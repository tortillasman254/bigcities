package com.example.bigcities.registry;

import com.example.bigcities.BigCities;
import com.example.bigcities.worldgen.CapitalPlacement;
import com.example.bigcities.worldgen.CityStructure;
import com.example.bigcities.worldgen.CitySpreadPlacement;
import com.example.bigcities.worldgen.piece.CityPiece;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/** Only vanilla-registry content (structure type/piece/placement): no blocks, items or entities, so vanilla clients can join. */
public final class BCRegistries {
    private BCRegistries() {}

    public static final DeferredRegister<StructureType<?>> STRUCTURE_TYPES = DeferredRegister.create(Registries.STRUCTURE_TYPE, BigCities.MODID);
    public static final DeferredRegister<StructurePieceType> PIECE_TYPES = DeferredRegister.create(Registries.STRUCTURE_PIECE, BigCities.MODID);
    public static final DeferredRegister<StructurePlacementType<?>> PLACEMENT_TYPES = DeferredRegister.create(Registries.STRUCTURE_PLACEMENT, BigCities.MODID);

    public static final RegistryObject<StructureType<CityStructure>> CITY = STRUCTURE_TYPES.register("city", () -> () -> CityStructure.CODEC);
    public static final RegistryObject<StructurePieceType> CITY_PIECE = PIECE_TYPES.register("city_piece", () -> (StructurePieceType) CityPiece::new);
    public static final RegistryObject<StructurePlacementType<CitySpreadPlacement>> CITY_SPREAD = PLACEMENT_TYPES.register("city_spread", () -> () -> CitySpreadPlacement.CODEC);

    public static final RegistryObject<StructurePlacementType<CapitalPlacement>> CAPITAL_SPREAD = PLACEMENT_TYPES.register("capital_spread", () -> () -> CapitalPlacement.CODEC);

    public static void register(IEventBus bus) {
        STRUCTURE_TYPES.register(bus);
        PIECE_TYPES.register(bus);
        PLACEMENT_TYPES.register(bus);
    }
}
