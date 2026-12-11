package io.github.willywonka125.SignolegisRPG.worldgen.gen;

import org.bukkit.HeightMap;
import org.bukkit.Material;
import org.bukkit.RegionAccessor;

/**
 * Per-column ground and water heights for one chunk, read after vanilla decoration. Only the
 * chunk being populated is read, so results don't depend on neighbour generation order.
 */
public final class Terrain {
    public static final int NONE = Integer.MIN_VALUE;

    private final int[] ground = new int[256];
    private final int[] waterTop = new int[256];
    private final int[] top = new int[256];
    private final Material[] groundType = new Material[256];

    public Terrain(RegionAccessor region, int baseX, int baseZ, int minY, int maxY, int scanFrom) {
        int[] out = new int[3];
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int i = lx * 16 + lz;
                groundType[i] = scanColumn(region, baseX + lx, baseZ + lz, minY, maxY, scanFrom, out);
                ground[i] = out[0];
                waterTop[i] = out[1];
                top[i] = out[2];
            }
        }
    }

    /**
     * Finds natural ground in one column.
     *
     * @param out out[0] = ground Y, out[1] = top of water above the ground or {@link #NONE},
     *            out[2] (if present) = highest non-air block in the column when scanned
     * @return ground material
     */
    public static Material scanColumn(RegionAccessor r, int wx, int wz, int minY, int maxY, int scanFrom, int[] out) {
        int start;
        try {
            start = r.getHighestBlockYAt(wx, wz, HeightMap.WORLD_SURFACE) + 1;
        } catch (RuntimeException e) {
            start = maxY - 1;
        }
        start = Math.min(maxY - 1, Math.max(start, scanFrom));
        if (out.length > 2) out[2] = start - 1;
        out[0] = minY;
        out[1] = NONE;
        for (int y = start; y >= minY; y--) {
            Material m = r.getType(wx, y, wz);
            if (m.isAir()) continue;
            if (Blocks.isWaterLike(m)) {
                if (out[1] == NONE) out[1] = y;
                continue;
            }
            if (Blocks.isGround(m)) {
                out[0] = y;
                return m;
            }
        }
        return Material.STONE;
    }

    public int ground(int lx, int lz) {
        return ground[lx * 16 + lz];
    }

    /** Highest non-air block in the column when it was scanned (everything above was air). */
    public int top(int lx, int lz) {
        return top[lx * 16 + lz];
    }

    public Material groundType(int lx, int lz) {
        return groundType[lx * 16 + lz];
    }

    public boolean isWater(int lx, int lz) {
        return waterTop[lx * 16 + lz] != NONE;
    }

    public int waterTop(int lx, int lz) {
        return waterTop[lx * 16 + lz];
    }
}
