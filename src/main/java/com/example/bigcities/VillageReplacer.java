package com.example.bigcities;

import com.example.bigcities.config.BCConfig;
import com.example.bigcities.worldgen.CityStructure;
import com.example.bigcities.worldgen.GuardedPlacement;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.StructureTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

/**
 * Edits structure sets once, when the server starts (registries are ready, levels not yet created). Structure sets are immutable
 * records, so the set instance held by its registry holder is swapped through reflection. Any failure only logs a warning.
 * <ul>
 *   <li>REPLACE_VILLAGES mode: removes the structures of tag #bigcities:replaced_villages from every set.</li>
 *   <li>Capitals (replaceVillages): wraps the random-spread placement of every village set in a {@link GuardedPlacement} so no village
 *       starts inside a capital footprint.</li>
 * </ul>
 */
final class VillageReplacer {
    private VillageReplacer() {}

    static void apply(MinecraftServer server) {
        boolean replace = BCConfig.MODE.get() == BCConfig.Mode.REPLACE_VILLAGES;
        boolean guard = BCConfig.CAPITALS_ENABLED.get() && BCConfig.CAPITAL_REPLACE_VILLAGES.get();
        if (!replace && !guard) return;
        try {
            Registry<StructureSet> sets = server.registryAccess().registryOrThrow(Registries.STRUCTURE_SET);
            TagKey<Structure> replaced = TagKey.create(Registries.STRUCTURE, new ResourceLocation(BigCities.MODID, "replaced_villages"));
            Field valueField = null;
            for (Field f : Holder.Reference.class.getDeclaredFields()) {
                if (f.getType() == Object.class && !Modifier.isFinal(f.getModifiers()) && !Modifier.isStatic(f.getModifiers())) { valueField = f; break; }
            }
            if (valueField == null) throw new IllegalStateException("Holder.Reference value field not found");
            valueField.setAccessible(true);
            int removed = 0, guarded = 0;
            for (var entry : sets.holders().toList()) {
                StructureSet set = entry.value();
                List<StructureSet.StructureSelectionEntry> keep = new ArrayList<>();
                boolean village = false;
                for (StructureSet.StructureSelectionEntry e : set.structures()) {
                    if (replace && e.structure().is(replaced)) { removed++; continue; }
                    keep.add(e);
                    if (e.structure().is(StructureTags.VILLAGE) && !(e.structure().value() instanceof CityStructure)) village = true;
                }
                var placement = set.placement();
                if (guard && village && placement instanceof RandomSpreadStructurePlacement rs && !(placement instanceof GuardedPlacement)
                        && !(placement instanceof com.example.bigcities.worldgen.CitySpreadPlacement) && !(placement instanceof com.example.bigcities.worldgen.CapitalPlacement)) {
                    placement = GuardedPlacement.wrap(rs);
                    guarded++;
                }
                if (keep.size() != set.structures().size() || placement != set.placement()) {
                    valueField.set(entry, new StructureSet(keep, placement));
                }
            }
            if (replace) BigCities.LOGGER.info("[bigcities] REPLACE mode: removed {} village structure entries", removed);
            if (guard) BigCities.LOGGER.info("[bigcities] capitals replace villages: {} village structure sets guarded", guarded);
        } catch (Throwable t) {
            BigCities.LOGGER.warn("[bigcities] could not edit structure sets ({}); cities/capitals will coexist with villages", t.toString());
        }
    }
}
