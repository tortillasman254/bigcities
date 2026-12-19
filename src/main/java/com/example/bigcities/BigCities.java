package com.example.bigcities;

import com.example.bigcities.compat.CompatPacks;
import com.example.bigcities.config.BCConfig;
import com.example.bigcities.registry.BCRegistries;
import com.mojang.logging.LogUtils;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

/** Big Cities - server-side only. No blocks, items or entities are registered. */
@Mod(BigCities.MODID)
public class BigCities {
    public static final String MODID = "bigcities";
    public static final Logger LOGGER = LogUtils.getLogger();

    public BigCities() {
        var modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, BCConfig.SPEC);
        BCRegistries.register(modBus);
        modBus.addListener(CompatPacks::onAddPackFinders);
        MinecraftForge.EVENT_BUS.register(new BigCitiesEvents());
        MinecraftForge.EVENT_BUS.register(BigCitiesEvents.THEFT);
    }
}
