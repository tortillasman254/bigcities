package com.example.bigcities.population;

import com.example.bigcities.BigCities;
import com.example.bigcities.config.BCConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.village.ReputationEventType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Theft watch: opening a chest, barrel, shulker box... inside a city while a villager or golem can SEE you is a crime.
 * Witnesses lose trust in the player (vanilla gossip, so trade prices go up), every golem around turns hostile for a while, and
 * reinforcements (iron golems, or Guard Villagers' guards if that mod is loaded) are called. Nobody looking (walls, distance) = no crime.
 * Uses only vanilla entities, nothing is registered.
 */
public final class TheftWatch {
    private final Map<UUID, Long> lastAlert = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> wanted = new ConcurrentHashMap<>();

    public record Result(int witnesses, int golemsAlerted, int summoned, int level) {}

    @SubscribeEvent(priority = EventPriority.LOW)
    public void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!BCConfig.THEFT_ENABLED.get() || event.getLevel().isClientSide()) return;
        if (event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) return;
        if (event.getUseBlock() == net.minecraftforge.eventbus.api.Event.Result.DENY) return;
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isCreative() || player.isSpectator()) return;
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        BlockEntity be = level.getBlockEntity(event.getPos());
        if (!(be instanceof RandomizableContainerBlockEntity)) return;
        if (CityLookup.findCityAt(level, event.getPos()) == null) return;
        report(level, player, event.getPos(), false);
    }

    /** Evaluates a theft at pos. Returns null when nobody saw it (or the player is on cooldown / trusted). */
    public Result report(ServerLevel level, Player player, BlockPos pos, boolean ignoreCooldown) {
        if (BCConfig.THEFT_IGNORE_HERO.get() && player.hasEffect(MobEffects.HERO_OF_THE_VILLAGE)) return null;
        long now = level.getGameTime();
        Long last = lastAlert.get(player.getUUID());
        if (!ignoreCooldown && last != null && now - last < BCConfig.THEFT_COOLDOWN_TICKS.get()) return null;

        double wr = BCConfig.THEFT_WITNESS_RADIUS.get();
        List<Villager> villagers = level.getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(wr), v -> v.isAlive() && v.hasLineOfSight(player));
        List<IronGolem> seeing = level.getEntitiesOfClass(IronGolem.class, player.getBoundingBox().inflate(wr), g -> g.isAlive() && g.hasLineOfSight(player));
        if (villagers.isEmpty() && seeing.isEmpty()) return null;
        int heat = (last != null && now - last < BCConfig.THEFT_HEAT_TICKS.get()) ? Math.min(5, wanted.getOrDefault(player.getUUID(), 0) + 1) : 1;
        wanted.put(player.getUUID(), heat);
        lastAlert.put(player.getUUID(), now);

        for (Villager v : villagers) v.onReputationEventFrom(ReputationEventType.VILLAGER_HURT, player);

        double ar = BCConfig.THEFT_ALERT_RADIUS.get() * (1 + 0.25 * (heat - 1));
        AABB alert = player.getBoundingBox().inflate(ar);
        List<IronGolem> golems = level.getEntitiesOfClass(IronGolem.class, alert, IronGolem::isAlive);
        for (IronGolem g : golems) { anger(g, player); g.setRemainingPersistentAngerTime(Math.max(g.getRemainingPersistentAngerTime(), 600 * heat)); }

        int summoned = 0;
        int base = BCConfig.THEFT_SUMMON_GUARDS.get();
        int target = base == 0 ? 0 : Math.min(BCConfig.THEFT_MAX_GUARDS.get(), base + 2 * (heat - 1));
        int want = target - golems.size();
        Mob anchor = !villagers.isEmpty() ? villagers.get(0) : seeing.get(0);
        for (int i = 0; i < want; i++) {
            Mob guard = summonGuard(level, anchor.blockPosition(), player);
            if (guard != null) summoned++;
        }
        if (player instanceof ServerPlayer sp) {
            sp.displayClientMessage(Component.literal("Un habitant vous a vu fouiller ! Les gardes arrivent. (recherché niveau " + heat + ")"), true);
        }
        if (BCConfig.DEBUG_LOG.get()) {
            BigCities.LOGGER.info("[bigcities] theft by {} at {}: {} villager witnesses, {} golems alerted, {} summoned", player.getName().getString(), pos,
                    villagers.size() + seeing.size(), golems.size(), summoned);
        }
        return new Result(villagers.size() + seeing.size(), golems.size(), summoned, heat);
    }

    private static void anger(Mob m, Player player) {
        m.setTarget(player);
        if (m instanceof IronGolem g) {
            g.setPersistentAngerTarget(player.getUUID());
            g.startPersistentAngerTimer();
        }
    }

    /** Spawns one guard 9-16 blocks from the witness, on a free spot. Golems bypass the city golem cap (it is a reinforcement). */
    private static Mob summonGuard(ServerLevel level, BlockPos around, Player player) {
        EntityType<?> type = EntityType.IRON_GOLEM;
        for (String id : BCConfig.THEFT_MOD_GUARDS.get()) {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            if (rl != null && ForgeRegistries.ENTITY_TYPES.containsKey(rl)) { type = ForgeRegistries.ENTITY_TYPES.getValue(rl); break; }
        }
        for (int attempt = 0; attempt < 12; attempt++) {
            double ang = level.random.nextDouble() * Math.PI * 2, dist = 9 + level.random.nextInt(8);
            BlockPos p = around.offset((int) (Math.cos(ang) * dist), 0, (int) (Math.sin(ang) * dist));
            for (int dy = 3; dy >= -4; dy--) {
                BlockPos q = p.above(dy);
                if (!level.getBlockState(q.below()).isFaceSturdy(level, q.below(), net.minecraft.core.Direction.UP)) continue;
                if (!level.getBlockState(q).getCollisionShape(level, q).isEmpty() || !level.getBlockState(q.above()).getCollisionShape(level, q.above()).isEmpty()
                        || !level.getBlockState(q.above(2)).getCollisionShape(level, q.above(2)).isEmpty()) continue;
                PopulationManager.managerSpawning = true;
                try {
                    var e = type.spawn(level, q, MobSpawnType.MOB_SUMMONED);
                    if (e instanceof Mob mob) {
                        mob.setPersistenceRequired();
                        anger(mob, player);
                        return mob;
                    }
                } finally {
                    PopulationManager.managerSpawning = false;
                }
            }
        }
        return null;
    }

    /** Debug entry used by /bigcity thieftest (needs a position, not a real click). */
    public Result debugReport(ServerLevel level, Player player) {
        return report(level, player, player.blockPosition(), true);
    }
}
