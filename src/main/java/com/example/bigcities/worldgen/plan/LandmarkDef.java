package com.example.bigcities.worldgen.plan;

import com.example.bigcities.BigCities;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.ModList;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Data-driven landmark entry (data/&lt;ns&gt;/bigcities_landmarks/*.json).
 * <pre>
 * {
 *   "group": "tavern",                       // the landmark TYPE. Several entries may share a group (variants)
 *   "districts": ["inn","center"],           // where it may appear: plaza, center, inn, artisan, residential, periphery
 *   "weight": 10.0, "min": 2, "max": 12, "min_distance": 48,   // group level (ignored when "variant_only")
 *   "variant_weight": 1.0,                   // weight of THIS entry when the group is chosen (compat variants use it)
 *   "variant_only": false,                   // true: only adds a variant to a group defined elsewhere
 *   "theme_weights": {"merchant": 1.6},      // multiplier per city theme
 *   "pools": {"plains": "bigcities:city/plains/landmark/tavern", "default": "..."},
 *   "required_mods": ["kaleidoscope_cookery"] // entry ignored if any is missing (belt and braces: the compat pack is only loaded then anyway)
 * }
 * </pre>
 */
public final class LandmarkDef {
    public enum District { PLAZA, CENTER, INN, ARTISAN, RESIDENTIAL, PERIPHERY;
        public static District byName(String s) {
            for (District d : values()) if (d.name().equalsIgnoreCase(s)) return d;
            return null;
        }
    }

    public final ResourceLocation id;
    public final String group;
    public final Set<District> districts = EnumSet.noneOf(District.class);
    public double weight = 1;
    public int min = 0, max = 99, minDistance = 40;
    public double variantWeight = 1;
    public boolean variantOnly;
    public final Map<String, Double> themeWeights = new HashMap<>();
    public final Map<String, ResourceLocation> pools = new HashMap<>();
    public final List<String> requiredMods = new ArrayList<>();

    private LandmarkDef(ResourceLocation id, String group) { this.id = id; this.group = group; }

    public static LandmarkDef parse(ResourceLocation id, JsonObject o) {
        String group = o.get("group").getAsString();
        LandmarkDef d = new LandmarkDef(id, group);
        if (o.has("districts")) for (JsonElement e : o.getAsJsonArray("districts")) {
            District di = District.byName(e.getAsString());
            if (di != null) d.districts.add(di); else BigCities.LOGGER.warn("[bigcities] {}: unknown district '{}'", id, e.getAsString());
        }
        if (d.districts.isEmpty()) d.districts.add(District.RESIDENTIAL);
        if (o.has("weight")) d.weight = o.get("weight").getAsDouble();
        if (o.has("min")) d.min = o.get("min").getAsInt();
        if (o.has("max")) d.max = o.get("max").getAsInt();
        if (o.has("min_distance")) d.minDistance = o.get("min_distance").getAsInt();
        if (o.has("variant_weight")) d.variantWeight = o.get("variant_weight").getAsDouble();
        if (o.has("variant_only")) d.variantOnly = o.get("variant_only").getAsBoolean();
        if (o.has("theme_weights")) for (var e : o.getAsJsonObject("theme_weights").entrySet()) d.themeWeights.put(e.getKey(), e.getValue().getAsDouble());
        if (o.has("pools")) for (var e : o.getAsJsonObject("pools").entrySet()) d.pools.put(e.getKey(), new ResourceLocation(e.getValue().getAsString()));
        if (o.has("required_mods")) {
            JsonArray a = o.getAsJsonArray("required_mods");
            for (JsonElement e : a) d.requiredMods.add(e.getAsString());
        }
        return d;
    }

    public boolean available() {
        for (String m : requiredMods) if (!ModList.get().isLoaded(m)) return false;
        return true;
    }

    public ResourceLocation poolFor(String variant) {
        ResourceLocation r = pools.get(variant);
        return r != null ? r : pools.get("default");
    }
}
