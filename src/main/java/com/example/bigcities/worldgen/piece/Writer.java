package com.example.bigcities.worldgen.piece;

import com.example.bigcities.worldgen.plan.Variant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Chunk-clipped block writer: pieces draw in world coordinates, anything outside the chunk currently being generated
 * is silently dropped (the neighbouring chunk's call draws it).
 */
public final class Writer {
    public final WorldGenLevel level;
    public final BoundingBox box;
    private final BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();

    public Writer(WorldGenLevel level, BoundingBox box) {
        this.level = level;
        this.box = box;
    }

    public boolean inside(int x, int y, int z) { return box.isInside(x, y, z); }

    public boolean set(int x, int y, int z, BlockState s) {
        if (!box.isInside(x, y, z)) return false;
        p.set(x, y, z);
        level.setBlock(p, s, 2);
        return true;
    }

    public BlockState get(int x, int y, int z) {
        if (!box.isInside(x, y, z)) return Blocks.AIR.defaultBlockState();
        p.set(x, y, z);
        return level.getBlockState(p);
    }

    public boolean isAir(int x, int y, int z) { return get(x, y, z).isAir(); }

    public void fill(int x1, int y1, int z1, int x2, int y2, int z2, BlockState s) {
        int ax = Math.max(Math.min(x1, x2), box.minX()), bx = Math.min(Math.max(x1, x2), box.maxX());
        int ay = Math.max(Math.min(y1, y2), box.minY()), by = Math.min(Math.max(y1, y2), box.maxY());
        int az = Math.max(Math.min(z1, z2), box.minZ()), bz = Math.min(Math.max(z1, z2), box.maxZ());
        for (int x = ax; x <= bx; x++) for (int y = ay; y <= by; y++) for (int z = az; z <= bz; z++) {
            p.set(x, y, z);
            level.setBlock(p, s, 2);
        }
    }

    /** Fill only where the current block is air or replaceable vegetation. */
    public void fillAir(int x1, int y1, int z1, int x2, int y2, int z2, BlockState s) {
        int ax = Math.max(Math.min(x1, x2), box.minX()), bx = Math.min(Math.max(x1, x2), box.maxX());
        int ay = Math.max(Math.min(y1, y2), box.minY()), by = Math.min(Math.max(y1, y2), box.maxY());
        int az = Math.max(Math.min(z1, z2), box.minZ()), bz = Math.min(Math.max(z1, z2), box.maxZ());
        for (int x = ax; x <= bx; x++) for (int y = ay; y <= by; y++) for (int z = az; z <= bz; z++) {
            p.set(x, y, z);
            if (level.getBlockState(p).isAir()) level.setBlock(p, s, 2);
        }
    }

    public void walls(int x1, int y1, int z1, int x2, int y2, int z2, BlockState s) {
        for (int x = x1; x <= x2; x++) for (int y = y1; y <= y2; y++) for (int z = z1; z <= z2; z++) {
            if (x == x1 || x == x2 || z == z1 || z == z2) set(x, y, z, s);
        }
    }

    public void clear(int x1, int y1, int z1, int x2, int y2, int z2) {
        fill(x1, y1, z1, x2, y2, z2, Blocks.AIR.defaultBlockState());
    }

    /** Top solid block Y of the natural terrain (before any feature) at this column. */
    public int terrainTop(int x, int z) {
        if (x < box.minX() || x > box.maxX() || z < box.minZ() || z > box.maxZ()) return Integer.MIN_VALUE;
        return level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
    }

    /** Y of the top water block when the column holds water (surface above the solid floor), else Integer.MIN_VALUE. */
    public int waterTop(int x, int z) {
        if (x < box.minX() || x > box.maxX() || z < box.minZ() || z > box.maxZ()) return Integer.MIN_VALUE;
        int surf = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
        int floor = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
        return surf > floor ? surf : Integer.MIN_VALUE;
    }

    /** Y of the solid floor below the water of this column. */
    public int waterFloor(int x, int z) {
        return level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
    }

    /**
     * Makes column (x,z) a clean ground column whose top block sits at y: fills holes with {@code fill}, cuts hills
     * above y and sets {@code top} at y. Returns false if the column is outside the chunk.
     */
    public boolean terraform(int x, int z, int y, BlockState top, BlockState fill) {
        if (x < box.minX() || x > box.maxX() || z < box.minZ() || z > box.maxZ()) return false;
        int t = terrainTop(x, z);
        if (t < y - 1) {
            int from = Math.max(t + 1, y - 40);
            for (int yy = from; yy <= y - 1; yy++) set(x, yy, z, fill);
        } else if (t > y) {
            int to = Math.min(t, y + 48);
            for (int yy = y + 1; yy <= to; yy++) set(x, yy, z, Blocks.AIR.defaultBlockState());
        }
        set(x, y, z, top);
        return true;
    }

    /** Clear a few blocks above a surface (vegetation poking out etc.). */
    public void clearAbove(int x, int y, int z, int h) {
        for (int yy = y + 1; yy <= y + h; yy++) {
            if (!isAir(x, yy, z)) set(x, yy, z, Blocks.AIR.defaultBlockState());
        }
    }

    public void snowCover(Variant v, int x, int y, int z) {
        if (v.snowy() && isAir(x, y + 1, z)) set(x, y + 1, z, Blocks.SNOW.defaultBlockState());
    }

    public BlockState horizontal(BlockState s, Direction facing) {
        return s.hasProperty(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING)
                ? s.setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, facing) : s;
    }
}
