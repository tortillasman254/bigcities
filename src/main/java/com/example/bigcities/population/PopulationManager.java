package com.example.bigcities.population;

import com.example.bigcities.BigCities;
import com.example.bigcities.config.BCConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Progressive population. Instead of creating hundreds of villagers during chunk generation (slow, and they would all
 * exist at once), a manager ticks every few seconds near each player standing in a city and tops up the number of
 * villagers around the player, placing them on real bed POIs (looked up through the POI registry, so modded beds count too).
 *
 * <p>Professions are NEVER assigned here: villagers spawn unemployed and the vanilla AI claims job sites (including modded
 * workstations present in the acquirable_job_site POI tag).</p>
 */
public final class PopulationManager {
    private PopulationManager() {}

    /** Set while the manager itself spawns a golem, so the golem limiter lets it through. */
    public static boolean managerSpawning = false;

    public static void tick(MinecraftServer server) {
        if (!BCConfig.POPULATION.get()) return;
        int interval = BCConfig.SPAWN_INTERVAL_TICKS.get();
        if (server.getTickCount() % interval != 0) return;
        for (ServerLevel level : server.getAllLevels()) {
            for (ServerPlayer p : level.players()) {
                if (p.isSpectator()) continue;
                try {
                    runCycle(level, p.blockPosition(), false);
                } catch (Exception e) {
                    BigCities.LOGGER.warn("[bigcities] population cycle failed near {}: {}", p.blockPosition(), e.toString());
                    BigCities.LOGGER.debug("[bigcities] population cycle stack trace", e);
                }
            }
        }
    }

    /** One population step around pos. Returns the number of entities spawned. */
    public static int runCycle(ServerLevel level, BlockPos pos, boolean force) {
        StructureStart city = CityLookup.findCityAt(level, pos);
        if (city == null) return 0;
        CitySavedData data = CitySavedData.get(level);
        CitySavedData.CityRecord rec = data.getOrCreate(city.getChunkPos());
        BoundingBox bb = city.getBoundingBox();
        int radius = BCConfig.ACTIVE_RADIUS.get();
        AABB near = new AABB(pos).inflate(radius, 64, radius);
        List<Villager> nearby = level.getEntitiesOfClass(Villager.class, near);
        int spawned = 0;
        PoiManager poi = level.getPoiManager();

        // --- villagers
        int room = BCConfig.MAX_ACTIVE_VILLAGERS.get() - nearby.size();
        int budget = Math.min(BCConfig.SPAWN_PER_CYCLE.get() * (force ? 8 : 1), room);
        if (budget > 0 && rec.villagersSpawned < BCConfig.MAX_VILLAGERS_PER_CITY.get()) {
            List<BlockPos> beds = poi.getInRange(h -> h.is(PoiTypes.HOME), pos, radius, PoiManager.Occupancy.ANY)
                    .map(PoiRecord::getPos)
                    .filter(bp -> bb.isInside(bp.getX(), bb.minY(), bp.getZ()) && level.isLoaded(bp))
                    .collect(Collectors.toCollection(ArrayList::new));
            Collections.shuffle(beds, new java.util.Random(level.random.nextLong()));
            for (BlockPos bed : beds) {
                if (spawned >= budget || rec.villagersSpawned >= BCConfig.MAX_VILLAGERS_PER_CITY.get()) break;
                // one villager per bed: skip beds that already have someone within 3 blocks
                if (!level.getEntitiesOfClass(Villager.class, new AABB(bed).inflate(3)).isEmpty()) continue;
                BlockPos at = bed.above();
                if (!level.getBlockState(at).getCollisionShape(level, at).isEmpty() || !level.getBlockState(at.above()).getCollisionShape(level, at.above()).isEmpty()) continue;
                Villager v = EntityType.VILLAGER.spawn(level, at, MobSpawnType.STRUCTURE);
                if (v == null) continue;
                if (level.random.nextDouble() < BCConfig.BABY_CHANCE.get()) v.setAge(-24000);
                v.setPersistenceRequired();
                rec.villagersSpawned++;
                spawned++;
            }
        }

        // --- golems (limited, near bells)
        int golemCap = BCConfig.MAX_GOLEMS_PER_CITY.get();
        if (golemCap > 0 && rec.golemsSpawned < golemCap * 4) {
            AABB cityBox = new AABB(bb.minX(), bb.minY(), bb.minZ(), bb.maxX() + 1, bb.maxY() + 1, bb.maxZ() + 1);
            int golems = level.getEntitiesOfClass(IronGolem.class, cityBox).size();
            if (golems < golemCap) {
                List<BlockPos> bells = poi.getInRange(h -> h.is(PoiTypes.MEETING), pos, radius, PoiManager.Occupancy.ANY)
                        .map(PoiRecord::getPos).filter(bp -> bb.isInside(bp.getX(), bb.minY(), bp.getZ())).toList();
                if (!bells.isEmpty()) {
                    BlockPos bell = bells.get(level.random.nextInt(bells.size()));
                    BlockPos at = bell.offset(level.random.nextInt(5) - 2, 1, level.random.nextInt(5) - 2);
                    managerSpawning = true;
                    try {
                        IronGolem g = EntityType.IRON_GOLEM.spawn(level, at, MobSpawnType.STRUCTURE);
                        if (g != null) { g.setPersistenceRequired(); rec.golemsSpawned++; spawned++; }
                    } finally {
                        managerSpawning = false;
                    }
                }
            }
        }
        if (spawned > 0) data.setDirty();
        return spawned;
    }
}
