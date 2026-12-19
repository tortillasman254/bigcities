package com.example.bigcities;

import com.example.bigcities.command.BigCityCommand;
import com.example.bigcities.config.BCConfig;
import com.example.bigcities.population.CityLookup;
import com.example.bigcities.population.CitySavedData;
import com.example.bigcities.population.PopulationManager;
import com.example.bigcities.worldgen.plan.LandmarkManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/** Forge-bus events: landmark reload listener, commands, population ticking, golem cap, replace-mode hook. */
public class BigCitiesEvents {
    public static final com.example.bigcities.population.TheftWatch THEFT = new com.example.bigcities.population.TheftWatch();

    @SubscribeEvent
    public void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new LandmarkManager());
    }

    @SubscribeEvent
    public void onCommands(RegisterCommandsEvent event) {
        BigCityCommand.register(event.getDispatcher());
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        PopulationManager.tick(event.getServer());
        com.example.bigcities.events.CityEvents.tick(event.getServer());
    }

    @SubscribeEvent
    public void onServerAboutToStart(ServerAboutToStartEvent event) {
        VillageReplacer.apply(event.getServer());
    }

    @SubscribeEvent
    public void onServerStopping(ServerStoppingEvent event) {
        com.example.bigcities.events.CityEvents.onServerStopping();
    }

    /** Leftover raiders from a raid that is no longer running (server restart, chunk unloaded at retreat) never come back. */
    @SubscribeEvent
    public void onRaiderJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (com.example.bigcities.events.CityEvents.shouldRejectRaider(event.getEntity())) event.setCanceled(true);
    }

    /** Cap iron golems inside cities: golems summoned by villagers beyond the configured number are cancelled. */
    @SubscribeEvent
    public void onGolemJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || event.loadedFromDisk()) return;
        if (!(event.getEntity() instanceof IronGolem golem) || golem.isPlayerCreated() || PopulationManager.managerSpawning) return;
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        int cap = BCConfig.MAX_GOLEMS_PER_CITY.get();
        StructureStart city = CityLookup.findCityAt(level, golem.blockPosition());
        if (city == null) return;
        BoundingBox bb = city.getBoundingBox();
        int existing = level.getEntitiesOfClass(IronGolem.class, new AABB(bb.minX(), bb.minY(), bb.minZ(), bb.maxX() + 1, bb.maxY() + 1, bb.maxZ() + 1)).size();
        if (existing >= cap) event.setCanceled(true);
    }
}
