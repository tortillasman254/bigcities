package com.example.bigcities.command;

import com.example.bigcities.BigCities;
import com.example.bigcities.config.BCConfig;
import com.example.bigcities.population.CityLookup;
import com.example.bigcities.population.CitySavedData;
import com.example.bigcities.population.PopulationManager;
import com.example.bigcities.worldgen.CityStructure;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import com.mojang.datafixers.util.Pair;

import java.util.Optional;

/**
 * /bigcity locate | spawn &lt;biome&gt; [force] | info | populate
 * Debug helpers so a city can be inspected without hours of exploring.
 */
public final class BigCityCommand {
    private BigCityCommand() {}

    private static final SuggestionProvider<CommandSourceStack> BIOMES = (c, b) -> SharedSuggestionProvider.suggest(BCConfig.BIOMES, b);

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("bigcity").requires(s -> s.hasPermission(2));
        root.then(Commands.literal("locate").executes(c -> locate(c.getSource(), "city"))
                .then(Commands.literal("capital").executes(c -> locate(c.getSource(), "capital"))));
        root.then(Commands.literal("spawn")
                .then(Commands.argument("biome", StringArgumentType.word()).suggests(BIOMES)
                        .executes(c -> spawn(c.getSource(), StringArgumentType.getString(c, "biome"), false, 1))
                        .then(Commands.argument("force", BoolArgumentType.bool())
                                .executes(c -> spawn(c.getSource(), StringArgumentType.getString(c, "biome"), BoolArgumentType.getBool(c, "force"), 1))
                                .then(Commands.argument("tiles", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 7))
                                        .executes(c -> spawn(c.getSource(), StringArgumentType.getString(c, "biome"), BoolArgumentType.getBool(c, "force"),
                                                com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "tiles")))))));
        root.then(Commands.literal("info").executes(c -> info(c.getSource())));
        root.then(Commands.literal("populate").executes(c -> populate(c.getSource())));
        root.then(Commands.literal("map").executes(c -> map(c.getSource())));
        root.then(Commands.literal("thieftest").executes(c -> thiefTest(c.getSource())));
        root.then(Commands.literal("scan").executes(c -> scan(c.getSource())));
        root.then(Commands.literal("darkspots").executes(c -> darkSpots(c.getSource())));
        root.then(Commands.literal("event")
                .executes(c -> event(c.getSource(), null))
                .then(Commands.literal("market").executes(c -> event(c.getSource(), com.example.bigcities.events.CityEvents.Type.MARKET)))
                .then(Commands.literal("festival").executes(c -> event(c.getSource(), com.example.bigcities.events.CityEvents.Type.FESTIVAL)))
                .then(Commands.literal("raid").executes(c -> event(c.getSource(), com.example.bigcities.events.CityEvents.Type.RAID)))
                .then(Commands.literal("stop").executes(c -> {
                    int n = com.example.bigcities.events.CityEvents.stopAll();
                    c.getSource().sendSuccess(() -> Component.literal("stopped " + n + " running city events"), true);
                    return n;
                })));
        d.register(root);
    }

    // ------------------------------------------------------------------ locate

    private static int locate(CommandSourceStack src, String tagName) {
        ServerLevel level = src.getLevel();
        TagKey<Structure> tag = TagKey.create(Registries.STRUCTURE, new ResourceLocation(BigCities.MODID, tagName));
        Optional<HolderSet.Named<Structure>> set = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getTag(tag);
        if (set.isEmpty()) { src.sendFailure(Component.literal("Tag #bigcities:city missing (datapack not loaded?)")); return 0; }
        BlockPos from = BlockPos.containing(src.getPosition());
        Pair<BlockPos, Holder<Structure>> r = level.getChunkSource().getGenerator().findNearestMapStructure(level, set.get(), from, tagName.equals("capital") ? 5 : 14, false);
        if (r == null) { src.sendFailure(Component.literal("Nothing found within the search radius (14 placement cells for cities, 5 for capitals; sites rejected for water or relief are skipped).")); return 0; }
        BlockPos p = r.getFirst();
        int dist = (int) Math.sqrt(from.distSqr(new BlockPos(p.getX(), from.getY(), p.getZ())));
        String name = r.getSecond().unwrapKey().map(k -> k.location().toString()).orElse("?");
        src.sendSuccess(() -> Component.literal("Nearest city: " + name + " start chunk at [" + p.getX() + ", ~, " + p.getZ() + "] (" + dist + " blocks away). The city is centred there.")
                .withStyle(s -> s.withClickEvent(new net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.SUGGEST_COMMAND, "/tp @s " + p.getX() + " ~ " + p.getZ()))), false);
        return dist;
    }

    // ------------------------------------------------------------------ spawn

    private static int spawn(CommandSourceStack src, String biome, boolean force, int tiles) {
        if (tiles > 1) return spawnCapital(src, biome, tiles);
        ServerLevel level = src.getLevel();
        ResourceLocation id = new ResourceLocation(BigCities.MODID, "city_" + biome);
        Structure structure = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(id);
        if (!(structure instanceof CityStructure)) {
            src.sendFailure(Component.literal("Unknown city flavour '" + biome + "' (plains, desert, savanna, taiga, snowy)"));
            return 0;
        }
        BlockPos pos = BlockPos.containing(src.getPosition());
        ChunkPos cp = new ChunkPos(pos);
        ChunkGenerator gen = level.getChunkSource().getGenerator();
        src.sendSuccess(() -> Component.literal("Generating a " + biome + " city around chunk " + cp + " ... (the server pauses for a few seconds)"), true);
        CityStructure.FORCE_SITE.set(force);
        StructureStart start;
        long t0 = System.nanoTime();
        try {
            start = structure.generate(level.registryAccess(), gen, gen.getBiomeSource(), level.getChunkSource().randomState(), level.getStructureManager(),
                    level.getSeed() + level.random.nextInt(), cp, 0, level, b -> true);
        } finally {
            CityStructure.FORCE_SITE.set(false);
        }
        if (start == null || !start.isValid()) {
            src.sendFailure(Component.literal("Site rejected (too much water/relief or too few houses). Move elsewhere or use: /bigcity spawn " + biome + " true"));
            return 0;
        }
        BoundingBox bb = start.getBoundingBox();
        ChunkPos min = new ChunkPos(bb.minX() >> 4, bb.minZ() >> 4), max = new ChunkPos(bb.maxX() >> 4, bb.maxZ() >> 4);
        int placed = 0;
        for (int x = min.x; x <= max.x; x++) {
            for (int z = min.z; z <= max.z; z++) {
                ChunkAccess chunk = level.getChunk(x, z); // generates/loads the chunk fully
                chunk.addReferenceForStructure(structure, cp.toLong());
                if (x == cp.x && z == cp.z) chunk.setStartForStructure(structure, start);
                chunk.setUnsaved(true);
            }
        }
        for (int x = min.x; x <= max.x; x++) {
            for (int z = min.z; z <= max.z; z++) {
                ChunkPos c = new ChunkPos(x, z);
                BoundingBox cb = new BoundingBox(c.getMinBlockX(), level.getMinBuildHeight(), c.getMinBlockZ(), c.getMaxBlockX(), level.getMaxBuildHeight(), c.getMaxBlockZ());
                start.placeInChunk(level, level.structureManager(), gen, level.getRandom(), cb, c);
                placed++;
            }
        }
        final int fplaced = placed;
        long ms = (System.nanoTime() - t0) / 1_000_000;
        int cx = (bb.minX() + bb.maxX()) / 2, cz = (bb.minZ() + bb.maxZ()) / 2;
        src.sendSuccess(() -> Component.literal("City generated: " + bb.getXSpan() + "x" + bb.getZSpan() + " blocks, " + start.getPieces().size() + " pieces, " + fplaced
                + " chunks, " + ms + " ms. Centre: " + cx + " " + cz), true);
        return 1;
    }


    /** Debug: generates a whole capital (tiles x tiles aligned city tiles) around the player. Needs ~ (16*tiles+1)^2 chunks: minutes. */
    private static int spawnCapital(CommandSourceStack src, String biome, int tilesIn) {
        ServerLevel level = src.getLevel();
        ResourceLocation id = new ResourceLocation(BigCities.MODID, "capital_" + biome);
        Structure structure = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(id);
        if (!(structure instanceof CityStructure)) {
            src.sendFailure(Component.literal("Unknown flavour '" + biome + "'"));
            return 0;
        }
        int tiles = tilesIn % 2 == 0 ? tilesIn + 1 : tilesIn;
        int h = (tiles - 1) / 2;
        ChunkPos centre = new ChunkPos(BlockPos.containing(src.getPosition()));
        ChunkGenerator gen = level.getChunkSource().getGenerator();
        src.sendSuccess(() -> Component.literal("Generating a " + biome + " capital of " + tiles + "x" + tiles + " tiles around chunk " + centre
                + " (" + (16 * tiles + 1) * (16 * tiles + 1) + " chunks: expect minutes of server freeze)"), true);
        java.util.List<StructureStart> starts = new java.util.ArrayList<>();
        java.util.List<ChunkPos> startChunks = new java.util.ArrayList<>();
        long t0 = System.nanoTime();
        for (int j = -h; j <= h; j++) {
            for (int i = -h; i <= h; i++) {
                ChunkPos cp = new ChunkPos(centre.x + i * 16, centre.z + j * 16);
                CityStructure.FORCE_TILE.set(new int[]{i, j, h, centre.x, centre.z});
                try {
                    StructureStart st = structure.generate(level.registryAccess(), gen, gen.getBiomeSource(), level.getChunkSource().randomState(),
                            level.getStructureManager(), level.getSeed() + 5, cp, 0, level, b -> true);
                    if (st != null && st.isValid()) { starts.add(st); startChunks.add(cp); }
                } finally {
                    CityStructure.FORCE_TILE.remove();
                }
            }
        }
        if (starts.isEmpty()) { src.sendFailure(Component.literal("No tile could be planned.")); return 0; }
        int minCx = Integer.MAX_VALUE, minCz = Integer.MAX_VALUE, maxCx = Integer.MIN_VALUE, maxCz = Integer.MIN_VALUE;
        for (StructureStart st : starts) {
            BoundingBox bb = st.getBoundingBox();
            minCx = Math.min(minCx, bb.minX() >> 4); minCz = Math.min(minCz, bb.minZ() >> 4);
            maxCx = Math.max(maxCx, bb.maxX() >> 4); maxCz = Math.max(maxCz, bb.maxZ() >> 4);
        }
        for (int x = minCx; x <= maxCx; x++) {
            for (int z = minCz; z <= maxCz; z++) {
                ChunkAccess chunk = level.getChunk(x, z);
                for (int k = 0; k < starts.size(); k++) {
                    BoundingBox bb = starts.get(k).getBoundingBox();
                    if (bb.intersects(x * 16, z * 16, x * 16 + 15, z * 16 + 15)) {
                        chunk.addReferenceForStructure(structure, startChunks.get(k).toLong());
                        if (startChunks.get(k).x == x && startChunks.get(k).z == z) chunk.setStartForStructure(structure, starts.get(k));
                    }
                }
                chunk.setUnsaved(true);
            }
        }
        int placed = 0;
        for (int x = minCx; x <= maxCx; x++) {
            for (int z = minCz; z <= maxCz; z++) {
                ChunkPos c = new ChunkPos(x, z);
                BoundingBox cb = new BoundingBox(c.getMinBlockX(), level.getMinBuildHeight(), c.getMinBlockZ(), c.getMaxBlockX(), level.getMaxBuildHeight(), c.getMaxBlockZ());
                for (StructureStart st : starts) {
                    if (st.getBoundingBox().intersects(cb)) st.placeInChunk(level, level.structureManager(), gen, level.getRandom(), cb, c);
                }
                placed++;
            }
        }
        final int fp = placed, nt = starts.size();
        long ms = (System.nanoTime() - t0) / 1000000;
        src.sendSuccess(() -> Component.literal("Capital generated: " + nt + " tiles, " + fp + " chunks, " + ms / 1000 + " s. Centre: "
                + (centre.x * 16 + 8) + " " + (centre.z * 16 + 8)), true);
        return 1;
    }

    // ------------------------------------------------------------------ events

    /** /bigcity event: shows the name and today's plan of the city under you; with a type, starts that event now. */
    private static int event(CommandSourceStack src, com.example.bigcities.events.CityEvents.Type type) {
        ServerLevel level = src.getLevel();
        var info = com.example.bigcities.events.CityEvents.infoAt(level, BlockPos.containing(src.getPosition()));
        if (info == null) { src.sendFailure(Component.literal("You are not inside a city.")); return 0; }
        String msg = type == null ? com.example.bigcities.events.CityEvents.describe(level, info) : com.example.bigcities.events.CityEvents.start(level, info, type, true);
        src.sendSuccess(() -> Component.literal(msg), true);
        return 1;
    }

    /**
     * Debug: outdoor columns of the city (loaded chunks) whose top is a spot where a zombie could spawn at night (valid floor, room
     * above, block light 0). "high" = more than 4 blocks above the square (roofs, wall walks).
     */
    private static int darkSpots(CommandSourceStack src) {
        ServerLevel level = src.getLevel();
        StructureStart start = CityLookup.findCityAt(level, BlockPos.containing(src.getPosition()));
        if (start == null) { src.sendFailure(Component.literal("You are not inside a city.")); return 0; }
        BoundingBox bb = start.getBoundingBox();
        int ref = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, start.getChunkPos().getMiddleBlockX(), start.getChunkPos().getMiddleBlockZ());
        int cols = 0, dark = 0, high = 0;
        java.util.List<String> samples = new java.util.ArrayList<>();
        java.util.Map<String, Integer> byBlock = new java.util.HashMap<>();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        // inside the walls only (the field belt and the countryside around are meant to be wild)
        int cxm = start.getChunkPos().getMiddleBlockX(), czm = start.getChunkPos().getMiddleBlockZ();
        boolean cap = start.getStructure() instanceof CityStructure cs && cs.capital;
        int in = cap ? 128 : Math.min(bb.getXSpan(), bb.getZSpan()) / 2 - 32;
        for (int x = cxm - in; x < cxm + in; x++) {
            for (int z = czm - in; z < czm + in; z++) {
                if (!level.hasChunk(x >> 4, z >> 4)) continue;
                int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                m.set(x, y, z);
                if (!level.getFluidState(m.below()).isEmpty()) continue;
                cols++;
                if (!net.minecraft.world.level.NaturalSpawner.isSpawnPositionOk(net.minecraft.world.entity.SpawnPlacements.Type.ON_GROUND, level, m, net.minecraft.world.entity.EntityType.ZOMBIE)) continue;
                if (!level.getBlockState(m.below()).isValidSpawn(level, m.below(), net.minecraft.world.entity.EntityType.ZOMBIE)) continue;
                if (level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, m) > 0) continue;
                dark++;
                if (y > ref + 4) high++;
                byBlock.merge(level.getBlockState(m.below()).getBlock().getName().getString(), 1, Integer::sum);
                if (samples.size() < 12 && (x + z) % 7 == 0) samples.add(x + " " + y + " " + z + " " + level.getBlockState(m.below()).getBlock().getName().getString());
            }
        }
        final String msg = "dark spawnable columns inside the walls: " + dark + " / " + cols + " (" + (cols == 0 ? 0 : 1000 * dark / cols / 10.0) + " %), of which high " + high + " | by floor block " + byBlock.entrySet().stream().sorted((p, q) -> q.getValue() - p.getValue()).limit(10).toList() + " | samples " + samples;
        src.sendSuccess(() -> Component.literal(msg), false);
        return dark;
    }

    // ------------------------------------------------------------------ info

    private static int info(CommandSourceStack src) {
        ServerLevel level = src.getLevel();
        BlockPos pos = BlockPos.containing(src.getPosition());
        StructureStart start = CityLookup.findCityAt(level, pos);
        if (start == null) { src.sendFailure(Component.literal("You are not inside a city (stand inside the wall/fields area).")); return 0; }
        BoundingBox bb = start.getBoundingBox();
        int poolPieces = 0, codePieces = 0;
        for (StructurePiece p : start.getPieces()) {
            if (p instanceof PoolElementStructurePiece) poolPieces++; else codePieces++;
        }
        PoiManager poi = level.getPoiManager();
        int radius = Math.max(bb.getXSpan(), bb.getZSpan()) / 2 + 8;
        BlockPos centre = new BlockPos((bb.minX() + bb.maxX()) / 2, pos.getY(), (bb.minZ() + bb.maxZ()) / 2);
        long beds = poi.getCountInRange(h -> h.is(PoiTypes.HOME), centre, radius, PoiManager.Occupancy.ANY);
        long jobs = poi.getCountInRange(h -> h.is(net.minecraft.tags.PoiTypeTags.ACQUIRABLE_JOB_SITE), centre, radius, PoiManager.Occupancy.ANY);
        long bells = poi.getCountInRange(h -> h.is(PoiTypes.MEETING), centre, radius, PoiManager.Occupancy.ANY);
        int villagers = level.getEntitiesOfClass(net.minecraft.world.entity.npc.Villager.class, new net.minecraft.world.phys.AABB(bb.minX(), bb.minY(), bb.minZ(), bb.maxX() + 1, bb.maxY() + 1, bb.maxZ() + 1)).size();
        int golems = level.getEntitiesOfClass(net.minecraft.world.entity.animal.IronGolem.class, new net.minecraft.world.phys.AABB(bb.minX(), bb.minY(), bb.minZ(), bb.maxX() + 1, bb.maxY() + 1, bb.maxZ() + 1)).size();
        CitySavedData.CityRecord rec = CitySavedData.get(level).find(start.getChunkPos());
        String id = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getKey(start.getStructure()).toString();
        java.util.Map<String, Integer> poiTypes = new java.util.TreeMap<>();
        poi.getInRange(h -> true, centre, radius, PoiManager.Occupancy.ANY).forEach(r -> poiTypes.merge(r.getPoiType().unwrapKey().map(k -> k.location().toString()).orElse("?"), 1, Integer::sum));
        var ident = com.example.bigcities.events.CityEvents.info(level, start);
        final String msg = (ident != null ? com.example.bigcities.events.CityEvents.describe(level, ident) + " || " : "") + "POI types " + poiTypes + " || " + id + ": " + bb.getXSpan() + "x" + bb.getZSpan() + " blocks, centre " + centre.getX() + "," + centre.getZ()
                + " | building pieces " + poolPieces + ", code pieces " + codePieces
                + " | loaded POIs: beds " + beds + ", job sites " + jobs + ", bells " + bells
                + " | villagers now " + villagers + ", golems " + golems
                + (rec != null ? " | spawned by manager: " + rec.villagersSpawned + " villagers, " + rec.golemsSpawned + " golems" : "");
        src.sendSuccess(() -> Component.literal(msg), false);
        return 1;
    }

    /** Debug: counts blocks of every non-vanilla namespace (and a few key vanilla ones) inside the city under the player. */
    private static int scan(CommandSourceStack src) {
        ServerLevel level = src.getLevel();
        BlockPos pos = BlockPos.containing(src.getPosition());
        StructureStart start = CityLookup.findCityAt(level, pos);
        if (start == null) { src.sendFailure(Component.literal("You are not inside a city.")); return 0; }
        BoundingBox bb = start.getBoundingBox();
        java.util.Map<String, Integer> counts = new java.util.TreeMap<>();
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        int y0 = Math.max(level.getMinBuildHeight(), pos.getY() - 30), y1 = Math.min(level.getMaxBuildHeight() - 1, pos.getY() + 60);
        for (int cx = bb.minX() >> 4; cx <= bb.maxX() >> 4; cx++) for (int cz = bb.minZ() >> 4; cz <= bb.maxZ() >> 4; cz++) level.getChunk(cx, cz);
        for (int x = bb.minX(); x <= bb.maxX(); x++) for (int z = bb.minZ(); z <= bb.maxZ(); z++) for (int y = y0; y <= y1; y++) {
            net.minecraft.world.level.block.state.BlockState st = level.getBlockState(mp.set(x, y, z));
            if (st.isAir()) continue;
            net.minecraft.resources.ResourceLocation id = net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(st.getBlock());
            if (id == null) continue;
            String ns = id.getNamespace();
            if (!ns.equals("minecraft") || id.getPath().matches("smoker|blast_furnace|barrel|lectern|cartography_table|loom|brewing_stand|grindstone|smithing_table|stonecutter|composter|bell|fletching_table|cauldron|hay_block|beehive|farmland|wheat|carrots|potatoes|beetroots|sweet_berry_bush|melon|pumpkin|sugar_cane|bamboo|cave_vines|.*_bed|.*_door|.*_banner|campfire|rooted_dirt"))
                counts.merge(id.toString(), 1, Integer::sum);
        }
        StringBuilder sb = new StringBuilder("Block census (y " + y0 + ".." + y1 + "): ");
        counts.forEach((k, v) -> sb.append(k).append('=').append(v).append(", "));
        src.sendSuccess(() -> Component.literal(sb.toString()), false);
        return counts.size();
    }

    /** Debug: renders a top-down PNG of the city under the player (map colours, 2 px per block) into ./bigcities_maps/. */
    private static int map(CommandSourceStack src) {
        ServerLevel level = src.getLevel();
        BlockPos pos = BlockPos.containing(src.getPosition());
        StructureStart start = CityLookup.findCityAt(level, pos);
        if (start == null) { src.sendFailure(Component.literal("You are not inside a city.")); return 0; }
        BoundingBox bb = start.getBoundingBox();
        if (start.getStructure() instanceof CityStructure cs && cs.capital) {
            // union of every tile of the capital (neighbours are 256 blocks apart)
            int c0 = (bb.minX() + bb.maxX()) / 2, c1 = (bb.minZ() + bb.maxZ()) / 2;
            int x0 = bb.minX(), x1 = bb.maxX(), z0 = bb.minZ(), z1 = bb.maxZ();
            for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
                StructureStart o = CityLookup.findCityAt(level, new BlockPos(c0 + dx * 256, pos.getY(), c1 + dz * 256));
                if (o == null) continue;
                BoundingBox ob = o.getBoundingBox();
                x0 = Math.min(x0, ob.minX()); x1 = Math.max(x1, ob.maxX()); z0 = Math.min(z0, ob.minZ()); z1 = Math.max(z1, ob.maxZ());
            }
            bb = new BoundingBox(x0, bb.minY(), z0, x1, bb.maxY(), z1);
        }
        int scale = bb.getXSpan() > 400 ? 1 : 2;
        int w = bb.getXSpan(), h = bb.getZSpan();
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(w * scale, h * scale, java.awt.image.BufferedImage.TYPE_INT_RGB);
        for (int cx = bb.minX() >> 4; cx <= bb.maxX() >> 4; cx++) for (int cz = bb.minZ() >> 4; cz <= bb.maxZ() >> 4; cz++) level.getChunk(cx, cz);
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        for (int x = 0; x < w; x++) {
            for (int z = 0; z < h; z++) {
                int wx = bb.minX() + x, wz = bb.minZ() + z;
                int rgb = 0x202020;
                if (level.hasChunkAt(mp.set(wx, 64, wz))) {
                    int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, wx, wz) - 1;
                    mp.set(wx, y, wz);
                    net.minecraft.world.level.block.state.BlockState st = level.getBlockState(mp);
                    int col = st.getMapColor(level, mp).col;
                    int yN = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, wx, wz - 1) - 1;
                    int shade = y > yN ? 255 : y < yN ? 180 : 220;
                    int r = ((col >> 16) & 255) * shade / 255, g = ((col >> 8) & 255) * shade / 255, b = (col & 255) * shade / 255;
                    rgb = (r << 16) | (g << 8) | b;
                }
                for (int dx = 0; dx < scale; dx++) for (int dz = 0; dz < scale; dz++) img.setRGB(x * scale + dx, z * scale + dz, rgb);
            }
        }
        try {
            java.io.File dir = new java.io.File("bigcities_maps");
            dir.mkdirs();
            java.io.File f = new java.io.File(dir, "city_" + start.getChunkPos().x + "_" + start.getChunkPos().z + ".png");
            javax.imageio.ImageIO.write(img, "png", f);
            src.sendSuccess(() -> Component.literal("Map written to " + f.getAbsolutePath()), false);
        } catch (Exception e) {
            src.sendFailure(Component.literal("Could not write map: " + e));
            return 0;
        }
        return 1;
    }

    /** Debug: a fake player "steals" at the command position; reports witnesses, alerted golems and summoned guards. */
    private static int thiefTest(CommandSourceStack src) {
        ServerLevel level = src.getLevel();
        net.minecraftforge.common.util.FakePlayer fp = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(level);
        fp.setPos(src.getPosition());
        var res = com.example.bigcities.BigCitiesEvents.THEFT.debugReport(level, fp);
        src.sendSuccess(() -> Component.literal(res == null ? "Nobody saw the theft (no villager/golem with line of sight within the witness radius)."
                : "Theft seen: " + res.witnesses() + " witnesses, " + res.golemsAlerted() + " golems alerted, " + res.summoned() + " guards summoned, wanted level " + res.level() + "."), false);
        return res == null ? 0 : 1;
    }

    private static int populate(CommandSourceStack src) {
        ServerLevel level = src.getLevel();
        BlockPos pos = BlockPos.containing(src.getPosition());
        int n = PopulationManager.runCycle(level, pos, true);
        src.sendSuccess(() -> Component.literal("Population cycle forced: " + n + " villagers/golems spawned."), false);
        return n;
    }
}
