package com.example.bigcities.events;

import com.example.bigcities.BigCities;
import com.example.bigcities.config.BCConfig;
import com.example.bigcities.population.CityLookup;
import com.example.bigcities.worldgen.CapitalGrid;
import com.example.bigcities.worldgen.CityNames;
import com.example.bigcities.worldgen.CityStructure;
import com.example.bigcities.worldgen.piece.CityPiece;
import com.example.bigcities.worldgen.plan.Archetype;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.horse.TraderLlama;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * City life: entry titles with the city name, and events rolled once per in-game day for every city a player is in:
 * <ul>
 *   <li><b>market day</b> (morning): a wandering trader and two llamas set up on the main square;</li>
 *   <li><b>festival night</b> (dusk): 90 s of fireworks over the square in the city colour, happy villagers;</li>
 *   <li><b>raider attack</b> (any time, never on Peaceful): pillagers and vindicators march from a gate to the square, with a boss bar.
 *       Beating them gives Hero of the Village and a few emeralds; after raidDurationTicks the survivors retreat.</li>
 * </ul>
 * Only vanilla entities and effects are used. Today's roll per city is saved with the world ({@link EventSavedData});
 * running events are not resumed after a restart, and their leftover raiders are removed when they load.
 */
public final class CityEvents {
    private CityEvents() {}

    public enum Type { MARKET, FESTIVAL, RAID }

    /** Who a city is: shared by worldgen (banner colour) and the runtime through {@link CityNames}. */
    public record Info(StructureStart start, CityStructure structure, long startKey, long idKey, String name, DyeColor color,
                       Archetype quarter, BlockPos plaza) {
        public boolean capital() { return structure.capital; }

        public BoundingBox box() { return start.getBoundingBox(); }

        public MutableComponent title() {
            return Component.literal(name).withStyle(Style.EMPTY.withColor(TextColor.fromRgb(textColor(color))).withBold(true));
        }

        public String kind() {
            return capital() ? "Capital" + (quarter != null ? " - " + CityNames.quarter(quarter) : "") : "City";
        }
    }

    public static Info info(ServerLevel level, StructureStart start) {
        if (start == null || !(start.getStructure() instanceof CityStructure cs)) return null;
        long seed = level.getSeed();
        long startKey = start.getChunkPos().toLong();
        BlockPos plaza = new BlockPos(start.getChunkPos().getMiddleBlockX(), 0, start.getChunkPos().getMiddleBlockZ());
        // 1.1.0+: identity written by the planner into the plaza piece (see CityPlanner#identityMeta)
        for (StructurePiece sp : start.getPieces()) {
            if (sp instanceof CityPiece cp && cp.kind == CityPiece.Kind.PLAZA && (cp.c & 1) == 1) {
                int m = cp.c;
                DyeColor colour = DyeColor.byId((m >> 1) & 15);
                long idKey = startKey;
                Archetype arch = null;
                if ((m >> 5 & 1) == 1) {
                    int i = ((m >> 10) & 31) - 16, j = ((m >> 15) & 31) - 16;
                    idKey = net.minecraft.world.level.ChunkPos.asLong(start.getChunkPos().x - i * CapitalGrid.TILE_CHUNKS, start.getChunkPos().z - j * CapitalGrid.TILE_CHUNKS);
                    arch = Archetype.values()[Math.min(Archetype.values().length - 1, (m >> 6) & 15)];
                }
                return new Info(start, cs, startKey, idKey, CityNames.name(seed, idKey, cs.variant.id), colour, arch, plaza);
            }
        }
        // cities generated before 1.1.0: recompute from the seed and the capital grid
        CapitalGrid.Tile tile = cs.capital ? CapitalGrid.tileAt(seed, CityStructure.CAPITAL_SALT, start.getChunkPos().x, start.getChunkPos().z) : null;
        long idKey = tile != null ? tile.key() : startKey;
        Archetype arch = tile != null ? CapitalGrid.archetype(tile, seed) : null;
        return new Info(start, cs, startKey, idKey, CityNames.name(seed, idKey, cs.variant.id), CityNames.color(seed, idKey), arch, plaza);
    }

    public static Info infoAt(ServerLevel level, BlockPos pos) {
        return info(level, CityLookup.findCityAt(level, pos));
    }

    // ---------------------------------------------------------------- state

    private static final class Seen { long idKey, startKey, tick; }

    private static final Map<UUID, Seen> SEEN = new HashMap<>();
    private static final List<Active> ACTIVE = new ArrayList<>();
    /** True while a Raid spawns its own raiders, so {@link #shouldRejectRaider} lets them in. */
    private static boolean spawningRaiders;

    /** Server stopping: end running events (boss bars, loaded raiders) and forget per-player state. */
    public static void onServerStopping() {
        stopAll();
        SEEN.clear();
    }

    /**
     * A raider tagged by one of our raids is joining a level: reject it unless a running raid still tracks it.
     * Covers raiders saved during a restart and raiders that were in unloaded chunks when their raid ended.
     */
    public static boolean shouldRejectRaider(Entity entity) {
        if (spawningRaiders || !entity.getTags().contains(Raid.TAG)) return false;
        UUID id = entity.getUUID();
        for (Active a : ACTIVE) if (a instanceof Raid r && r.raiders.containsKey(id)) return false;
        return true;
    }

    public static void tick(MinecraftServer server) {
        if (!ACTIVE.isEmpty() && server.getTickCount() % 10 == 0) {
            for (Iterator<Active> it = ACTIVE.iterator(); it.hasNext(); ) {
                Active a = it.next();
                boolean keep;
                try {
                    keep = a.tick();
                } catch (Exception e) {
                    BigCities.LOGGER.warn("[bigcities] city event failed in {}", a.info.name(), e);
                    keep = false;
                }
                if (!keep) { a.stop(); it.remove(); }
            }
        }
        if (server.getTickCount() % 20 != 0 || !BCConfig.EVENTS_ENABLED.get()) return;
        for (ServerLevel level : server.getAllLevels()) {
            if (level.players().isEmpty()) continue;
            Map<Long, Info> occupied = new HashMap<>();
            for (ServerPlayer p : level.players()) {
                if (p.isSpectator()) continue;
                Info info;
                try {
                    info = infoAt(level, p.blockPosition());
                } catch (Exception e) {
                    BigCities.LOGGER.debug("[bigcities] city lookup failed at {}", p.blockPosition(), e);
                    continue;
                }
                if (info == null) continue;
                if (BCConfig.ENTRY_TITLES.get()) greet(p, info, server.getTickCount());
                occupied.putIfAbsent(info.startKey(), info);
            }
            for (Info info : occupied.values()) schedule(level, info);
        }
    }

    private static void greet(ServerPlayer p, Info info, long tick) {
        Seen s = SEEN.computeIfAbsent(p.getUUID(), u -> new Seen());
        boolean fresh = s.idKey != info.idKey() || tick - s.tick > 600;
        if (fresh) {
            p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 50, 20));
            p.connection.send(new ClientboundSetTitleTextPacket(info.title()));
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(info.kind()).withStyle(ChatFormatting.GRAY)));
        } else if (s.startKey != info.startKey() && info.quarter() != null) {
            p.displayClientMessage(Component.literal(CityNames.quarter(info.quarter())).withStyle(ChatFormatting.GOLD), true);
        }
        s.idKey = info.idKey();
        s.startKey = info.startKey();
        s.tick = tick;
    }

    /** One roll per city and per in-game day; the chosen event fires at its hour if a player is still in the city. */
    private static void schedule(ServerLevel level, Info info) {
        long dayTime = level.getDayTime(), day = dayTime / 24000L, time = dayTime % 24000L, now = level.getGameTime();
        EventSavedData data = EventSavedData.get(level);
        EventSavedData.Plan plan = data.plan(info.startKey());
        if (plan == null || plan.day != day) {
            data.prune(day);
            plan = new EventSavedData.Plan();
            plan.day = day;
            RandomSource r = level.random;
            if (level.getDifficulty() != Difficulty.PEACEFUL && r.nextDouble() < BCConfig.RAID_CHANCE.get()) {
                plan.type = Type.RAID;
                plan.at = now + 600 + r.nextInt(3000);
            } else if (time < 12000 && r.nextDouble() < BCConfig.FESTIVAL_CHANCE.get()) {
                plan.type = Type.FESTIVAL;
                plan.at = now + (12600 - time);
            } else if (time < 6000 && r.nextDouble() < BCConfig.MARKET_CHANCE.get()) {
                plan.type = Type.MARKET;
                plan.at = now + Math.max(40, 1000 - time);
            }
            data.put(info.startKey(), plan);
        }
        if (plan.type != null && !plan.done && now >= plan.at) {
            data.markDone(plan);
            start(level, info, plan.type);
        }
    }

    /** Starts an event now (also used by /bigcity event). Returns a short report. */
    public static String start(ServerLevel level, Info info, Type type) {
        return start(level, info, type, false);
    }

    /** forced = started by a command: runs even with no player in the city (console / RCON testing). */
    public static String start(ServerLevel level, Info info, Type type, boolean forced) {
        for (Active a : ACTIVE) {
            boolean same = (type == Type.RAID && a instanceof Raid) || (type == Type.FESTIVAL && a instanceof Festival);
            if (same && a.info.startKey() == info.startKey()) return type + " already running in " + info.name();
        }
        switch (type) {
            case MARKET -> { return market(level, info); }
            case FESTIVAL -> { Festival f = new Festival(level, info); f.forced = forced; ACTIVE.add(f); return "festival started in " + info.name(); }
            case RAID -> {
                if (level.getDifficulty() == Difficulty.PEACEFUL) return "no raid on Peaceful";
                Raid r = new Raid(level, info);
                r.forced = forced;
                if (r.total == 0) return "no loaded spawn point for raiders near " + info.name() + " (" + r.diag + ")";
                ACTIVE.add(r);
                return "raid started in " + info.name() + ": " + r.total + " raiders";
            }
        }
        return "";
    }

    public static int stopAll() {
        int n = ACTIVE.size();
        for (Active a : ACTIVE) a.stop();
        ACTIVE.clear();
        return n;
    }

    public static String describe(ServerLevel level, Info info) {
        EventSavedData.Plan p = EventSavedData.get(level).plan(info.startKey());
        StringBuilder sb = new StringBuilder(info.name() + " (" + info.kind() + ", colour " + info.color().getName() + ")");
        if (p != null) sb.append(", today: ").append(p.type == null ? "nothing" : p.type + (p.done ? " (done)" : " planned"));
        for (Active a : ACTIVE) if (a.info.startKey() == info.startKey()) sb.append(", running: ").append(a.getClass().getSimpleName());
        return sb.toString();
    }

    // ---------------------------------------------------------------- helpers

    private static int textColor(DyeColor c) {
        return switch (c) {      // brighter than DyeColor#getTextColor for the dark dyes, readable on any sky
            case BLUE -> 0x5A8CFF; case BROWN -> 0xC08A50; case PURPLE -> 0xB46CFF; case GREEN -> 0x6CC24A;
            default -> c.getTextColor();
        };
    }

    static List<ServerPlayer> playersIn(ServerLevel level, Info info, int margin) {
        BoundingBox b = info.box();
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : level.players()) {
            BlockPos q = p.blockPosition();
            if (!p.isSpectator() && q.getX() >= b.minX() - margin && q.getX() <= b.maxX() + margin && q.getZ() >= b.minZ() - margin && q.getZ() <= b.maxZ() + margin) out.add(p);
        }
        return out;
    }

    static void announce(ServerLevel level, Info info, String text, ChatFormatting colour) {
        Component msg = Component.empty().append(info.title()).append(Component.literal("  " + text).withStyle(colour));
        for (ServerPlayer p : playersIn(level, info, 48)) p.sendSystemMessage(msg);
    }

    static BlockPos surface(ServerLevel level, int x, int z) {
        if (!level.hasChunk(x >> 4, z >> 4)) return null;
        return new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
    }

    /** A free standing spot (solid floor, two air blocks, not liquid) near (x, z), searched in rings; null if none is loaded. */
    static BlockPos standable(ServerLevel level, int x, int z, int minR, int maxR, RandomSource r) {
        for (int attempt = 0; attempt < 40; attempt++) {
            double ang = r.nextDouble() * Math.PI * 2;
            int d = minR + r.nextInt(Math.max(1, maxR - minR + 1));
            BlockPos s = surface(level, x + (int) Math.round(Math.cos(ang) * d), z + (int) Math.round(Math.sin(ang) * d));
            if (s == null) continue;
            // any floor with a collision box (dirt paths and farmland are not "sturdy" but are fine to stand on), never a liquid
            if (!level.getFluidState(s.below()).isEmpty() || !level.getFluidState(s).isEmpty() || level.getBlockState(s.below()).getCollisionShape(level, s.below()).isEmpty()) continue;
            if (!level.getBlockState(s).getCollisionShape(level, s).isEmpty() || !level.getBlockState(s.above()).getCollisionShape(level, s.above()).isEmpty()) continue;
            return s;
        }
        return null;
    }

    // ---------------------------------------------------------------- market day

    private static String market(ServerLevel level, Info info) {
        BlockPos at = standable(level, info.plaza().getX(), info.plaza().getZ(), 6, 14, level.random);
        if (at == null) return "no free spot on the square";
        WanderingTrader t = EntityType.WANDERING_TRADER.spawn(level, at, MobSpawnType.EVENT);
        if (t == null) return "trader spawn failed";
        t.setDespawnDelay(12000);
        t.setWanderTarget(at);
        for (int i = 0; i < 2; i++) {
            BlockPos lp = standable(level, at.getX(), at.getZ(), 1, 4, level.random);
            TraderLlama l = EntityType.TRADER_LLAMA.spawn(level, lp == null ? at : lp, MobSpawnType.EVENT);
            if (l != null) l.setLeashedTo(t, true);
        }
        announce(level, info, "Market day! A travelling merchant has set up shop on the main square.", ChatFormatting.YELLOW);
        return "market day in " + info.name() + " at " + at.toShortString();
    }

    // ---------------------------------------------------------------- running events

    private abstract static class Active {
        final ServerLevel level;
        final Info info;
        final long started;
        boolean forced;
        Active(ServerLevel level, Info info) { this.level = level; this.info = info; this.started = level.getGameTime(); }
        /** Called every 10 ticks; false ends the event. */
        abstract boolean tick();
        void stop() {}
    }

    /** Festival night: fireworks over the square for 90 s, happy particles on the villagers around it. */
    private static final class Festival extends Active {
        Festival(ServerLevel level, Info info) {
            super(level, info);
            announce(level, info, "Festival night! Fireworks over the main square.", ChatFormatting.LIGHT_PURPLE);
        }

        @Override
        boolean tick() {
            long age = level.getGameTime() - started;
            if (age > 1800 || (!forced && playersIn(level, info, 96).isEmpty())) return false;
            RandomSource r = level.random;
            int n = age > 1500 ? 3 : 1 + r.nextInt(2);       // a final bouquet
            for (int i = 0; i < n; i++) {
                BlockPos s = surface(level, info.plaza().getX() + r.nextInt(29) - 14, info.plaza().getZ() + r.nextInt(19) - 9);
                if (s == null) continue;
                level.addFreshEntity(new FireworkRocketEntity(level, s.getX() + 0.5, s.getY() + 1, s.getZ() + 0.5, rocket(r)));
            }
            if (age % 40 == 0) {
                AABB around = new AABB(info.plaza()).inflate(32, 0, 32).setMinY(level.getMinBuildHeight()).setMaxY(level.getMaxBuildHeight());
                for (Villager v : level.getEntitiesOfClass(Villager.class, around)) {
                    level.sendParticles(ParticleTypes.HAPPY_VILLAGER, v.getX(), v.getY() + 2.1, v.getZ(), 4, 0.3, 0.3, 0.3, 0.0);
                }
            }
            return true;
        }

        private ItemStack rocket(RandomSource r) {
            ItemStack st = new ItemStack(Items.FIREWORK_ROCKET);
            CompoundTag fw = st.getOrCreateTagElement("Fireworks");
            fw.putByte("Flight", (byte) (1 + r.nextInt(2)));
            ListTag list = new ListTag();
            CompoundTag e = new CompoundTag();
            int[] shapes = {0, 1, 2, 4};
            e.putByte("Type", (byte) shapes[r.nextInt(shapes.length)]);
            DyeColor second = r.nextBoolean() ? DyeColor.WHITE : DyeColor.YELLOW;
            e.putIntArray("Colors", new int[]{info.color().getFireworkColor(), second.getFireworkColor()});
            e.putIntArray("FadeColors", new int[]{second.getFireworkColor()});
            e.putBoolean("Flicker", r.nextInt(3) == 0);
            e.putBoolean("Trail", r.nextBoolean());
            list.add(e);
            fw.put("Explosions", list);
            return st;
        }
    }

    /** Raider attack: a patrol walks from a gate to the main square; boss bar with the survivors. */
    private static final class Raid extends Active {
        static final String TAG = "bigcities_raider";
        final Map<UUID, BlockPos> raiders = new HashMap<>();
        final int total;
        final ServerBossEvent bar;
        String diag = "";
        boolean glowing;

        Raid(ServerLevel level, Info info) {
            super(level, info);
            RandomSource r = level.random;
            int players = playersIn(level, info, 0).size();
            int count = BCConfig.RAID_SIZE.get();
            if (info.capital()) count = count * 3 / 2;
            count += Math.max(0, players - 1);
            BlockPos origin = spawnPoint(r);
            BlockPos target = standable(level, info.plaza().getX(), info.plaza().getZ(), 3, 10, r);
            if (origin != null && target != null) {
                spawningRaiders = true;
                try {
                    for (int i = 0; i < count; i++) {
                        BlockPos at = standable(level, origin.getX(), origin.getZ(), 0, 4, r);
                        if (at == null) at = origin;
                        EntityType<? extends Raider> type = i % 3 == 2 ? EntityType.VINDICATOR : EntityType.PILLAGER;
                        Raider m = type.spawn(level, at, MobSpawnType.EVENT);
                        if (m == null) continue;
                        m.setPatrolTarget(target);
                        m.setPatrolLeader(false);   // also switches "patrolling" on (setPatrolling is protected); no leader = no ominous banner
                        m.addTag(TAG);
                        raiders.put(m.getUUID(), m.blockPosition());
                    }
                } finally {
                    spawningRaiders = false;
                }
            }
            total = raiders.size();
            bar = new ServerBossEvent(Component.literal("Raiders attack ").append(info.title()), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);
            if (total > 0) {
                announce(level, info, "Raiders are marching on the city! Defend the main square.", ChatFormatting.RED);
                for (ServerPlayer p : playersIn(level, info, 48)) p.playNotifySound(SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 64f, 1f);
            }
        }

        /** Outside a gate (18 blocks out), else at the edge of the tile; the loaded candidate closest to the players but >= 24 blocks away. */
        private BlockPos spawnPoint(RandomSource r) {
            List<BlockPos> cands = new ArrayList<>();
            for (StructurePiece sp : info.start().getPieces()) {
                if (sp instanceof CityPiece cp && cp.kind == CityPiece.Kind.GATE) {
                    BoundingBox b = cp.getBoundingBox();
                    Direction out = Direction.from2DDataValue(cp.b);
                    int x = (b.minX() + b.maxX()) / 2 + out.getStepX() * 18, z = (b.minZ() + b.maxZ()) / 2 + out.getStepZ() * 18;
                    cands.add(new BlockPos(x, 0, z));
                }
            }
            if (cands.isEmpty()) {
                int half = info.capital() ? 118 : 110;
                for (Direction d : Direction.Plane.HORIZONTAL) cands.add(info.plaza().offset(d.getStepX() * half, 0, d.getStepZ() * half));
            }
            List<ServerPlayer> ps = playersIn(level, info, 48);
            BlockPos best = null;
            double bestD = Double.MAX_VALUE;
            diag = "candidates " + cands.size();
            for (BlockPos c : cands) {
                BlockPos s = standable(level, c.getX(), c.getZ(), 0, 3, r);
                if (s == null) { diag += " " + c.getX() + "," + c.getZ() + (level.hasChunk(c.getX() >> 4, c.getZ() >> 4) ? ":blocked" : ":unloaded"); continue; }
                double dmin = Double.MAX_VALUE;
                for (ServerPlayer p : ps) dmin = Math.min(dmin, p.blockPosition().distSqr(s));
                if (dmin < 24 * 24) continue;
                if (best == null || dmin < bestD) { bestD = dmin; best = s; }
            }
            return best;
        }

        @Override
        boolean tick() {
            long age = level.getGameTime() - started;
            int alive = 0;
            List<LivingEntity> loaded = new ArrayList<>();
            for (Map.Entry<UUID, BlockPos> e : raiders.entrySet()) {
                Entity en = level.getEntity(e.getKey());
                if (en instanceof LivingEntity le && le.isAlive()) {
                    alive++;
                    loaded.add(le);
                    e.setValue(le.blockPosition());
                } else if (en == null && !level.isLoaded(e.getValue())) {
                    alive++;      // unloaded with its chunk: still out there
                }
            }
            List<ServerPlayer> ps = playersIn(level, info, 48);
            for (ServerPlayer p : ps) bar.addPlayer(p);
            for (ServerPlayer p : new ArrayList<>(bar.getPlayers())) if (!ps.contains(p)) bar.removePlayer(p);
            bar.setProgress(total == 0 ? 0f : alive / (float) total);
            if (alive == 0) {
                victory(ps);
                return false;
            }
            if (!glowing && (alive <= 2 || age > 2400)) {      // help find the last ones, like a vanilla raid bell
                glowing = true;
                for (LivingEntity le : loaded) le.addEffect(new MobEffectInstance(MobEffects.GLOWING, 6000, 0, false, false));
            }
            if (age > BCConfig.RAID_DURATION.get() || (!forced && ps.isEmpty() && age > 1200)) {
                for (LivingEntity le : loaded) {
                    level.sendParticles(ParticleTypes.POOF, le.getX(), le.getY() + 1, le.getZ(), 12, 0.4, 0.6, 0.4, 0.02);
                    le.discard();
                }
                if (!ps.isEmpty()) announce(level, info, "The raiders retreat into the wild.", ChatFormatting.GRAY);
                return false;
            }
            return true;
        }

        private void victory(List<ServerPlayer> ps) {
            announce(level, info, "Victory! The city is safe and its people are grateful.", ChatFormatting.GREEN);
            RandomSource r = level.random;
            for (ServerPlayer p : ps) {
                p.addEffect(new MobEffectInstance(MobEffects.HERO_OF_THE_VILLAGE, 24000, 0, false, false, true));
                ItemStack em = new ItemStack(Items.EMERALD, 2 + r.nextInt(4) + (info.capital() ? 2 : 0));
                if (!p.getInventory().add(em)) p.drop(em, false);
                p.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1f, 1f);
            }
        }

        /** Ends the raid: removes the boss bar and any raider still loaded (unloaded ones are rejected when they load). */
        @Override
        void stop() {
            bar.removeAllPlayers();
            for (UUID id : raiders.keySet()) {
                Entity en = level.getEntity(id);
                if (en != null && en.isAlive()) en.discard();
            }
        }
    }
}
