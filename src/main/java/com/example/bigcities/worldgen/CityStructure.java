package com.example.bigcities.worldgen;

import com.example.bigcities.BigCities;
import com.example.bigcities.config.BCConfig;
import com.example.bigcities.registry.BCRegistries;
import com.example.bigcities.worldgen.plan.CityPlanner;
import com.example.bigcities.worldgen.plan.CityTerrain;
import com.example.bigcities.worldgen.plan.Variant;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

/**
 * The city structure type. One registered Structure JSON per biome flavour (plains, desert, savanna, taiga, snowy) selects the
 * {@link Variant}; biome restriction comes from the biome tags {@code #bigcities:has_structure/city_<variant>}.
 *
 * <p>With {@code capital=true} the structure is ONE TILE of a capital (see {@link CapitalGrid}): all tiles of a capital agree on the
 * flavour (taken from the biome at the capital centre), on the site verdict and on which sides get walls.</p>
 */
public class CityStructure extends Structure {
    public static final Codec<CityStructure> CODEC = RecordCodecBuilder.<CityStructure>mapCodec(i -> i.group(
            settingsCodec(i),
            Codec.STRING.fieldOf("variant").forGetter(s -> s.variant.id),
            Codec.BOOL.optionalFieldOf("capital", false).forGetter(s -> s.capital)
    ).apply(i, (settings, v, cap) -> new CityStructure(settings, Variant.byId(v), cap))).codec();

    /** Debug: /bigcity spawn ... true bypasses the site checks (water / relief / house count). */
    public static final ThreadLocal<Boolean> FORCE_SITE = ThreadLocal.withInitial(() -> false);
    /** Debug: /bigcity spawn with tiles forces one capital tile {i, j, h, centreChunkX, centreChunkZ} instead of the capital grid lookup. */
    public static final ThreadLocal<int[]> FORCE_TILE = new ThreadLocal<>();

    /** Salt of the capital placement (must match the structure set JSON). */
    public static final int CAPITAL_SALT = 1771420250;

    /** Most specific flavour first: #forge:is_plains also holds snowy plains, #minecraft:is_taiga holds snowy taiga. */
    private static final String[] ORDER = {"snowy", "desert", "savanna", "taiga", "plains"};

    public final Variant variant;
    public final boolean capital;

    public CityStructure(StructureSettings settings, Variant variant, boolean capital) {
        super(settings);
        this.variant = variant;
        this.capital = capital;
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext ctx) {
        if (!BCConfig.ENABLED.get() || !BCConfig.biomeEnabled(variant.id)) return Optional.empty();
        return capital ? findCapitalTile(ctx) : findCity(ctx);
    }

    private Optional<GenerationStub> findCity(GenerationContext ctx) {
        int cx = ctx.chunkPos().getMiddleBlockX(), cz = ctx.chunkPos().getMiddleBlockZ();
        // cheap early biome test: with five structures sharing one set, every start attempt would otherwise pay for terrain sampling
        // before the (late) vanilla biome validation.
        if (!ctx.validBiome().test(biomeAt(ctx, cx, cz))) return Optional.empty();
        int minR = Math.min(BCConfig.MIN_RADIUS.get(), BCConfig.MAX_RADIUS.get());
        int maxR = Math.max(BCConfig.MIN_RADIUS.get(), BCConfig.MAX_RADIUS.get());
        int R = minR + (maxR > minR ? ctx.random().nextInt(maxR - minR + 1) : 0);
        boolean force = FORCE_SITE.get();
        CityTerrain terrain = CityTerrain.sample(ctx.chunkGenerator(), ctx.heightAccessor(), ctx.randomState(), cx, cz, R,
                BCConfig.MAX_WATER_FRACTION.get(), BCConfig.MAX_HEIGHT_RANGE.get(), force);
        if (terrain.rejected != null) {
            if (BCConfig.DEBUG_LOG.get()) BigCities.LOGGER.info("[bigcities] site {},{} rejected: {}", cx, cz, terrain.rejected);
            return Optional.empty();
        }
        int y = terrain.ground(cx, cz);
        final int fR = R;
        return Optional.of(new GenerationStub(new BlockPos(cx, y, cz), builder -> {
            CityPlanner planner = new CityPlanner(ctx, variant, terrain, cx, cz, fR, builder);
            planner.plan();
            if (!force && planner.houses < 40) {
                builder.clear(); // too hostile a site: clear everything so the start is invalid
                if (BCConfig.DEBUG_LOG.get()) BigCities.LOGGER.info("[bigcities] site {},{} rejected: only {} houses fit", cx, cz, planner.houses);
            }
        }));
    }

    private Optional<GenerationStub> findCapitalTile(GenerationContext ctx) {
        int[] forced = FORCE_TILE.get();
        CapitalGrid.Tile tile;
        if (forced != null) {
            tile = new CapitalGrid.Tile(forced[3], forced[4], forced[0], forced[1], forced[2]);
        } else {
            tile = CapitalGrid.tileAt(ctx.seed(), CAPITAL_SALT, ctx.chunkPos().x, ctx.chunkPos().z);
            if (tile == null) return Optional.empty();
        }
        int ccx = tile.centerX() * 16 + 8, ccz = tile.centerZ() * 16 + 8;
        boolean force = FORCE_SITE.get() || forced != null;
        // flavour: the biome at the capital centre decides for all tiles; only the matching structure builds
        if (!variant.id.equals(flavourAt(ctx, ccx, ccz))) return Optional.empty();
        int cx = ctx.chunkPos().getMiddleBlockX(), cz = ctx.chunkPos().getMiddleBlockZ();
        // tiles never reject on their own: a coastal tile just has fewer lots
        CityTerrain terrain = CityTerrain.sample(ctx.chunkGenerator(), ctx.heightAccessor(), ctx.randomState(), cx, cz, 144, 1.0, Integer.MAX_VALUE, true);
        CityPlanner.Tile pt = new CityPlanner.Tile(128, tile.extN(), tile.extE(), tile.extS(), tile.extW(), tile.center(), tile.i() == 0 && tile.extN(), CapitalGrid.archetype(tile, ctx.seed()), tile.key());
        // the stub position is only used for the biome check: use the capital centre so every tile validates against the same biome
        BlockPos stubPos = new BlockPos(ccx, ctx.chunkGenerator().getSeaLevel() + 4, ccz);
        return Optional.of(new GenerationStub(stubPos, builder -> {
            CityPlanner planner = new CityPlanner(ctx, variant, terrain, cx, cz, 128, builder, pt);
            planner.plan();
            if (BCConfig.DEBUG_LOG.get()) BigCities.LOGGER.info("[bigcities] capital tile ({},{}) at {},{}", tile.i(), tile.j(), cx, cz);
        }));
    }

    /** Flavour of the capital whose centre block is (x, z): first flavour whose biome tag holds the biome, else derived from temperature. */
    private static String flavourAt(GenerationContext ctx, int x, int z) {
        Holder<Biome> biome = biomeAt(ctx, x, z);
        var reg = ctx.registryAccess().registryOrThrow(Registries.STRUCTURE);
        for (String v : ORDER) {
            Structure other = reg.get(new ResourceLocation(BigCities.MODID, "capital_" + v));
            if (other != null && BCConfig.biomeEnabled(v) && other.biomes().contains(biome)) return v;
        }
        float t = biome.value().getBaseTemperature();
        String f = t < 0.15f ? "snowy" : t < 0.45f ? "taiga" : t > 1.5f ? "desert" : t > 1.0f ? "savanna" : "plains";
        return BCConfig.biomeEnabled(f) ? f : "plains";
    }

    /** Capital tiles are placed independently of the biome tag of the stub position (the flavour logic above already decided). */
    @Override
    public Optional<GenerationStub> findValidGenerationPoint(GenerationContext ctx) {
        return capital ? findGenerationPoint(ctx) : super.findValidGenerationPoint(ctx);
    }

    private static Holder<Biome> biomeAt(GenerationContext ctx, int x, int z) {
        int y = ctx.chunkGenerator().getSeaLevel() + 4;
        return ctx.biomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z), ctx.randomState().sampler());
    }

    @Override
    public StructureType<?> type() { return BCRegistries.CITY.get(); }
}
