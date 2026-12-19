package com.example.bigcities.worldgen;

import com.example.bigcities.config.BCConfig;
import com.example.bigcities.registry.BCRegistries;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.Vec3i;
import net.minecraft.tags.StructureTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/**
 * Random-spread placement whose spacing / separation / rarity / village exclusion come from the common config instead of
 * the JSON. It extends {@link RandomSpreadStructurePlacement} on purpose: vanilla's {@code /locate} only understands that
 * class (and concentric rings), so a custom base class would break {@code /locate structure bigcities:...}.
 *
 * <p>Cohabitation with villages: a city start chunk is refused when any structure set containing a structure of tag
 * {@code #minecraft:village} (vanilla, CTOV, Epic Villages...) has a start chunk within the configured distance. Unlike the
 * built-in {@code exclusion_zone} (one fixed set, max 16 chunks) this works for every mod that follows the tag convention.</p>
 */
public class CitySpreadPlacement extends RandomSpreadStructurePlacement {
    public static final Codec<CitySpreadPlacement> CODEC = RecordCodecBuilder.create(i -> placementCodec(i).apply(i,
            (off, method, freq, salt, excl) -> new CitySpreadPlacement(off, method, freq, salt, excl)));

    /** Cache of village-like structure sets per chunk generator state. */
    private static final Map<ChunkGeneratorStructureState, List<Holder<StructureSet>>> VILLAGE_SETS = new WeakHashMap<>();

    public CitySpreadPlacement(Vec3i locateOffset, FrequencyReductionMethod method, float frequency, int salt,
                               Optional<ExclusionZone> exclusion) {
        super(locateOffset, method, frequency, salt, exclusion, 2, 1, RandomSpreadType.LINEAR);
    }

    @Override
    public int spacing() { return BCConfig.SPACING_CHUNKS.get(); }

    @Override
    public int separation() { return Math.min(BCConfig.SEPARATION_CHUNKS.get(), spacing() - 1); }

    @Override
    public RandomSpreadType spreadType() { return RandomSpreadType.LINEAR; }

    @Override
    public ChunkPos getPotentialStructureChunk(long seed, int cx, int cz) {
        int spacing = spacing(), separation = separation();
        int gx = Math.floorDiv(cx, spacing), gz = Math.floorDiv(cz, spacing);
        WorldgenRandom r = new WorldgenRandom(new LegacyRandomSource(0L));
        r.setLargeFeatureWithSalt(seed, gx, gz, this.salt());
        int range = spacing - separation;
        return new ChunkPos(gx * spacing + r.nextInt(range), gz * spacing + r.nextInt(range));
    }

    @Override
    protected boolean isPlacementChunk(ChunkGeneratorStructureState state, int cx, int cz) {
        ChunkPos p = getPotentialStructureChunk(state.getLevelSeed(), cx, cz);
        return p.x == cx && p.z == cz;
    }

    @Override
    public boolean isStructureChunk(ChunkGeneratorStructureState state, int cx, int cz) {
        if (!BCConfig.ENABLED.get()) return false;
        if (!isPlacementChunk(state, cx, cz)) return false;
        // rarity: deterministic per placement chunk
        WorldgenRandom r = new WorldgenRandom(new LegacyRandomSource(0L));
        r.setLargeFeatureWithSalt(state.getLevelSeed(), cx, cz, this.salt() + 7919);
        if (r.nextDouble() >= BCConfig.SPAWN_CHANCE.get()) return false;
        // cities keep away from capitals (one-directional on purpose: capitals do not look at cities, which would recurse)
        if (BCConfig.CAPITALS_ENABLED.get()) {
            int range = CapitalGrid.extentChunks() + 10;
            for (Holder<StructureSet> set : state.possibleStructureSets()) {
                if (set.value().placement() instanceof CapitalPlacement && state.hasStructureChunkInRange(set, cx, cz, range)) return false;
            }
        }
        int excl = BCConfig.VILLAGE_EXCLUSION_CHUNKS.get();
        if (excl > 0) {
            for (Holder<StructureSet> set : villageSets(state)) {
                if (state.hasStructureChunkInRange(set, cx, cz, excl)) return false;
            }
        }
        return true;
    }

    static List<Holder<StructureSet>> villageSets(ChunkGeneratorStructureState state) {
        synchronized (VILLAGE_SETS) {
            return VILLAGE_SETS.computeIfAbsent(state, s -> {
                List<Holder<StructureSet>> out = new ArrayList<>();
                for (Holder<StructureSet> set : s.possibleStructureSets()) {
                    if (set.value().placement() instanceof CitySpreadPlacement || set.value().placement() instanceof CapitalPlacement) continue; // never exclude against ourselves
                    boolean village = false;
                    for (StructureSet.StructureSelectionEntry e : set.value().structures()) {
                        if (e.structure().is(StructureTags.VILLAGE) && !(e.structure().value() instanceof CityStructure)) { village = true; break; }
                    }
                    if (village) out.add(set);
                }
                return out;
            });
        }
    }

    @Override
    public StructurePlacementType<?> type() { return BCRegistries.CITY_SPREAD.get(); }
}
