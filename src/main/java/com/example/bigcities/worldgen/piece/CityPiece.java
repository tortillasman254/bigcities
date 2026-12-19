package com.example.bigcities.worldgen.piece;

import com.example.bigcities.registry.BCRegistries;
import com.example.bigcities.worldgen.plan.Variant;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * One generic, serialisable piece for everything the mod draws by code (roads, plazas, lot pads, walls, towers, gates,
 * fields, decor). The {@link Kind} selects the painter. Parameters are generic ints so a single StructurePieceType is
 * enough and old saves stay readable. No NBT template is involved: all blocks are placed programmatically.
 */
public class CityPiece extends StructurePiece {
    public enum Kind { ROAD, PLAZA, PAD, WALL, TOWER, GATE, FIELD, DECOR }

    public final Kind kind;
    public final Variant variant;
    public final long seed;
    /** generic parameters; meaning depends on kind (documented at each painter). */
    public final int a, b, c, d;
    public final HeightGrid grid;

    public CityPiece(Kind kind, Variant variant, BoundingBox bb, HeightGrid grid, long seed, int a, int b, int c, int d) {
        super(BCRegistries.CITY_PIECE.get(), 0, bb);
        this.kind = kind;
        this.variant = variant;
        this.grid = grid;
        this.seed = seed;
        this.a = a; this.b = b; this.c = c; this.d = d;
    }

    public CityPiece(StructurePieceSerializationContext ctx, CompoundTag tag) {
        super(BCRegistries.CITY_PIECE.get(), tag);
        this.kind = Kind.values()[tag.getInt("k")];
        this.variant = Variant.byOrdinal(tag.getInt("v"));
        this.seed = tag.getLong("s");
        this.a = tag.getInt("a"); this.b = tag.getInt("b"); this.c = tag.getInt("c"); this.d = tag.getInt("d");
        this.grid = tag.contains("g") ? HeightGrid.load(tag, "g") : null;
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) {
        tag.putInt("k", kind.ordinal());
        tag.putInt("v", variant.ordinal());
        tag.putLong("s", seed);
        tag.putInt("a", a); tag.putInt("b", b); tag.putInt("c", c); tag.putInt("d", d);
        if (grid != null) grid.save(tag, "g");
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager sm, ChunkGenerator gen, RandomSource rand,
                            BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
        Writer w = new Writer(level, chunkBox);
        RandomSource r = RandomSource.create(seed);
        switch (kind) {
            case ROAD -> RoadPainter.road(w, this, r);
            case PLAZA -> RoadPainter.plaza(w, this, r);
            case PAD -> RoadPainter.pad(w, this, r);
            case WALL -> WallPainter.wall(w, this, r);
            case TOWER -> WallPainter.tower(w, this, r);
            case GATE -> WallPainter.gate(w, this, r);
            case FIELD -> FieldPainter.field(w, this, r);
            case DECOR -> RoadPainter.decor(w, this, r);
        }
    }
}
