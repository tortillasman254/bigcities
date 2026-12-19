package com.example.bigcities.worldgen;

import com.example.bigcities.worldgen.plan.Archetype;
import net.minecraft.world.item.DyeColor;

/**
 * Identity of a city, as a pure function of (world seed, identity key): its name and its colour (banners on towers and gates,
 * festival fireworks). The key is the start chunk of a stand-alone city, or the centre chunk of a capital ({@link CapitalGrid.Tile#key()}),
 * so every tile of a capital shares one name and one colour. Worldgen (banners) and the runtime (titles, events) use the same function.
 */
public final class CityNames {
    private CityNames() {}

    private static final String[][] PRE = {
            /* plains  */ {"Ash", "Bright", "Oak", "Mill", "Stone", "Green", "Elder", "Fair", "Hollow", "Wheat", "Bram", "Kings", "Willow", "Thorn", "Gold", "Ember", "Lark", "Merry", "Har", "Wen"},
            /* desert  */ {"Al", "Sar", "Qa", "Zan", "Ka", "Mer", "Ish", "Tal", "Nah", "Su", "Dar", "Ra", "Ash", "Ez", "Kha", "Om", "Ya", "Bel", "Tam", "Har"},
            /* savanna */ {"Ka", "Mbo", "Za", "Lu", "Tem", "Aka", "Ndo", "Sa", "Ru", "Ki", "Ba", "Ola", "Nya", "Ta", "Wa", "Ema", "Jo", "Mo", "Ena", "Da"},
            /* taiga   */ {"Fjell", "Ulf", "Bjorn", "Elk", "Pine", "Gry", "Hald", "Sig", "Rav", "Tor", "Vald", "Ask", "Ing", "Frey", "Mos", "Kol", "Dal", "Hed", "Lind", "Ro"},
            /* snowy   */ {"Frost", "Rime", "Winter", "Ice", "Snow", "Hail", "White", "Glacier", "Silver", "North", "Cold", "Pale", "Sleet", "Crystal", "Star", "Mist", "Storm", "Aur", "Bor", "Yule"}};
    private static final String[][] SUF = {
            /* plains  */ {"ford", "bury", "ham", "wick", "field", "ton", "brook", "stead", "wood", "dale", "bridge", "minster", "haven", "mere", "gate"},
            /* desert  */ {"ara", "esh", "un", "im", "abad", "ir", "akar", "uba", "andra", "et", "ush", "ida", "oum", "ar", "esir"},
            /* savanna */ {"ani", "uru", "ba", "zi", "kana", "ndu", "wari", "lo", "mbe", "tu", "ya", "go", "si", "ra", "ke"},
            /* taiga   */ {"heim", "vik", "stad", "berg", "by", "holm", "fjord", "gard", "lund", "strand", "dal", "havn", "nes", "vang", "sund"},
            /* snowy   */ {"hold", "peak", "gard", "fell", "reach", "spire", "watch", "crest", "mark", "haven", "keep", "vale", "march", "helm", "horn"}};

    private static long mix(long seed, long key) {
        long h = seed * 0x9E3779B97F4A7C15L + key * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 31; h *= 0xBF58476D1CE4E5B9L; h ^= h >>> 29;
        return h;
    }

    private static int idx(String variant) {
        return switch (variant) { case "desert" -> 1; case "savanna" -> 2; case "taiga" -> 3; case "snowy" -> 4; default -> 0; };
    }

    public static String name(long seed, long key, String variant) {
        long h = mix(seed, key);
        int v = idx(variant);
        String a = PRE[v][(int) Math.floorMod(h, (long) PRE[v].length)];
        String b = SUF[v][(int) Math.floorMod(h >>> 20, (long) SUF[v].length)];
        // avoid doubled letters at the joint ("Ashham" -> "Asham")
        if (Character.toLowerCase(a.charAt(a.length() - 1)) == b.charAt(0)) b = b.substring(1);
        return a + b;
    }

    /** City colour (banners, fireworks). Black and grey are skipped: they read badly at night. */
    public static DyeColor color(long seed, long key) {
        DyeColor[] pick = {DyeColor.RED, DyeColor.BLUE, DyeColor.YELLOW, DyeColor.GREEN, DyeColor.PURPLE, DyeColor.ORANGE, DyeColor.CYAN,
                DyeColor.MAGENTA, DyeColor.LIGHT_BLUE, DyeColor.LIME, DyeColor.WHITE, DyeColor.PINK, DyeColor.BROWN};
        return pick[(int) Math.floorMod(mix(seed, key) >>> 40, (long) pick.length)];
    }

    public static String quarter(Archetype a) {
        return switch (a) {
            case CENTER -> "Old Town";
            case MARKET -> "Market Quarter";
            case ARTISAN -> "Craftsmen's Quarter";
            case RESIDENTIAL -> "Residential Quarter";
            case GARDENS -> "Garden Quarter";
            case INN -> "Inn Quarter";
            case TEMPLE -> "Temple Quarter";
            case SCHOLARS -> "Scholars' Quarter";
            case GARRISON -> "Garrison Quarter";
        };
    }
}
