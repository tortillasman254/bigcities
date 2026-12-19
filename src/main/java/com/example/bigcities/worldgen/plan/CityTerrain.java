package com.example.bigcities.worldgen.plan;

import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;

import java.util.Arrays;

/**
 * Coarse (4 block) height field of a city site, sampled once from the chunk generator at planning time.
 * Provides a smoothed "city ground" surface g(x,z) that roads, lots and walls follow, plus water/steepness masks.
 */
public final class CityTerrain {
    public static final int STEP = 8;

    private final int x0, z0, n;
    private final int[] raw;      // top solid block (or water surface) per cell
    private final boolean[] wet;  // any water at the cell
    private final float[] g;      // smoothed ground

    public final double wetFraction;
    public final int heightRange;
    public final int seaLevel;

    private CityTerrain(int x0, int z0, int n, int[] raw, boolean[] wet, float[] g, double wetFraction, int heightRange, int seaLevel) {
        this.x0 = x0; this.z0 = z0; this.n = n;
        this.raw = raw; this.wet = wet; this.g = g;
        this.wetFraction = wetFraction; this.heightRange = heightRange; this.seaLevel = seaLevel;
    }

    /** Reason a site was rejected during sampling (null when accepted). */
    public String rejected;

    private static final class Cols {
        int surf, floor;
    }

    private static void column(ChunkGenerator gen, LevelHeightAccessor acc, RandomState rs, int x, int z, Cols out) {
        NoiseColumn col = gen.getBaseColumn(x, z, acc, rs);
        int minY = acc.getMinBuildHeight(), maxY = acc.getMaxBuildHeight() - 1;
        boolean found = false;
        out.surf = minY; out.floor = minY;
        for (int y = maxY; y >= minY; y--) {
            BlockState b = col.getBlock(y);
            if (!found && !b.isAir()) { out.surf = y; found = true; }
            if (found && !b.isAir() && b.getFluidState().isEmpty()) { out.floor = y; break; }
        }
    }

    /**
     * Samples the square [cx-r, cx+r] x [cz-r, cz+r] in two phases: first every second sample (enough to reject water-logged or
     * mountainous sites quickly, which is what /locate and failed placements pay for), then the rest. getBaseColumn is the
     * expensive call of the whole generator (one full noise column), so the count is kept to ~1.3k per accepted city.
     */
    public static CityTerrain sample(ChunkGenerator gen, LevelHeightAccessor acc, RandomState rs, int cx, int cz, int r,
                                     double maxWet, int maxRange, boolean force) {
        int x0 = cx - r - STEP, z0 = cz - r - STEP;
        int n = (2 * r + 2 * STEP) / STEP + 2;
        int[] raw = new int[n * n];
        boolean[] wet = new boolean[n * n];
        boolean[] done = new boolean[n * n];
        Cols c = new Cols();
        String reject = null;
        for (int phase = 0; phase < 2; phase++) {
            int wetCount = 0, inCount = 0;
            int[] vals = new int[n * n];
            int vc = 0;
            for (int i = 0; i < n; i++) {
                for (int j = 0; j < n; j++) {
                    boolean coarse = (i % 2 == 0) && (j % 2 == 0);
                    int idx = i * n + j;
                    if (phase == 0 && !coarse) continue;
                    if (!done[idx]) {
                        column(gen, acc, rs, x0 + i * STEP, z0 + j * STEP, c);
                        raw[idx] = c.surf;
                        wet[idx] = c.floor < c.surf;
                        done[idx] = true;
                    }
                    int x = x0 + i * STEP, z = z0 + j * STEP;
                    if (Math.abs(x - cx) <= r && Math.abs(z - cz) <= r) {
                        inCount++;
                        if (wet[idx]) wetCount++; else vals[vc++] = raw[idx];
                    }
                }
            }
            if (phase == 0 && !force) {
                double wf = inCount == 0 ? 1 : (double) wetCount / inCount;
                if (wf > maxWet) { reject = String.format("%d%% water", (int) (wf * 100)); break; }
                int range = percentileRange(vals, vc);
                if (range > maxRange) { reject = "height range " + range; break; }
            }
        }
        if (reject != null) {
            CityTerrain t = new CityTerrain(x0, z0, n, raw, wet, new float[n * n], 1, 0, gen.getSeaLevel());
            t.rejected = reject;
            return t;
        }
        // statistics over the complete grid
        int wetCount = 0, inCount = 0;
        int[] vals = new int[n * n];
        int vc = 0;
        for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) {
            int x = x0 + i * STEP, z = z0 + j * STEP;
            if (Math.abs(x - cx) <= r && Math.abs(z - cz) <= r) {
                inCount++;
                if (wet[i * n + j]) wetCount++; else vals[vc++] = raw[i * n + j];
            }
        }
        float[] a = new float[n * n];
        for (int k = 0; k < a.length; k++) a[k] = raw[k];
        float[] b = new float[n * n];
        for (int pass = 0; pass < 3; pass++) {
            for (int i = 0; i < n; i++) {
                for (int j = 0; j < n; j++) {
                    float sum = 0; int cnt = 0;
                    for (int di = -1; di <= 1; di++) {
                        int ii = i + di; if (ii < 0 || ii >= n) continue;
                        for (int dj = -1; dj <= 1; dj++) {
                            int jj = j + dj; if (jj < 0 || jj >= n) continue;
                            sum += a[ii * n + jj]; cnt++;
                        }
                    }
                    b[i * n + j] = sum / cnt;
                }
            }
            float[] t = a; a = b; b = t;
        }
        // slope limit between neighbouring cells (<= 4.5 blocks per 8-block cell)
        float lim = 4.5f;
        for (int pass = 0; pass < 6; pass++) {
            for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) {
                float v = a[i * n + j];
                if (i > 0) v = clamp(v, a[(i - 1) * n + j] - lim, a[(i - 1) * n + j] + lim);
                if (j > 0) v = clamp(v, a[i * n + j - 1] - lim, a[i * n + j - 1] + lim);
                a[i * n + j] = v;
            }
            for (int i = n - 1; i >= 0; i--) for (int j = n - 1; j >= 0; j--) {
                float v = a[i * n + j];
                if (i < n - 1) v = clamp(v, a[(i + 1) * n + j] - lim, a[(i + 1) * n + j] + lim);
                if (j < n - 1) v = clamp(v, a[i * n + j + 1] - lim, a[i * n + j + 1] + lim);
                a[i * n + j] = v;
            }
        }
        double wf = inCount == 0 ? 1 : (double) wetCount / inCount;
        return new CityTerrain(x0, z0, n, raw, wet, a, wf, percentileRange(vals, vc), gen.getSeaLevel());
    }

    /** Cheap capital-wide verdict (water share and relief) from a coarse grid; identical for every tile of the capital. */
    public static String coarseReject(ChunkGenerator gen, LevelHeightAccessor acc, RandomState rs, int cx, int cz, int half, int step, double maxWet, int maxRange) {
        Cols c = new Cols();
        int n = 0, wetN = 0, vc = 0;
        int[] vals = new int[(2 * half / step + 2) * (2 * half / step + 2)];
        for (int x = cx - half; x <= cx + half; x += step) {
            for (int z = cz - half; z <= cz + half; z += step) {
                column(gen, acc, rs, x, z, c);
                n++;
                if (c.floor < c.surf) wetN++; else vals[vc++] = c.surf;
            }
        }
        double wf = n == 0 ? 1 : (double) wetN / n;
        if (wf > maxWet) return String.format("%d%% water", (int) (wf * 100));
        int range = percentileRange(vals, vc);
        if (range > maxRange) return "height range " + range;
        return null;
    }

    private static int percentileRange(int[] vals, int vc) {
        if (vc <= 10) return 0;
        int[] v2 = Arrays.copyOf(vals, vc);
        Arrays.sort(v2);
        return v2[(int) (vc * 0.95)] - v2[(int) (vc * 0.05)];
    }

    private static float clamp(float v, float lo, float hi) { return v < lo ? lo : Math.min(v, hi); }

    private int cell(int x, int z) {
        int i = Math.min(n - 1, Math.max(0, Math.floorDiv(x - x0, STEP)));
        int j = Math.min(n - 1, Math.max(0, Math.floorDiv(z - z0, STEP)));
        return i * n + j;
    }

    /** Smoothed city ground level (the Y of the top solid block roads should use). */
    public int ground(int x, int z) {
        float fx = (x - x0) / (float) STEP, fz = (z - z0) / (float) STEP;
        int i = (int) Math.floor(fx), j = (int) Math.floor(fz);
        float tx = fx - i, tz = fz - j;
        i = Math.max(0, Math.min(n - 2, i)); j = Math.max(0, Math.min(n - 2, j));
        float v00 = g[i * n + j], v10 = g[(i + 1) * n + j], v01 = g[i * n + j + 1], v11 = g[(i + 1) * n + j + 1];
        float v = (v00 * (1 - tx) + v10 * tx) * (1 - tz) + (v01 * (1 - tx) + v11 * tx) * tz;
        return Math.round(v);
    }

    /** Natural (unsmoothed) terrain level at the nearest sample. */
    public int natural(int x, int z) { return raw[cell(x, z)]; }

    /** True when the nearest sample column has water (no buildings/roads there). */
    public boolean wet(int x, int z) {
        return wet[cell(x, z)];
    }

    /** A rectangle is unusable when more than a quarter of its sample points are wet. */
    public boolean rectBlocked(int minX, int minZ, int maxX, int maxZ) {
        int total = 0, w = 0;
        for (int x = minX; x <= maxX; x += 3) {
            for (int z = minZ; z <= maxZ; z += 3) {
                total++;
                if (wet(x, z)) w++;
            }
        }
        return total > 0 && w * 4 > total;
    }

    /** Max natural height difference to a given Y over a rectangle (sampled). */
    public int maxDeviation(int minX, int minZ, int maxX, int maxZ, int y) {
        int dev = 0;
        for (int x = minX; x <= maxX + STEP - 1; x += STEP) {
            for (int z = minZ; z <= maxZ + STEP - 1; z += STEP) {
                dev = Math.max(dev, Math.abs(natural(Math.min(x, maxX), Math.min(z, maxZ)) - y));
            }
        }
        return dev;
    }
}
