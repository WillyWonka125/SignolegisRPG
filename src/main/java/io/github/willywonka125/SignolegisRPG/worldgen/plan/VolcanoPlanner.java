package io.github.willywonka125.SignolegisRPG.worldgen.plan;

import io.github.willywonka125.SignolegisRPG.worldgen.config.GenConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Places volcanoes from the seed alone. The world is split into volcano cells of
 * {@code spacing x spacing} settlement regions; a cell holds at most one volcano, which takes over
 * one whole settlement region (no settlement is planned there, and roads never cross it). The
 * volcano and its ash ring stay inside that region. Thread-safe.
 */
public final class VolcanoPlanner {

    private final long seed;
    private final GenConfig cfg;
    private final Map<Long, Optional<Volcano>> cache = new ConcurrentHashMap<>();

    /** Regions a volcano may not take (capitols). */
    private final java.util.function.BiPredicate<Integer, Integer> reserved;

    public VolcanoPlanner(long worldSeed, GenConfig cfg) {
        this(worldSeed, cfg, (rx, rz) -> false);
    }

    public VolcanoPlanner(long worldSeed, GenConfig cfg, java.util.function.BiPredicate<Integer, Integer> reserved) {
        this.seed = Hash.mix(worldSeed ^ 0x701CA40L ^ cfg.layoutSalt * 0x9E3779B97F4A7C15L);
        this.cfg = cfg;
        this.reserved = reserved;
    }

    private static long key(int a, int b) {
        return ((long) a << 32) ^ (b & 0xFFFFFFFFL);
    }

    public Volcano volcanoInCell(int vx, int vz) {
        if (!cfg.volcanoesEnabled) return null;
        return cache.computeIfAbsent(key(vx, vz), k -> Optional.ofNullable(plan(vx, vz))).orElse(null);
    }

    /** The volcano occupying a settlement region, or null. */
    public Volcano inRegion(int rx, int rz) {
        if (!cfg.volcanoesEnabled) return null;
        int S = cfg.volcanoSpacing;
        Volcano v = volcanoInCell(Math.floorDiv(rx, S), Math.floorDiv(rz, S));
        return v != null && v.regionX() == rx && v.regionZ() == rz ? v : null;
    }

    /** The volcano whose zone (cone plus ash ring) touches this chunk, or null. */
    public Volcano affecting(int cx, int cz) {
        Volcano v = inRegion(Math.floorDiv(cx, cfg.regionSize), Math.floorDiv(cz, cfg.regionSize));
        return v != null && v.chunkInZone(cx, cz) ? v : null;
    }

    /** The volcano whose zone contains this column, or null. */
    public Volcano at(int x, int z) {
        Volcano v = inRegion(Math.floorDiv(x >> 4, cfg.regionSize), Math.floorDiv(z >> 4, cfg.regionSize));
        if (v == null) return null;
        double dx = x - v.x(), dz = z - v.z();
        double r = v.zoneRadius();
        return dx * dx + dz * dz <= r * r ? v : null;
    }

    /** True if the road passes through (or close to) a volcano. */
    public boolean blocksRoad(Road r) {
        if (!cfg.volcanoesEnabled) return false;
        double minX = Double.MAX_VALUE, minZ = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        for (int i = 0; i < r.xs().length; i++) {
            minX = Math.min(minX, r.xs()[i]);
            maxX = Math.max(maxX, r.xs()[i]);
            minZ = Math.min(minZ, r.zs()[i]);
            maxZ = Math.max(maxZ, r.zs()[i]);
        }
        double[] out = new double[4];
        int R = cfg.regionSize * 16;
        for (int rx = Math.floorDiv((int) minX, R); rx <= Math.floorDiv((int) maxX, R); rx++) {
            for (int rz = Math.floorDiv((int) minZ, R); rz <= Math.floorDiv((int) maxZ, R); rz++) {
                Volcano v = inRegion(rx, rz);
                if (v == null) continue;
                r.nearest(v.x(), v.z(), out);
                if (out[0] < v.zoneRadius() + 16) return true;
            }
        }
        return false;
    }

    /** Volcanoes whose centre is within {@code radius} blocks. */
    public List<Volcano> within(int x, int z, int radius) {
        List<Volcano> out = new ArrayList<>();
        if (!cfg.volcanoesEnabled) return out;
        int C = cfg.volcanoSpacing * cfg.regionSize * 16;
        for (int vx = Math.floorDiv(x - radius, C); vx <= Math.floorDiv(x + radius, C); vx++) {
            for (int vz = Math.floorDiv(z - radius, C); vz <= Math.floorDiv(z + radius, C); vz++) {
                Volcano v = volcanoInCell(vx, vz);
                if (v != null && Math.hypot(v.x() - x, v.z() - z) <= radius) out.add(v);
            }
        }
        return out;
    }

    public Volcano nearest(int x, int z, int maxBlocks, Predicate<Volcano> accept) {
        if (!cfg.volcanoesEnabled) return null;
        int C = cfg.volcanoSpacing * cfg.regionSize * 16;
        int vx0 = Math.floorDiv(x, C), vz0 = Math.floorDiv(z, C);
        int maxRings = maxBlocks / C + 1;
        Volcano best = null;
        double bestD = Double.MAX_VALUE;
        for (int ring = 0; ring <= maxRings; ring++) {
            for (int vx = vx0 - ring; vx <= vx0 + ring; vx++) {
                for (int vz = vz0 - ring; vz <= vz0 + ring; vz++) {
                    if (Math.max(Math.abs(vx - vx0), Math.abs(vz - vz0)) != ring) continue;
                    Volcano v = volcanoInCell(vx, vz);
                    if (v == null || !accept.test(v)) continue;
                    double d = Math.hypot(v.x() - x, v.z() - z);
                    if (d < bestD && d <= maxBlocks) {
                        bestD = d;
                        best = v;
                    }
                }
            }
            if (best != null && bestD < ring * (double) C) break;
        }
        return best;
    }

    // ------------------------------------------------------------------ planning

    private Volcano plan(int vx, int vz) {
        long h = Hash.of(seed, vx, vz);
        if (Hash.unit(Hash.of(h, 1)) >= cfg.volcanoChance) return null;
        SplittableRandom r = new SplittableRandom(Hash.of(h, 2));
        int S = cfg.volcanoSpacing;
        int rx = vx * S + r.nextInt(S), rz = vz * S + r.nextInt(S);
        if (reserved.test(rx, rz)) return null;

        int radius = range(r, cfg.volcanoMinRadius, cfg.volcanoMaxRadius);
        int height = range(r, cfg.volcanoMinHeight, cfg.volcanoMaxHeight);
        int baseY = cfg.seaLevel - 2;
        int peakY = Math.min(cfg.seaLevel + height, 300);
        int regionBlocks = cfg.regionSize * 16, half = regionBlocks / 2;
        int zone = (int) Math.ceil(radius * Volcano.ZONE * 1.15) + 2;
        int jitter = Math.max(0, half - zone - 16);
        int x = rx * regionBlocks + half + range(r, -jitter, jitter);
        int z = rz * regionBlocks + half + range(r, -jitter, jitter);
        int craterRadius = (int) Math.round(radius * 0.16) + r.nextInt(4);
        int craterDepth = Math.max(8, Math.min(range(r, 12, 18), height - 24));
        double[] edge = new double[12];
        for (int i = 0; i < edge.length; i++) edge[i] = 0.88 + 0.24 * r.nextDouble();
        int nTubes = cfg.volcanoTubes;
        double a0 = r.nextDouble() * 2 * Math.PI;
        double sector = 2 * Math.PI / Math.max(1, nTubes);
        int nGullies = Math.max(2, nTubes);
        double gSector = 2 * Math.PI / nGullies;
        double[] gullies = new double[nGullies];
        for (int i = 0; i < nGullies; i++) gullies[i] = a0 + (i + 0.5) * gSector + (r.nextDouble() - 0.5) * 0.5;
        double gullyDepth = 3.5 + r.nextDouble() * 1.5;
        // Deep under the crater, but high enough that the tubes down to it stay gentle.
        int chamberLakeY = Math.max(cfg.seaLevel + 2, peakY - craterDepth - 38);
        int chamberRadius = range(r, 14, 17);
        int tier = Math.hypot(x, z) > 3000 ? 5 : 4;
        long id = Hash.of(h, 3);

        Volcano v = new Volcano(id, Names.volcano(id), rx, rz, x, z, radius, peakY, baseY, craterRadius, craterDepth,
                tier, edge, gullies, gullyDepth, Hash.of(h, 4), chamberLakeY, chamberRadius);

        // Lava tubes: rotated copies of one spiral, so they never cross each other.
        double sign = r.nextBoolean() ? 1 : -1;
        double tubeR = 2.8;
        double re = radius * 0.48, rEnd = chamberRadius * 0.9 - 3;
        int yEnd = chamberLakeY + 1;
        double[] endAngles = new double[nTubes];
        for (int k = 0; k < nTubes; k++) {
            double ang = a0 + k * sector;
            double mx = x + Math.cos(ang) * re, mz = z + Math.sin(ang) * re;
            int y0 = (int) Math.floor(v.surface(mx, mz) + 0.5) - 1;
            double need = 2.1 * Math.max(0, y0 - yEnd);
            double da = 0;
            for (double t = 0; t <= 3.2; t += 0.05) {
                da = t;
                if (spiralLength(re, rEnd, t) >= need) break;
            }
            double phase = r.nextDouble() * Math.PI * 2;
            int n = 32;
            double[] xs = new double[n], zs = new double[n], fl = new double[n], cum = new double[n];
            for (int i = 0; i < n; i++) {
                double s = i / (double) (n - 1);
                double rr = re + (rEnd - re) * s + 2.2 * Math.sin(s * Math.PI * 3 + phase) * 4 * s * (1 - s);
                // Head inwards first (under cover quickly), curl around lower down.
                double a = ang + sign * da * Math.pow(s, 1.6);
                xs[i] = x + Math.cos(a) * rr;
                zs[i] = z + Math.sin(a) * rr;
                if (i > 0) cum[i] = cum[i - 1] + Math.hypot(xs[i] - xs[i - 1], zs[i] - zs[i - 1]);
            }
            double total = cum[n - 1];
            for (int i = 0; i < n; i++) {
                // Level for the first few blocks so the mouth is a proper cave entrance.
                double along = Math.max(0, cum[i] - 3) / Math.max(1, total - 3);
                fl[i] = y0 + (yEnd - y0) * Math.min(1, along);
            }
            int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
            for (int i = 0; i < n; i++) {
                minX = Math.min(minX, (int) Math.floor(xs[i] - tubeR - 2));
                maxX = Math.max(maxX, (int) Math.ceil(xs[i] + tubeR + 2));
                minZ = Math.min(minZ, (int) Math.floor(zs[i] - tubeR - 2));
                maxZ = Math.max(maxZ, (int) Math.ceil(zs[i] + tubeR + 2));
            }
            Volcano.Tube tube = new Volcano.Tube(xs, zs, fl, cum, tubeR, minX, minZ, maxX, maxZ);
            v.mutableTubes().add(tube);
            endAngles[k] = Math.atan2(zs[n - 1] - z, xs[n - 1] - x);

            // Bridge from the tube's end to the island
            double ex = xs[n - 1], ez = zs[n - 1];
            double ux = Math.cos(endAngles[k]), uz = Math.sin(endAngles[k]);
            v.mutableBridges().add(new Volcano.Bridge(ex, ez, x + ux * (Volcano.ISLAND_RADIUS - 1), z + uz * (Volcano.ISLAND_RADIUS - 1)));

            // A chest in an alcove and a spawner further down each tube
            addTubeFeature(v, tube, 0.42, -1, Volcano.FeatureType.CHEST, "RUINED_PORTAL");
            if (cfg.volcanoSpawners) addTubeFeature(v, tube, 0.72, 1, Volcano.FeatureType.SPAWNER, "magma_cube");
        }

        // Pillars between the bridges, spawners and treasure on the island
        for (int k = 0; k < nTubes; k++) {
            double pa = endAngles[k] + sign * sector / 2;
            double pr = chamberRadius * 0.62;
            v.mutablePillars().add(new Volcano.Pillar(x + Math.cos(pa) * pr, z + Math.sin(pa) * pr, 1.4 + r.nextDouble() * 0.8));
        }
        int topY = chamberLakeY + 2;
        double oa = endAngles[0] + Math.PI;
        for (int side = -1; side <= 1; side += 2) {
            double px = x + 0.5 + Math.cos(oa) * 3.5 - Math.sin(oa) * 1.3 * side;
            double pz = z + 0.5 + Math.sin(oa) * 3.5 + Math.cos(oa) * 1.3 * side;
            int fx = (int) Math.floor(px), fz = (int) Math.floor(pz);
            v.mutableFeatures().add(new Volcano.Feature(Volcano.FeatureType.CHEST, fx, topY, fz,
                    facingTowards(x - fx, z - fz), side < 0 ? "BASTION_TREASURE" : "NETHER_BRIDGE", "CHAMBER"));
        }
        if (cfg.volcanoSpawners) {
            String[] mobs = {"blaze", "magma_cube"};
            for (int k = 0; k < Math.min(2, nTubes); k++) {
                double sa = endAngles[k] + sign * sector / 2;
                int fx = (int) Math.floor(x + 0.5 + Math.cos(sa) * 3.8), fz = (int) Math.floor(z + 0.5 + Math.sin(sa) * 3.8);
                v.mutableFeatures().add(new Volcano.Feature(Volcano.FeatureType.SPAWNER, fx, topY, fz, 0, mobs[k], "CHAMBER"));
            }
        }

        // Shrine on the crater rim, between the first tube and the first gully
        double as = a0 + sign * sector * 0.25;
        double cd = craterRadius * v.edgeFactor(as) + 1;
        int sx = (int) Math.round(x + Math.cos(as) * cd), sz = (int) Math.round(z + Math.sin(as) * cd);
        int sy = v.plannedHeight(sx, sz) + 1;
        int ox = (int) Math.round(Math.cos(as)), oz = (int) Math.round(Math.sin(as));
        if (ox == 0 && oz == 0) ox = 1;
        return v.finish(sx, sz, sy, ox, oz);
    }

    private static void addTubeFeature(Volcano v, Volcano.Tube t, double frac, int side, Volcano.FeatureType type, String data) {
        double target = t.length() * frac;
        double[] xs = t.xs(), zs = t.zs(), cum = t.cum();
        int i = 0;
        while (i + 2 < xs.length && cum[i + 1] < target) i++;
        double seg = Math.max(1e-9, cum[i + 1] - cum[i]);
        double f = Math.max(0, Math.min(1, (target - cum[i]) / seg));
        double px = xs[i] + (xs[i + 1] - xs[i]) * f, pz = zs[i] + (zs[i + 1] - zs[i]) * f;
        double dx = xs[i + 1] - xs[i], dz = zs[i + 1] - zs[i];
        double len = Math.max(1e-9, Math.hypot(dx, dz));
        double nx = -dz / len * side, nz = dx / len * side;
        double off = t.radius() - 1.2;
        int fx = (int) Math.floor(px + nx * off), fz = (int) Math.floor(pz + nz * off);
        double[] q = new double[3];
        Volcano.tubeQuery(t, fx + 0.5, fz + 0.5, q);
        int y = (int) Math.floor(q[1]);
        int facing = facingTowards(px - (fx + 0.5), pz - (fz + 0.5));
        v.mutableFeatures().add(new Volcano.Feature(type, fx, y, fz, facing, data, "TUBE"));
    }

    /** 0 = north (-z), 1 = south (+z), 2 = east (+x), 3 = west (-x). */
    private static int facingTowards(double dx, double dz) {
        if (Math.abs(dx) >= Math.abs(dz)) return dx >= 0 ? 2 : 3;
        return dz >= 0 ? 1 : 0;
    }

    private static double spiralLength(double r0, double r1, double da) {
        double len = 0, px = r0, pz = 0;
        for (int i = 1; i <= 48; i++) {
            double s = i / 48.0;
            double rr = r0 + (r1 - r0) * s, a = da * Math.pow(s, 1.6);
            double qx = Math.cos(a) * rr, qz = Math.sin(a) * rr;
            len += Math.hypot(qx - px, qz - pz);
            px = qx;
            pz = qz;
        }
        return len;
    }

    private static int range(SplittableRandom r, int min, int max) {
        return max <= min ? min : min + r.nextInt(max - min + 1);
    }
}
