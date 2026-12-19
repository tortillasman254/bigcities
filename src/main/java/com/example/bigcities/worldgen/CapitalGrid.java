package com.example.bigcities.worldgen;

import com.example.bigcities.config.BCConfig;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;

/**
 * Deterministic layout of "capitals": a capital is a square of N x N aligned city TILES, each tile being an ordinary structure start
 * 16 chunks (256 blocks) from its neighbours. The engine links a structure start only to chunks within 8 chunks, so no single start
 * can exceed ~270 blocks; aligned starts have no such limit, and since every tile start is a pure function of (seed, cell) all tiles
 * of a capital always exist together. N = capitalTiles (odd). N = 3 gives ~770 blocks, N = 5 ~1280.
 */
public final class CapitalGrid {
    private CapitalGrid() {}

    public static final int TILE_CHUNKS = 16;

    /** A tile start: capital centre chunk and the tile index (i,j) relative to the centre, each in [-h, h]. */
    public record Tile(int centerX, int centerZ, int i, int j, int h) {
        public boolean center() { return i == 0 && j == 0; }
        public boolean extN() { return j == -h; }
        public boolean extS() { return j == h; }
        public boolean extW() { return i == -h; }
        public boolean extE() { return i == h; }
        public long key() { return ChunkPos.asLong(centerX, centerZ); }
    }

    /** Archetype of a tile: CENTER for the middle one, the eight outer archetypes (shuffled per capital) for the others. */
    public static com.example.bigcities.worldgen.plan.Archetype archetype(Tile t, long seed) {
        var outer = new java.util.ArrayList<>(com.example.bigcities.worldgen.plan.Archetype.OUTER);
        if (t.center()) return com.example.bigcities.worldgen.plan.Archetype.CENTER;
        java.util.Collections.shuffle(outer, new java.util.Random(seed * 31L + ChunkPos.asLong(t.centerX(), t.centerZ())));
        int side = 2 * t.h() + 1;
        int lin = (t.j() + t.h()) * side + (t.i() + t.h());
        int centre = (side * side) / 2;
        if (lin > centre) lin--;
        return outer.get(Math.floorMod(lin, outer.size()));
    }

    public static int tiles() {
        int n = Math.max(1, BCConfig.CAPITAL_TILES.get());
        return n % 2 == 0 ? n + 1 : n;
    }

    public static int spacing() { return BCConfig.CAPITAL_SPACING_CHUNKS.get(); }

    public static int separation() { return Math.min(BCConfig.CAPITAL_SEPARATION_CHUNKS.get(), spacing() - 1); }

    /** Half extent of a capital in chunks, measured from its centre chunk to the far edge of its outer tiles. */
    public static int extentChunks() { return ((tiles() - 1) / 2) * TILE_CHUNKS + 8; }

    /** Centre chunk of the capital belonging to the spacing cell (gx, gz). */
    public static ChunkPos centerOfCell(long seed, int salt, int gx, int gz) {
        int spacing = spacing(), range = spacing - separation();
        WorldgenRandom r = new WorldgenRandom(new LegacyRandomSource(0L));
        r.setLargeFeatureWithSalt(seed, gx, gz, salt);
        return new ChunkPos(gx * spacing + r.nextInt(range), gz * spacing + r.nextInt(range));
    }

    /** The cell-centre chunk of the cell containing (cx, cz): this is what /locate reports. */
    public static ChunkPos potentialCenter(long seed, int salt, int cx, int cz) {
        int spacing = spacing();
        return centerOfCell(seed, salt, Math.floorDiv(cx, spacing), Math.floorDiv(cz, spacing));
    }

    /** True when chunk (cx, cz) lies inside the footprint (plus margin chunks) of a capital that really exists. */
    public static boolean insideFootprint(net.minecraft.world.level.chunk.ChunkGeneratorStructureState state, int cx, int cz, int margin) {
        if (!BCConfig.ENABLED.get() || !BCConfig.CAPITALS_ENABLED.get() || !BCConfig.CAPITAL_REPLACE_VILLAGES.get()) return false;
        int spacing = spacing(), ext = extentChunks() + margin;
        int gx = Math.floorDiv(cx, spacing), gz = Math.floorDiv(cz, spacing);
        int reach = ext / spacing + 1;
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                ChunkPos c = centerOfCell(state.getLevelSeed(), com.example.bigcities.worldgen.CityStructure.CAPITAL_SALT, gx + dx, gz + dz);
                if (Math.abs(cx - c.x) <= ext && Math.abs(cz - c.z) <= ext && CapitalPlacement.exists(state, c.x, c.z)) return true;
            }
        }
        return false;
    }

    /** If chunk (cx, cz) is the start chunk of a tile of some capital, returns that tile; else null. */
    public static Tile tileAt(long seed, int salt, int cx, int cz) {
        int spacing = spacing(), h = (tiles() - 1) / 2;
        int gx = Math.floorDiv(cx, spacing), gz = Math.floorDiv(cz, spacing);
        int reach = (h * TILE_CHUNKS) / spacing + 1;
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                ChunkPos c = centerOfCell(seed, salt, gx + dx, gz + dz);
                int ox = cx - c.x, oz = cz - c.z;
                if (ox % TILE_CHUNKS != 0 || oz % TILE_CHUNKS != 0) continue;
                int i = ox / TILE_CHUNKS, j = oz / TILE_CHUNKS;
                if (Math.abs(i) <= h && Math.abs(j) <= h) return new Tile(c.x, c.z, i, j, h);
            }
        }
        return null;
    }
}
