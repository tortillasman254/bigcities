package com.example.bigcities.worldgen;

import com.example.bigcities.config.BCConfig;
import com.example.bigcities.registry.BCRegistries;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;

import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Placement of capitals: every tile start chunk of a capital is a placement chunk. It extends RandomSpreadStructurePlacement so that
 * /locate works (it reports the centre tile).
 *
 * <p>Whether a capital exists is a PURE function of the world seed (rarity roll + a climate based site test, see {@link #exists}), so
 * all tiles agree, no tile ever "fails" on its own, and the village sets can be told to stand aside inside the capital footprint
 * (see {@link GuardedPlacement}). Terrain only shapes the capital (lots on water or steep ground are skipped), it never rejects it.</p>
 */
public class CapitalPlacement extends RandomSpreadStructurePlacement {
    public static final Codec<CapitalPlacement> CODEC = RecordCodecBuilder.create(i -> placementCodec(i).apply(i,
            (off, method, freq, salt, excl) -> new CapitalPlacement(off, method, freq, salt, excl)));

    private static final Map<ChunkGeneratorStructureState, Map<Long, Boolean>> CACHE = new WeakHashMap<>();

    public CapitalPlacement(Vec3i locateOffset, FrequencyReductionMethod method, float frequency, int salt, Optional<ExclusionZone> exclusion) {
        super(locateOffset, method, frequency, salt, exclusion, 2, 1, RandomSpreadType.LINEAR);
    }

    @Override
    public int spacing() { return CapitalGrid.spacing(); }

    @Override
    public int separation() { return CapitalGrid.separation(); }

    @Override
    public RandomSpreadType spreadType() { return RandomSpreadType.LINEAR; }

    @Override
    public ChunkPos getPotentialStructureChunk(long seed, int cx, int cz) {
        return CapitalGrid.potentialCenter(seed, CityStructure.CAPITAL_SALT, cx, cz);
    }

    @Override
    protected boolean isPlacementChunk(ChunkGeneratorStructureState state, int cx, int cz) {
        return CapitalGrid.tileAt(state.getLevelSeed(), CityStructure.CAPITAL_SALT, cx, cz) != null;
    }

    @Override
    public boolean isStructureChunk(ChunkGeneratorStructureState state, int cx, int cz) {
        if (!BCConfig.ENABLED.get() || !BCConfig.CAPITALS_ENABLED.get()) return false;
        CapitalGrid.Tile t = CapitalGrid.tileAt(state.getLevelSeed(), CityStructure.CAPITAL_SALT, cx, cz);
        return t != null && exists(state, t.centerX(), t.centerZ());
    }

    /** True when the capital whose centre chunk is (ccx, ccz) really exists (cached per world). */
    public static boolean exists(ChunkGeneratorStructureState state, int ccx, int ccz) {
        Map<Long, Boolean> cache;
        synchronized (CACHE) {
            cache = CACHE.computeIfAbsent(state, s -> new ConcurrentHashMap<>());
        }
        return cache.computeIfAbsent(ChunkPos.asLong(ccx, ccz), k -> evaluate(state, ccx, ccz));
    }

    private static boolean evaluate(ChunkGeneratorStructureState state, int ccx, int ccz) {
        WorldgenRandom r = new WorldgenRandom(new LegacyRandomSource(0L));
        r.setLargeFeatureWithSalt(state.getLevelSeed(), ccx, ccz, CityStructure.CAPITAL_SALT + 4421);
        if (r.nextDouble() >= BCConfig.CAPITAL_CHANCE.get()) return false;
        if (!siteLooksGood(state, ccx * 16 + 8, ccz * 16 + 8)) return false;
        if (!BCConfig.CAPITAL_REPLACE_VILLAGES.get()) {
            int range = BCConfig.CAPITAL_VILLAGE_EXCLUSION_CHUNKS.get() + CapitalGrid.extentChunks();
            for (Holder<StructureSet> set : CitySpreadPlacement.villageSets(state)) {
                if (state.hasStructureChunkInRange(set, ccx, ccz, range)) return false;
            }
        }
        return true;
    }

    /**
     * Placement-time land test using only the climate noise (available without a chunk generator): the centre and a ring of points
     * around the metropolis must be inland (continentalness) and not mountainous (erosion, weirdness). At least 8 of 9 points.
     */
    private static boolean siteLooksGood(ChunkGeneratorStructureState state, int bx, int bz) {
        Climate.Sampler sampler = state.randomState().sampler();
        int reach = ((CapitalGrid.tiles() - 1) / 2) * 256 + 100;
        int good = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                Climate.TargetPoint p = sampler.sample(QuartPos.fromBlock(bx + dx * reach), QuartPos.fromBlock(64), QuartPos.fromBlock(bz + dz * reach));
                double cont = Climate.unquantizeCoord(p.continentalness());
                double eros = Climate.unquantizeCoord(p.erosion());
                double weird = Climate.unquantizeCoord(p.weirdness());
                if (cont >= 0.02 && eros >= -0.25 && Math.abs(weird) <= 0.65) good++;
            }
        }
        return good >= 8;
    }

    @Override
    public StructurePlacementType<?> type() { return BCRegistries.CAPITAL_SPREAD.get(); }
}
