package io.github.willywonka125.SignolegisRPG.worldgen.plan;

import java.util.List;

/**
 * A colossal "world tree": a hollow trunk you can walk into, with a spiral stair up to a balcony,
 * huge surface roots, and a canopy of great branches hung with glowing vines. Planned from the
 * seed alone (see {@link WorldTreePlanner}).
 *
 * <p>Everything above the trunk's hollow is placed at fixed heights, so chunks far from the trunk
 * agree without reading the terrain. Only the trunk itself (its hollow, stair, door and balcony)
 * depends on the ground height at the trunk's centre, which every chunk the trunk touches can read
 * from the world-generation heightmap.
 *
 * @param x          trunk centre (block x)
 * @param z          trunk centre (block z)
 * @param radius     trunk radius near the ground (before the root flare)
 * @param topRadius  trunk radius at the top
 * @param baseY      height the trunk taper is measured from (sea level)
 * @param topY       top of the trunk
 * @param facing     direction of the doorway, radians (0 = +x, pi/2 = +z)
 * @param hollow     height of the hollow inside the trunk
 */
public record WorldTree(long id, String name, int regionX, int regionZ, int x, int z, int radius, int topRadius,
                        int baseY, int topY, double facing, int hollow, List<Branch> branches, List<Blob> blobs,
                        List<Root> roots, int zone) {

    /** A tapered limb from (x0, y0, z0) to (x1, y1, z1). */
    public record Branch(double x0, double y0, double z0, double x1, double y1, double z1, double r0, double r1) {
        public int minX() { return (int) Math.floor(Math.min(x0, x1) - r0 - 1); }
        public int maxX() { return (int) Math.ceil(Math.max(x0, x1) + r0 + 1); }
        public int minZ() { return (int) Math.floor(Math.min(z0, z1) - r0 - 1); }
        public int maxZ() { return (int) Math.ceil(Math.max(z0, z1) + r0 + 1); }
    }

    /** An ellipsoid cluster of leaves. */
    public record Blob(double x, double y, double z, double rx, double ry) {
        public int minX() { return (int) Math.floor(x - rx * 1.15 - 1); }
        public int maxX() { return (int) Math.ceil(x + rx * 1.15 + 1); }
        public int minZ() { return (int) Math.floor(z - rx * 1.15 - 1); }
        public int maxZ() { return (int) Math.ceil(z + rx * 1.15 + 1); }
    }

    /** A surface root: a polyline outwards from the trunk, thick at the trunk and thin at its tip. */
    public record Root(double[] xs, double[] zs, double r0) {}

    /** Trunk radius at height y (without the flare at the foot). */
    public double radiusAt(int y) {
        double t = Math.max(0, Math.min(1, (y - baseY) / (double) Math.max(1, topY - baseY)));
        return radius + (topRadius - radius) * t;
    }

    /** Radius of the hollow inside the trunk. */
    public double hollowRadius(int y) {
        return Math.max(3.5, radiusAt(y) - 3);
    }

    public boolean chunkInZone(int cx, int cz) {
        int x0 = cx << 4, z0 = cz << 4;
        double dx = Math.max(0, Math.max(x0 - x, x - (x0 + 15)));
        double dz = Math.max(0, Math.max(z0 - z, z - (z0 + 15)));
        return dx * dx + dz * dz <= (double) zone * zone;
    }

    /** Chunks within this distance of the trunk's centre draw part of the trunk. */
    public int trunkReach() {
        return radius + 6;
    }

    public double distance(double px, double pz) {
        return Math.hypot(px - (x + 0.5), pz - (z + 0.5));
    }
}
