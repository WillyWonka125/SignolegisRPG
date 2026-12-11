package io.github.willywonka125.SignolegisRPG.worldgen.gen;

import org.bukkit.HeightMap;
import org.bukkit.generator.LimitedRegion;

/**
 * Finds vanilla cave entrances that open onto the surface: narrow trenches and pits that noise
 * caves cut into hillsides. A dry column is a cave mouth when ground within {@link #REACH} blocks on
 * both opposite sides (along x or z) stands at least {@link #DEPTH} blocks higher: a steep-walled
 * cut. A plain slope only rises on one side, wide valleys rise too gently, and river or pond beds
 * are under water, so none of those are flagged.
 *
 * <p>Heights come from the world-generation ocean-floor heightmap, which is fixed when the noise
 * (and its caves) is generated and ignores trees and water. It can be read in neighbouring chunks
 * inside the populator's buffer, so a trench just across the chunk border is seen too, and the
 * result doesn't depend on which neighbours have been populated.
 */
public final class CaveMouths {
    static final int REACH = 3, DEPTH = 3;
    /** How far outside the chunk mouths are looked for (chunk-local -RING .. 15 + RING). */
    static final int RING = 6;
    private static final int SIZE = 16 + 2 * RING;

    /** Benchmark counters: [0] scans, [1] scans finding mouths, [2] heightmap unavailable, [3] spots rejected,
     *  [4] placements tried, [5] placements that found no spot only because of cave mouths. */
    static final java.util.concurrent.atomic.AtomicLongArray STATS = new java.util.concurrent.atomic.AtomicLongArray(6);
    /** A few rejected spots with their surrounding heights, for the benchmark report. */
    static final java.util.List<String> SAMPLES = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
    static final boolean DIAG = Boolean.getBoolean("swg.benchmark.map");

    private final boolean[] mouth = new boolean[SIZE * SIZE];
    private final boolean any;
    private final int[] heights;
    private final int baseX, baseZ;
    private boolean sampled;

    CaveMouths(ChunkCtx ctx) {
        int pad = RING + REACH, n = 16 + 2 * pad;
        int[] h = new int[n * n];
        boolean[] wet = new boolean[n * n];
        heights = h;
        baseX = ctx.baseX;
        baseZ = ctx.baseZ;
        STATS.incrementAndGet(0);
        boolean ok = ctx.region instanceof LimitedRegion;
        if (ok) {
            LimitedRegion lr = (LimitedRegion) ctx.region;
            try {
                for (int i = 0; i < n; i++)
                    for (int j = 0; j < n; j++) {
                        int wx = ctx.baseX - pad + i, wz = ctx.baseZ - pad + j;
                        h[i * n + j] = lr.getHighestBlockYAt(wx, wz, HeightMap.OCEAN_FLOOR_WG);
                        wet[i * n + j] = lr.getHighestBlockYAt(wx, wz, HeightMap.WORLD_SURFACE_WG) > h[i * n + j];
                    }
            } catch (RuntimeException e) {
                ok = false; // heightmap not available here: fall back to "no mouths"
                STATS.incrementAndGet(2);
            }
        }
        boolean found = false;
        if (ok) {
            for (int i = REACH; i < n - REACH; i++) {
                for (int j = REACH; j < n - REACH; j++) {
                    if (wet[i * n + j]) continue;
                    int y = h[i * n + j] + DEPTH;
                    boolean xs = higher(h, n, i, j, -1, 0, y) && higher(h, n, i, j, 1, 0, y);
                    boolean zs = !xs && higher(h, n, i, j, 0, -1, y) && higher(h, n, i, j, 0, 1, y);
                    if (xs || zs) {
                        mouth[(i - REACH) * SIZE + (j - REACH)] = true;
                        found = true;
                    }
                }
            }
        }
        any = found;
        if (found) STATS.incrementAndGet(1);
    }

    /** Count a rejected spot; in benchmark map mode keep a height map of the first few. */
    void rejected(String what, int x0, int z0, int x1, int z1) {
        STATS.incrementAndGet(3);
        if (!DIAG || sampled || SAMPLES.size() >= 8) return;
        sampled = true;
        int pad = RING + REACH, n = 16 + 2 * pad;
        int ax = Math.max(-RING, Math.min(x0, x1)), bx = Math.min(15 + RING, Math.max(x0, x1));
        int az = Math.max(-RING, Math.min(z0, z1)), bz = Math.min(15 + RING, Math.max(z0, z1));
        StringBuilder sb = new StringBuilder(what + " spot " + (baseX + ax) + "," + (baseZ + az) + " .. "
                + (baseX + bx) + "," + (baseZ + bz) + " (heights relative to the spot's lowest; * = cave mouth; rows z, columns x)\n");
        int lo = Integer.MAX_VALUE;
        for (int x = ax; x <= bx; x++) for (int z = az; z <= bz; z++) lo = Math.min(lo, heights[(x + pad) * n + (z + pad)]);
        for (int z = az; z <= bz; z++) {
            sb.append("    ");
            for (int x = ax; x <= bx; x++) {
                int d = heights[(x + pad) * n + (z + pad)] - lo;
                sb.append(String.format("%3s", (mouth[(x + RING) * SIZE + (z + RING)] ? "*" : "") + Math.min(d, 99)));
            }
            sb.append('\n');
        }
        SAMPLES.add(sb.toString());
    }

    private static boolean higher(int[] h, int n, int i, int j, int di, int dj, int y) {
        for (int k = 1; k <= REACH; k++) if (h[(i + di * k) * n + (j + dj * k)] >= y) return true;
        return false;
    }

    /** True if a cave mouth lies in the chunk-local box (clamped to what was scanned). */
    boolean near(int x0, int z0, int x1, int z1) {
        if (!any) return false;
        int ax = Math.max(-RING, Math.min(x0, x1)), bx = Math.min(15 + RING, Math.max(x0, x1));
        int az = Math.max(-RING, Math.min(z0, z1)), bz = Math.min(15 + RING, Math.max(z0, z1));
        for (int x = ax; x <= bx; x++)
            for (int z = az; z <= bz; z++) if (mouth[(x + RING) * SIZE + (z + RING)]) return true;
        return false;
    }

    /** Benchmark report lines. */
    public static String report() {
        StringBuilder sb = new StringBuilder(String.format(
                "cave mouths: %d chunk scans, %d with a mouth nearby, %d without heightmap, %d site spots rejected; %d placements, %d lost to cave mouths%n",
                STATS.get(0), STATS.get(1), STATS.get(2), STATS.get(3), STATS.get(4), STATS.get(5)));
        synchronized (SAMPLES) {
            for (String s : SAMPLES) sb.append("  ").append(s);
        }
        return sb.toString();
    }
}
