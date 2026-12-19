package com.example.bigcities.worldgen.piece;

import com.example.bigcities.worldgen.plan.Variant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BambooLeaves;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Painter for FIELD pieces: farmland, gardens, orchards, vineyards, greenhouses, pens, ponds...
 * <p>FIELD parameters: a = {@link Type} ordinal, b = 0 rows along X / 1 rows along Z, c = sub style / animal kind, d = unused.</p>
 * Crops are read from block tags {@code bigcities:farm_crops_<name>} so datapacks (compat packs) can add modded crops. A crop is only
 * placed when it can survive on the prepared soil, otherwise it falls back to vanilla wheat.
 */
final class FieldPainter {
    private FieldPainter() {}

    enum Type { CLASSIC, GARDEN, PUMPKIN, CANE, BAMBOO, BERRY, ORCHARD, VINEYARD, GREENHOUSE, PEN, BEEHIVES, POND, PADDY }

    static final String NS = "bigcities";

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    /** Local coordinate frame: u runs along the rows, v across the rows. */
    private static final class Frame {
        final Writer w; final int minX, minZ, y, L, W; final boolean alongX; final Variant v; final long seed;
        Frame(Writer w, CityPiece p) {
            BoundingBox bb = p.getBoundingBox();
            this.w = w; this.minX = bb.minX(); this.minZ = bb.minZ(); this.y = p.grid.base();
            this.alongX = p.b == 0;
            this.L = alongX ? bb.getXSpan() : bb.getZSpan();
            this.W = alongX ? bb.getZSpan() : bb.getXSpan();
            this.v = p.variant; this.seed = p.seed;
        }
        int x(int u, int vv) { return alongX ? minX + u : minX + vv; }
        int z(int u, int vv) { return alongX ? minZ + vv : minZ + u; }
        void set(int u, int vv, int dy, BlockState s) { w.set(x(u, vv), y + dy, z(u, vv), s); }
        BlockState get(int u, int vv, int dy) { return w.get(x(u, vv), y + dy, z(u, vv)); }
        boolean border(int u, int vv) { return u == 0 || vv == 0 || u == L - 1 || vv == W - 1; }
        int hash(int u, int vv) { return Variant.hash(x(u, vv), z(u, vv)) ^ (int) seed; }
        BlockPos pos(int u, int vv, int dy) { return new BlockPos(x(u, vv), y + dy, z(u, vv)); }
        Direction dirU() { return alongX ? Direction.EAST : Direction.SOUTH; }
        Direction dirV() { return alongX ? Direction.SOUTH : Direction.EAST; }
    }

    static void field(Writer w, CityPiece p, RandomSource r) {
        Frame f = new Frame(w, p);
        Type type = Type.values()[Math.min(p.a, Type.values().length - 1)];
        BoundingBox bb = p.getBoundingBox();
        // 1. ground: flatten + natural top (+snow). Skipped columns outside the chunk are handled by Writer clipping.
        BlockState top = f.v.top;
        for (int x = Math.max(bb.minX(), w.box.minX()); x <= Math.min(bb.maxX(), w.box.maxX()); x++) {
            for (int z = Math.max(bb.minZ(), w.box.minZ()); z <= Math.min(bb.maxZ(), w.box.maxZ()); z++) {
                w.terraform(x, z, f.y, top, f.v.fill);
            }
        }
        switch (type) {
            case CLASSIC -> classic(f, p, r, "classic");
            case PADDY -> paddy(f, p, r);
            case GARDEN -> garden(f, p, r);
            case PUMPKIN -> pumpkin(f, p, r);
            case CANE -> cane(f, p, r);
            case BAMBOO -> bamboo(f, p, r);
            case BERRY -> berry(f, p, r);
            case ORCHARD -> orchard(f, p, r);
            case VINEYARD -> vineyard(f, p, r);
            case GREENHOUSE -> greenhouse(f, p, r);
            case PEN -> pen(f, p, r);
            case BEEHIVES -> beehives(f, p, r);
            case POND -> pond(f, p, r);
        }
        for (int x = Math.max(bb.minX(), w.box.minX()); x <= Math.min(bb.maxX(), w.box.maxX()); x++) {
            for (int z = Math.max(bb.minZ(), w.box.minZ()); z <= Math.min(bb.maxZ(), w.box.maxZ()); z++) {
                if (w.isAir(x, f.y + 1, z) && w.get(x, f.y, z).is(f.v.top.getBlock())) w.snowCover(f.v, x, f.y, z);
            }
        }
    }

    // ------------------------------------------------------------ tags & crops

    static List<Block> cropsFromTag(String tagName, Block... fallback) {
        List<Block> out = new ArrayList<>();
        TagKey<Block> key = TagKey.create(Registries.BLOCK, new ResourceLocation(NS, tagName));
        Optional<HolderSet.Named<Block>> tag = BuiltInRegistries.BLOCK.getTag(key);
        if (tag.isPresent()) for (Holder<Block> h : tag.get()) out.add(h.value());
        if (out.isEmpty()) for (Block b : fallback) out.add(b);
        return out;
    }

    /** Fully grown state of a crop-like block (age property at max), or its default state. */
    static BlockState mature(Block b) {
        BlockState s = b.defaultBlockState();
        if (b instanceof CropBlock c) return c.getStateForAge(c.getMaxAge());
        for (var prop : s.getProperties()) {
            if (prop instanceof IntegerProperty ip && ip.getName().equals("age")) {
                int max = ip.getPossibleValues().stream().mapToInt(i -> i).max().orElse(0);
                return s.setValue(ip, max);
            }
        }
        return s;
    }

    private static final java.lang.reflect.Method MAY_PLACE_ON;

    static {
        java.lang.reflect.Method m = null;
        try {
            m = net.minecraftforge.fml.util.ObfuscationReflectionHelper.findMethod(net.minecraft.world.level.block.BushBlock.class, "m_6266_",
                    BlockState.class, net.minecraft.world.level.BlockGetter.class, BlockPos.class);
        } catch (Throwable t) {
            com.example.bigcities.BigCities.LOGGER.warn("[bigcities] BushBlock#mayPlaceOn not found ({}); crop soil checks fall back to canSurvive", t.toString());
        }
        MAY_PLACE_ON = m;
    }

    /**
     * Can this crop live on the soil that is already placed under it? BlockState#canSurvive cannot be used during world
     * generation: vanilla CropBlock also demands sky light, which does not exist yet at that stage, so EVERY crop would fail.
     * We therefore ask the block's own soil rule (BushBlock#mayPlaceOn, overridable by modded crops: Croptopia accepts dirt and sand,
     * Kaleidoscope accepts its rich soil...). Anything that is not a BushBlock (leaf crops, bamboo...) is accepted.
     */
    static boolean canLiveOn(Block crop, Frame f, int u, int vv) { return canLiveOn(crop, f, u, vv, 0); }

    static boolean canLiveOn(Block crop, Frame f, int u, int vv, int soilDy) {
        if (!(crop instanceof net.minecraft.world.level.block.BushBlock)) return true;
        BlockPos soilPos = f.pos(u, vv, soilDy);
        BlockState soil = f.get(u, vv, soilDy);
        if (MAY_PLACE_ON != null) {
            try {
                return (boolean) MAY_PLACE_ON.invoke(crop, soil, f.w.level, soilPos);
            } catch (Throwable ignored) {
                // this crop rejects the reflective call: use the fallback check below
            }
        }
        return crop.defaultBlockState().canSurvive(f.w.level, soilPos.above());
    }

    /** Plants (or falls back to vanilla wheat) at (u,v) on the soil block already at y. */
    static void plant(Frame f, int u, int vv, Block crop) {
        if (!canLiveOn(crop, f, u, vv)) crop = Blocks.WHEAT;
        BlockState st = mature(crop);
        f.set(u, vv, 1, st);
        // double-height crops (tall modded plants) need an upper half
        if (st.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            f.set(u, vv, 1, st.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.DOUBLE_BLOCK_HALF,
                    net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER));
            f.set(u, vv, 2, st.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.DOUBLE_BLOCK_HALF,
                    net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        }
    }

    static BlockState farmland() {
        return Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7);
    }

    // ------------------------------------------------------------ shared decoration

    static void fenceBorder(Frame f, boolean gate) {
        for (int u = 0; u < f.L; u++) for (int vv = 0; vv < f.W; vv++) {
            if (!f.border(u, vv)) continue;
            f.set(u, vv, 1, f.v.fence);
        }
        if (gate && f.L > 4) {
            int gu = f.L / 2;
            BlockState g = f.v.fenceGate.setValue(FenceGateBlock.FACING, f.dirV());
            f.set(gu, 0, 1, g);
            f.set(gu, 0, 0, f.v.path);
            f.set(gu, f.W - 1, 1, f.v.fenceGate.setValue(FenceGateBlock.FACING, f.dirV()));
            f.set(gu, f.W - 1, 0, f.v.path);
        }
    }

    static void scarecrow(Frame f, int u, int vv, int dy) {
        f.set(u, vv, dy, f.v.fence);
        f.set(u, vv, dy + 1, Blocks.HAY_BLOCK.defaultBlockState());
        f.set(u, vv, dy + 2, Blocks.CARVED_PUMPKIN.defaultBlockState().setValue(net.minecraft.world.level.block.CarvedPumpkinBlock.FACING, f.dirV()));
        f.set(u - 1, vv, dy + 1, f.v.fence.setValue(net.minecraft.world.level.block.FenceBlock.EAST, true));
    }

    // ------------------------------------------------------------ types

    /** Rows of farmland, a water canal every 5th row, fence and scarecrows. Crops from #bigcities:farm_crops_<tag>. */
    private static void classic(Frame f, CityPiece p, RandomSource r, String tag) {
        List<Block> crops = cropsFromTag("farm_crops_" + tag, Blocks.WHEAT, Blocks.CARROTS, Blocks.POTATOES, Blocks.BEETROOTS);
        // pick a crop per soil-row pair
        int lanes = f.W;
        Block[] laneCrop = new Block[lanes];
        RandomSource lr = RandomSource.create(f.seed);
        for (int i = 0; i < lanes; i++) laneCrop[i] = (i > 0 && i % 5 != 2 && (i % 5 == 1 || i % 5 == 4) && laneCrop[i - 1] != null) ? laneCrop[i - 1] : crops.get(lr.nextInt(crops.size()));
        for (int vv = 1; vv < f.W - 1; vv++) {
            boolean canal = vv % 5 == 2;
            for (int u = 1; u < f.L - 1; u++) {
                if (canal) {
                    f.set(u, vv, 0, Blocks.WATER.defaultBlockState());
                    f.set(u, vv, 1, AIR);
                } else {
                    f.set(u, vv, 0, farmland());
                    plant(f, u, vv, laneCrop[vv]);
                }
            }
        }
        fenceBorder(f, true);
        // scarecrows on the canal rows' ends
        scarecrow(f, 2, Math.max(1, (f.W / 5) * 5 - 3 > 0 ? (f.W / 2) : 1), 0);
    }

    /**
     * Flooded terraces (paddies). Basins are one block of water over dirt, crops from #bigcities:farm_crops_paddy stand IN the water
     * (rice of Croptopia / Kaleidoscope / Farmer's Delight are waterlogged crops); the vanilla default is lily pads in the basins and
     * sugar cane on the dykes (cane needs water next to its base, hence water at ground level).
     */
    private static void paddy(Frame f, CityPiece p, RandomSource r) {
        List<Block> crops = cropsFromTag("farm_crops_paddy", Blocks.SUGAR_CANE);
        for (int u = 0; u < f.L; u++) for (int vv = 0; vv < f.W; vv++) {
            boolean dykeU = u % 7 == 0 || u == f.L - 1, dykeV = vv % 6 == 0 || vv == f.W - 1;
            if (dykeU || dykeV) {
                f.set(u, vv, 0, f.v.top.is(Blocks.SAND) ? Blocks.SAND.defaultBlockState() : Blocks.DIRT.defaultBlockState());
                if (!(u == 0 || vv == 0 || u == f.L - 1 || vv == f.W - 1) && Math.floorMod(f.hash(u, vv), 3) == 0) {
                    Block c = crops.contains(Blocks.SUGAR_CANE) ? Blocks.SUGAR_CANE : null;
                    if (c != null) { f.set(u, vv, 1, c.defaultBlockState()); f.set(u, vv, 2, c.defaultBlockState()); }
                }
            } else {
                f.set(u, vv, -1, Blocks.DIRT.defaultBlockState());
                f.set(u, vv, 0, Blocks.WATER.defaultBlockState());
                Block c = crops.get(Math.floorMod(f.hash(u, vv), crops.size()));
                if (c == Blocks.SUGAR_CANE || !canLiveOn(c, f, u, vv, -1)) {
                    if (Math.floorMod(f.hash(u, vv), 4) == 0) f.set(u, vv, 1, Blocks.LILY_PAD.defaultBlockState());
                } else {
                    BlockState st = mature(c);
                    if (st.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED))
                        st = st.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, true);
                    f.set(u, vv, 0, st);
                }
            }
        }
    }

    /** Kitchen garden: 3x3 beds of mixed vegetables separated by paths, composter and flowers. */
    private static void garden(Frame f, CityPiece p, RandomSource r) {
        List<Block> crops = cropsFromTag("farm_crops_garden", Blocks.CARROTS, Blocks.POTATOES, Blocks.BEETROOTS, Blocks.WHEAT);
        for (int u = 0; u < f.L; u++) for (int vv = 0; vv < f.W; vv++) {
            if (f.border(u, vv)) { f.set(u, vv, 1, f.v.fence); continue; }
            boolean pathU = u % 4 == 0, pathV = vv % 4 == 0;
            if (pathU || pathV) {
                f.set(u, vv, 0, f.v.path);
                continue;
            }
            int bu = u / 4, bv = vv / 4;
            Block c = crops.get(Math.floorMod(Variant.hash(bu, bv) ^ (int) f.seed, crops.size()));
            if (u % 4 == 2 && vv % 4 == 2 && Math.floorMod(Variant.hash(bu * 3, bv * 5) ^ (int) f.seed, 6) == 0) {
                f.set(u, vv, 0, f.v.top);
                f.set(u, vv, 1, Blocks.COMPOSTER.defaultBlockState());
                continue;
            }
            f.set(u, vv, 0, u % 4 == 2 && vv % 4 == 2 ? Blocks.WATER.defaultBlockState() : farmland());
            if (!(u % 4 == 2 && vv % 4 == 2)) plant(f, u, vv, c);
        }
        if (f.L > 4) {
            int gu = f.L / 2; gu -= gu % 4 == 0 ? 1 : 0;
            f.set(gu, 0, 1, f.v.fenceGate.setValue(FenceGateBlock.FACING, f.dirV()));
        }
    }

    /** Stems with their fruit. Fruit blocks come from #bigcities:farm_crops_pumpkin (default pumpkin, melon). */
    private static void pumpkin(Frame f, CityPiece p, RandomSource r) {
        List<Block> fruits = cropsFromTag("farm_crops_pumpkin", Blocks.PUMPKIN, Blocks.MELON);
        for (int vv = 1; vv < f.W - 1; vv++) {
            for (int u = 1; u < f.L - 1; u++) {
                if (vv % 3 == 0) { f.set(u, vv, 0, f.v.path); continue; }
                f.set(u, vv, 0, farmland());
                if (vv % 3 == 1 && u % 3 == 1) {
                    Block fr = fruits.get(Math.floorMod(Variant.hash(u / 3, vv / 3) ^ (int) f.seed, fruits.size()));
                    boolean pump = fr == Blocks.PUMPKIN, melon = fr == Blocks.MELON;
                    if (pump || melon) {
                        f.set(u, vv, 1, (pump ? Blocks.ATTACHED_PUMPKIN_STEM : Blocks.ATTACHED_MELON_STEM).defaultBlockState()
                                .setValue(net.minecraft.world.level.block.AttachedStemBlock.FACING, f.dirV()));
                        if (vv + 1 < f.W - 1) { f.set(u, vv + 1, 0, farmland()); f.set(u, vv + 1, 1, fr.defaultBlockState()); }
                    } else {
                        plant(f, u, vv, fr);
                    }
                }
            }
        }
        // irrigation along the first row
        for (int u = 1; u < f.L - 1; u++) { f.set(u, 1, 0, farmland()); }
        fenceBorder(f, true);
    }

    /** Sugar cane between water channels on sand/dirt. Crops from #bigcities:farm_crops_cane. */
    private static void cane(Frame f, CityPiece p, RandomSource r) {
        List<Block> crops = cropsFromTag("farm_crops_cane", Blocks.SUGAR_CANE);
        BlockState soil = f.v.top.is(Blocks.SAND) ? Blocks.SAND.defaultBlockState() : Blocks.DIRT.defaultBlockState();
        for (int vv = 1; vv < f.W - 1; vv++) {
            boolean water = vv % 3 == 1;
            for (int u = 1; u < f.L - 1; u++) {
                if (water) {
                    f.set(u, vv, 0, Blocks.WATER.defaultBlockState());
                } else {
                    f.set(u, vv, 0, soil);
                    Block c = crops.get(Math.floorMod(f.hash(u, vv), crops.size()));
                    int h = 2 + Math.floorMod(f.hash(u * 7, vv * 3), 3);
                    for (int k = 1; k <= h; k++) f.set(u, vv, k, c.defaultBlockState());
                }
            }
        }
        fenceBorder(f, false);
    }

    private static void bamboo(Frame f, CityPiece p, RandomSource r) {
        List<Block> crops = cropsFromTag("farm_crops_bamboo", Blocks.BAMBOO);
        for (int u = 0; u < f.L; u++) for (int vv = 0; vv < f.W; vv++) {
            if (f.border(u, vv)) { f.set(u, vv, 1, f.v.fence); continue; }
            f.set(u, vv, 0, Blocks.PODZOL.defaultBlockState());
            if ((u + vv) % 2 == 0 && Math.floorMod(f.hash(u, vv), 3) != 0) {
                Block c = crops.get(Math.floorMod(f.hash(u, vv) >> 3, crops.size()));
                int h = 4 + Math.floorMod(f.hash(u * 5, vv * 11), 6);
                for (int k = 1; k <= h; k++) {
                    BlockState s = c.defaultBlockState();
                    if (c == Blocks.BAMBOO) {
                        s = s.setValue(BambooStalkBlock.AGE, 1);
                        if (k == h) s = s.setValue(BambooStalkBlock.LEAVES, BambooLeaves.LARGE);
                        else if (k == h - 1) s = s.setValue(BambooStalkBlock.LEAVES, BambooLeaves.SMALL);
                    }
                    f.set(u, vv, k, s);
                }
            }
        }
        f.set(f.L / 2, 0, 1, f.v.fenceGate.setValue(FenceGateBlock.FACING, f.dirV()));
        f.set(f.L / 2, 0, 0, f.v.path);
    }

    private static void berry(Frame f, CityPiece p, RandomSource r) {
        List<Block> crops = cropsFromTag("farm_crops_berry", Blocks.SWEET_BERRY_BUSH);
        for (int u = 0; u < f.L; u++) for (int vv = 0; vv < f.W; vv++) {
            if (f.border(u, vv)) { f.set(u, vv, 1, f.v.fence); continue; }
            boolean lane = vv % 3 == 1;
            if (lane) {
                f.set(u, vv, 0, Blocks.DIRT.defaultBlockState());
                Block c = crops.get(Math.floorMod(Variant.hash(vv, 0) ^ (int) f.seed, crops.size()));
                if (!canLiveOn(c, f, u, vv)) c = Blocks.SWEET_BERRY_BUSH;
                f.set(u, vv, 1, mature(c));
            } else if (vv % 3 == 2 && u % 5 == 2) {
                f.set(u, vv, 1, Blocks.COBBLESTONE_SLAB.defaultBlockState());
            } else {
                f.set(u, vv, 0, f.v.path);
            }
        }
        f.set(f.L / 2, 0, 1, f.v.fenceGate.setValue(FenceGateBlock.FACING, f.dirV()));
    }

    /** Fruit trees on a 4x4 lattice. Leaves from #bigcities:orchard_leaves_<biome> (compat adds fruit leaves). */
    private static void orchard(Frame f, CityPiece p, RandomSource r) {
        List<Block> leaves = cropsFromTag("orchard_leaves_" + f.v.id, f.v.leaves.getBlock());
        for (int u = 0; u < f.L; u++) for (int vv = 0; vv < f.W; vv++) {
            if (f.border(u, vv)) { f.set(u, vv, 1, f.v.fence); continue; }
            f.set(u, vv, 0, f.v.top);
            if (u % 4 == 2 && vv % 4 == 2) tree(f, u, vv, leaves);
            else if (u % 4 == 0 || vv % 4 == 0) f.set(u, vv, 0, f.v.path);
            else if (Math.floorMod(f.hash(u, vv), 5) == 0) f.set(u, vv, 1, Blocks.GRASS.defaultBlockState());
        }
        f.set(f.L / 2, 0, 1, f.v.fenceGate.setValue(FenceGateBlock.FACING, f.dirV()));
    }

    private static void tree(Frame f, int u, int vv, List<Block> leaves) {
        int h = 3 + Math.floorMod(f.hash(u, vv), 2);
        f.set(u, vv, 0, Blocks.DIRT.defaultBlockState());
        for (int k = 1; k <= h; k++) f.set(u, vv, k, f.v.treeLog);
        Block lb = leaves.get(Math.floorMod(f.hash(u * 3, vv * 7), leaves.size()));
        BlockState ls = mature(lb);
        if (ls.hasProperty(LeavesBlock.PERSISTENT)) ls = ls.setValue(LeavesBlock.PERSISTENT, true);
        for (var prop : ls.getProperties()) if (prop instanceof net.minecraft.world.level.block.state.properties.BooleanProperty bp && bp.getName().equals("persistent")) ls = ls.setValue(bp, true);
        for (int du = -1; du <= 1; du++) for (int dv = -1; dv <= 1; dv++) for (int k = h - 1; k <= h + 1; k++) {
            if (du == 0 && dv == 0 && k <= h) continue;
            if (Math.abs(du) + Math.abs(dv) == 2 && k == h + 1) continue;
            if (f.get(u + du, vv + dv, k).isAir()) f.set(u + du, vv + dv, k, ls);
        }
    }

    /** Pergola vineyard: trellis posts with a slab beam and berry vines hanging underneath. */
    private static void vineyard(Frame f, CityPiece p, RandomSource r) {
        for (int u = 0; u < f.L; u++) for (int vv = 0; vv < f.W; vv++) {
            if (f.border(u, vv)) { f.set(u, vv, 1, f.v.fence); continue; }
            boolean row = vv % 3 == 1;
            if (row) {
                f.set(u, vv, 0, Blocks.COARSE_DIRT.defaultBlockState());
                if (u % 3 == 1) {
                    f.set(u, vv, 1, f.v.fence); f.set(u, vv, 2, f.v.fence);
                }
                f.set(u, vv, 3, f.v.slab.setValue(SlabBlock.TYPE, SlabType.BOTTOM));
                if (u % 3 != 1 && Math.floorMod(f.hash(u, vv), 4) != 0) {
                    BlockState vine = Blocks.CAVE_VINES.defaultBlockState().setValue(net.minecraft.world.level.block.CaveVines.BERRIES, true);
                    f.set(u, vv, 2, vine);
                }
            } else {
                f.set(u, vv, 0, f.v.path);
            }
        }
        f.set(f.L / 2, 0, 1, f.v.fenceGate.setValue(FenceGateBlock.FACING, f.dirV()));
        f.set(f.L / 2, 0, 0, f.v.path);
    }

    /** Glass greenhouse around two crop beds and a water channel. Crops from #bigcities:farm_crops_greenhouse. */
    private static void greenhouse(Frame f, CityPiece p, RandomSource r) {
        List<Block> crops = cropsFromTag("farm_crops_greenhouse", Blocks.CARROTS, Blocks.POTATOES, Blocks.BEETROOTS, Blocks.WHEAT);
        BlockState glass = Blocks.GLASS.defaultBlockState();
        BlockState base = f.v.cobble;
        int roofH = 4 + Math.min(3, f.W / 4);
        for (int u = 0; u < f.L; u++) for (int vv = 0; vv < f.W; vv++) {
            boolean edgeU = u == 0 || u == f.L - 1, edgeV = vv == 0 || vv == f.W - 1;
            f.set(u, vv, 0, base);
            if (edgeU || edgeV) {
                f.set(u, vv, 1, base);
                for (int k = 2; k <= 3; k++) f.set(u, vv, k, glass);
                if ((edgeU && edgeV)) for (int k = 1; k <= 3; k++) f.set(u, vv, k, f.v.log);
            } else {
                int mid = f.W / 2;
                int rise = Math.min(Math.abs(vv - mid), mid);
                int roofY = roofH - (Math.abs(vv - mid) * 2 > f.W ? 0 : 0);
                f.set(u, vv, 4, glass);
                if (vv == mid) {
                    f.set(u, vv, 0, Blocks.WATER.defaultBlockState());
                } else {
                    f.set(u, vv, 0, farmland());
                    plant(f, u, vv, crops.get(Math.floorMod(Variant.hash(vv, 0) ^ (int) f.seed, crops.size())));
                }
            }
        }
        // roof ring and door
        for (int u = 0; u < f.L; u++) { f.set(u, 0, 4, glass); f.set(u, f.W - 1, 4, glass); }
        for (int vv = 0; vv < f.W; vv++) { f.set(0, vv, 4, glass); f.set(f.L - 1, vv, 4, glass); }
        f.set(f.L / 2, 0, 1, AIR); f.set(f.L / 2, 0, 2, AIR); f.set(f.L / 2, 0, 3, AIR);
        f.set(f.L / 2, 0, 0, f.v.path);
        f.set(f.L / 2 + 1, 1, 2, Blocks.LANTERN.defaultBlockState());
        f.set(f.L / 2 + 1, 1, 1, Blocks.AIR.defaultBlockState());
        f.set(f.L / 2 + 1, 1, 3, Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true));
    }

    /** Animal pen: fenced yard, hay, trough; c = 0 cow, 1 sheep, 2 pig, 3 chicken. */
    private static void pen(Frame f, CityPiece p, RandomSource r) {
        fenceBorder(f, true);
        for (int u = 1; u < f.L - 1; u++) for (int vv = 1; vv < f.W - 1; vv++) {
            int h = f.hash(u, vv);
            f.set(u, vv, 0, Math.floorMod(h, 4) == 0 ? Blocks.COARSE_DIRT.defaultBlockState() : f.v.top);
        }
        f.set(f.L - 3, f.W - 2, 1, Blocks.HAY_BLOCK.defaultBlockState());
        f.set(f.L - 2, f.W - 2, 1, Blocks.HAY_BLOCK.defaultBlockState());
        f.set(1, f.W - 2, 1, Blocks.WATER_CAULDRON.defaultBlockState().setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
        // shelter roof
        if (f.L >= 8 && f.W >= 7) {
            for (int u = f.L - 5; u < f.L - 1; u++) {
                f.set(u, f.W - 2, 3, f.v.slab.setValue(SlabBlock.TYPE, SlabType.BOTTOM));
                f.set(u, f.W - 3, 3, f.v.slab.setValue(SlabBlock.TYPE, SlabType.BOTTOM));
            }
            f.set(f.L - 5, f.W - 2, 1, f.v.fence); f.set(f.L - 5, f.W - 2, 2, f.v.fence);
            f.set(f.L - 5, f.W - 3, 1, f.v.fence); f.set(f.L - 5, f.W - 3, 2, f.v.fence);
        }
        int n = com.example.bigcities.config.BCConfig.ANIMALS_PER_PEN.get();
        EntityType<? extends Mob> et = switch (p.c) { case 1 -> EntityType.SHEEP; case 2 -> EntityType.PIG; case 3 -> EntityType.CHICKEN; default -> EntityType.COW; };
        // spawn only from the chunk that owns the centre column, so a pen straddling chunks is not populated twice
        int cx = f.x(f.L / 2, f.W / 2), cz = f.z(f.L / 2, f.W / 2);
        if (!f.w.inside(cx, f.y + 1, cz)) return;
        for (int i = 0; i < n; i++) {
            Mob m = et.create(f.w.level.getLevel());
            if (m == null) continue;
            m.moveTo(f.x(2 + (i * 2) % Math.max(1, f.L - 4), 2 + i % Math.max(1, f.W - 4)) + 0.5, f.y + 1, f.z(2 + (i * 2) % Math.max(1, f.L - 4), 2 + i % Math.max(1, f.W - 4)) + 0.5,
                    (float) (i * 90), 0);
            if (!f.w.inside(m.blockPosition().getX(), m.blockPosition().getY(), m.blockPosition().getZ())) continue;
            m.finalizeSpawn(f.w.level, f.w.level.getCurrentDifficultyAt(m.blockPosition()), MobSpawnType.STRUCTURE, null, null);
            m.setPersistenceRequired();
            f.w.level.addFreshEntityWithPassengers(m);
        }
    }

    private static void beehives(Frame f, CityPiece p, RandomSource r) {
        for (int u = 0; u < f.L; u++) for (int vv = 0; vv < f.W; vv++) {
            if (f.border(u, vv)) { f.set(u, vv, 1, f.v.fence); continue; }
            int h = f.hash(u, vv);
            Block fl = switch (Math.floorMod(h >> 3, 6)) {
                case 0 -> Blocks.DANDELION; case 1 -> Blocks.CORNFLOWER; case 2 -> Blocks.LILY_OF_THE_VALLEY;
                case 3 -> Blocks.AZURE_BLUET; case 4 -> Blocks.ALLIUM; default -> Blocks.POPPY;
            };
            if (Math.floorMod(h, 3) != 0) f.set(u, vv, 1, fl.defaultBlockState());
        }
        int n = Math.max(2, f.L / 4);
        for (int i = 0; i < n; i++) {
            int u = 2 + i * 3, vv = f.W / 2;
            if (u >= f.L - 1) break;
            f.set(u, vv, 1, f.v.log);
            f.set(u, vv, 2, Blocks.BEEHIVE.defaultBlockState().setValue(net.minecraft.world.level.block.BeehiveBlock.FACING, f.dirV()));
        }
        f.set(f.L / 2, 0, 1, f.v.fenceGate.setValue(FenceGateBlock.FACING, f.dirV()));
    }

    /** Fishing pond with a wooden pier. */
    private static void pond(Frame f, CityPiece p, RandomSource r) {
        double cu = (f.L - 1) / 2.0, cv = (f.W - 1) / 2.0;
        double ru = f.L / 2.0 - 2, rv = f.W / 2.0 - 2;
        for (int u = 0; u < f.L; u++) for (int vv = 0; vv < f.W; vv++) {
            double d = Math.pow((u - cu) / ru, 2) + Math.pow((vv - cv) / rv, 2);
            if (d <= 1.0) {
                int depth = d < 0.4 ? 3 : d < 0.75 ? 2 : 1;
                for (int k = 0; k < depth; k++) f.set(u, vv, -k, Blocks.WATER.defaultBlockState());
                f.set(u, vv, -depth, f.v.top.is(Blocks.SAND) ? Blocks.SAND.defaultBlockState() : Blocks.CLAY.defaultBlockState());
                if (d > 0.55 && Math.floorMod(f.hash(u, vv), 6) == 0) f.set(u, vv, 1, Blocks.LILY_PAD.defaultBlockState());
            } else if (d <= 1.5) {
                f.set(u, vv, 0, f.v.top.is(Blocks.SAND) ? Blocks.SAND.defaultBlockState() : Blocks.SAND.defaultBlockState());
                if (Math.floorMod(f.hash(u, vv), 4) == 0) {
                    f.set(u, vv, 1, Blocks.SUGAR_CANE.defaultBlockState());
                }
            }
        }
        // pier
        int pv = (int) cv;
        for (int u = 0; u < (int) (cu - 1); u++) {
            f.set(u, pv, 1, f.v.planks);
            if (u % 3 == 0) f.set(u, pv, 0, f.v.log);
        }
        f.set(1, pv, 2, f.v.fence); f.set(1, pv, 3, Blocks.LANTERN.defaultBlockState());
        f.set(0, pv, 1, f.v.planks);
        int fish = com.example.bigcities.config.BCConfig.ANIMALS_PER_PEN.get();
        int cx = f.x((int) cu, (int) cv), cz = f.z((int) cu, (int) cv);
        if (fish > 0 && f.w.inside(cx, f.y - 1, cz)) {
            for (int i = 0; i < Math.min(3, fish); i++) {
                Mob m = (i % 2 == 0 ? EntityType.COD : EntityType.SALMON).create(f.w.level.getLevel());
                if (m == null) continue;
                m.moveTo(cx + 0.5 + i * 0.4, f.y - 1, cz + 0.5, 0, 0);
                m.finalizeSpawn(f.w.level, f.w.level.getCurrentDifficultyAt(m.blockPosition()), MobSpawnType.STRUCTURE, null, null);
                m.setPersistenceRequired();
                f.w.level.addFreshEntityWithPassengers(m);
            }
        }
    }
}
