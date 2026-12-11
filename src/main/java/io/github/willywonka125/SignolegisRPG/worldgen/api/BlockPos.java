package io.github.willywonka125.SignolegisRPG.worldgen.api;

import org.bukkit.Location;
import org.bukkit.World;

/** Immutable block position. */
public record BlockPos(int x, int y, int z) {

    /** Centre of the block (x + 0.5, y, z + 0.5): a good place to stand or spawn something. */
    public Location toLocation(World world) {
        return new Location(world, x + 0.5, y, z + 0.5);
    }

    public double distanceSquared(double ox, double oy, double oz) {
        double dx = x + 0.5 - ox, dy = y - oy, dz = z + 0.5 - oz;
        return dx * dx + dy * dy + dz * dz;
    }
}
