package com.example.bigcities.worldgen.plan;

import com.example.bigcities.config.BCConfig;
import net.minecraft.util.RandomSource;

/** Light "personality" of a city: biases landmark weights and the share of workshops / farms. */
public enum Theme {
    MERCHANT("merchant"), AGRICULTURAL("agricultural"), ARTISAN("artisan"), BALANCED("balanced");

    public final String id;

    Theme(String id) { this.id = id; }

    public static Theme pick(RandomSource r) {
        double[] w = new double[values().length];
        double total = 0;
        for (int i = 0; i < w.length; i++) { w[i] = 1; }
        for (String s : BCConfig.THEME_WEIGHTS.get()) {
            String[] kv = s.split("=");
            if (kv.length != 2) continue;
            for (Theme t : values()) {
                if (t.id.equalsIgnoreCase(kv[0].trim())) {
                    try { w[t.ordinal()] = Math.max(0, Double.parseDouble(kv[1].trim())); } catch (NumberFormatException ignored) { }
                }
            }
        }
        for (double x : w) total += x;
        if (total <= 0) return BALANCED;
        double x = r.nextDouble() * total;
        for (int i = 0; i < w.length; i++) { x -= w[i]; if (x <= 0) return values()[i]; }
        return BALANCED;
    }

    public double workshopFactor() { return this == ARTISAN ? 1.8 : this == MERCHANT ? 0.9 : 1.0; }
    public double farmFactor() { return this == AGRICULTURAL ? 2.0 : 1.0; }
}
