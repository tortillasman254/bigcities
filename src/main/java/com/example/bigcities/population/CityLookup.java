package com.example.bigcities.population;

import com.example.bigcities.worldgen.CityStructure;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;

import java.util.Map;

/** Finds the city (StructureStart) covering a position using the chunk structure references (cheap, no scanning). */
public final class CityLookup {
    private CityLookup() {}

    public static StructureStart findCityAt(ServerLevel level, BlockPos pos) {
        StructureManager sm = level.structureManager();
        Map<Structure, LongSet> refs;
        try {
            refs = sm.getAllStructuresAt(pos);
        } catch (Exception e) {
            com.example.bigcities.BigCities.LOGGER.debug("[bigcities] structure lookup failed at {}", pos, e);
            return null;
        }
        for (Map.Entry<Structure, LongSet> e : refs.entrySet()) {
            if (!(e.getKey() instanceof CityStructure)) continue;
            for (long l : e.getValue()) {
                ChunkPos cp = new ChunkPos(l);
                ChunkAccess chunk = level.getChunk(cp.x, cp.z, ChunkStatus.STRUCTURE_STARTS, false);
                if (chunk == null) continue;
                StructureStart start = sm.getStartForStructure(SectionPos.bottomOf(chunk), e.getKey(), chunk);
                if (start != null && start.isValid() && start.getBoundingBox().isInside(pos.getX(), start.getBoundingBox().minY(), pos.getZ())) return start;
            }
        }
        return null;
    }
}
