package com.example.bigcities.worldgen.plan;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Biome flavour of a city. Holds every vanilla block the code-generated pieces (roads, walls, towers, plazas, fields)
 * need, so a city of a given variant looks like the vanilla village of that biome.
 * Only vanilla blocks here: modded variants live in datapacks (compat packs), never in code.
 */
public enum Variant {
    PLAINS("plains", Blocks.OAK_LOG, Blocks.OAK_PLANKS, Blocks.OAK_SLAB, Blocks.OAK_STAIRS, Blocks.OAK_FENCE, Blocks.OAK_FENCE_GATE,
            Blocks.COBBLESTONE, Blocks.COBBLESTONE_SLAB, Blocks.COBBLESTONE_STAIRS, Blocks.COBBLESTONE_WALL,
            Blocks.DIRT_PATH, Blocks.GRAVEL, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE,
            Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.OAK_LEAVES, Blocks.OAK_LOG, Blocks.STONE_BRICKS),
    DESERT("desert", Blocks.CUT_SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.SMOOTH_SANDSTONE_SLAB, Blocks.SMOOTH_SANDSTONE_STAIRS, Blocks.JUNGLE_FENCE, Blocks.JUNGLE_FENCE_GATE,
            Blocks.SANDSTONE, Blocks.SANDSTONE_SLAB, Blocks.SANDSTONE_STAIRS, Blocks.SANDSTONE_WALL,
            Blocks.SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.CUT_SANDSTONE,
            Blocks.SAND, Blocks.SANDSTONE, Blocks.ACACIA_LEAVES, Blocks.ACACIA_LOG, Blocks.CUT_SANDSTONE),
    SAVANNA("savanna", Blocks.ACACIA_LOG, Blocks.ACACIA_PLANKS, Blocks.ACACIA_SLAB, Blocks.ACACIA_STAIRS, Blocks.ACACIA_FENCE, Blocks.ACACIA_FENCE_GATE,
            Blocks.COBBLESTONE, Blocks.COBBLESTONE_SLAB, Blocks.COBBLESTONE_STAIRS, Blocks.COBBLESTONE_WALL,
            Blocks.DIRT_PATH, Blocks.COARSE_DIRT, Blocks.COBBLESTONE, Blocks.COBBLESTONE,
            Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.ACACIA_LEAVES, Blocks.ACACIA_LOG, Blocks.TERRACOTTA),
    TAIGA("taiga", Blocks.SPRUCE_LOG, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_SLAB, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_FENCE, Blocks.SPRUCE_FENCE_GATE,
            Blocks.COBBLESTONE, Blocks.COBBLESTONE_SLAB, Blocks.COBBLESTONE_STAIRS, Blocks.COBBLESTONE_WALL,
            Blocks.DIRT_PATH, Blocks.GRAVEL, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE,
            Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.SPRUCE_LEAVES, Blocks.SPRUCE_LOG, Blocks.STONE_BRICKS),
    SNOWY("snowy", Blocks.SPRUCE_LOG, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_SLAB, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_FENCE, Blocks.SPRUCE_FENCE_GATE,
            Blocks.STONE_BRICKS, Blocks.STONE_BRICK_SLAB, Blocks.STONE_BRICK_STAIRS, Blocks.STONE_BRICK_WALL,
            Blocks.DIRT_PATH, Blocks.GRAVEL, Blocks.STONE_BRICKS, Blocks.PACKED_ICE,
            Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.SPRUCE_LEAVES, Blocks.SPRUCE_LOG, Blocks.STONE_BRICKS);

    public final String id;
    public final BlockState log, planks, slab, stairs, fence, fenceGate;
    public final BlockState cobble, cobbleSlab, cobbleStairs, cobbleWall;
    /** street surface for secondary roads / main roads (two shades) / track. */
    public final BlockState path, pathAlt, mainRoad, mainRoadAlt;
    /** natural top layer + subsurface fill used when terraforming. */
    public final BlockState top, fill;
    public final BlockState leaves, treeLog, bricks;

    Variant(String id, Block log, Block planks, Block slab, Block stairs, Block fence, Block gate,
            Block cobble, Block cobbleSlab, Block cobbleStairs, Block cobbleWall,
            Block path, Block pathAlt, Block main, Block mainAlt,
            Block top, Block fill, Block leaves, Block treeLog, Block bricks) {
        this.id = id;
        this.log = log.defaultBlockState();
        this.planks = planks.defaultBlockState();
        this.slab = slab.defaultBlockState();
        this.stairs = stairs.defaultBlockState();
        this.fence = fence.defaultBlockState();
        this.fenceGate = gate.defaultBlockState();
        this.cobble = cobble.defaultBlockState();
        this.cobbleSlab = cobbleSlab.defaultBlockState();
        this.cobbleStairs = cobbleStairs.defaultBlockState();
        this.cobbleWall = cobbleWall.defaultBlockState();
        this.path = path.defaultBlockState();
        this.pathAlt = pathAlt.defaultBlockState();
        this.mainRoad = main.defaultBlockState();
        this.mainRoadAlt = mainAlt.defaultBlockState();
        this.top = top.defaultBlockState();
        this.fill = fill.defaultBlockState();
        this.leaves = leaves.defaultBlockState();
        this.treeLog = treeLog.defaultBlockState();
        this.bricks = bricks.defaultBlockState();
    }

    public static Variant byId(String id) {
        for (Variant v : values()) if (v.id.equals(id)) return v;
        return PLAINS;
    }

    public static Variant byOrdinal(int o) {
        Variant[] vs = values();
        return vs[Math.floorMod(o, vs.length)];
    }

    /** Surface block for a road of the given kind; hash gives deterministic variation without needing a random. */
    public BlockState roadSurface(int kind, int hash) {
        return switch (kind) {
            case RoadKind.MAIN -> (hash % 7 == 0) ? mainRoadAlt : mainRoad;
            case RoadKind.SECONDARY -> (hash % 5 == 0) ? pathAlt : path;
            default -> (hash % 6 == 0) ? Blocks.COARSE_DIRT.defaultBlockState() : path;
        };
    }

    /** Variant specific snow cover decision. */
    public boolean snowy() {
        return this == SNOWY;
    }

    public static int hash(int x, int z) {
        int h = x * 374761393 + z * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return (h ^ (h >>> 16)) & 0x7fffffff;
    }

    /** Road surface classes. */
    public static final class RoadKind {
        public static final int MAIN = 0, SECONDARY = 1, TRACK = 2;
        private RoadKind() {}
    }
}
