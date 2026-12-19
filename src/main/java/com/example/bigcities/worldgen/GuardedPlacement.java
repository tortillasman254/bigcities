package com.example.bigcities.worldgen;

import com.example.bigcities.BigCities;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;

import java.lang.reflect.Field;
import java.util.Optional;

/**
 * Wrapper installed (at server start) around the random-spread placement of every village structure set. It behaves exactly like the
 * original, except that it refuses start chunks inside the footprint of a capital: the capital REPLACES villages in its area (they
 * could not coexist anyway, and the engine cannot link a village start next to a 770 block metropolis without overlap).
 * It extends RandomSpreadStructurePlacement so /locate keeps working for the wrapped sets.
 */
public final class GuardedPlacement extends RandomSpreadStructurePlacement {
    private final RandomSpreadStructurePlacement original;

    private GuardedPlacement(RandomSpreadStructurePlacement o, Vec3i off, FrequencyReductionMethod method, float freq, int salt, Optional<ExclusionZone> excl) {
        super(off, method, freq, salt, excl, o.spacing(), o.separation(), o.spreadType());
        this.original = o;
    }

    /** Builds the wrapper through reflection on the private fields of StructurePlacement (their values have no public getter). */
    @SuppressWarnings("unchecked")
    public static GuardedPlacement wrap(RandomSpreadStructurePlacement o) throws ReflectiveOperationException {
        Vec3i off = null; FrequencyReductionMethod method = null; Float freq = null; Integer salt = null; Optional<ExclusionZone> excl = Optional.empty();
        for (Field f : StructurePlacement.class.getDeclaredFields()) {
            if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
            f.setAccessible(true);
            Object v = f.get(o);
            if (v instanceof Vec3i x) off = x;
            else if (v instanceof FrequencyReductionMethod x) method = x;
            else if (v instanceof Float x) freq = x;
            else if (v instanceof Integer x) salt = x;
            else if (v instanceof Optional<?> x) excl = (Optional<ExclusionZone>) x;
        }
        if (off == null || method == null || freq == null || salt == null) throw new IllegalStateException("StructurePlacement fields not found");
        return new GuardedPlacement(o, off, method, freq, salt, excl);
    }

    @Override
    public int spacing() { return original.spacing(); }

    @Override
    public int separation() { return original.separation(); }

    @Override
    public RandomSpreadType spreadType() { return original.spreadType(); }

    @Override
    public ChunkPos getPotentialStructureChunk(long seed, int cx, int cz) { return original.getPotentialStructureChunk(seed, cx, cz); }

    @Override
    protected boolean isPlacementChunk(ChunkGeneratorStructureState state, int cx, int cz) {
        ChunkPos p = original.getPotentialStructureChunk(state.getLevelSeed(), cx, cz);
        return p.x == cx && p.z == cz;
    }

    @Override
    public boolean isStructureChunk(ChunkGeneratorStructureState state, int cx, int cz) {
        if (!original.isStructureChunk(state, cx, cz)) return false;
        return !CapitalGrid.insideFootprint(state, cx, cz, 10);
    }

    @Override
    public StructurePlacementType<?> type() { return original.type(); }

}
