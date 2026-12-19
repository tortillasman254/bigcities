package com.example.bigcities.events;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;

/**
 * Per-dimension record of today's event roll for each city, keyed by the city's start chunk, so a server restart
 * (or switching worlds in single player) neither re-rolls nor replays the day's event.
 */
public final class EventSavedData extends SavedData {
    private static final String NAME = "bigcities_events";

    static final class Plan {
        long day;
        CityEvents.Type type;   // null = nothing today
        long at;                // game time at which the event fires
        boolean done;
    }

    private final Map<Long, Plan> plans = new HashMap<>();

    public static EventSavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(EventSavedData::load, EventSavedData::new, NAME);
    }

    Plan plan(long startKey) { return plans.get(startKey); }

    void put(long startKey, Plan plan) {
        plans.put(startKey, plan);
        setDirty();
    }

    void markDone(Plan plan) {
        plan.done = true;
        setDirty();
    }

    /** Drops plans older than yesterday so the file does not grow with every city ever visited. */
    void prune(long today) {
        if (plans.values().removeIf(p -> p.day < today - 1)) setDirty();
    }

    public static EventSavedData load(CompoundTag tag) {
        EventSavedData d = new EventSavedData();
        ListTag list = tag.getList("plans", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            Plan p = new Plan();
            p.day = c.getLong("day");
            p.at = c.getLong("at");
            p.done = c.getBoolean("done");
            if (c.contains("type", Tag.TAG_STRING)) {
                try {
                    p.type = CityEvents.Type.valueOf(c.getString("type"));
                } catch (IllegalArgumentException e) {
                    p.type = null;      // unknown event type from another version: treat as "nothing today"
                }
            }
            d.plans.put(c.getLong("city"), p);
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Map.Entry<Long, Plan> e : plans.entrySet()) {
            Plan p = e.getValue();
            CompoundTag c = new CompoundTag();
            c.putLong("city", e.getKey());
            c.putLong("day", p.day);
            c.putLong("at", p.at);
            c.putBoolean("done", p.done);
            if (p.type != null) c.putString("type", p.type.name());
            list.add(c);
        }
        tag.put("plans", list);
        return tag;
    }
}
