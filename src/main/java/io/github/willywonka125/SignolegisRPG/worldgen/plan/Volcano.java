package io.github.willywonka125.SignolegisRPG.worldgen.plan;

import java.util.List;

/**
 * A planned volcano: a cone with a lava-filled crater, lava tubes winding down into a magma
 * chamber, and a shrine on the crater rim. Everything here is a pure function of the plan, so
 * every chunk computes identical heights and caverns no matter in which order chunks generate.
 *
 * <p>Distances are "normalised" by an angular edge factor so the cone isn't a perfect circle.
 */
public final class Volcano {

    /** A lava tube: polyline from its mouth on the flank (index 0) to inside the magma chamber. */
    public record Tube(double[] xs, double[] zs, double[] floors, double[] cum, double radius,
                       int minX, int minZ, int maxX, int maxZ) {
        public int mouthX() {
            return (int) Math.floor(xs[0]);
        }

        public int mouthZ() {
            return (int) Math.floor(zs[0]);
        }

        public int mouthFloor() {
            return (int) Math.floor(floors[0]);
        }

        public double length() {
            return cum[cum.length - 1];
        }
    }

    public enum FeatureType { CHEST, SPAWNER }

    /**
     * @param facing 0 = north, 1 = south, 2 = east, 3 = west (chests)
     * @param data   loot table enum name (chests) or entity type (spawners)
     * @param place  where it is: "TUBE" or "CHAMBER"
     */
    public record Feature(FeatureType type, int x, int y, int z, int facing, String data, String place) {}

    /** Basalt column standing in the chamber's lava lake. */
    public record Pillar(double x, double z, double r) {}

    /** Bridge across the chamber lake from a tube end to the central island. */
    public record Bridge(double x0, double z0, double x1, double z1) {}

    public static final double CUT = 0.62, BLEND_END = 0.85, SKIRT = 1.25, ZONE = 1.45;
    public static final int ISLAND_RADIUS = 6;

    private final long id;
    private final String name;
    private final int regionX, regionZ;
    private final int x, z;
    private final int radius, peakY, baseY, craterRadius, craterDepth, lavaY, tier;
    private final double[] edge;
    private final double[] gullies;
    private final double gullyDepth;
    private final long noiseSeed;
    // magma chamber
    private final int chamberLakeY, chamberRadius;
    private final List<Tube> tubes;
    private final List<Pillar> pillars;
    private final List<Bridge> bridges;
    private final List<Feature> features;
    // rim shrine
    private final int shrineX, shrineZ, shrineFloorY, shrineOutX, shrineOutZ;

    Volcano(long id, String name, int regionX, int regionZ, int x, int z, int radius, int peakY, int baseY,
            int craterRadius, int craterDepth, int tier, double[] edge, double[] gullies, double gullyDepth,
            long noiseSeed, int chamberLakeY, int chamberRadius) {
        this.id = id;
        this.name = name;
        this.regionX = regionX;
        this.regionZ = regionZ;
        this.x = x;
        this.z = z;
        this.radius = radius;
        this.peakY = peakY;
        this.baseY = baseY;
        this.craterRadius = craterRadius;
        this.craterDepth = craterDepth;
        this.lavaY = peakY - craterDepth + 3;
        this.tier = tier;
        this.edge = edge;
        this.gullies = gullies;
        this.gullyDepth = gullyDepth;
        this.noiseSeed = noiseSeed;
        this.chamberLakeY = chamberLakeY;
        this.chamberRadius = chamberRadius;
        this.tubes = new java.util.ArrayList<>();
        this.pillars = new java.util.ArrayList<>();
        this.bridges = new java.util.ArrayList<>();
        this.features = new java.util.ArrayList<>();
        // Shrine: filled in by finishShrine (needs the surface function)
        this.shrineX = 0;
        this.shrineZ = 0;
        this.shrineFloorY = 0;
        this.shrineOutX = 0;
        this.shrineOutZ = 0;
    }

    private Volcano(Volcano v, int sx, int sz, int sy, int ox, int oz) {
        this.id = v.id;
        this.name = v.name;
        this.regionX = v.regionX;
        this.regionZ = v.regionZ;
        this.x = v.x;
        this.z = v.z;
        this.radius = v.radius;
        this.peakY = v.peakY;
        this.baseY = v.baseY;
        this.craterRadius = v.craterRadius;
        this.craterDepth = v.craterDepth;
        this.lavaY = v.lavaY;
        this.tier = v.tier;
        this.edge = v.edge;
        this.gullies = v.gullies;
        this.gullyDepth = v.gullyDepth;
        this.noiseSeed = v.noiseSeed;
        this.chamberLakeY = v.chamberLakeY;
        this.chamberRadius = v.chamberRadius;
        this.tubes = List.copyOf(v.tubes);
        this.pillars = List.copyOf(v.pillars);
        this.bridges = List.copyOf(v.bridges);
        this.features = List.copyOf(v.features);
        this.shrineX = sx;
        this.shrineZ = sz;
        this.shrineFloorY = sy;
        this.shrineOutX = ox;
        this.shrineOutZ = oz;
    }

    /** Freeze the plan with its shrine position. */
    Volcano finish(int sx, int sz, int sy, int ox, int oz) {
        return new Volcano(this, sx, sz, sy, ox, oz);
    }

    List<Tube> mutableTubes() {
        return tubes;
    }

    List<Pillar> mutablePillars() {
        return pillars;
    }

    List<Bridge> mutableBridges() {
        return bridges;
    }

    List<Feature> mutableFeatures() {
        return features;
    }

    // ------------------------------------------------------------------ accessors

    public long id() { return id; }
    public String name() { return name; }
    public int regionX() { return regionX; }
    public int regionZ() { return regionZ; }
    public int x() { return x; }
    public int z() { return z; }
    public int radius() { return radius; }
    public int peakY() { return peakY; }
    public int baseY() { return baseY; }
    public int craterRadius() { return craterRadius; }
    public int craterFloorY() { return peakY - craterDepth; }
    public int lavaY() { return lavaY; }
    public int tier() { return tier; }
    public int chamberLakeY() { return chamberLakeY; }
    public int chamberRadius() { return chamberRadius; }
    public List<Tube> tubes() { return tubes; }
    public List<Pillar> pillars() { return pillars; }
    public List<Bridge> bridges() { return bridges; }
    public List<Feature> features() { return features; }
    public int shrineX() { return shrineX; }
    public int shrineZ() { return shrineZ; }
    public int shrineFloorY() { return shrineFloorY; }
    /** Unit-ish step (dx, dz in -1..1) pointing from the shrine away from the crater. */
    public int shrineOutX() { return shrineOutX; }
    public int shrineOutZ() { return shrineOutZ; }

    /** Radius (blocks) of everything the volcano touches, including the ash ring. */
    public int zoneRadius() {
        return (int) Math.ceil(radius * ZONE * 1.15) + 2;
    }

    /** Standing position on the chamber island's dais. */
    public int bossY() {
        return chamberLakeY + 3;
    }

    public int chamberBottomY() {
        return chamberLakeY - 4;
    }

    public int chamberCeilingY() {
        return chamberLakeY + 13;
    }

    public boolean chunkInZone(int cx, int cz) {
        double nx = Math.max(cx * 16, Math.min(x, cx * 16 + 15)), nz = Math.max(cz * 16, Math.min(z, cz * 16 + 15));
        double dx = nx - x, dz = nz - z;
        double r = zoneRadius();
        return dx * dx + dz * dz <= r * r;
    }

    // ------------------------------------------------------------------ shape

    /** Smooth angular radius factor (0.88 .. 1.12). */
    public double edgeFactor(double angle) {
        double a = (angle / (2 * Math.PI) + 1) % 1.0 * edge.length;
        int i = (int) a;
        double f = a - i;
        f = f * f * (3 - 2 * f);
        return edge[i % edge.length] * (1 - f) + edge[(i + 1) % edge.length] * f;
    }

    /** Distance from the centre divided by the local edge factor. */
    public double normDist(double wx, double wz) {
        double dx = wx - x, dz = wz - z;
        return Math.sqrt(dx * dx + dz * dz) / edgeFactor(Math.atan2(dz, dx));
    }

    /** 0 at the crater rim, 1 at the foot of the cone. */
    public double slopeT(double dn) {
        return Math.max(0, Math.min(1, (dn - craterRadius) / (double) (radius - craterRadius)));
    }

    /** How much a column lies in a lava gully (0..1). */
    public double gullyness(double wx, double wz) {
        double dx = wx - x, dz = wz - z;
        double d = Math.sqrt(dx * dx + dz * dz);
        double ang = Math.atan2(dz, dx);
        double dn = d / edgeFactor(ang);
        return gully(ang, dn) / gullyDepth;
    }

    private double gully(double ang, double dn) {
        if (dn <= craterRadius || dn >= radius) return 0;
        double t = slopeT(dn);
        double window = smooth(t / 0.06) * (1 - smooth((t - 0.55) / 0.3));
        if (window <= 0) return 0;
        double best = 0;
        for (double g : gullies) {
            double da = Math.abs(Math.IEEEremainder(ang - g, 2 * Math.PI));
            double lat = da * dn;
            double w = 3.2 + 2.5 * t;
            double v = Math.exp(-(lat * lat) / (w * w));
            if (v > best) best = v;
        }
        return gullyDepth * best * window;
    }

    /** Planned surface height (fractional) of the cone at a column; falls below the land past the foot. */
    public double surface(double wx, double wz) {
        double dx = wx - x, dz = wz - z;
        double d = Math.sqrt(dx * dx + dz * dz);
        double ang = Math.atan2(dz, dx);
        double dn = d / edgeFactor(ang);
        double h;
        int floor = peakY - craterDepth;
        if (dn < craterRadius) {
            double u = dn / craterRadius;
            h = floor + craterDepth * smooth((u - 0.3) / 0.7);
        } else if (dn < radius) {
            double t = (dn - craterRadius) / (radius - craterRadius);
            h = baseY + (peakY - baseY) * Math.pow(1 - t, 1.35) - gully(ang, dn);
        } else {
            h = baseY - (dn - radius) * 1.4; // underwater skirt for volcanic islands
        }
        // Rough surface; calm on the crater floor so the lava lake stays level.
        double amp = dn < craterRadius ? smooth((dn / craterRadius - 0.45) / 0.4) : 1;
        if (amp > 0) h += amp * (2.2 * noise(noiseSeed, wx / 15.0, wz / 15.0) + 0.9 * noise(noiseSeed ^ 0x55L, wx / 5.5, wz / 5.5));
        return h;
    }

    /** Rounded planned height. */
    public int plannedHeight(int wx, int wz) {
        return (int) Math.floor(surface(wx, wz) + 0.5);
    }

    // ------------------------------------------------------------------ magma chamber

    private double chamberFactor(double angle) {
        // Re-use the edge table, rotated, for a lumpy cavern outline.
        return 0.9 + (edgeFactor(angle + 1.7) - 0.88) * 0.9;
    }

    /** {@code grow} extra blocks on every side (for the sealing shell). */
    public boolean inChamber(int wx, int y, int wz, double grow) {
        double dx = wx + 0.5 - x, dz = wz + 0.5 - z;
        double rh = chamberRadius * chamberFactor(Math.atan2(dz, dx)) + grow;
        double cy = chamberLakeY + 2;
        double dy = y - cy;
        double ry = (dy < 0 ? 6 : 11) + grow;
        return (dx * dx + dz * dz) / (rh * rh) + (dy * dy) / (ry * ry) <= 1;
    }

    public int chamberReach() {
        return (int) Math.ceil(chamberRadius * 1.15) + 4;
    }

    // ------------------------------------------------------------------ tubes

    /**
     * Nearest point of a tube to a column.
     *
     * @param out out[0] = horizontal distance, out[1] = floor height there, out[2] = distance along the tube
     */
    public static void tubeQuery(Tube t, double px, double pz, double[] out) {
        double best = Double.MAX_VALUE, bf = 0, bs = 0;
        double[] xs = t.xs(), zs = t.zs(), fl = t.floors(), cum = t.cum();
        for (int i = 0; i + 1 < xs.length; i++) {
            double ax = xs[i], az = zs[i], bx = xs[i + 1], bz = zs[i + 1];
            double vx = bx - ax, vz = bz - az;
            double len2 = vx * vx + vz * vz;
            double f = len2 == 0 ? 0 : Math.max(0, Math.min(1, ((px - ax) * vx + (pz - az) * vz) / len2));
            double qx = ax + vx * f - px, qz = az + vz * f - pz;
            double d2 = qx * qx + qz * qz;
            if (d2 < best) {
                best = d2;
                bf = fl[i] + (fl[i + 1] - fl[i]) * f;
                bs = cum[i] + (cum[i + 1] - cum[i]) * f;
            }
        }
        out[0] = Math.sqrt(best);
        out[1] = bf;
        out[2] = bs;
    }

    /** Interior height of a tube above its floor at a horizontal distance from the centre line. */
    public static int tubeHeight(Tube t, double dist) {
        double q = dist / t.radius();
        if (q >= 1) return -1;
        return 1 + (int) Math.round(3.4 * Math.sqrt(1 - q * q));
    }

    /** True if (x, y, z) is open air inside any tube. */
    public boolean inTube(int wx, int y, int wz) {
        double[] q = new double[3];
        for (Tube t : tubes) {
            if (wx < t.minX() - 4 || wx > t.maxX() + 4 || wz < t.minZ() - 4 || wz > t.maxZ() + 4) continue;
            tubeQuery(t, wx + 0.5, wz + 0.5, q);
            int h = tubeHeight(t, q[0]);
            if (h < 0) continue;
            int floor = (int) Math.floor(q[1]);
            if (y >= floor && y <= floor + h) return true;
        }
        return false;
    }

    /** Horizontal distance from a column to the nearest tube centre line. */
    public double tubeDistance(double wx, double wz) {
        double[] q = new double[3];
        double best = Double.MAX_VALUE;
        for (Tube t : tubes) {
            if (wx < t.minX() - 12 || wx > t.maxX() + 12 || wz < t.minZ() - 12 || wz > t.maxZ() + 12) continue;
            tubeQuery(t, wx, wz, q);
            best = Math.min(best, q[0]);
        }
        return best;
    }

    // ------------------------------------------------------------------ helpers

    public static double smooth(double t) {
        if (t <= 0) return 0;
        if (t >= 1) return 1;
        return t * t * (3 - 2 * t);
    }

    /** Smooth value noise in [-1, 1]. */
    public static double noise(long seed, double px, double pz) {
        int x0 = (int) Math.floor(px), z0 = (int) Math.floor(pz);
        double fx = px - x0, fz = pz - z0;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double a = lattice(seed, x0, z0), b = lattice(seed, x0 + 1, z0);
        double c = lattice(seed, x0, z0 + 1), d = lattice(seed, x0 + 1, z0 + 1);
        double ab = a + (b - a) * fx, cd = c + (d - c) * fx;
        return ab + (cd - ab) * fz;
    }

    private static double lattice(long seed, int x, int z) {
        return Hash.unit(Hash.of(seed, x, z)) * 2 - 1;
    }
}
