package com.example.bigcities.worldgen.piece;

import com.example.bigcities.worldgen.plan.Variant;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Central squares other than the classic market square (style 0, in RoadPainter). Style: 1 park with pond, 2 monument square,
 * 3 parade ground, 4 bazaar, 5 village green with gazebo, 6 beer garden. All squares share the 35 x 23 footprint the planner reserves.
 */
final class PlazaPainter {
    private PlazaPainter() {}

    private static final BlockState WATER = Blocks.WATER.defaultBlockState();
    private static final BlockState LANTERN_STAND = Blocks.LANTERN.defaultBlockState();
    private static final int HX = 17, HZ = 11;

    static void paint(Writer w, CityPiece p, RandomSource r) {
        BoundingBox bb = p.getBoundingBox();
        Variant v = p.variant;
        int y = p.grid.base();
        int cx = (bb.minX() + bb.maxX()) / 2, cz = (bb.minZ() + bb.maxZ()) / 2;
        int style = p.b;
        for (int x = Math.max(bb.minX(), w.box.minX()); x <= Math.min(bb.maxX(), w.box.maxX()); x++) {
            for (int z = Math.max(bb.minZ(), w.box.minZ()); z <= Math.min(bb.maxZ(), w.box.maxZ()); z++) {
                int dx = x - cx, dz = z - cz;
                w.terraform(x, z, y, ground(v, style, dx, dz, x, z), v.fill);
                w.clearAbove(x, y, z, 11);
            }
        }
        switch (style) {
            case 1 -> park(w, v, cx, y, cz);
            case 2 -> monument(w, v, cx, y, cz);
            case 3 -> parade(w, v, cx, y, cz);
            case 4 -> bazaar(w, p, v, cx, y, cz);
            case 5 -> gazebo(w, v, cx, y, cz);
            default -> beerGarden(w, v, cx, y, cz);
        }
        for (int x = Math.max(bb.minX(), w.box.minX()); x <= Math.min(bb.maxX(), w.box.maxX()); x++) {
            for (int z = Math.max(bb.minZ(), w.box.minZ()); z <= Math.min(bb.maxZ(), w.box.maxZ()); z++) w.snowCover(v, x, y, z);
        }
    }

    private static BlockState ground(Variant v, int style, int dx, int dz, int x, int z) {
        boolean edge = Math.abs(dx) == HX || Math.abs(dz) == HZ;
        int h = Variant.hash(x, z);
        switch (style) {
            case 1: {   // park: lawn crossed by paths
                if (Math.abs(dx) <= 1 || Math.abs(dz) <= 1) return v.path;
                return v.top;
            }
            case 2:
                return edge ? v.bricks : (((Math.floorDiv(dx, 3) + Math.floorDiv(dz, 3)) & 1) == 0 ? v.mainRoad : v.mainRoadAlt);
            case 3:
                return edge ? v.cobble : (h % 5 == 0 ? Blocks.GRAVEL.defaultBlockState() : v.mainRoad);
            case 4:
                return edge ? v.bricks : (Math.floorMod(dx + 3, 7) == 0 ? v.mainRoadAlt : v.mainRoad);
            case 5: {   // lawn, paved ring around the gazebo, path cross
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d >= 6 && d <= 7.5) return v.path;
                if (d < 6) return v.bricks;
                if (Math.abs(dx) <= 1 || Math.abs(dz) <= 1) return v.path;
                return v.top;
            }
            default:
                return edge ? v.bricks : v.planks;
        }
    }

    // ------------------------------------------------------------------ 1. park

    private static void park(Writer w, Variant v, int cx, int y, int cz) {
        for (int dx = -HX; dx <= HX; dx++) for (int dz = -HZ; dz <= HZ; dz++) {
            int x = cx + dx, z = cz + dz;
            double e = Math.pow(dx / 6.0, 2) + Math.pow(dz / 4.0, 2);
            int h = Variant.hash(x, z);
            if (e <= 1.0) {
                w.set(x, y - 1, z, Blocks.CLAY.defaultBlockState());
                w.set(x, y, z, WATER);
                if (e > 0.5 && h % 5 == 0) w.set(x, y + 1, z, Blocks.LILY_PAD.defaultBlockState());
            } else if (e <= 1.35) {
                w.set(x, y, z, Blocks.SAND.defaultBlockState());
            } else if (Math.abs(dx) == HX || Math.abs(dz) == HZ) {
                if (Math.abs(dx) > 1 && Math.abs(dz) > 1) hedge(w, v, x, y, z);
            } else if (Math.abs(dx) > 1 && Math.abs(dz) > 1 && h % 9 == 0) {
                Block f = switch (Math.floorMod(h >> 5, 5)) { case 0 -> Blocks.POPPY; case 1 -> Blocks.DANDELION; case 2 -> Blocks.CORNFLOWER; case 3 -> Blocks.AZURE_BLUET; default -> Blocks.OXEYE_DAISY; };
                if (w.isAir(x, y + 1, z)) w.set(x, y + 1, z, f.defaultBlockState());
            }
        }
        int[][] trees = {{-11, -6}, {11, -6}, {-11, 6}, {11, 6}, {-14, 0}, {14, 0}, {-5, -8}, {5, 8}};
        for (int[] t : trees) RoadPainter.planter(w, v, cx + t[0], y, cz + t[1]);
        for (Direction d : Direction.Plane.HORIZONTAL) {          // benches around the pond
            int bx = cx + (d.getAxis() == Direction.Axis.X ? d.getStepX() * 8 : 3), bz = cz + (d.getAxis() == Direction.Axis.Z ? d.getStepZ() * 6 : 3);
            if (d.getAxis() == Direction.Axis.X) bz = cz + 2; else bx = cx + 2;
            w.set(bx, y + 1, bz, v.stairs.setValue(StairBlock.FACING, d.getOpposite()));
        }
        for (int[] l : new int[][]{{-8, -2}, {8, 2}, {-2, 8}, {2, -8}, {-15, 2}, {15, -2}}) RoadPainter.lamp(w, v, cx + l[0], y, cz + l[1]);
    }

    private static void hedge(Writer w, Variant v, int x, int y, int z) {
        BlockState l = v.leaves;
        if (l.hasProperty(LeavesBlock.PERSISTENT)) l = l.setValue(LeavesBlock.PERSISTENT, true);
        w.set(x, y + 1, z, l);
        w.set(x, y + 2, z, l);
    }

    // ------------------------------------------------------------------ 2. monument square

    private static void monument(Writer w, Variant v, int cx, int y, int cz) {
        BlockState slab = v.cobbleSlab, block = v.bricks;
        for (int dx = -7; dx <= 7; dx++) for (int dz = -7; dz <= 7; dz++) {
            int m = Math.max(Math.abs(dx), Math.abs(dz));
            int x = cx + dx, z = cz + dz;
            if (m <= 1) { w.set(x, y + 1, z, block); w.set(x, y + 2, z, block); }
            else if (m <= 3) { w.set(x, y + 1, z, block); w.set(x, y + 2, z, slab); }
            else if (m <= 5) w.set(x, y + 1, z, block);
            else w.set(x, y + 1, z, slab);
        }
        for (int h = 3; h <= 8; h++) w.set(cx, y + h, cz, block);
        w.set(cx, y + 9, cz, v.cobbleWall);
        w.set(cx, y + 10, cz, LANTERN_STAND);
        for (int dx = -1; dx <= 1; dx += 2) for (int dz = -1; dz <= 1; dz += 2) for (int h = 3; h <= 4; h++) w.set(cx + dx, y + h, cz + dz, v.cobbleWall);
        for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2) {   // corner basins
            int bx = cx + sx * 12, bz = cz + sz * 6;
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                boolean rim = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                w.set(bx + dx, y, bz + dz, rim ? block : WATER);
                if (rim) w.set(bx + dx, y + 1, bz + dz, v.cobbleSlab);
                else w.set(bx + dx, y - 1, bz + dz, block);
            }
            RoadPainter.lamp(w, v, bx + sx * 3, y, bz);
        }
        for (Direction d : Direction.Plane.HORIZONTAL) {            // stairs up to the dais
            w.set(cx + d.getStepX() * 8, y + 1, cz + d.getStepZ() * 8, v.stairs.setValue(StairBlock.FACING, d.getOpposite()));
        }
    }

    // ------------------------------------------------------------------ 3. parade ground

    private static void parade(Writer w, Variant v, int cx, int y, int cz) {
        for (int dx = -3; dx <= 3; dx++) for (int dz = -1; dz <= 1; dz++) w.set(cx + dx, y + 1, cz + dz, v.bricks);
        for (int dx = -4; dx <= 4; dx++) { w.set(cx + dx, y + 1, cz + 2, v.cobbleSlab); w.set(cx + dx, y + 1, cz - 2, v.cobbleSlab); }
        for (int s = -1; s <= 1; s += 2) {                           // flagpoles with banners
            int fx = cx + s * 12;
            for (int h = 1; h <= 9; h++) w.set(fx, y + h, cz, v.fence);
            Block c = s < 0 ? Blocks.RED_WOOL : Blocks.WHITE_WOOL, c2 = s < 0 ? Blocks.WHITE_WOOL : Blocks.RED_WOOL;
            for (int k = 1; k <= 3; k++) { w.set(fx + k * s, y + 8, cz, c.defaultBlockState()); w.set(fx + k * s, y + 7, cz, c2.defaultBlockState()); }
        }
        for (int dx = -12; dx <= -4; dx += 2) {                      // archery range
            w.set(cx + dx, y + 1, cz - 9, Blocks.HAY_BLOCK.defaultBlockState());
            w.set(cx + dx, y + 2, cz - 9, Blocks.TARGET.defaultBlockState());
            w.set(cx + dx, y + 1, cz - 5, v.fence);
        }
        for (int dx = 4; dx <= 12; dx += 4) {                        // sparring posts
            w.set(cx + dx, y + 1, cz + 8, v.log); w.set(cx + dx, y + 2, cz + 8, v.log);
            w.set(cx + dx, y + 3, cz + 8, Blocks.CARVED_PUMPKIN.defaultBlockState().setValue(net.minecraft.world.level.block.CarvedPumpkinBlock.FACING, Direction.NORTH));
            w.set(cx + dx - 1, y + 2, cz + 8, v.fence.setValue(net.minecraft.world.level.block.FenceBlock.EAST, true));
        }
        for (int dx = -12; dx <= 12; dx += 8) { RoadPainter.lamp(w, v, cx + dx, y, cz - 6); RoadPainter.lamp(w, v, cx + dx, y, cz + 6); }
        w.set(cx - 3, y + 2, cz, Blocks.ANVIL.defaultBlockState());
        w.set(cx + 3, y + 2, cz, Blocks.GRINDSTONE.defaultBlockState());
    }

    // ------------------------------------------------------------------ 4. bazaar

    private static void bazaar(Writer w, CityPiece p, Variant v, int cx, int y, int cz) {
        int k = 0;
        for (int dz = -7; dz <= 7; dz += 7) for (int dx = -14; dx <= 14; dx += 7) {
            if (dx == 0 && dz == 0) continue;
            RoadPainter.stall(w, v, cx + dx, y, cz + dz, RoadPainter.dye(k), Math.floorMod(Variant.hash(dx, dz) ^ (int) p.seed, 4));
            k++;
        }
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {   // central basin
            boolean rim = Math.abs(dx) == 2 || Math.abs(dz) == 2;
            w.set(cx + dx, y, cz + dz, rim ? v.bricks : WATER);
            if (rim) w.set(cx + dx, y + 1, cz + dz, v.bricks);
        }
        for (int h = 1; h <= 4; h++) w.set(cx, y + h, cz, v.cobbleWall);
        w.set(cx, y + 5, cz, LANTERN_STAND);
        for (int dx = -14; dx <= 14; dx += 7) { RoadPainter.lamp(w, v, cx + dx, y, cz - 11 + 1); RoadPainter.lamp(w, v, cx + dx, y, cz + 11 - 1); }
    }

    // ------------------------------------------------------------------ 5. green with gazebo

    private static void gazebo(Writer w, Variant v, int cx, int y, int cz) {
        for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2) for (int h = 1; h <= 4; h++) w.set(cx + sx * 3, y + h, cz + sz * 3, v.log);
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
            if (Math.abs(dx) == 4 && Math.abs(dz) == 4) continue;
            w.set(cx + dx, y + 5, cz + dz, v.slab);
        }
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) w.set(cx + dx, y + 5, cz + dz, v.planks);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) w.set(cx + dx, y + 6, cz + dz, v.slab);
        w.set(cx, y + 6, cz, v.planks);
        w.set(cx, y + 7, cz, v.slab);
        w.set(cx, y + 4, cz, Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true));
        for (Direction d : Direction.Plane.HORIZONTAL) w.set(cx + d.getStepX() * 2, y + 1, cz + d.getStepZ() * 2, v.stairs.setValue(StairBlock.FACING, d.getOpposite()));
        for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2) {   // flower beds and trees
            bed(w, v, cx + sx * 10, y, cz + sz * 6);
            RoadPainter.planter(w, v, cx + sx * 14, y, cz + sz * 8);
        }
        for (int dx = -HX; dx <= HX; dx++) for (int dz = -HZ; dz <= HZ; dz++) {
            int h = Variant.hash(cx + dx, cz + dz);
            if (h % 11 == 0 && w.get(cx + dx, y, cz + dz).is(v.top.getBlock()) && w.isAir(cx + dx, y + 1, cz + dz)) w.set(cx + dx, y + 1, cz + dz, Blocks.DANDELION.defaultBlockState());
        }
        for (int[] l : new int[][]{{-9, 0}, {9, 0}, {0, -8}, {0, 8}}) RoadPainter.lamp(w, v, cx + l[0], y, cz + l[1]);
    }

    private static void bed(Writer w, Variant v, int bx, int y, int bz) {
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            boolean b = Math.abs(dx) == 2 || Math.abs(dz) == 2;
            w.set(bx + dx, y, bz + dz, v.top);
            w.set(bx + dx, y + 1, bz + dz, b ? v.fence : (Variant.hash(bx + dx, bz + dz) % 2 == 0 ? Blocks.ALLIUM : Blocks.PINK_TULIP).defaultBlockState());
        }
    }

    // ------------------------------------------------------------------ 6. beer garden

    private static void beerGarden(Writer w, Variant v, int cx, int y, int cz) {
        for (int dx : new int[]{-13, -7, 7, 13}) for (int dz : new int[]{-6, 0, 6}) {
            int x = cx + dx, z = cz + dz;
            w.set(x, y + 1, z, v.fence);
            w.set(x, y + 2, z, v.slab);
            w.set(x - 1, y + 1, z, v.stairs.setValue(StairBlock.FACING, Direction.EAST));
            w.set(x + 1, y + 1, z, v.stairs.setValue(StairBlock.FACING, Direction.WEST));
            w.set(x, y + 1, z - 1, v.stairs.setValue(StairBlock.FACING, Direction.SOUTH));
            w.set(x, y + 1, z + 1, v.stairs.setValue(StairBlock.FACING, Direction.NORTH));
            w.set(x, y + 3, z, Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, false));
        }
        for (int h = 1; h <= 9; h++) w.set(cx, y + h, cz, v.log);          // maypole with ribbons
        w.set(cx, y + 10, cz, LANTERN_STAND);
        Block[] cols = {Blocks.RED_WOOL, Blocks.YELLOW_WOOL, Blocks.LIGHT_BLUE_WOOL, Blocks.LIME_WOOL};
        for (int i = 0; i < 4; i++) {
            Direction d = Direction.from2DDataValue(i);
            for (int k = 1; k <= 4; k++) w.set(cx + d.getStepX() * k, y + 9 - k, cz + d.getStepZ() * k, cols[i].defaultBlockState());
        }
        for (int dx = -4; dx <= 4; dx++) for (int dz = -1; dz <= 1; dz++) if (Math.abs(dx) == 4 && dz != 0) w.set(cx + dx, y + 1, cz + dz + 0, v.fence);
        for (int s = -1; s <= 1; s += 2) {                                   // barrel stacks
            for (int k = 0; k < 3; k++) {
                w.set(cx + s * 16, y + 1, cz - 3 + k * 3, Blocks.BARREL.defaultBlockState());
                w.set(cx + s * 16, y + 2, cz - 3 + k * 3, Blocks.BARREL.defaultBlockState());
            }
        }
        for (int[] l : new int[][]{{-10, -9}, {10, -9}, {-10, 9}, {10, 9}, {0, -9}, {0, 9}}) RoadPainter.lamp(w, v, cx + l[0], y, cz + l[1]);
    }
}
