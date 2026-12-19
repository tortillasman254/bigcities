package com.example.bigcities.worldgen.plan;

import com.example.bigcities.BigCities;
import com.example.bigcities.config.BCConfig;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reload listener for landmark entries. Compat datapacks drop extra JSON files in the same folder
 * (data/&lt;ns&gt;/bigcities_landmarks/) to add variants (variant_only) or whole new landmark types.
 * Entries whose required mods are missing are ignored, as are malformed files (logged, never fatal).
 */
public class LandmarkManager extends SimpleJsonResourceReloadListener {
    private static final Gson GSON = new GsonBuilder().setLenient().create();
    private static volatile List<LandmarkDef> entries = List.of();

    public LandmarkManager() { super(GSON, "bigcities_landmarks"); }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager rm, ProfilerFiller profiler) {
        List<LandmarkDef> out = new ArrayList<>();
        for (var e : files.entrySet()) {
            try {
                if (!e.getValue().isJsonObject()) continue;
                LandmarkDef d = LandmarkDef.parse(e.getKey(), e.getValue().getAsJsonObject());
                if (!d.available()) { BigCities.LOGGER.debug("[bigcities] landmark {} skipped (missing mod)", e.getKey()); continue; }
                out.add(d);
            } catch (Exception ex) {
                BigCities.LOGGER.warn("[bigcities] could not parse landmark {}: {}", e.getKey(), ex.toString());
            }
        }
        entries = List.copyOf(out);
        BigCities.LOGGER.info("[bigcities] loaded {} landmark entries in {} groups", out.size(), groups().size());
    }

    public static List<LandmarkDef> entries() { return entries; }

    /** A landmark type with resolved group parameters (config overrides applied) and its variants. */
    public static final class Group {
        public final String id;
        public double weight; public int min, max, minDistance;
        public final java.util.Set<LandmarkDef.District> districts = java.util.EnumSet.noneOf(LandmarkDef.District.class);
        public final Map<String, Double> themeWeights = new LinkedHashMap<>();
        public final List<LandmarkDef> variants = new ArrayList<>();
        Group(String id) { this.id = id; }

        public LandmarkDef pickVariant(net.minecraft.util.RandomSource r, String biome) {
            double total = 0;
            for (LandmarkDef d : variants) if (d.poolFor(biome) != null) total += d.variantWeight;
            if (total <= 0) return null;
            double x = r.nextDouble() * total;
            for (LandmarkDef d : variants) {
                if (d.poolFor(biome) == null) continue;
                x -= d.variantWeight;
                if (x <= 0) return d;
            }
            return variants.get(0);
        }
    }

    public static Map<String, Group> groups() {
        Map<String, Group> g = new LinkedHashMap<>();
        for (LandmarkDef d : entries) {
            Group gr = g.computeIfAbsent(d.group, Group::new);
            gr.variants.add(d);
            if (!d.variantOnly) {
                gr.weight = d.weight; gr.min = d.min; gr.max = d.max; gr.minDistance = d.minDistance;
                gr.districts.addAll(d.districts);
                gr.themeWeights.putAll(d.themeWeights);
            }
        }
        // config overrides "group=weight,min,max"
        for (String s : BCConfig.LANDMARK_OVERRIDES.get()) {
            try {
                String[] kv = s.split("=");
                Group gr = g.get(kv[0].trim());
                if (gr == null) continue;
                String[] v = kv[1].split(",");
                double w = Double.parseDouble(v[0].trim());
                if (w >= 0) gr.weight = w;
                if (v.length > 1) { int mn = Integer.parseInt(v[1].trim()); if (mn >= 0) gr.min = mn; }
                if (v.length > 2) { int mx = Integer.parseInt(v[2].trim()); if (mx >= 0) gr.max = mx; }
            } catch (Exception ex) {
                BigCities.LOGGER.warn("[bigcities] bad landmark override '{}' (expected group=weight,min,max)", s);
            }
        }
        // variant-only groups with no primary definition are useless
        g.values().removeIf(gr -> gr.districts.isEmpty());
        return g;
    }
}
