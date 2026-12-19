package com.example.bigcities.worldgen.piece;

import com.example.bigcities.worldgen.plan.CityTerrain;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Per-column surface Y of a piece, stored compactly (base + signed byte offsets) so it survives save/load of the
 * structure start. A flat grid has no array. A column flagged {@link #BLOCKED} is skipped (water, cliff, ...).
 */
public final class HeightGrid {
    public static final byte BLOCKED = Byte.MIN_VALUE;

    private final int minX, minZ, sx, sz;
    private final int base;
    private final byte[] dy; // null => flat

    private HeightGrid(int minX, int minZ, int sx, int sz, int base, byte[] dy) {
        this.minX = minX; this.minZ = minZ; this.sx = sx; this.sz = sz; this.base = base; this.dy = dy;
    }

    public static HeightGrid flat(BoundingBox bb, int y) {
        return new HeightGrid(bb.minX(), bb.minZ(), bb.getXSpan(), bb.getZSpan(), y, null);
    }

    /** Follows the smoothed city ground. Wet columns are flagged blocked when skipWater. */
    public static HeightGrid follow(CityTerrain t, BoundingBox bb, boolean skipWater) {
        int sx = bb.getXSpan(), sz = bb.getZSpan();
        byte[] d = new byte[sx * sz];
        int base = t.ground((bb.minX() + bb.maxX()) / 2, (bb.minZ() + bb.maxZ()) / 2);
        for (int x = 0; x < sx; x++) {
            for (int z = 0; z < sz; z++) {
                int wx = bb.minX() + x, wz = bb.minZ() + z;
                if (skipWater && t.wet(wx, wz)) { d[x * sz + z] = BLOCKED; continue; }
                int v = t.ground(wx, wz) - base;
                d[x * sz + z] = (byte) Math.max(-120, Math.min(120, v));
            }
        }
        return new HeightGrid(bb.minX(), bb.minZ(), sx, sz, base, d);
    }

    /**
     * Follows the city ground and allows bridges: wet columns stay usable, except in runs of water longer than maxBridge blocks along
     * the road (open sea): those are flagged blocked so no bridge ever crosses a bay or an ocean.
     */
    public static HeightGrid followBridged(CityTerrain t, BoundingBox bb, boolean alongX, int maxBridge) {
        int sx = bb.getXSpan(), sz = bb.getZSpan();
        byte[] d = new byte[sx * sz];
        int base = t.ground((bb.minX() + bb.maxX()) / 2, (bb.minZ() + bb.maxZ()) / 2);
        for (int x = 0; x < sx; x++) {
            for (int z = 0; z < sz; z++) {
                int v = t.ground(bb.minX() + x, bb.minZ() + z) - base;
                d[x * sz + z] = (byte) Math.max(-120, Math.min(120, v));
            }
        }
        int along = alongX ? sx : sz, across = alongX ? sz : sx;
        int mid = across / 2;      // wetness is decided on the centre line, then applied to the whole width
        int run = 0, start = 0;
        for (int a = 0; a <= along; a++) {
            boolean wet = a < along && t.wet(alongX ? bb.minX() + a : bb.minX() + mid, alongX ? bb.minZ() + mid : bb.minZ() + a);
            if (wet) { if (run == 0) start = a; run++; continue; }
            if (run > maxBridge) {
                for (int k = start - 4; k < start + run + 4; k++) {
                    if (k < 0 || k >= along) continue;
                    for (int c = 0; c < across; c++) {
                        int x = alongX ? k : c, z = alongX ? c : k;
                        d[x * sz + z] = BLOCKED;
                    }
                }
            }
            run = 0;
        }
        return new HeightGrid(bb.minX(), bb.minZ(), sx, sz, base, d);
    }

    /** Ground blended toward natural terrain by t in [0,1] (0 = city ground, 1 = natural) - used for the outer belt. */
    public static HeightGrid blended(CityTerrain t, BoundingBox bb, java.util.function.IntBinaryOperator weight1000) {
        int sx = bb.getXSpan(), sz = bb.getZSpan();
        byte[] d = new byte[sx * sz];
        int base = t.ground((bb.minX() + bb.maxX()) / 2, (bb.minZ() + bb.maxZ()) / 2);
        for (int x = 0; x < sx; x++) {
            for (int z = 0; z < sz; z++) {
                int wx = bb.minX() + x, wz = bb.minZ() + z;
                if (t.wet(wx, wz)) { d[x * sz + z] = BLOCKED; continue; }
                double w = weight1000.applyAsInt(wx, wz) / 1000.0;
                double v = t.ground(wx, wz) * (1 - w) + t.natural(wx, wz) * w;
                d[x * sz + z] = (byte) Math.max(-120, Math.min(120, Math.round(v) - base));
            }
        }
        return new HeightGrid(bb.minX(), bb.minZ(), sx, sz, base, d);
    }

    public boolean flat() { return dy == null; }
    public int base() { return base; }

    public boolean blocked(int x, int z) {
        if (dy == null) return false;
        int ix = x - minX, iz = z - minZ;
        if (ix < 0 || iz < 0 || ix >= sx || iz >= sz) return true;
        return dy[ix * sz + iz] == BLOCKED;
    }

    public int y(int x, int z) {
        if (dy == null) return base;
        int ix = Math.max(0, Math.min(sx - 1, x - minX)), iz = Math.max(0, Math.min(sz - 1, z - minZ));
        byte v = dy[ix * sz + iz];
        return v == BLOCKED ? base : base + v;
    }

    public void save(CompoundTag tag, String key) {
        CompoundTag c = new CompoundTag();
        c.putInt("x", minX); c.putInt("z", minZ); c.putInt("sx", sx); c.putInt("sz", sz); c.putInt("b", base);
        if (dy != null) c.putByteArray("d", dy);
        tag.put(key, c);
    }

    public static HeightGrid load(CompoundTag tag, String key) {
        CompoundTag c = tag.getCompound(key);
        return new HeightGrid(c.getInt("x"), c.getInt("z"), c.getInt("sx"), c.getInt("sz"), c.getInt("b"),
                c.contains("d") ? c.getByteArray("d") : null);
    }
}
