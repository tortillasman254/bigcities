package com.example.bigcities.worldgen.plan;

import com.example.bigcities.BigCities;
import com.example.bigcities.config.BCConfig;
import com.example.bigcities.worldgen.piece.CityPiece;
import com.example.bigcities.worldgen.piece.CityPiece.Kind;
import com.example.bigcities.worldgen.piece.HeightGrid;
import com.example.bigcities.worldgen.plan.LandmarkDef.District;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.pools.EmptyPoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds the whole city plan (roads, plaza, rows of lots, landmarks, walls, towers, field belt) and emits pieces.
 *
 * <p>Why not a plain jigsaw: the jigsaw engine caps a structure at 128 blocks from its centre and (worse) at depth 7, and
 * cannot lay a regular grid. Here the layout is computed in code, while buildings still come from template pools:
 * every lot asks a pool for an element, rotates it so its {@code minecraft:building_entrance} jigsaw faces the street and
 * places it as a regular {@link PoolElementStructurePiece} (so vanilla processors and entity templates keep working).</p>
 *
 * <p>Geometry (all relative to the city centre, R = half size 126..134): plaza in the middle, E-W streets every ~27-31 blocks,
 * N-S streets at +-20 (main) and +-60, rows of lots on both sides of each E-W street, wall ring at R-34, agricultural belt outside.
 * The engine only loads structure pieces within 8 chunks of the start chunk, hence the hard cap R &lt;= 134.</p>
 */
public final class CityPlanner {
    /** extraHousePools ids already reported as invalid (worldgen runs on several threads). */
    private static final java.util.Set<String> BAD_POOL_IDS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    // ---------------------------------------------------------------- inputs
    private final Structure.GenerationContext ctx;
    private final Variant variant;
    private final CityTerrain terrain;
    private final RandomSource rng;
    private final StructurePiecesBuilder out;
    private final StructureTemplateManager mgr;
    private final Registry<StructureTemplatePool> pools;
    private final Theme theme;
    private final int cx, cz, R, Rb;
    private final Tile tile;
    private final Archetype arch;
    /** half = distance from the tile centre to its edge (city: R). ext* = side is the OUTSIDE of the capital (wall + belt); false = avenue shared with a neighbour tile. */
    private final int half;
    private final boolean extN, extE, extS, extW;
    private final int limN, limE, limS, limW; // inner usable extent per side

    /**
     * One 256x256 tile of a capital (or null for a stand-alone city). Tiles of a capital are separate structure starts placed 16 chunks
     * apart: the engine links a start only to chunks within 8 chunks, so one start can never exceed ~270 blocks, but several aligned
     * starts can tile an arbitrarily large metropolis. Interior sides get an avenue on the shared boundary instead of a wall.
     */
    public record Tile(int half, boolean n, boolean e, boolean s, boolean w, boolean center, boolean waystone, Archetype arch, long key) {}

    /**
     * Identity stored in the PLAZA piece (param c) so the runtime (titles, events) reads exactly what worldgen used, even for capitals
     * spawned by command away from the capital grid: bit 0 = present, bits 1-4 colour, bit 5 = capital tile, bits 6-9 archetype,
     * bits 10-14 / 15-19 = tile i / j + 16 (the capital centre chunk is the start chunk minus 16 * (i, j)).
     */
    private int identityMeta() {
        int m = 1 | ((bannerColor() - 1) << 1);
        if (tile != null) {
            net.minecraft.world.level.ChunkPos c = new net.minecraft.world.level.ChunkPos(tile.key());
            int i = Math.floorDiv((cx >> 4) - c.x, com.example.bigcities.worldgen.CapitalGrid.TILE_CHUNKS);
            int j = Math.floorDiv((cz >> 4) - c.z, com.example.bigcities.worldgen.CapitalGrid.TILE_CHUNKS);
            m |= 1 << 5 | arch.ordinal() << 6 | (i + 16) << 10 | (j + 16) << 15;
        }
        return m;
    }

    /** Banner colour of the city (DyeColor id + 1, 0 = none), shared by all tiles of a capital: see {@link com.example.bigcities.worldgen.CityNames}. */
    private int bannerColor() {
        long key = tile == null ? net.minecraft.world.level.ChunkPos.asLong(cx >> 4, cz >> 4) : tile.key();
        return com.example.bigcities.worldgen.CityNames.color(ctx.seed(), key).getId() + 1;
    }

    // ---------------------------------------------------------------- results (for logging / tests)
    public int houses, workshops, landmarks, fields, villagerPieces, lots, skippedLots, pieces;
    public final Map<String, Integer> landmarkCounts = new HashMap<>();
    public final Map<String, Integer> fieldCounts = new HashMap<>();
    /** house templates actually placed, by template name (debug log): shows how much of the custom catalogue is used. */
    public final Map<String, Integer> houseKinds = new HashMap<>();

    private final List<int[]> placedLandmarks = new ArrayList<>(); // {groupHash, x, z}

    // pieces are staged in layers so the final order is: roads, plaza, lots, buildings, walls, fields
    private final List<net.minecraft.world.level.levelgen.structure.StructurePiece> roadPieces = new ArrayList<>();
    private final List<net.minecraft.world.level.levelgen.structure.StructurePiece> lotPieces = new ArrayList<>();
    private final List<net.minecraft.world.level.levelgen.structure.StructurePiece> buildingPieces = new ArrayList<>();
    private final List<net.minecraft.world.level.levelgen.structure.StructurePiece> wallPieces = new ArrayList<>();
    private final List<net.minecraft.world.level.levelgen.structure.StructurePiece> fieldPieces = new ArrayList<>();

    public CityPlanner(Structure.GenerationContext ctx, Variant variant, CityTerrain terrain, int cx, int cz, int R, StructurePiecesBuilder out) {
        this(ctx, variant, terrain, cx, cz, R, out, null);
    }

    public CityPlanner(Structure.GenerationContext ctx, Variant variant, CityTerrain terrain, int cx, int cz, int R, StructurePiecesBuilder out, Tile tile) {
        this.ctx = ctx;
        this.variant = variant;
        this.terrain = terrain;
        this.rng = RandomSource.create(ctx.random().nextLong());
        this.out = out;
        this.mgr = ctx.structureTemplateManager();
        this.pools = ctx.registryAccess().registryOrThrow(Registries.TEMPLATE_POOL);
        this.theme = Theme.pick(rng);
        this.cx = cx; this.cz = cz; this.R = R;
        this.Rb = R - 30;
        this.tile = tile;
        this.arch = tile == null ? Archetype.CENTER : tile.arch();
        this.half = tile == null ? R : tile.half();
        this.extN = tile == null || tile.n(); this.extE = tile == null || tile.e();
        this.extS = tile == null || tile.s(); this.extW = tile == null || tile.w();
        this.limN = extN ? Rb - 4 : half - 4; this.limE = extE ? Rb - 4 : half - 4;
        this.limS = extS ? Rb - 4 : half - 4; this.limW = extW ? Rb - 4 : half - 4;
    }

    public Theme theme() { return theme; }

    // ---------------------------------------------------------------- layout primitives

    /** Road line: runs along X (ew) or Z; off = offset from centre of the perpendicular axis. */
    private record Line(boolean ew, int off, int hw, boolean main, boolean boundary) {
        Line(boolean ew, int off, int hw, boolean main) { this(ew, off, hw, main, false); }
    }

    /** A strip of lots next to a road. origin is the first cell adjacent to the road; depth grows away from the road. */
    private static final class Row {
        final int ox, oz; final Direction along, front; final int length, depth; final District district; final boolean plaza;
        Row(int ox, int oz, Direction along, Direction front, int length, int depth, District district, boolean plaza) {
            this.ox = ox; this.oz = oz; this.along = along; this.front = front; this.length = length; this.depth = depth; this.district = district; this.plaza = plaza;
        }
        int x(int u, int d) { return ox + along.getStepX() * u - front.getStepX() * d; }
        int z(int u, int d) { return oz + along.getStepZ() * u - front.getStepZ() * d; }
        boolean alongX() { return along.getAxis() == Direction.Axis.X; }
    }

    private final List<Line> lines = new ArrayList<>();
    private final List<Row> rows = new ArrayList<>();
    private District[] quadrantRole = new District[4];

    // ---------------------------------------------------------------- entry point

    public void plan() {
        long t0 = System.nanoTime();
        layoutLines();
        buildRows();
        emitRoads();
        emitPlaza();
        List<Pick> picks = pickLandmarks();
        fillRows(picks);
        if (BCConfig.WALLS.get()) emitWalls();
        emitWaystone();
        if (BCConfig.FIELDS.get()) emitFields();
        for (var p : roadPieces) out.addPiece(p);
        for (var p : lotPieces) out.addPiece(p);
        for (var p : buildingPieces) out.addPiece(p);
        for (var p : wallPieces) out.addPiece(p);
        for (var p : fieldPieces) out.addPiece(p);
        pieces = roadPieces.size() + lotPieces.size() + buildingPieces.size() + wallPieces.size() + fieldPieces.size();
        if (BCConfig.DEBUG_LOG.get()) {
            BigCities.LOGGER.info("[bigcities] planned {} city R={} at {},{}: theme={} houses={} workshops={} landmarks={} {} fields={} {} villagerPieces={} lots={} skipped={} pieces={} in {} ms houseKinds={}",
                    variant.id, R, cx, cz, theme.id + "/" + arch, houses, workshops, landmarks, landmarkCounts, fields, fieldCounts, villagerPieces, lots, skippedLots, pieces, (System.nanoTime() - t0) / 1_000_000, houseKinds);
        }
    }

    // ---------------------------------------------------------------- lines & rows

    private void layoutLines() {
        // E-W streets: main streets at +-14, then every 26 blocks in the commercial core (rows 11 deep, room for landmarks)
        // and every 22 blocks further out (rows 9 deep, dense housing), while the street still fits inside the wall.
        int[] offs = {14, 40, 62, 84, 106};
        for (int s = -1; s <= 1; s += 2) {
            int limit = (s < 0 ? limN : limS) - 2;
            for (int i = 0; i < offs.length; i++) {
                if (offs[i] > limit) break;
                int jit = (arch != Archetype.CENTER && i > 0) ? rng.nextInt(7) - 3 : 0;
                lines.add(new Line(true, s * (offs[i] + jit), i == 0 ? 2 : 1, i == 0));
            }
        }
        // N-S: main at +-20, secondary at +-60 and +-100 (if inside)
        lines.add(new Line(false, -20, 2, true));
        lines.add(new Line(false, 20, 2, true));
        for (int off : new int[]{60, 100}) {
            int jw = arch != Archetype.CENTER ? rng.nextInt(9) - 4 : 0, je = arch != Archetype.CENTER ? rng.nextInt(9) - 4 : 0;
            if (limW > off + 6) lines.add(new Line(false, -(off + jw), 1, false));
            if (limE > off + 6) lines.add(new Line(false, off + je, 1, false));
        }
        // avenues on the shared tile boundaries (capital tiles only); the neighbour tile paints the other half
        if (tile != null) {
            if (!extN) lines.add(new Line(true, -half, 3, false, true));
            if (!extS) lines.add(new Line(true, half, 3, false, true));
            if (!extW) lines.add(new Line(false, -half, 3, false, true));
            if (!extE) lines.add(new Line(false, half, 3, false, true));
        }
        // district roles of the four quadrants: one inn quarter, one artisan quarter, two residential
        District[] roles = {District.INN, District.ARTISAN, District.RESIDENTIAL, District.RESIDENTIAL};
        for (int i = roles.length - 1; i > 0; i--) { int j = rng.nextInt(i + 1); District t = roles[i]; roles[i] = roles[j]; roles[j] = t; }
        quadrantRole = roles;
        if (arch != Archetype.CENTER) {      // the quarter's personality dominates three quadrants, the fourth stays random
            int odd = rng.nextInt(4);
            for (int i = 0; i < 4; i++) if (i != odd) quadrantRole[i] = arch.role();
        }
    }

    private District districtAt(int x, int z) {
        int dx = x - cx, dz = z - cz;
        int d = Math.max(Math.abs(dx), Math.abs(dz));
        boolean peri = (extE && dx >= Rb - 22) || (extW && -dx >= Rb - 22) || (extN && -dz >= Rb - 22) || (extS && dz >= Rb - 22);
        if (peri) return District.PERIPHERY;
        if (d < 48 && Math.abs(dx) < 62 && Math.abs(dz) < 42) return arch == Archetype.CENTER ? District.CENTER : arch.role();
        int q = (dx >= 0 ? 1 : 0) + (dz >= 0 ? 2 : 0);
        if (d > (tile != null ? 110 : 84)) return District.RESIDENTIAL;
        return quadrantRole[q];
    }

    private void buildRows() {
        List<Line> ns = new ArrayList<>();
        for (Line l : lines) if (!l.ew) ns.add(l);
        List<Line> ewSorted = new ArrayList<>();
        for (Line l : lines) if (l.ew) ewSorted.add(l);
        ewSorted.sort((a, b) -> Integer.compare(a.off, b.off));

        for (int idx = 0; idx < ewSorted.size(); idx++) {
            Line l = ewSorted.get(idx);
            for (int side = -1; side <= 1; side += 2) {
                if (l.boundary && side == Integer.signum(l.off)) continue; // the outer side belongs to the neighbour tile
                // side -1 = row north of the road (front faces SOUTH), +1 = south of the road (front faces NORTH)
                Line next = null;
                for (Line o : ewSorted) {
                    if (side < 0 && o.off < l.off && (next == null || o.off > next.off)) next = o;
                    if (side > 0 && o.off > l.off && (next == null || o.off < next.off)) next = o;
                }
                boolean inner = l.main && ((side < 0 && l.off > 0) || (side > 0 && l.off < 0)); // faces the plaza band
                int depth;
                if (inner) depth = 11;
                else if (next == null) depth = Math.min(9, (l.off < 0 ? limN : limS) - (Math.abs(l.off) + l.hw + 1) + 1);
                else depth = Math.max(7, Math.min(11, (Math.abs(next.off - l.off) - l.hw - next.hw - 1) / 2));
                if (depth < 6) continue;
                int roadEdgeZ = cz + l.off + side * l.hw;
                int oz = roadEdgeZ + side;
                Direction front = side < 0 ? Direction.SOUTH : Direction.NORTH;
                // blocked x ranges: N-S roads (+1 clearance) and plaza band for inner rows / plaza frontage
                List<int[]> blocked = new ArrayList<>();
                for (Line n : ns) blocked.add(new int[]{cx + n.off - n.hw - 1, cx + n.off + n.hw + 1});
                int a = cx - limW, b = cx + limE;
                for (int[] seg : segments(a, b, blocked)) {
                    int len = seg[1] - seg[0] + 1;
                    if (len < 8) continue;
                    boolean plazaBand = seg[0] >= cx - 19 && seg[1] <= cx + 19;
                    if (inner && plazaBand) continue; // that side is the plaza itself
                    boolean plaza = l.main && !inner && plazaBand;
                    int mx = (seg[0] + seg[1]) / 2;
                    District di = plaza ? District.PLAZA : districtAt(mx, oz);
                    rows.add(new Row(seg[0], oz, Direction.EAST, front, len, depth, di, plaza));
                }
            }
        }
        // rows beside the plaza on the N-S main streets, outer sides, between the two E-W main streets
        for (int sx = -1; sx <= 1; sx += 2) {
            int roadEdgeX = cx + sx * (20 + 2);
            int ox = roadEdgeX + sx;
            Direction front = sx < 0 ? Direction.EAST : Direction.WEST;
            rows.add(new Row(ox, cz - 11, Direction.SOUTH, front, 23, 11, District.PLAZA, true));
        }
    }

    private static List<int[]> segments(int a, int b, List<int[]> blocked) {
        List<int[]> out = new ArrayList<>();
        List<int[]> bl = new ArrayList<>(blocked);
        bl.sort((p, q) -> Integer.compare(p[0], q[0]));
        int cur = a;
        for (int[] r : bl) {
            if (r[1] < cur || r[0] > b) continue;
            if (r[0] > cur) out.add(new int[]{cur, Math.min(b, r[0] - 1)});
            cur = Math.max(cur, r[1] + 1);
        }
        if (cur <= b) out.add(new int[]{cur, b});
        return out;
    }

    // ---------------------------------------------------------------- roads & plaza

    private void emitRoads() {
        long base = rng.nextLong();
        int minX = cx - half, maxX = cx + half - 1, minZ = cz - half, maxZ = cz + half - 1; // tile rectangle (city: the whole footprint)
        for (int pass = 0; pass < 2; pass++) {
            for (Line l : lines) {
                if ((l.main || l.boundary) != (pass == 1)) continue;
                int hw = l.hw;
                int kind = l.main || l.boundary ? Variant.RoadKind.MAIN : Variant.RoadKind.SECONDARY;
                if (l.ew) {
                    int x1 = extW ? cx - limW : minX, x2 = extE ? cx + limE : maxX;
                    int z1 = Math.max(minZ, cz + l.off - hw), z2 = Math.min(maxZ, cz + l.off + hw);
                    HeightGrid g = addRoad(new BoundingBox(x1, 0, z1, x2, 0, z2), true, kind, base + l.off);
                    avenueTrees(l, g, x1, x2, Math.floorMod((int) (base + l.off), 9));
                    if (l.main) {   // main streets cross the wall and continue as farm tracks, on exterior sides only
                        if (extW) {
                            addRoad(new BoundingBox(cx - Rb, 0, z1, cx - limW - 1, 0, z2), true, Variant.RoadKind.MAIN, base + l.off + 1);
                            addRoad(new BoundingBox(cx - R, 0, cz + l.off - 1, cx - Rb - 1, 0, cz + l.off + 1), true, Variant.RoadKind.TRACK, base + l.off + 3);
                        }
                        if (extE) {
                            addRoad(new BoundingBox(cx + limE + 1, 0, z1, cx + Rb, 0, z2), true, Variant.RoadKind.MAIN, base + l.off + 2);
                            addRoad(new BoundingBox(cx + Rb + 1, 0, cz + l.off - 1, cx + R, 0, cz + l.off + 1), true, Variant.RoadKind.TRACK, base + l.off + 4);
                        }
                    }
                } else {
                    int z1 = extN ? cz - limN : minZ, z2 = extS ? cz + limS : maxZ;
                    int x1 = Math.max(minX, cx + l.off - hw), x2 = Math.min(maxX, cx + l.off + hw);
                    HeightGrid g = addRoad(new BoundingBox(x1, 0, z1, x2, 0, z2), false, kind, base + l.off);
                    avenueTrees(l, g, z1, z2, Math.floorMod((int) (base + l.off), 9));
                    if (l.main) {
                        if (extN) {
                            addRoad(new BoundingBox(x1, 0, cz - Rb, x2, 0, cz - limN - 1), false, Variant.RoadKind.MAIN, base + l.off + 1);
                            addRoad(new BoundingBox(cx + l.off - 1, 0, cz - R, cx + l.off + 1, 0, cz - Rb - 1), false, Variant.RoadKind.TRACK, base + l.off + 3);
                        }
                        if (extS) {
                            addRoad(new BoundingBox(x1, 0, cz + limS + 1, x2, 0, cz + Rb), false, Variant.RoadKind.MAIN, base + l.off + 2);
                            addRoad(new BoundingBox(cx + l.off - 1, 0, cz + Rb + 1, cx + l.off + 1, 0, cz + R), false, Variant.RoadKind.TRACK, base + l.off + 4);
                        }
                    }
                }
            }
        }
    }

    private HeightGrid addRoad(BoundingBox flat, boolean alongX, int kind, long seed) {
        int gy = terrain.ground((flat.minX() + flat.maxX()) / 2, (flat.minZ() + flat.maxZ()) / 2);
        BoundingBox bb = new BoundingBox(flat.minX(), gy - 24, flat.minZ(), flat.maxX(), gy + 24, flat.maxZ());
        HeightGrid g = HeightGrid.followBridged(terrain, bb, alongX, 44);   // rivers and lakes are bridged, open sea is not
        roadPieces.add(new CityPiece(Kind.ROAD, variant, bb, g, seed, alongX ? 1 : 0, kind, Math.floorMod((int) seed, 9), 0));
        return g;
    }

    /**
     * Capital avenues: a row of trees down the middle of the tile-boundary avenues. Only the tile on the south / east side of the avenue
     * plants them, one block inside its own half, so the crowns never reach the neighbour tile (which paints its half separately and
     * would cut them). Trees keep clear of the tile corners, of the street crossings (the neighbours' street offsets are the same
     * +-20 / +-60 / +-100 pattern, jittered by at most 4) and of the lamp posts.
     */
    private void avenueTrees(Line l, HeightGrid g, int from, int to, int lampPhase) {
        if (!l.boundary || l.off > 0 || variant == Variant.DESERT) return;
        int fixed = l.ew ? cz + l.off + 1 : cx + l.off + 1;       // cross index 1 of this tile's half (cross 0 = the avenue centre line)
        for (int a = from + 10; a <= to - 10; a += 11) {
            int rel = a - (l.ew ? cx : cz);
            int ar = Math.abs(rel);
            if (Math.abs(ar - 20) <= 5 || Math.abs(ar - 60) <= 8 || Math.abs(ar - 100) <= 8 || ar <= 3) continue;
            if (Math.floorMod(a - from + lampPhase, 9) <= 1 || Math.floorMod(a - from + lampPhase, 9) == 8) continue;
            int x = l.ew ? a : fixed, z = l.ew ? fixed : a;
            if (terrain.wet(x, z) || g.blocked(x, z)) continue;
            int y = g.y(x, z);
            BoundingBox bb = new BoundingBox(x - 1, y, z - 1, x + 1, y + 7, z + 1);
            lotPieces.add(new CityPiece(Kind.DECOR, variant, bb, HeightGrid.flat(bb, y), rng.nextLong(), 2, 0, 0, 0));
        }
    }

    private void emitPlaza() {
        int y = terrain.ground(cx, cz);
        BoundingBox bb = new BoundingBox(cx - 17, y - 10, cz - 11, cx + 17, y + 14, cz + 11);
        roadPieces.add(new CityPiece(Kind.PLAZA, variant, bb, HeightGrid.flat(bb, y), rng.nextLong(), 1, arch.plazaStyle, identityMeta(), 0));
        bump(arch.plazaStyle == 0 ? "market_square" : "square_style_" + arch.plazaStyle, true);
    }

    // ---------------------------------------------------------------- landmarks

    private final Map<StructurePoolElement, int[]> dimCache = new HashMap<>();

    /** {depth, width} of a template as seen from the street (depth = extent along the entrance axis), or null when unusable. */
    private int[] dims(StructurePoolElement el) {
        return dimCache.computeIfAbsent(el, e -> {
            try {
                Direction f0 = null;
                for (StructureTemplate.StructureBlockInfo info : e.getShuffledJigsawBlocks(mgr, BlockPos.ZERO, Rotation.NONE, rng)) {
                    if (info.nbt() != null && "minecraft:building_entrance".equals(info.nbt().getString("name"))) { f0 = JigsawBlock.getFrontFacing(info.state()); break; }
                }
                BoundingBox b = e.getBoundingBox(mgr, BlockPos.ZERO, Rotation.NONE);
                if (b.getXSpan() < 3 || b.getZSpan() < 3) return new int[]{999, 999};
                boolean xAxis = f0 == null || f0.getAxis() == Direction.Axis.X;
                return xAxis ? new int[]{b.getXSpan(), b.getZSpan()} : new int[]{b.getZSpan(), b.getXSpan()};
            } catch (Exception ex) {
                BigCities.LOGGER.debug("[bigcities] could not measure pool element {}: {}", e, ex.toString());
                return new int[]{999, 999};
            }
        });
    }

    /** Smallest street frontage any template of the group needs for this biome. */
    private int groupMinWidth(LandmarkManager.Group g) {
        int best = 999;
        for (LandmarkDef d : g.variants) {
            ResourceLocation pl = d.poolFor(variant.id);
            if (pl == null) continue;
            StructureTemplatePool p = pools.getOptional(pl).orElse(null);
            if (p == null) continue;
            for (StructurePoolElement el : p.getShuffledTemplates(rng)) {
                if (el == EmptyPoolElement.INSTANCE) continue;
                best = Math.min(best, dims(el)[1]);
            }
        }
        return best;
    }

    /** Smallest street depth any template of the group needs for this biome. */
    private int groupMinDepth(LandmarkManager.Group g) {
        int best = 999;
        for (LandmarkDef d : g.variants) {
            ResourceLocation pl = d.poolFor(variant.id);
            if (pl == null) continue;
            StructureTemplatePool p = pools.getOptional(pl).orElse(null);
            if (p == null) continue;
            for (StructurePoolElement el : p.getShuffledTemplates(rng)) {
                if (el == EmptyPoolElement.INSTANCE) continue;
                best = Math.min(best, dims(el)[0]);
            }
        }
        return best;
    }

    private record Pick(Row row, int offset, LandmarkManager.Group group) {}

    private List<Pick> pickLandmarks() {
        Map<String, LandmarkManager.Group> groups = LandmarkManager.groups();
        List<Pick> picks = new ArrayList<>();
        if (groups.isEmpty()) return picks;
        int slots = 0;
        for (Row r : rows) slots += r.length / 10;
        double budget = slots * 0.19;
        double sum = 0;
        Map<String, Double> w = new HashMap<>();
        if (tile != null && !tile.center()) groups.remove("town_hall");
        for (var g : groups.values()) {
            double tw = g.weight * g.themeWeights.getOrDefault(theme.id, 1.0) * arch.landmarkMult(g.id);
            // groups whose pools exist for this biome only
            boolean has = false;
            for (LandmarkDef d : g.variants) if (d.poolFor(variant.id) != null) has = true;
            if (!has) tw = 0;
            w.put(g.id, tw);
            sum += tw;
        }
        if (sum <= 0) return picks;
        for (var g : groups.values()) {
            double tw = w.get(g.id);
            if (tw <= 0) continue;
            int n = (int) Math.round(budget * tw / sum + (rng.nextDouble() - 0.5));
            double am = arch.landmarkMult(g.id);
            int effMin = am >= 1.5 || arch == Archetype.CENTER ? g.min : g.min / 2;
            int effMax = (int) Math.ceil(g.max * Math.max(1.0, am));
            n = Math.max(effMin, Math.min(effMax, n));
            for (int i = 0; i < n; i++) {
                // choose a row by district match (weighted by length), try a few random offsets respecting min distance
                for (int attempt = 0; attempt < 12; attempt++) {
                    int need = groupMinDepth(g);
                    double tot = 0;
                    for (Row r : rows) if (g.districts.contains(r.district) && r.depth >= need) tot += r.length;
                    if (tot <= 0) break;
                    double x = rng.nextDouble() * tot;
                    Row chosen = null;
                    for (Row r : rows) { if (!g.districts.contains(r.district) || r.depth < need) continue; x -= r.length; if (x <= 0) { chosen = r; break; } }
                    if (chosen == null) continue;
                    int off = rng.nextInt(Math.max(1, chosen.length - groupMinWidth(g) - 2));
                    int px = chosen.x(off, 0), pz = chosen.z(off, 0);
                    boolean ok = true;
                    for (int[] pl : placedLandmarks) {
                        if (pl[0] == g.id.hashCode() && Math.hypot(pl[1] - px, pl[2] - pz) < g.minDistance) { ok = false; break; }
                    }
                    if (!ok && attempt < 11) continue;
                    if (!ok && g.min <= i) break; // beyond the minimum, respect distance strictly
                    placedLandmarks.add(new int[]{g.id.hashCode(), px, pz});
                    picks.add(new Pick(chosen, off, g));
                    break;
                }
            }
        }
        // per row, sorted by offset
        picks.sort((a, b) -> Integer.compare(a.offset, b.offset));
        return picks;
    }

    // ---------------------------------------------------------------- filling rows with buildings

    private final List<Holder> houseSources = new ArrayList<>();

    private record Holder(StructureTemplatePool pool, double weight) {}

    private StructureTemplatePool pool(String path) {
        return pools.getOptional(new ResourceLocation("bigcities", "city/" + variant.id + "/" + path)).orElse(null);
    }

    private StructurePoolElement draw(StructureTemplatePool p) {
        if (p == null || p.size() == 0) return null;
        for (int i = 0; i < 4; i++) {
            StructurePoolElement e = p.getRandomTemplate(rng);
            if (e != EmptyPoolElement.INSTANCE) return e;
        }
        return null;
    }

    private StructurePoolElement drawHouse() {
        if (houseSources.isEmpty()) {
            StructureTemplatePool base = pool("houses");
            if (base != null) houseSources.add(new Holder(base, 4.0));
            for (String id : BCConfig.EXTRA_HOUSE_POOLS.get(variant.id).get()) {
                try {
                    StructureTemplatePool p = pools.getOptional(new ResourceLocation(id)).orElse(null);
                    if (p != null && p.size() > 0) houseSources.add(new Holder(p, 1.5));
                } catch (Exception ex) {
                    if (BAD_POOL_IDS.add(id)) BigCities.LOGGER.warn("[bigcities] extraHousePools_{}: invalid pool id '{}' ({})", variant.id, id, ex.toString());
                }
            }
        }
        if (houseSources.isEmpty()) return null;
        double tot = 0;
        for (Holder h : houseSources) tot += h.weight;
        double x = rng.nextDouble() * tot;
        for (Holder h : houseSources) { x -= h.weight; if (x <= 0) return draw(h.pool); }
        return draw(houseSources.get(0).pool);
    }

    private record Fit(Rotation rot, BoundingBox bb0, int w, int d) {}

    private Fit fit(StructurePoolElement el, Row row, int maxW, int maxD) {
        try {
            Direction desired = row.front;
            Rotation rot = null;
            Direction f0 = null;
            for (StructureTemplate.StructureBlockInfo info : el.getShuffledJigsawBlocks(mgr, BlockPos.ZERO, Rotation.NONE, rng)) {
                if (info.nbt() != null && "minecraft:building_entrance".equals(info.nbt().getString("name"))) {
                    f0 = JigsawBlock.getFrontFacing(info.state());
                    break;
                }
            }
            if (f0 != null && f0.getAxis().isHorizontal()) {
                for (Rotation r : Rotation.values()) if (r.rotate(f0) == desired) { rot = r; break; }
            } else {
                rot = Rotation.getRandom(rng);
            }
            if (rot == null) return null;
            BoundingBox bb0 = el.getBoundingBox(mgr, BlockPos.ZERO, rot);
            int sx = bb0.getXSpan(), sz = bb0.getZSpan();
            if (sx < 3 || sz < 3) return null; // template missing => empty
            int w = row.alongX() ? sx : sz, d = row.alongX() ? sz : sx;
            if (w > maxW || d > maxD) return null;
            return new Fit(rot, bb0, w, d);
        } catch (Exception e) {
            BigCities.LOGGER.debug("[bigcities] element rejected", e);
            return null;
        }
    }

    /** Places a template at row position u. Returns its width or 0 if the lot is unusable (water / cliff). */
    private int place(Row row, int u, StructurePoolElement el, Fit fit, boolean allowVillagers) {
        int x1 = row.x(u, 0), z1 = row.z(u, 0), x2 = row.x(u + fit.w - 1, fit.d - 1), z2 = row.z(u + fit.w - 1, fit.d - 1);
        int minX = Math.min(x1, x2), maxX = Math.max(x1, x2), minZ = Math.min(z1, z2), maxZ = Math.max(z1, z2);
        int fx = row.x(u + fit.w / 2, 0), fz = row.z(u + fit.w / 2, 0);
        int y = terrain.ground(fx, fz);
        if (terrain.rectBlocked(minX, minZ, maxX, maxZ)) return 0;
        if (terrain.maxDeviation(minX, minZ, maxX, maxZ, y) > 6) return 0;
        BlockPos pos = new BlockPos(minX - fit.bb0.minX(), y - fit.bb0.minY(), minZ - fit.bb0.minZ());
        BoundingBox bbw = fit.bb0.moved(pos.getX(), pos.getY(), pos.getZ());
        BoundingBox padBox = new BoundingBox(minX, y - 12, minZ, maxX, y + 16, maxZ);
        lotPieces.add(new CityPiece(Kind.PAD, variant, padBox, HeightGrid.flat(padBox, y), 0L, 0, 0, 0, 0));
        buildingPieces.add(new PoolElementStructurePiece(mgr, el, pos, 1, fit.rot, bbw));
        if (allowVillagers) addVillagers(el, pos, fit.rot);
        // back yard: whatever depth the building leaves free in the row becomes a small fenced garden bed
        int yard = row.depth - fit.d - 1;
        if (yard >= 3 && fit.w >= 5 && rng.nextInt(3) != 0) {
            int ya = row.x(u + 1, fit.d + 1), yb = row.z(u + 1, fit.d + 1), yc = row.x(u + fit.w - 2, row.depth - 1), yd = row.z(u + fit.w - 2, row.depth - 1);
            BoundingBox yb2 = new BoundingBox(Math.min(ya, yc), y - 8, Math.min(yb, yd), Math.max(ya, yc), y + 12, Math.max(yb, yd));
            if (!terrain.rectBlocked(yb2.minX(), yb2.minZ(), yb2.maxX(), yb2.maxZ())) {
                lotPieces.add(new CityPiece(Kind.DECOR, variant, yb2, HeightGrid.flat(yb2, y), rng.nextLong(), 1, 0, 0, 0));
            }
        }
        return fit.w;
    }

    private void addVillagers(StructurePoolElement el, BlockPos pos, Rotation rot) {
        double frac = BCConfig.INITIAL_VILLAGER_FRACTION.get();
        if (frac <= 0) return;
        StructureTemplatePool vp = pool("villagers");
        if (vp == null) return;
        try {
            for (StructureTemplate.StructureBlockInfo info : el.getShuffledJigsawBlocks(mgr, pos, rot, rng)) {
                if (info.nbt() == null) continue;
                String pn = info.nbt().getString("pool");
                if (!pn.endsWith("/villagers") && !pn.endsWith("villagers")) continue;
                if (rng.nextDouble() >= frac) continue;
                StructurePoolElement ve = draw(vp);
                if (ve == null) continue;
                Direction fd = JigsawBlock.getFrontFacing(info.state());
                BlockPos origin = info.pos().relative(fd);
                BoundingBox vb = ve.getBoundingBox(mgr, origin, Rotation.NONE);
                buildingPieces.add(new PoolElementStructurePiece(mgr, ve, origin, 1, Rotation.NONE, vb));
                villagerPieces++;
            }
        } catch (Exception e) {
            BigCities.LOGGER.debug("[bigcities] villager jigsaw failed", e);
        }
    }

    private static int prio(District d) { return switch (d) { case PLAZA -> 0; case CENTER -> 1; case INN, ARTISAN -> 2; default -> 3; }; }

    private final List<LandmarkManager.Group> leftovers = new ArrayList<>();

    private void fillRows(List<Pick> picks) {
        Map<Row, List<Pick>> byRow = new HashMap<>();
        for (Pick p : picks) byRow.computeIfAbsent(p.row, k -> new ArrayList<>()).add(p);
        List<Row> order = new ArrayList<>(rows);
        order.sort((x, y) -> Integer.compare(prio(x.district), prio(y.district)));
        for (Row row : order) {
            List<Pick> mine = new ArrayList<>(byRow.getOrDefault(row, List.of()));
            // picks that failed in earlier rows migrate to the next compatible row
            for (var it = leftovers.iterator(); it.hasNext();) {
                LandmarkManager.Group g = it.next();
                if (g.districts.contains(row.district) && row.depth >= groupMinDepth(g)) { mine.add(new Pick(row, 0, g)); it.remove(); }
            }
            mine.sort((x, y) -> Integer.compare(x.offset, y.offset));
            int pi = 0, tries = 0;
            int u = 0;
            while (u < row.length - 4) {
                int remaining = row.length - u;
                int used = 0;
                if (pi < mine.size() && mine.get(pi).offset <= u + 9) {
                    used = placeLandmark(row, u, remaining, mine.get(pi).group);
                    if (used > 0) { pi++; tries = 0; u += used + 1; continue; }
                    if (++tries >= 5) { leftovers.add(mine.get(pi).group); pi++; tries = 0; }
                }
                used = placeOrdinary(row, u, remaining);
                u += (used > 0 ? used : 2) + 1;
                lots++;
            }
            for (; pi < mine.size(); pi++) leftovers.add(mine.get(pi).group);
        }
        if (BCConfig.DEBUG_LOG.get() && !leftovers.isEmpty()) {
            BigCities.LOGGER.info("[bigcities] {} landmark picks could not be placed: {}", leftovers.size(), leftovers.stream().map(g -> g.id).toList());
        }
    }

    private int placeLandmark(Row row, int u, int remaining, LandmarkManager.Group g) {
        for (int attempt = 0; attempt < 6; attempt++) {
            LandmarkDef def = g.pickVariant(rng, variant.id);
            if (def == null) return 0;
            StructureTemplatePool p = pools.getOptional(def.poolFor(variant.id)).orElse(null);
            StructurePoolElement el = draw(p);
            if (el == null) continue;
            Fit f = fit(el, row, remaining, row.depth);
            if (f == null) continue;
            int w = place(row, u, el, f, true);
            if (w > 0) {
                landmarks++;
                bump(g.id, true);
                return w;
            }
        }
        return 0;
    }

    private int placeOrdinary(Row row, int u, int remaining) {
        double r = rng.nextDouble();
        District d = row.district;
        double workshop = switch (d) { case ARTISAN -> 0.16; case CENTER, PLAZA -> 0.10; case PERIPHERY -> 0.06; case INN -> 0.07; default -> 0.04; } * theme.workshopFactor() * arch.workshopMult();
        double farm = switch (d) { case PERIPHERY -> 0.14; case RESIDENTIAL -> 0.05; default -> 0.02; } * theme.farmFactor();
        double stable = d == District.PERIPHERY ? 0.07 : 0.01;
        double enclave = (d == District.PLAZA ? 0.0 : d == District.CENTER ? 0.03 : d == District.PERIPHERY ? 0.12 : 0.07) * theme.farmFactor() * arch.enclaveMult();
        double temple = d == District.PLAZA ? 0.10 : 0.01;
        String kind;
        if ((r -= workshop) < 0) kind = "workshops";
        else if ((r -= farm) < 0) kind = "farmsteads";
        else if ((r -= stable) < 0) kind = "stables";
        else if ((r -= temple) < 0) kind = "temples";
        else if ((r -= enclave) < 0) kind = "enclave";
        else kind = "houses";
        if (kind.equals("enclave")) {
            int w = placeEnclave(row, u, remaining);
            if (w > 0) return w;
            kind = "houses";
        }
        for (int attempt = 0; attempt < 7; attempt++) {
            StructurePoolElement el = kind.equals("houses") ? drawHouse() : draw(pool(kind));
            if (el == null) { kind = "houses"; continue; }
            Fit f = fit(el, row, remaining, row.depth);
            if (f == null) { if (attempt > 3) kind = "houses"; continue; }
            int w = place(row, u, el, f, true);
            if (w > 0) {
                if (kind.equals("houses")) {
                    houses++;
                    String n = String.valueOf(el);
                    int i = n.lastIndexOf('/'), j = n.indexOf(']', i < 0 ? 0 : i);
                    if (i >= 0 && j > i) houseKinds.merge(n.substring(i + 1, j).replaceAll("_[0-9]+$", ""), 1, Integer::sum);
                } else workshops++;
                return w;
            }
            skippedLots++;
            return 0; // lot unusable here (water/cliff): move on
        }
        return 0;
    }

    private int placeEnclave(Row row, int u, int remaining) {
        // small garden-like plots inside the city
        int[][] opts = {{FieldTypes.GARDEN, 9, 9}, {FieldTypes.GARDEN, 13, 9}, {FieldTypes.BERRY, 10, 8}, {FieldTypes.BEEHIVES, 9, 8}, {FieldTypes.PEN, 11, 8},
                {FieldTypes.ORCHARD, 9, 9}, {FieldTypes.POND, 11, 9}, {FieldTypes.PUMPKIN, 10, 9}};
        int[] o = opts[rng.nextInt(opts.length)];
        int w = o[1], d = Math.min(o[2], row.depth);
        if (w > remaining) return 0;
        int x1 = row.x(u, 0), z1 = row.z(u, 0), x2 = row.x(u + w - 1, d - 1), z2 = row.z(u + w - 1, d - 1);
        int minX = Math.min(x1, x2), maxX = Math.max(x1, x2), minZ = Math.min(z1, z2), maxZ = Math.max(z1, z2);
        int y = terrain.ground(row.x(u + w / 2, 0), row.z(u + w / 2, 0));
        if (terrain.rectBlocked(minX, minZ, maxX, maxZ) || terrain.maxDeviation(minX, minZ, maxX, maxZ, y) > 5) return 0;
        addField(o[0], minX, minZ, maxX, maxZ, y, row.alongX() ? 0 : 1);
        return w;
    }

    // ---------------------------------------------------------------- walls, gates, towers

    private void emitWalls() {
        int t = 3; // thickness
        List<Integer> gateX = new ArrayList<>(); // N-S main streets -> gates on N and S walls
        for (Line l : lines) if (!l.ew && l.main) gateX.add(l.off);
        List<Integer> gateZ = new ArrayList<>();
        for (Line l : lines) if (l.ew && l.main) gateZ.add(l.off);
        int half3 = 3;
        int tMinX = cx - half, tMaxX = cx + half - 1, tMinZ = cz - half, tMaxZ = cz + half - 1;
        // plain openings (no arch) where the avenue shared with a neighbouring tile crosses the wall
        List<int[]> openX = new ArrayList<>(), openZ = new ArrayList<>();
        if (!extW) openX.add(new int[]{cx - half - 4, cx - half + 4});
        if (!extE) openX.add(new int[]{cx + half - 4, cx + half + 4});
        if (!extN) openZ.add(new int[]{cz - half - 4, cz - half + 4});
        if (!extS) openZ.add(new int[]{cz + half - 4, cz + half + 4});
        // N and S walls (run along X)
        for (int s = -1; s <= 1; s += 2) {
            if (s < 0 ? !extN : !extS) continue;
            int z0 = s < 0 ? cz - Rb : cz + Rb - (t - 1);
            Direction out = s < 0 ? Direction.NORTH : Direction.SOUTH;
            List<int[]> gaps = new ArrayList<>(openX);
            for (int g : gateX) gaps.add(new int[]{cx + g - half3, cx + g + half3});
            int from = extW ? cx - Rb : tMinX, to = extE ? cx + Rb : tMaxX;
            for (int[] seg : segments(from, to, gaps)) addWall(seg[0], z0, seg[1], z0 + t - 1, true, out);
            for (int g : gateX) addGate(cx + g - half3, z0, cx + g + half3, z0 + t - 1, true, out);
        }
        for (int s = -1; s <= 1; s += 2) {
            if (s < 0 ? !extW : !extE) continue;
            int x0 = s < 0 ? cx - Rb : cx + Rb - (t - 1);
            Direction out = s < 0 ? Direction.WEST : Direction.EAST;
            List<int[]> gaps = new ArrayList<>(openZ);
            for (int g : gateZ) gaps.add(new int[]{cz + g - half3, cz + g + half3});
            int from = extN ? cz - Rb : tMinZ, to = extS ? cz + Rb : tMaxZ;
            for (int[] seg : segments(from, to, gaps)) addWall(x0, seg[0], x0 + t - 1, seg[1], false, out);
            for (int g : gateZ) addGate(x0, cz + g - half3, x0 + t - 1, cz + g + half3, false, out);
        }
        if (BCConfig.TOWERS.get()) {
            for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2) {
                if (!(sx < 0 ? extW : extE) || !(sz < 0 ? extN : extS)) continue; // only convex corners of the capital
                addTower(cx + sx * (Rb - 1), cz + sz * (Rb - 1), sz < 0 ? Direction.SOUTH : Direction.NORTH);
            }
            for (int g : gateX) for (int s = -1; s <= 1; s += 2) for (int e = -1; e <= 1; e += 2) {
                if (s < 0 ? !extN : !extS) continue;
                addTower(cx + g + e * (half3 + 4), cz + s * (Rb - 1), s < 0 ? Direction.SOUTH : Direction.NORTH);
            }
            for (int g : gateZ) for (int s = -1; s <= 1; s += 2) for (int e = -1; e <= 1; e += 2) {
                if (s < 0 ? !extW : !extE) continue;
                addTower(cx + s * (Rb - 1), cz + g + e * (half3 + 4), s < 0 ? Direction.EAST : Direction.WEST);
            }
            for (int s = -1; s <= 1; s += 2) {   // intermediate towers on long stretches
                if (extN) addTower(cx + (s * 56), cz - (Rb - 1), Direction.SOUTH);
                if (extS) addTower(cx + (s * 56), cz + (Rb - 1), Direction.NORTH);
                if (extW) addTower(cx - (Rb - 1), cz + (s * 56), Direction.EAST);
                if (extE) addTower(cx + (Rb - 1), cz + (s * 56), Direction.WEST);
            }
        }
    }

    private void addWall(int x1, int z1, int x2, int z2, boolean alongX, Direction out) {
        int gy = terrain.ground((x1 + x2) / 2, (z1 + z2) / 2);
        BoundingBox bb = new BoundingBox(x1, gy - 24, z1, x2, gy + 24, z2);
        wallPieces.add(new CityPiece(Kind.WALL, variant, bb, HeightGrid.follow(terrain, bb, true), 0L, alongX ? 1 : 0, out.get2DDataValue(), 0, 0));
    }

    private void addGate(int x1, int z1, int x2, int z2, boolean alongX, Direction out) {
        int gy = terrain.ground((x1 + x2) / 2, (z1 + z2) / 2);
        BoundingBox bb = new BoundingBox(x1, gy - 2, z1, x2, gy + 12, z2);
        wallPieces.add(new CityPiece(Kind.GATE, variant, bb, HeightGrid.flat(bb, gy), 0L, alongX ? 1 : 0, out.get2DDataValue(), 0, bannerColor()));
    }

    private void addTower(int x, int z, Direction door) {
        if (terrain.wet(x, z)) return;
        int gy = terrain.ground(x, z);
        BoundingBox bb = new BoundingBox(x - 3, gy - 12, z - 3, x + 3, gy + 16, z + 3);
        wallPieces.add(new CityPiece(Kind.TOWER, variant, bb, HeightGrid.flat(bb, gy), 0L, 10, door.get2DDataValue(), 0, bannerColor()));
    }

    // ---------------------------------------------------------------- guaranteed waystone at the main gate

    private final List<int[]> reserved = new ArrayList<>(); // {minX, minZ, maxX, maxZ} kept free of fields

    /**
     * If the Waystones compat pack is active (pool bigcities:city/&lt;biome&gt;/gate_waystone exists) and the config asks for it,
     * puts one waystone just outside the north gate. The template comes from the Waystones mod itself, so it is never placed
     * without the mod.
     */
    private void emitWaystone() {
        if (!BCConfig.GUARANTEE_WAYSTONE.get()) return;
        if (tile != null && !(tile.waystone() && extN)) return;
        StructureTemplatePool p = pool("gate_waystone");
        StructurePoolElement el = draw(p);
        if (el == null) return;
        try {
            Rotation rot = Rotation.getRandom(rng);
            BoundingBox b0 = el.getBoundingBox(mgr, BlockPos.ZERO, rot);
            if (b0.getXSpan() < 3) return; // template missing
            int gx = cx - 20 + 5, gz = cz - Rb - 2 - b0.getZSpan() - 3;
            int y = terrain.ground(gx + b0.getXSpan() / 2, gz + b0.getZSpan() / 2);
            if (terrain.rectBlocked(gx, gz, gx + b0.getXSpan() - 1, gz + b0.getZSpan() - 1)) return;
            BlockPos pos = new BlockPos(gx - b0.minX(), y - b0.minY(), gz - b0.minZ());
            BoundingBox bb = b0.moved(pos.getX(), pos.getY(), pos.getZ());
            BoundingBox padBox = new BoundingBox(gx - 1, y - 12, gz - 1, gx + b0.getXSpan(), y + 14, gz + b0.getZSpan());
            lotPieces.add(new CityPiece(Kind.PAD, variant, padBox, HeightGrid.flat(padBox, y), 0L, 0, 0, 0, 0));
            buildingPieces.add(new PoolElementStructurePiece(mgr, el, pos, 1, rot, bb));
            reserved.add(new int[]{padBox.minX() - 1, padBox.minZ() - 1, padBox.maxX() + 1, padBox.maxZ() + 1});
            landmarkCounts.merge("gate_waystone", 1, Integer::sum);
        } catch (Exception e) {
            BigCities.LOGGER.debug("[bigcities] waystone skipped", e);
        }
    }

    private boolean hitsReserved(int minX, int minZ, int maxX, int maxZ) {
        for (int[] r : reserved) if (!(maxX < r[0] || minX > r[2] || maxZ < r[1] || minZ > r[3])) return true;
        return false;
    }

    // ---------------------------------------------------------------- fields belt

    /** Field type ids (match FieldPainter.Type ordinals). */
    public static final class FieldTypes {
        public static final int CLASSIC = 0, GARDEN = 1, PUMPKIN = 2, CANE = 3, BAMBOO = 4, BERRY = 5, ORCHARD = 6, VINEYARD = 7, GREENHOUSE = 8,
                PEN = 9, BEEHIVES = 10, POND = 11, PADDY = 12;
        static final String[] NAMES = {"classic", "garden", "pumpkin", "cane", "bamboo", "berry", "orchard", "vineyard", "greenhouse", "pen", "beehives", "pond", "paddy"};
        private FieldTypes() {}
    }

    private double fieldWeight(int type) {
        double w = switch (type) {
            case FieldTypes.CLASSIC -> 6; case FieldTypes.GARDEN -> 2.5; case FieldTypes.PUMPKIN -> 2; case FieldTypes.CANE -> 1.2;
            case FieldTypes.BAMBOO -> 0.8; case FieldTypes.BERRY -> 1.6; case FieldTypes.ORCHARD -> 3; case FieldTypes.VINEYARD -> 1.8;
            case FieldTypes.GREENHOUSE -> 1.2; case FieldTypes.PEN -> 3; case FieldTypes.BEEHIVES -> 1.2; case FieldTypes.POND -> 1; case FieldTypes.PADDY -> 1.1;
            default -> 1;
        };
        if (variant == Variant.DESERT) { if (type == FieldTypes.ORCHARD || type == FieldTypes.BAMBOO || type == FieldTypes.BEEHIVES) w *= 0.3; if (type == FieldTypes.CANE) w *= 2; }
        if (variant == Variant.SNOWY) { if (type == FieldTypes.CANE || type == FieldTypes.BAMBOO || type == FieldTypes.PADDY) w *= 0.3; if (type == FieldTypes.BERRY) w *= 2; }
        if (variant == Variant.TAIGA && type == FieldTypes.BERRY) w *= 2;
        if (theme == Theme.AGRICULTURAL && (type == FieldTypes.CLASSIC || type == FieldTypes.PEN)) w *= 1.5;
        return w;
    }

    private int pickFieldType() {
        double tot = 0;
        for (int t = 0; t <= FieldTypes.PADDY; t++) tot += fieldWeight(t);
        double x = rng.nextDouble() * tot;
        for (int t = 0; t <= FieldTypes.PADDY; t++) { x -= fieldWeight(t); if (x <= 0) return t; }
        return 0;
    }

    private int[] fieldSize(int type) {
        return switch (type) {
            case FieldTypes.CLASSIC -> new int[]{15 + 5 * rng.nextInt(3), 11 + 5 * rng.nextInt(2)};
            case FieldTypes.GARDEN -> new int[]{13 + 4 * rng.nextInt(2), 13};
            case FieldTypes.PUMPKIN -> new int[]{14 + rng.nextInt(5), 13};
            case FieldTypes.CANE -> new int[]{14 + rng.nextInt(6), 11 + 3 * rng.nextInt(2)};
            case FieldTypes.BAMBOO -> new int[]{11 + rng.nextInt(4), 11};
            case FieldTypes.BERRY -> new int[]{15 + rng.nextInt(5), 10 + 3 * rng.nextInt(2)};
            case FieldTypes.ORCHARD -> new int[]{13 + 4 * rng.nextInt(2), 13 + 4 * rng.nextInt(2)};
            case FieldTypes.VINEYARD -> new int[]{16 + rng.nextInt(5), 13};
            case FieldTypes.GREENHOUSE -> new int[]{13 + rng.nextInt(3), 9 + 2 * rng.nextInt(2)};
            case FieldTypes.PEN -> new int[]{11 + rng.nextInt(4), 9 + rng.nextInt(3)};
            case FieldTypes.BEEHIVES -> new int[]{11 + rng.nextInt(4), 9};
            case FieldTypes.POND -> new int[]{15 + rng.nextInt(4), 13};
            default -> new int[]{15 + 7 * rng.nextInt(2), 13};
        };
    }

    private void emitFields() {
        int depthTotal = R - Rb - 1;      // belt depth beyond the wall (~29)
        int layer = (depthTotal - 1) / 2;  // two layers of plots
        // gate tracks (keep corridors free)
        List<int[]> trackX = new ArrayList<>(); // x ranges of N-S tracks
        List<int[]> trackZ = new ArrayList<>();
        for (Line l : lines) if (l.main) {
            if (l.ew) trackZ.add(new int[]{cz + l.off - 3, cz + l.off + 3}); else trackX.add(new int[]{cx + l.off - 3, cx + l.off + 3});
        }
        // north & south strips (full width), west & east strips (between)
        for (int side = 0; side < 4; side++) {
            for (int lay = 0; lay < 2; lay++) {
                int near = Rb + 1 + lay * (layer + 1);          // distance of the layer's inner edge from centre
                int far = near + layer - 1;
                if (far > R) far = R;
                int depth = far - near + 1;
                if (depth < 8) continue;
                boolean horizontal = side < 2; // strips running along X (north/south)
                int sgn = (side % 2 == 0) ? -1 : 1;
                if (side == 0 && !extN || side == 1 && !extS || side == 2 && !extW || side == 3 && !extE) continue; // interior side: no belt
                int from = horizontal ? (extW ? cx - R : cx - half) : (extN ? cz - Rb : cz - half);
                int to = horizontal ? (extE ? cx + R : cx + half - 1) : (extS ? cz + Rb : cz + half - 1);
                List<int[]> blocked = horizontal ? trackX : trackZ;
                int cur = from;
                while (cur < to - 8) {
                    int type = pickFieldType();
                    int[] size = fieldSize(type);
                    int along = Math.min(size[0], to - cur + 1), across = Math.min(size[1], depth);
                    if (along < 8 || across < 7) { cur += 8; continue; }
                    int a1 = cur, a2 = cur + along - 1;
                    boolean hit = false;
                    for (int[] b : blocked) if (!(a2 < b[0] || a1 > b[1])) { cur = b[1] + 2; hit = true; break; }
                    if (hit) continue;
                    int minX, maxX, minZ, maxZ;
                    if (horizontal) {
                        minX = a1; maxX = a2;
                        if (sgn < 0) { maxZ = cz - near; minZ = maxZ - across + 1; } else { minZ = cz + near; maxZ = minZ + across - 1; }
                    } else {
                        minZ = a1; maxZ = a2;
                        if (sgn < 0) { maxX = cx - near; minX = maxX - across + 1; } else { minX = cx + near; maxX = minX + across - 1; }
                    }
                    int cxm = (minX + maxX) / 2, czm = (minZ + maxZ) / 2;
                    int y = (int) Math.round(terrain.ground(cxm, czm) * 0.5 + terrain.natural(cxm, czm) * 0.5);
                    if (!hitsReserved(minX, minZ, maxX, maxZ) && !terrain.rectBlocked(minX, minZ, maxX, maxZ) && terrain.maxDeviation(minX, minZ, maxX, maxZ, y) <= 6) {
                        // rows run along the strip
                        addField(type, minX, minZ, maxX, maxZ, y, horizontal ? 0 : 1);
                    }
                    cur += along + 1;
                }
            }
        }
    }

    private void addField(int type, int minX, int minZ, int maxX, int maxZ, int y, int orient) {
        BoundingBox bb = new BoundingBox(minX, y - 12, minZ, maxX, y + 12, maxZ);
        int sub = rng.nextInt(4);
        fieldPieces.add(new CityPiece(Kind.FIELD, variant, bb, HeightGrid.flat(bb, y), rng.nextLong(), type, orient, type == FieldTypes.PEN ? rng.nextInt(4) : sub, 0));
        fields++;
        fieldCounts.merge(FieldTypes.NAMES[type], 1, Integer::sum);
    }

    private void bump(String key, boolean landmark) {
        landmarkCounts.merge(key, 1, Integer::sum);
    }
}
