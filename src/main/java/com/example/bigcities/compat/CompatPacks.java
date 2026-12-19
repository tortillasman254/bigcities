package com.example.bigcities.compat;

import com.example.bigcities.BigCities;
import com.example.bigcities.config.BCConfig;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.forgespi.language.IModFileInfo;
import net.minecraftforge.resource.PathPackResources;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Optional compat datapacks. They are shipped inside the jar under {@code compat/<pack>/} (and sources live in the repository
 * {@code compat/} folder) and are enabled automatically, as REQUIRED built-in server datapacks, only when one of the mods
 * listed for them is loaded. Detection uses {@link ModList} at the time Forge asks for pack finders (AddPackFindersEvent,
 * SERVER_DATA), which is the supported 1.20.1 mechanism for mod-provided datapacks and needs no mixin.
 *
 * <p>A pack contains only JSON/NBT: block tags that append modded crops (optional entries, so unknown ids are harmless),
 * template pools, structures and landmark catalogue entries. Nothing from a pack is ever referenced by the base pack.</p>
 */
public final class CompatPacks {
    private CompatPacks() {}

    /** pack folder name -> mods; the pack is enabled when ANY of them is loaded. */
    private static final Map<String, List<String>> PACKS = new LinkedHashMap<>();

    static {
        PACKS.put("bigcities_compat_croptopia", List.of("croptopia"));
        PACKS.put("bigcities_compat_kaleidoscope", List.of("kaleidoscope_cookery", "kaleidoscope_tavern"));
        PACKS.put("bigcities_compat_farmersdelight", List.of("farmersdelight"));
        PACKS.put("bigcities_compat_waystones", List.of("waystones"));
    }

    public static void onAddPackFinders(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.SERVER_DATA) return;
        boolean enabled = true;
        try {
            enabled = BCConfig.ENABLE_COMPAT_PACKS.get();
        } catch (Exception ignored) {
            // config not loaded yet: default to enabled
        }
        if (!enabled) return;
        IModFileInfo self = ModList.get().getModFileById(BigCities.MODID);
        if (self == null) return;
        for (Map.Entry<String, List<String>> e : PACKS.entrySet()) {
            boolean present = e.getValue().stream().anyMatch(m -> ModList.get().isLoaded(m));
            if (!present) continue;
            Path path = self.getFile().findResource("compat", e.getKey());
            if (!Files.isDirectory(path)) {
                BigCities.LOGGER.warn("[bigcities] compat pack {} not found in the jar", e.getKey());
                continue;
            }
            String id = "bigcities/" + e.getKey();
            Pack pack = Pack.readMetaAndCreate(id, Component.literal("Big Cities compat: " + e.getKey().substring("bigcities_compat_".length())), true,
                    name -> new PathPackResources(name, true, path), PackType.SERVER_DATA, Pack.Position.TOP, PackSource.BUILT_IN);
            if (pack == null) {
                BigCities.LOGGER.warn("[bigcities] compat pack {} has no valid pack.mcmeta", e.getKey());
                continue;
            }
            event.addRepositorySource(consumer -> consumer.accept(pack));
            BigCities.LOGGER.info("[bigcities] compat pack enabled: {}", e.getKey());
        }
    }
}
