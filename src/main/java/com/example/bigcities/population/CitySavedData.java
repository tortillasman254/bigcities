package com.example.bigcities.population;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;

/** Per-dimension bookkeeping of what the population manager already spawned for each city, keyed by the start chunk. */
public class CitySavedData extends SavedData {
    private static final String NAME = "bigcities_population";

    public static final class CityRecord {
        public final long startChunk;
        public int villagersSpawned;
        public int golemsSpawned;
        CityRecord(long startChunk) { this.startChunk = startChunk; }
    }

    private final Map<Long, CityRecord> cities = new HashMap<>();

    public static CitySavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(CitySavedData::load, CitySavedData::new, NAME);
    }

    public CityRecord find(ChunkPos cp) { return cities.get(cp.toLong()); }

    public CityRecord getOrCreate(ChunkPos cp) {
        return cities.computeIfAbsent(cp.toLong(), CityRecord::new);
    }

    public static CitySavedData load(CompoundTag tag) {
        CitySavedData d = new CitySavedData();
        ListTag list = tag.getList("cities", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            CityRecord r = new CityRecord(c.getLong("chunk"));
            r.villagersSpawned = c.getInt("villagers");
            r.golemsSpawned = c.getInt("golems");
            d.cities.put(r.startChunk, r);
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (CityRecord r : cities.values()) {
            CompoundTag c = new CompoundTag();
            c.putLong("chunk", r.startChunk);
            c.putInt("villagers", r.villagersSpawned);
            c.putInt("golems", r.golemsSpawned);
            list.add(c);
        }
        tag.put("cities", list);
        return tag;
    }
}
