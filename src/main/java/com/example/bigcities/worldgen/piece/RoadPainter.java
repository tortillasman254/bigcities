package com.example.bigcities.worldgen.piece;

import com.example.bigcities.worldgen.plan.Variant;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Painters for ROAD, PLAZA, PAD and DECOR pieces. */
final class RoadPainter {
    private RoadPainter() {}

    private static final BlockState LANTERN = Blocks.LANTERN.defaultBlockState();

    /** ROAD: a = 1 when the road runs along X, b = RoadKind, c = lamp phase. Surface Y follows the piece's HeightGrid. */
    static void road(Writer w, CityPiece p, RandomSource r) {
        BoundingBox bb = p.getBoundingBox();
        boolean alongX = p.a == 1;
        Variant v = p.variant;
        int minX = Math.max(bb.minX(), w.box.minX()), maxX = Math.min(bb.maxX(), w.box.maxX());
        int minZ = Math.max(bb.minZ(), w.box.minZ()), maxZ = Math.min(bb.maxZ(), w.box.maxZ());
        int width = alongX ? bb.getZSpan() : bb.getXSpan();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                if (p.grid.blocked(x, z)) continue;
                int y = p.grid.y(x, z);
                int hash = Variant.hash(x, z);
                int along = alongX ? x - bb.minX() : z - bb.minZ();
                int cross = alongX ? z - bb.minZ() : x - bb.minX();
                int wt = w.waterTop(x, z);
                if (wt != Integer.MIN_VALUE) {   // river / lake: the road becomes a bridge
                    bridge(w, p, v, x, z, y, wt, along, cross, width, alongX);
                    continue;
                }
                w.terraform(x, z, y, v.roadSurface(p.b, hash), v.fill);
                // lamp posts on alternating edges every 9 blocks (not on tracks)
                if (p.b != Variant.RoadKind.TRACK && width >= 3 && (along + p.c) % 9 == 0) {
                    int side = ((along + p.c) / 9) % 2;
                    boolean edge = (side == 0 && cross == 0) || (side == 1 && cross == width - 1);
                    if (edge) lamp(w, v, x, y, z);
                }
            }
        }
    }

    /**
     * One column of a bridge: plank deck at least one block above the water, fence railings with lamps on both edges, and log
     * piers (every 5 blocks, on the edges and the middle) standing on the lake / river floor.
     */
    private static void bridge(Writer w, CityPiece p, Variant v, int x, int z, int groundY, int waterTop, int along, int cross, int width, boolean alongX) {
        int deck = Math.max(groundY, waterTop + 1);
        boolean edge = cross == 0 || cross == width - 1;
        w.set(x, deck, z, v.planks);
        for (int h = 1; h <= 3; h++) if (!w.isAir(x, deck + h, z)) w.set(x, deck + h, z, Blocks.AIR.defaultBlockState());
        for (int yy = waterTop + 1; yy < deck; yy++) w.set(x, yy, z, v.planks);   // fills the gap when the deck is raised above the water
        if (edge) {
            BlockState rail = v.fence;
            if (alongX) rail = rail.setValue(net.minecraft.world.level.block.FenceBlock.EAST, true).setValue(net.minecraft.world.level.block.FenceBlock.WEST, true);
            else rail = rail.setValue(net.minecraft.world.level.block.FenceBlock.NORTH, true).setValue(net.minecraft.world.level.block.FenceBlock.SOUTH, true);
            w.set(x, deck + 1, z, rail);
            if ((along + p.c) % 9 == 0) {
                w.set(x, deck + 2, z, v.fence);
                w.set(x, deck + 3, z, LANTERN);
            }
        }
        boolean pier = along % 5 == 0 && (edge || (width >= 5 && cross == width / 2));
        if (pier) {
            int floor = w.waterFloor(x, z);
            BlockState pillar = v.log.hasProperty(net.minecraft.world.level.block.RotatedPillarBlock.AXIS)
                    ? v.log.setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, Direction.Axis.Y) : v.log;
            for (int yy = deck - 1, n = 0; yy > floor && n < 40; yy--, n++) w.set(x, yy, z, pillar);
        }
    }

    static void lamp(Writer w, Variant v, int x, int y, int z) {
        w.set(x, y + 1, z, v.fence);
        w.set(x, y + 2, z, v.fence);
        w.set(x, y + 3, z, LANTERN);
    }

    /** PAD: terraform a whole lot to flat level grid.base() with natural top. */
    static void pad(Writer w, CityPiece p, RandomSource r) {
        BoundingBox bb = p.getBoundingBox();
        int minX = Math.max(bb.minX(), w.box.minX()), maxX = Math.min(bb.maxX(), w.box.maxX());
        int minZ = Math.max(bb.minZ(), w.box.minZ()), maxZ = Math.min(bb.maxZ(), w.box.maxZ());
        int y = p.grid.base();
        Variant v = p.variant;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                w.terraform(x, z, y, v.top, v.fill);
                w.snowCover(v, x, y, z);
            }
        }
    }

    /** DECOR: a = 0 lamp post at bb.min, 1 = small flower/hay garden bed filling the bb, 2 = avenue tree centred in the 3x3 bb. */
    static void decor(Writer w, CityPiece p, RandomSource r) {
        BoundingBox bb = p.getBoundingBox();
        Variant v = p.variant;
        int y = p.grid.base();
        if (p.a == 0) {
            lamp(w, v, bb.minX(), y, bb.minZ());
            return;
        }
        if (p.a == 2) {
            avenueTree(w, v, bb.minX() + 1, y, bb.minZ() + 1, p.seed);
            return;
        }
        // garden bed: grass patch with flowers and a fence border
        for (int x = bb.minX(); x <= bb.maxX(); x++) {
            for (int z = bb.minZ(); z <= bb.maxZ(); z++) {
                if (!w.inside(x, y, z)) continue;
                w.terraform(x, z, y, v.top, v.fill);
                boolean border = x == bb.minX() || x == bb.maxX() || z == bb.minZ() || z == bb.maxZ();
                int h = Variant.hash(x, z) ^ (int) p.seed;
                if (border) {
                    w.set(x, y + 1, z, v.fence);
                } else if (h % 3 == 0) {
                    Block f = switch (Math.floorMod(h >> 4, 5)) {
                        case 0 -> Blocks.POPPY; case 1 -> Blocks.DANDELION; case 2 -> Blocks.CORNFLOWER;
                        case 3 -> Blocks.AZURE_BLUET; default -> Blocks.OXEYE_DAISY;
                    };
                    w.set(x, y + 1, z, f.defaultBlockState());
                } else if (h % 7 == 0) {
                    w.set(x, y + 1, z, Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE, 3));
                }
            }
        }
    }

    /** Small street tree: 4-block trunk in a stone-edged pit, 3x3 crown from y+3 to y+5 and a top leaf. Never wider than its 3x3 bb. */
    static void avenueTree(Writer w, Variant v, int x, int y, int z, long seed) {
        BlockState leaves = v.leaves.hasProperty(net.minecraft.world.level.block.LeavesBlock.PERSISTENT)
                ? v.leaves.setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true) : v.leaves;
        int trunk = 4 + (int) Math.floorMod(seed, 2L);
        w.set(x, y, z, Blocks.ROOTED_DIRT.defaultBlockState());
        for (int h = 1; h <= trunk; h++) w.set(x, y + h, z, v.treeLog);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            for (int h = trunk - 1; h <= trunk + 1; h++) {
                boolean corner = dx != 0 && dz != 0;
                if (dx == 0 && dz == 0 && h <= trunk) continue;
                if (corner && h == trunk + 1) continue;
                if (w.isAir(x + dx, y + h, z + dz)) w.set(x + dx, y + h, z + dz, leaves);
            }
        }
        if (w.isAir(x, y + trunk + 2, z)) w.set(x, y + trunk + 2, z, leaves);
        if (v.snowy() && w.isAir(x, y + trunk + 3, z)) w.set(x, y + trunk + 3, z, Blocks.SNOW.defaultBlockState());
    }

    // ---------------------------------------------------------------- PLAZA

    /** PLAZA: flat at grid.base(); fountain in the middle, stalls, planters with trees, benches and lamps. a = 1 if wider along X. */
    static void plaza(Writer w, CityPiece p, RandomSource r) {
        if (p.b != 0) { PlazaPainter.paint(w, p, r); return; }
        BoundingBox bb = p.getBoundingBox();
        Variant v = p.variant;
        int y = p.grid.base();
        int cx = (bb.minX() + bb.maxX()) / 2, cz = (bb.minZ() + bb.maxZ()) / 2;
        int minX = Math.max(bb.minX(), w.box.minX()), maxX = Math.min(bb.maxX(), w.box.maxX());
        int minZ = Math.max(bb.minZ(), w.box.minZ()), maxZ = Math.min(bb.maxZ(), w.box.maxZ());
        BlockState a = v.mainRoad, b = v.mainRoadAlt, border = v.bricks;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                boolean edge = x == bb.minX() || x == bb.maxX() || z == bb.minZ() || z == bb.maxZ();
                boolean checker = ((x - cx) / 3 + (z - cz) / 3) % 2 == 0;
                w.terraform(x, z, y, edge ? border : (checker ? a : b), v.fill);
                w.clearAbove(x, y, z, 6);
            }
        }
        // fountain
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            int x = cx + dx, z = cz + dz;
            boolean rim = Math.abs(dx) == 2 || Math.abs(dz) == 2;
            w.set(x, y, z, v.bricks);
            if (rim) {
                w.set(x, y + 1, z, v.bricks);
            } else {
                w.set(x, y + 1, z, Blocks.WATER.defaultBlockState());
            }
        }
        for (int h = 1; h <= 3; h++) w.set(cx, y + h, cz, v.cobbleWall);
        w.set(cx, y + 4, cz, LANTERN);
        w.set(cx, y + 3, cz, Blocks.WATER.defaultBlockState());
        // stalls
        int[][] stallPos = {{-12, -7}, {-4, -7}, {4, -7}, {12, -7}, {-12, 7}, {-4, 7}, {4, 7}, {12, 7}};
        DyeColor[] colors = {DyeColor.RED, DyeColor.WHITE, DyeColor.YELLOW, DyeColor.ORANGE, DyeColor.LIGHT_BLUE, DyeColor.GREEN, DyeColor.PINK, DyeColor.LIME};
        boolean wide = p.a == 1;
        for (int i = 0; i < stallPos.length; i++) {
            int sx = cx + (wide ? stallPos[i][0] : stallPos[i][1]);
            int sz = cz + (wide ? stallPos[i][1] : stallPos[i][0]);
            if (!inBox(bb, sx, sz, 3)) continue;
            stall(w, v, sx, y, sz, colors[i % colors.length], Math.abs(Variant.hash(sx, sz)) % 4);
        }
        // planters with trees at the four corners
        int ex = (bb.getXSpan() - 1) / 2 - 3, ez = (bb.getZSpan() - 1) / 2 - 3;
        for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2) {
            planter(w, v, cx + sx * ex, y, cz + sz * ez);
        }
        // lamps around
        for (int dx = -ex - 1; dx <= ex + 1; dx += 6) {
            lamp(w, v, cx + dx, y, bb.minZ() + 1);
            lamp(w, v, cx + dx, y, bb.maxZ() - 1);
        }
        // meeting bell on a small gallows (a real vanilla bell = meeting point POI for the villager schedule)
        int belx = cx + 6, belz = cz + 5;
        for (int h = 1; h <= 3; h++) w.set(belx, y + h, belz, v.fence);
        w.set(belx + 1, y + 3, belz, v.planks);
        w.set(belx + 1, y + 2, belz, Blocks.BELL.defaultBlockState()
                .setValue(net.minecraft.world.level.block.BellBlock.ATTACHMENT, net.minecraft.world.level.block.state.properties.BellAttachType.CEILING)
                .setValue(net.minecraft.world.level.block.BellBlock.FACING, Direction.NORTH));
        // benches facing the fountain
        for (Direction d : Direction.Plane.HORIZONTAL) {
            int bx = cx + d.getStepX() * 4, bz = cz + d.getStepZ() * 4;
            w.set(bx, y + 1, bz, v.stairs.setValue(StairBlock.FACING, d.getOpposite()));
        }
    }

    private static boolean inBox(BoundingBox bb, int x, int z, int margin) {
        return x - margin >= bb.minX() && x + margin <= bb.maxX() && z - margin >= bb.minZ() && z + margin <= bb.maxZ();
    }

    static net.minecraft.world.item.DyeColor dye(int k) {
        net.minecraft.world.item.DyeColor[] c = {DyeColor.RED, DyeColor.WHITE, DyeColor.YELLOW, DyeColor.ORANGE, DyeColor.LIGHT_BLUE, DyeColor.GREEN, DyeColor.PINK, DyeColor.LIME};
        return c[Math.floorMod(k, c.length)];
    }

    static void stall(Writer w, Variant v, int cx, int y, int cz, DyeColor color, int goods) {
        // 3x3 canopy on four posts, counter in the middle row
        for (int dx = -1; dx <= 1; dx += 2) for (int dz = -1; dz <= 1; dz += 2) {
            w.set(cx + dx, y + 1, cz + dz, v.fence);
            w.set(cx + dx, y + 2, cz + dz, v.fence);
        }
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            boolean stripe = (dx + dz) % 2 == 0;
            w.set(cx + dx, y + 3, cz + dz, (stripe ? wool(color) : wool(DyeColor.WHITE)));
        }
        BlockState slab = v.slab.setValue(SlabBlock.TYPE, SlabType.BOTTOM);
        for (int dx = -1; dx <= 1; dx++) {
            w.set(cx + dx, y + 1, cz, slab);
            Block g = switch (goods) {
                case 0 -> Blocks.MELON; case 1 -> Blocks.PUMPKIN; case 2 -> Blocks.HAY_BLOCK; default -> Blocks.CARVED_PUMPKIN;
            };
            if (dx == 0 || Variant.hash(cx + dx, cz) % 2 == 0) w.set(cx + dx, y + 2, cz, goods == 3 ? Blocks.MELON.defaultBlockState() : g.defaultBlockState());
        }
        w.set(cx, y + 2, cz, Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, false));
    }

    private static BlockState wool(DyeColor c) {
        return switch (c) {
            case RED -> Blocks.RED_WOOL.defaultBlockState();
            case YELLOW -> Blocks.YELLOW_WOOL.defaultBlockState();
            case ORANGE -> Blocks.ORANGE_WOOL.defaultBlockState();
            case LIGHT_BLUE -> Blocks.LIGHT_BLUE_WOOL.defaultBlockState();
            case GREEN -> Blocks.GREEN_WOOL.defaultBlockState();
            case PINK -> Blocks.PINK_WOOL.defaultBlockState();
            case LIME -> Blocks.LIME_WOOL.defaultBlockState();
            default -> Blocks.WHITE_WOOL.defaultBlockState();
        };
    }

    static void planter(Writer w, Variant v, int cx, int y, int cz) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            w.set(cx + dx, y, cz + dz, v.top.is(Blocks.SAND) ? Blocks.SAND.defaultBlockState() : Blocks.DIRT.defaultBlockState());
            if (Math.abs(dx) == 1 || Math.abs(dz) == 1) w.set(cx + dx, y + 1, cz + dz, v.cobbleSlab.setValue(SlabBlock.TYPE, SlabType.BOTTOM));
        }
        if (v == Variant.DESERT) {
            w.set(cx, y, cz, Blocks.SAND.defaultBlockState());
            for (int h = 1; h <= 3; h++) w.set(cx, y + h, cz, Blocks.CACTUS.defaultBlockState());
            return;
        }
        w.set(cx, y, cz, Blocks.DIRT.defaultBlockState());
        for (int h = 1; h <= 4; h++) w.set(cx, y + h, cz, v.treeLog);
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = 3; dy <= 5; dy++) {
            int d2 = dx * dx + dz * dz + (dy - 4) * (dy - 4) * 2;
            if (d2 <= 5 && w.isAir(cx + dx, y + dy, cz + dz)) {
                w.set(cx + dx, y + dy, cz + dz, v.leaves.hasProperty(net.minecraft.world.level.block.LeavesBlock.PERSISTENT)
                        ? v.leaves.setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true) : v.leaves);
            }
        }
    }
}
