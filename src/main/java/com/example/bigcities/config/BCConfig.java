package com.example.bigcities.config;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeConfigSpec.BooleanValue;
import net.minecraftforge.common.ForgeConfigSpec.ConfigValue;
import net.minecraftforge.common.ForgeConfigSpec.DoubleValue;
import net.minecraftforge.common.ForgeConfigSpec.EnumValue;
import net.minecraftforge.common.ForgeConfigSpec.IntValue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Common config (config/bigcities-common.toml). Everything that can be tuned without a datapack lives here.
 * Values baked in structure_set JSON (salt, structure list) are datapack-driven instead.
 */
public final class BCConfig {
    public enum Mode { ADD_TO_VILLAGES, REPLACE_VILLAGES }

    public static final ForgeConfigSpec SPEC;

    // --- general
    public static final BooleanValue ENABLED;
    public static final EnumValue<Mode> MODE;
    public static final BooleanValue DEBUG_LOG;
    // --- placement
    public static final IntValue SPACING_CHUNKS;
    public static final IntValue SEPARATION_CHUNKS;
    public static final IntValue VILLAGE_EXCLUSION_CHUNKS;
    public static final DoubleValue SPAWN_CHANCE;
    // --- size
    public static final IntValue MIN_RADIUS;
    public static final IntValue MAX_RADIUS;
    public static final DoubleValue MAX_WATER_FRACTION;
    public static final IntValue MAX_HEIGHT_RANGE;
    // --- capitals
    public static final BooleanValue CAPITALS_ENABLED;
    public static final IntValue CAPITAL_TILES;
    public static final IntValue CAPITAL_SPACING_CHUNKS;
    public static final IntValue CAPITAL_SEPARATION_CHUNKS;
    public static final IntValue CAPITAL_VILLAGE_EXCLUSION_CHUNKS;
    public static final DoubleValue CAPITAL_CHANCE;
    public static final BooleanValue CAPITAL_REPLACE_VILLAGES;
    // --- biomes
    public static final Map<String, BooleanValue> BIOME_ENABLED = new HashMap<>();
    public static final Map<String, ConfigValue<List<? extends String>>> EXTRA_HOUSE_POOLS = new HashMap<>();
    // --- walls
    public static final BooleanValue WALLS;
    public static final BooleanValue TOWERS;
    // --- landmarks & themes
    public static final ConfigValue<List<? extends String>> LANDMARK_OVERRIDES;
    public static final ConfigValue<List<? extends String>> THEME_WEIGHTS;
    // --- fields
    public static final BooleanValue FIELDS;
    public static final IntValue ANIMALS_PER_PEN;
    // --- population
    public static final BooleanValue POPULATION;
    public static final IntValue MAX_VILLAGERS_PER_CITY;
    public static final IntValue MAX_ACTIVE_VILLAGERS;
    public static final IntValue ACTIVE_RADIUS;
    public static final IntValue SPAWN_INTERVAL_TICKS;
    public static final IntValue SPAWN_PER_CYCLE;
    public static final DoubleValue BABY_CHANCE;
    public static final DoubleValue INITIAL_VILLAGER_FRACTION;
    public static final IntValue MAX_GOLEMS_PER_CITY;
    // --- theft
    public static final BooleanValue THEFT_ENABLED;
    public static final IntValue THEFT_WITNESS_RADIUS;
    public static final IntValue THEFT_ALERT_RADIUS;
    public static final IntValue THEFT_SUMMON_GUARDS;
    public static final IntValue THEFT_COOLDOWN_TICKS;
    public static final BooleanValue THEFT_IGNORE_HERO;
    public static final IntValue THEFT_HEAT_TICKS;
    public static final IntValue THEFT_MAX_GUARDS;
    public static final ConfigValue<List<? extends String>> THEFT_MOD_GUARDS;
    // --- events
    public static final BooleanValue EVENTS_ENABLED;
    public static final BooleanValue ENTRY_TITLES;
    public static final DoubleValue MARKET_CHANCE;
    public static final DoubleValue FESTIVAL_CHANCE;
    public static final DoubleValue RAID_CHANCE;
    public static final IntValue RAID_SIZE;
    public static final IntValue RAID_DURATION;
    // --- compat
    public static final BooleanValue GUARANTEE_WAYSTONE;
    public static final BooleanValue ENABLE_COMPAT_PACKS;

    public static final String[] BIOMES = {"plains", "desert", "savanna", "taiga", "snowy"};

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();

        b.push("general");
        ENABLED = b.comment("Master switch. false = no new city is generated (existing cities stay).").define("enabled", true);
        MODE = b.comment("ADD_TO_VILLAGES: cities spawn alongside villages (never overlapping them).",
                "REPLACE_VILLAGES: structures listed in tag #bigcities:replaced_villages stop generating",
                "(applied when the server starts, needs a restart to change).")
                .defineEnum("mode", Mode.ADD_TO_VILLAGES);
        DEBUG_LOG = b.comment("Verbose logging of city planning (counts, timings).").define("debugLog", false);
        b.pop();

        b.push("placement");
        SPACING_CHUNKS = b.comment("Average distance between two cities, in chunks (like structure_set spacing). 1 chunk = 16 blocks.")
                .defineInRange("spacingChunks", 48, 20, 4096);
        SEPARATION_CHUNKS = b.comment("Minimum distance between two cities, in chunks. Must be lower than spacingChunks (else it is reduced).")
                .defineInRange("separationChunks", 24, 8, 4095);
        VILLAGE_EXCLUSION_CHUNKS = b.comment("No city start within this many chunks of any structure of tag #minecraft:village",
                "(vanilla, CTOV, Epic Villages... anything registered in that tag). 0 disables the check.")
                .defineInRange("villageExclusionChunks", 14, 0, 64);
        SPAWN_CHANCE = b.comment("Chance that an eligible placement really becomes a city (rarity).").defineInRange("spawnChance", 0.75, 0.0, 1.0);
        b.pop();

        b.push("size");
        MIN_RADIUS = b.comment("City half-size in blocks (min). The engine only loads structure pieces within 8 chunks (128 blocks)",
                "of the start chunk, so the practical hard cap is ~134. 125 gives a diameter >= 250.")
                .defineInRange("minRadius", 126, 60, 134);
        MAX_RADIUS = b.comment("City half-size in blocks (max).").defineInRange("maxRadius", 134, 60, 134);
        MAX_WATER_FRACTION = b.comment("Reject a city site if more than this fraction of its footprint is water.")
                .defineInRange("maxWaterFraction", 0.22, 0.0, 1.0);
        MAX_HEIGHT_RANGE = b.comment("Reject a city site when terrain height (5th..95th percentile) varies more than this.")
                .defineInRange("maxHeightRange", 22, 4, 128);
        b.pop();

        b.push("capitals");
        CAPITALS_ENABLED = b.comment("Capitals: huge metropolises made of N x N aligned city tiles (each tile is a 256x256 structure start, so the engine",
                "limit of 8 chunks around a start is respected). Independent from stand-alone cities.").define("enabled", true);
        CAPITAL_TILES = b.comment("Tiles per side (odd; even values are rounded up). 3 = ~770 blocks wide (~9 districts, ~900 houses), 5 = ~1280 blocks.",
                "Cost: each tile is generated like a city, a 3x3 capital means 9 tiles. Changing it on an existing world moves FUTURE capitals only.")
                .defineInRange("tiles", 3, 1, 7);
        CAPITAL_SPACING_CHUNKS = b.comment("Average distance between two capitals, in chunks (must exceed the capital size: 3 tiles = 48 chunks).")
                .defineInRange("spacingChunks", 192, 56, 4096);
        CAPITAL_SEPARATION_CHUNKS = b.comment("Minimum distance between two capitals, in chunks. Must be lower than spacingChunks.")
                .defineInRange("separationChunks", 130, 50, 4095);
        CAPITAL_VILLAGE_EXCLUSION_CHUNKS = b.comment("No capital within this many chunks (beyond its own size) of any #minecraft:village structure start.")
                .defineInRange("villageExclusionChunks", 16, 0, 64);
        CAPITAL_CHANCE = b.comment("Chance that an eligible capital cell really gets a capital.").defineInRange("chance", 0.8, 0.0, 1.0);
        CAPITAL_REPLACE_VILLAGES = b.comment("true: a capital REPLACES the villages (vanilla, CTOV, ...) whose start would fall inside its footprint: the village sets are wrapped",
                "at server start (needed because village placement chunks exist in every 34-chunk cell, so a 49x49 chunk metropolis would otherwise",
                "never find a free spot). false: capitals avoid villages (they then become extremely rare).").define("replaceVillages", true);
        b.pop();

        b.push("biomes");
        for (String bm : BIOMES) {
            BIOME_ENABLED.put(bm, b.comment("Generate '" + bm + "' cities (biome tag #bigcities:has_structure/city_" + bm + ").")
                    .define("enable_" + bm, true));
        }
        b.comment("Extra template pools merged into the house selection of each biome (missing pools are ignored).",
                "Example: [\"ctov:village/plains/house\"]. Elements should contain a 'minecraft:building_entrance' jigsaw.");
        for (String bm : BIOMES) {
            EXTRA_HOUSE_POOLS.put(bm, b.defineListAllowEmpty("extraHousePools_" + bm, new ArrayList<String>(), o -> o instanceof String));
        }
        b.pop();

        b.push("walls");
        WALLS = b.comment("Build an enclosure wall with gates.").define("walls", true);
        TOWERS = b.comment("Build watch towers on the wall (needs walls).").define("towers", true);
        b.pop();

        b.push("landmarks");
        LANDMARK_OVERRIDES = b.comment("Override landmark groups: \"group=weight,min,max\" (e.g. \"tavern=10,3,12\").",
                "Group ids are the 'group' field of data/bigcities/bigcities_landmarks/*.json. Use -1 to keep a datapack value.")
                .defineListAllowEmpty("overrides", new ArrayList<String>(), o -> o instanceof String);
        THEME_WEIGHTS = b.comment("Relative weight of each city theme (merchant, agricultural, artisan, balanced) as \"theme=weight\"; 0 disables it.")
                .defineListAllowEmpty("themeWeights", List.of("merchant=1", "agricultural=1", "artisan=1", "balanced=1"), o -> o instanceof String);
        b.pop();

        b.push("fields");
        FIELDS = b.comment("Generate the agricultural belt and farm enclaves.").define("fields", true);
        ANIMALS_PER_PEN = b.comment("Animals spawned at generation per pen (0 = none).").defineInRange("animalsPerPen", 2, 0, 6);
        b.pop();

        b.push("population");
        POPULATION = b.comment("Progressive population manager (villagers/golems appear when a player is near).").define("enabled", true);
        MAX_VILLAGERS_PER_CITY = b.comment("Max villagers the manager will spawn for one city (breeding is not capped by this).")
                .defineInRange("maxVillagersPerCity", 400, 0, 5000);
        MAX_ACTIVE_VILLAGERS = b.comment("Max villagers around a player (within activeRadius) before the manager stops spawning.")
                .defineInRange("maxActiveVillagers", 80, 0, 1000);
        ACTIVE_RADIUS = b.comment("Radius around each player in which the manager works (blocks).").defineInRange("activeRadius", 96, 32, 256);
        SPAWN_INTERVAL_TICKS = b.comment("Ticks between two population cycles.").defineInRange("spawnIntervalTicks", 100, 20, 6000);
        SPAWN_PER_CYCLE = b.comment("Max villagers spawned per cycle per player.").defineInRange("spawnPerCycle", 4, 1, 32);
        BABY_CHANCE = b.comment("Chance a spawned villager is a child.").defineInRange("babyChance", 0.08, 0.0, 1.0);
        INITIAL_VILLAGER_FRACTION = b.comment("Fraction of houses that get a villager from the vanilla 'villagers' pool at world generation.")
                .defineInRange("initialVillagerFraction", 0.12, 0.0, 1.0);
        MAX_GOLEMS_PER_CITY = b.comment("Iron golems per city (manager spawns up to this many; golems summoned by villagers are blocked beyond it).")
                .defineInRange("maxGolemsPerCity", 6, 0, 64);
        b.pop();

        b.push("theft");
        THEFT_ENABLED = b.comment("Opening a chest/barrel/shulker inside a city while a villager or golem can see you is a crime: witnesses lose trust",
                "in you (vanilla gossip: higher prices), golems turn hostile and reinforcements come.").define("enabled", true);
        THEFT_WITNESS_RADIUS = b.comment("Max distance (blocks) at which a villager/golem with a clear line of sight counts as a witness.").defineInRange("witnessRadius", 20, 4, 64);
        THEFT_ALERT_RADIUS = b.comment("Golems within this distance of the thief are alerted and hunt the player.").defineInRange("alertRadius", 48, 8, 128);
        THEFT_SUMMON_GUARDS = b.comment("Minimum number of guards around after an alert: missing ones are called in (they ignore the city golem cap). 0 = never summon.")
                .defineInRange("summonGuards", 2, 0, 12);
        THEFT_COOLDOWN_TICKS = b.comment("Ticks before the same player can trigger another alert (20 ticks = 1 s).").defineInRange("cooldownTicks", 400, 0, 72000);
        THEFT_HEAT_TICKS = b.comment("Wanted level: another theft within this many ticks of the previous one raises the level (max 5): +2 guards, +25 % alert radius",
                "and longer golem anger per level. Without a new theft the level is forgotten after this delay (6000 ticks = 5 minutes).")
                .defineInRange("wantedMemoryTicks", 6000, 0, 720000);
        THEFT_MAX_GUARDS = b.comment("Upper bound of guards summoned per alert, whatever the wanted level.").defineInRange("maxGuards", 10, 0, 40);
        THEFT_IGNORE_HERO = b.comment("Players under Hero of the Village are trusted and never reported.").define("ignoreHeroOfTheVillage", true);
        THEFT_MOD_GUARDS = b.comment("Entity ids tried (first one that exists) instead of iron golems for summoned reinforcements. Missing mod = iron golems.",
                "Example: [\"guardvillagers:guard\"]. Not tested without the mod.").defineListAllowEmpty("modGuardEntities", new ArrayList<String>(), o -> o instanceof String);
        b.pop();

        b.push("events");
        EVENTS_ENABLED = b.comment("City life events (market days, festival nights, raider attacks). Only cities with a player inside take part.").define("enabled", true);
        ENTRY_TITLES = b.comment("Show the city name (and the quarter of a capital) as a title when a player walks in.").define("entryTitles", true);
        MARKET_CHANCE = b.comment("Chance per city and per in-game day of a market day: a wandering trader and his llamas set up on the main square in the morning.")
                .defineInRange("marketChance", 0.35, 0.0, 1.0);
        FESTIVAL_CHANCE = b.comment("Chance per city and per day of a festival night: fireworks over the square at dusk, in the city colour.")
                .defineInRange("festivalChance", 0.2, 0.0, 1.0);
        RAID_CHANCE = b.comment("Chance per city and per day of a raider attack (pillagers and vindicators march from a gate to the square).",
                "Never on Peaceful. Defenders get Hero of the Village and a few emeralds; the raiders retreat after raidDurationTicks.")
                .defineInRange("raidChance", 0.08, 0.0, 1.0);
        RAID_SIZE = b.comment("Raiders in a city attack (a capital quarter gets 50 % more, +1 per extra player in the city).").defineInRange("raidSize", 4, 1, 30);
        RAID_DURATION = b.comment("Ticks before undefeated raiders retreat (6000 = 5 minutes).").defineInRange("raidDurationTicks", 6000, 600, 72000);
        b.pop();

        b.push("compat");
        ENABLE_COMPAT_PACKS = b.comment("Auto-enable bundled compat datapacks when their target mod is loaded.").define("enableCompatPacks", true);
        GUARANTEE_WAYSTONE = b.comment("Place a Waystone (if the mod is loaded) at the main gate of every city.").define("guaranteeWaystone", true);
        b.pop();

        SPEC = b.build();
    }

    private BCConfig() {}

    public static boolean biomeEnabled(String variant) {
        BooleanValue v = BIOME_ENABLED.get(variant);
        return v == null || v.get();
    }
}
