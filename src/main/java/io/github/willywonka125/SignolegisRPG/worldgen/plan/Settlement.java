package io.github.willywonka125.SignolegisRPG.worldgen.plan;

import io.github.willywonka125.SignolegisRPG.worldgen.config.SettlementType;

/**
 * A planned settlement. Everything here is derived from the world seed only, so every chunk
 * agrees on the layout regardless of generation order.
 *
 * @param id          per-settlement hash used to seed all layout decisions
 * @param centerCX    chunk X of the central plaza
 * @param centerCZ    chunk Z of the central plaza
 * @param radius      radius in chunks
 * @param edgeFactors 8 radial multipliers giving the outline an irregular shape
 */
public record Settlement(long id, int regionX, int regionZ, int centerCX, int centerCZ, int radius,
                         SettlementType type, double[] edgeFactors) {

    public int centerBlockX() {
        return centerCX * 16 + 8;
    }

    public int centerBlockZ() {
        return centerCZ * 16 + 8;
    }

    public boolean isCenter(int cx, int cz) {
        return cx == centerCX && cz == centerCZ;
    }

    public double chunkDistance(int cx, int cz) {
        double dx = cx - centerCX, dz = cz - centerCZ;
        return Math.sqrt(dx * dx + dz * dz);
    }
}
