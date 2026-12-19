package com.example.bigcities.worldgen.piece;

import com.example.bigcities.worldgen.plan.Variant;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.BannerBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Painters for WALL, TOWER and GATE pieces. */
final class WallPainter {
    private WallPainter() {}

    static final int WALL_HEIGHT = 5; // solid height above ground reference; walkway on top at +5

    private static BlockState wallBlock(Variant v, int hash) {
        if (hash % 9 == 0 && (v == Variant.PLAINS || v == Variant.TAIGA)) return Blocks.MOSSY_COBBLESTONE.defaultBlockState();
        return v.cobble;
    }

    /** WALL: 3 thick straight segment. a = 1 along X; b = outward direction index (Direction.get2DDataValue). Y follows the grid centre line. */
    static void wall(Writer w, CityPiece p, RandomSource r) {
        BoundingBox bb = p.getBoundingBox();
        Variant v = p.variant;
        boolean alongX = p.a == 1;
        Direction out = Direction.from2DDataValue(p.b);
        int minX = Math.max(bb.minX(), w.box.minX()), maxX = Math.min(bb.maxX(), w.box.maxX());
        int minZ = Math.max(bb.minZ(), w.box.minZ()), maxZ = Math.min(bb.maxZ(), w.box.maxZ());
        int cxMid = (bb.minX() + bb.maxX()) / 2, czMid = (bb.minZ() + bb.maxZ()) / 2;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                int gx = alongX ? x : cxMid, gz = alongX ? czMid : z;
                if (p.grid.blocked(gx, gz)) continue;
                int y = p.grid.y(gx, gz);
                int hash = Variant.hash(x, z);
                // foundation / terraform with wall material so the base is closed
                w.terraform(x, z, y, wallBlock(v, hash), v.cobble);
                for (int h = 1; h <= WALL_HEIGHT; h++) {
                    boolean top = h == WALL_HEIGHT;
                    w.set(x, y + h, z, top ? v.bricks : wallBlock(v, hash + h));
                }
                int along = alongX ? x - bb.minX() : z - bb.minZ();
                int cross = alongX ? z - bb.minZ() : x - bb.minX();
                int crossOut = outerCross(out, alongX, cross);
                // battlements on the outer edge: every other block rises, parapet on the inner edge is a low wall
                if (crossOut == 0 && along % 2 == 0) {
                    w.set(x, y + WALL_HEIGHT + 1, z, v.cobble);
                    w.set(x, y + WALL_HEIGHT + 2, z, v.cobbleWall);
                } else if (crossOut == 0) {
                    w.set(x, y + WALL_HEIGHT + 1, z, v.cobbleWall);
                } else if (crossOut == 2 && along % 12 == 6) {
                    w.set(x, y + WALL_HEIGHT + 1, z, v.fence);
                    w.set(x, y + WALL_HEIGHT + 2, z, Blocks.LANTERN.defaultBlockState());
                }
            }
        }
    }

    /** 0 = outer edge column, 1 = middle, 2 = inner edge. */
    private static int outerCross(Direction out, boolean alongX, int cross) {
        int outerSide; // cross index of the outer edge: 0 (min) or 2 (max)
        if (alongX) outerSide = out == Direction.NORTH ? 0 : 2;       // wall along X, out is N or S
        else outerSide = out == Direction.WEST ? 0 : 2;                // wall along Z, out is W or E
        if (cross == 1) return 1;
        return cross == outerSide ? 0 : 2;
    }

    /** TOWER: 7x7 footprint. a = height above ground, b = door side (Direction.get2DDataValue). Ground flat at grid.base(). */
    static void tower(Writer w, CityPiece p, RandomSource r) {
        BoundingBox bb = p.getBoundingBox();
        Variant v = p.variant;
        int y = p.grid.base();
        int h = p.a;
        int cx = (bb.minX() + bb.maxX()) / 2, cz = (bb.minZ() + bb.maxZ()) / 2;
        Direction door = Direction.from2DDataValue(p.b);
        BlockState body = v.bricks;
        for (int x = bb.minX(); x <= bb.maxX(); x++) {
            for (int z = bb.minZ(); z <= bb.maxZ(); z++) {
                if (!w.inside(x, y, z)) continue;
                w.terraform(x, z, y, v.cobble, v.cobble);
            }
        }
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
            int x = cx + dx, z = cz + dz;
            boolean edge = Math.abs(dx) == 3 || Math.abs(dz) == 3;
            boolean corner = Math.abs(dx) == 3 && Math.abs(dz) == 3;
            for (int k = 1; k <= h; k++) {
                if (edge) {
                    BlockState s = corner ? v.log.hasProperty(net.minecraft.world.level.block.RotatedPillarBlock.AXIS)
                            ? v.log.setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, Direction.Axis.Y) : v.log : body;
                    w.set(x, y + k, z, s);
                } else {
                    w.set(x, y + k, z, Blocks.AIR.defaultBlockState());
                }
            }
            // floors every 5 levels
            if (!edge) {
                w.set(x, y + h, z, v.planks);
                if (h > 6) w.set(x, y + 5, z, v.planks);
            }
            // crown
            if (edge) {
                boolean merlon = (Math.abs(dx) + Math.abs(dz)) % 2 == 0;
                w.set(x, y + h + 1, z, merlon ? v.cobble : v.cobbleWall);
                if (merlon) w.set(x, y + h + 2, z, v.cobbleWall);
            }
        }
        // door + windows
        int dxD = door.getStepX() * 3, dzD = door.getStepZ() * 3;
        w.set(cx + dxD, y + 1, cz + dzD, Blocks.AIR.defaultBlockState());
        w.set(cx + dxD, y + 2, cz + dzD, Blocks.AIR.defaultBlockState());
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (d == door) continue;
            w.set(cx + d.getStepX() * 3, y + h - 2, cz + d.getStepZ() * 3, Blocks.IRON_BARS.defaultBlockState());
            w.set(cx + d.getStepX() * 3, y + 3, cz + d.getStepZ() * 3, Blocks.IRON_BARS.defaultBlockState());
        }
        // ladder along the inside of the wall opposite to the door, up to the roof
        Direction back = door.getOpposite();
        int lx = cx + back.getStepX() * 2, lz = cz + back.getStepZ() * 2;
        for (int k = 1; k <= h; k++) {
            w.set(lx, y + k, lz, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, door));
        }
        w.set(lx, y + h, lz, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, door)); // keep ladder through trapdoor-less hole
        w.set(lx, y + h, lz, Blocks.AIR.defaultBlockState());
        w.set(lx, y + h + 1, lz, Blocks.AIR.defaultBlockState());
        // lanterns
        w.set(cx, y + h - 1, cz, Blocks.AIR.defaultBlockState());
        w.set(cx, y + h + 1, cz, v.fence);
        w.set(cx, y + h + 2, cz, Blocks.LANTERN.defaultBlockState());
        w.set(cx + door.getStepX() * 2, y + 3, cz + door.getStepZ() * 2, Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, false));
        w.set(cx + door.getStepX() * 2, y + 2, cz + door.getStepZ() * 2, Blocks.AIR.defaultBlockState());
        // city banners on the four roof corners, facing outward (d = DyeColor id + 1; 0 = pieces saved before 1.1.0)
        if (p.d > 0) {
            DyeColor c = DyeColor.byId(p.d - 1);
            int[][] corners = {{2, -2, 10}, {2, 2, 14}, {-2, 2, 2}, {-2, -2, 6}};   // {dx, dz, rotation}: 0 = south, 4 = west, 8 = north, 12 = east
            for (int[] k : corners) {
                w.set(cx + k[0], y + h + 1, cz + k[1], BannerBlock.byColor(c).defaultBlockState().setValue(BannerBlock.ROTATION, k[2]));
            }
        }
    }

    static BlockState wallBanner(DyeColor c, Direction facing) {
        Block b = BuiltInRegistries.BLOCK.get(new ResourceLocation("minecraft", c.getName() + "_wall_banner"));
        if (!(b instanceof WallBannerBlock)) b = Blocks.WHITE_WALL_BANNER;
        return b.defaultBlockState().setValue(WallBannerBlock.FACING, facing);
    }

    /**
     * GATE: bb = the wall thickness x the opening. a = 1 when the wall runs along X (opening is along X).
     * Draws a lintel + walkway bridge over the opening and clears it; the road piece passes below.
     */
    static void gate(Writer w, CityPiece p, RandomSource r) {
        BoundingBox bb = p.getBoundingBox();
        Variant v = p.variant;
        boolean alongX = p.a == 1;
        Direction out = Direction.from2DDataValue(p.b);
        int y = p.grid.base();
        for (int x = bb.minX(); x <= bb.maxX(); x++) {
            for (int z = bb.minZ(); z <= bb.maxZ(); z++) {
                if (!w.inside(x, y + 1, z)) continue;
                int along = alongX ? x - bb.minX() : z - bb.minZ();
                int len = alongX ? bb.getXSpan() : bb.getZSpan();
                int cross = alongX ? z - bb.minZ() : x - bb.minX();
                // free passage 4 high, then the arch
                for (int h = 1; h <= 4; h++) w.set(x, y + h, z, Blocks.AIR.defaultBlockState());
                boolean pillar = along == 0 || along == len - 1;
                if (pillar) {
                    for (int h = 1; h <= 4; h++) w.set(x, y + h, z, v.bricks);
                }
                w.set(x, y + 5, z, v.bricks);
                // arch stairs under the lintel on the inside of the pillars
                if (along == 1 || along == len - 2) {
                    Direction face = (along == 1) ? (alongX ? Direction.EAST : Direction.SOUTH) : (alongX ? Direction.WEST : Direction.NORTH);
                    w.set(x, y + 4, z, v.cobbleStairs.setValue(StairBlock.FACING, face).setValue(StairBlock.HALF, Half.TOP));
                }
                int crossOut = outerCross(out, alongX, cross);
                if (crossOut == 0) {
                    boolean merlon = along % 2 == 0;
                    w.set(x, y + 6, z, merlon ? v.cobble : v.cobbleWall);
                    if (merlon) w.set(x, y + 7, z, v.cobbleWall);
                }
            }
        }
        // city banners hanging on the inner faces of both pillars, at the two ends of the passage
        if (p.d > 0) {
            DyeColor c = DyeColor.byId(p.d - 1);
            int len = alongX ? bb.getXSpan() : bb.getZSpan(), thick = alongX ? bb.getZSpan() : bb.getXSpan();
            for (int cross : new int[]{0, thick - 1}) {
                for (int end = 0; end <= 1; end++) {
                    int along = end == 0 ? 1 : len - 2;
                    Direction face = end == 0 ? (alongX ? Direction.EAST : Direction.SOUTH) : (alongX ? Direction.WEST : Direction.NORTH);
                    int x = alongX ? bb.minX() + along : bb.minX() + cross, z = alongX ? bb.minZ() + cross : bb.minZ() + along;
                    w.set(x, y + 3, z, wallBanner(c, face));
                }
            }
        }
        // hanging lanterns in the passage
        int mx = (bb.minX() + bb.maxX()) / 2, mz = (bb.minZ() + bb.maxZ()) / 2;
        w.set(mx, y + 4, mz, Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true));
        w.set(mx + (alongX ? 0 : 0), y + 4, mz, Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true));
    }
}
