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
 * Places world trees from the seed alone. The world is split into cells of
 * {@code spacing x spacing} settlement regions; a cell holds at most one tree, in one of its
 * regions that has no settlement and no volcano (if every region is taken, the cell has no tree).
 * The tree and its canopy stay inside that region, and roads never cross it. Thread-safe.
 */
public final class WorldTreePlanner {

    /** Tells whether a settlement region would be empty without trees (no settlement, no volcano). */
    public interface RegionCheck {
        boolean free(int rx, int rz);
    }

    private static final String[] ADJ = {"Elder", "Mother", "Ancient", "Whispering", "Dreaming", "Eternal", "Silver",
            "Sleeping", "Singing", "Old", "Great", "Hollow", "Evergreen", "Moonlit", "Wandering"};
    private static final String[] NOUN = {"Tree", "Oak", "Heartwood", "Hometree", "Worldroot", "Canopy", "Tree of Souls",
            "Grove-Mother", "Yew", "Bough"};

    private final long seed;
    private final GenConfig cfg;
    private final RegionCheck regions;
    private final Map<Long, Optional<WorldTree>> cache = new ConcurrentHashMap<>();

    public WorldTreePlanner(long worldSeed, GenConfig cfg, RegionCheck regions) {
        this.seed = Hash.mix(worldSeed ^ 0x7EEE5L ^ cfg.layoutSalt * 0x9E3779B97F4A7C15L);
        this.cfg = cfg;
        this.regions = regions;
    }

    private static long key(int a, int b) {
        return ((long) a << 32) ^ (b & 0xFFFFFFFFL);
    }

    public WorldTree treeInCell(int tx, int tz) {
        if (!cfg.worldTreesEnabled) return null;
        return cache.computeIfAbsent(key(tx, tz), k -> Optional.ofNullable(plan(tx, tz))).orElse(null);
    }

    /** The tree occupying a settlement region, or null. */
    public WorldTree inRegion(int rx, int rz) {
        if (!cfg.worldTreesEnabled) return null;
        int S = cfg.worldTreeSpacing;
        WorldTree t = treeInCell(Math.floorDiv(rx, S), Math.floorDiv(rz, S));
        return t != null && t.regionX() == rx && t.regionZ() == rz ? t : null;
    }

    /** The tree whose zone (canopy and roots) touches this chunk, or null. */
    public WorldTree affecting(int cx, int cz) {
        WorldTree t = inRegion(Math.floorDiv(cx, cfg.regionSize), Math.floorDiv(cz, cfg.regionSize));
        return t != null && t.chunkInZone(cx, cz) ? t : null;
    }

    /** The tree whose zone contains this column, or null. */
    public WorldTree at(int x, int z) {
        WorldTree t = inRegion(Math.floorDiv(x >> 4, cfg.regionSize), Math.floorDiv(z >> 4, cfg.regionSize));
        return t != null && t.distance(x + 0.5, z + 0.5) <= t.zone() ? t : null;
    }

    /** True if the road passes through (or close to) a world tree. */
    public boolean blocksRoad(Road r) {
        if (!cfg.worldTreesEnabled) return false;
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
                WorldTree t = inRegion(rx, rz);
                if (t == null) continue;
                r.nearest(t.x(), t.z(), out);
                if (out[0] < t.zone() + 16) return true;
            }
        }
        return false;
    }

    /** Trees whose trunk is within {@code radius} blocks. */
    public List<WorldTree> within(int x, int z, int radius) {
        List<WorldTree> out = new ArrayList<>();
        if (!cfg.worldTreesEnabled) return out;
        int C = cfg.worldTreeSpacing * cfg.regionSize * 16;
        for (int tx = Math.floorDiv(x - radius, C); tx <= Math.floorDiv(x + radius, C); tx++) {
            for (int tz = Math.floorDiv(z - radius, C); tz <= Math.floorDiv(z + radius, C); tz++) {
                WorldTree t = treeInCell(tx, tz);
                if (t != null && Math.hypot(t.x() - x, t.z() - z) <= radius) out.add(t);
            }
        }
        out.sort(java.util.Comparator.comparingDouble(t -> Math.hypot(t.x() - x, t.z() - z)));
        return out;
    }

    public WorldTree nearest(int x, int z, int maxBlocks, Predicate<WorldTree> accept) {
        if (!cfg.worldTreesEnabled) return null;
        int C = cfg.worldTreeSpacing * cfg.regionSize * 16;
        int tx0 = Math.floorDiv(x, C), tz0 = Math.floorDiv(z, C);
        int maxRings = maxBlocks / C + 1;
        WorldTree best = null;
        double bestD = Double.MAX_VALUE;
        for (int ring = 0; ring <= maxRings; ring++) {
            for (int tx = tx0 - ring; tx <= tx0 + ring; tx++) {
                for (int tz = tz0 - ring; tz <= tz0 + ring; tz++) {
                    if (Math.max(Math.abs(tx - tx0), Math.abs(tz - tz0)) != ring) continue;
                    WorldTree t = treeInCell(tx, tz);
                    if (t == null || !accept.test(t)) continue;
                    double d = Math.hypot(t.x() - x, t.z() - z);
                    if (d < bestD && d <= maxBlocks) {
                        bestD = d;
                        best = t;
                    }
                }
            }
            if (best != null && bestD < ring * (double) C) break;
        }
        return best;
    }

    // ------------------------------------------------------------------ planning

    private WorldTree plan(int tx, int tz) {
        long h = Hash.of(seed, tx, tz);
        if (Hash.unit(Hash.of(h, 1)) >= cfg.worldTreeChance) return null;
        SplittableRandom r = new SplittableRandom(Hash.of(h, 2));
        int S = cfg.worldTreeSpacing;
        // The first empty region of the cell, in a random order.
        int n = S * S, start = r.nextInt(n), rx = 0, rz = 0;
        boolean found = false;
        for (int i = 0; i < n && !found; i++) {
            int k = (start + i) % n;
            rx = tx * S + k % S;
            rz = tz * S + k / S;
            found = regions.free(rx, rz);
        }
        if (!found) return null;

        int radius = 8 + r.nextInt(3);                 // 8..10 (the trunk must stay within a chunk's reach)
        int topRadius = Math.max(4, radius / 2);
        int baseY = cfg.seaLevel;
        int height = 85 + r.nextInt(16);              // 85..100 above sea level
        int topY = Math.min(baseY + height, 300);
        double facing = r.nextDouble() * Math.PI * 2;
        int hollow = 22 + r.nextInt(5);

        int regionBlocks = cfg.regionSize * 16, half = regionBlocks / 2;
        List<WorldTree.Branch> branches = new ArrayList<>();
        List<WorldTree.Blob> blobs = new ArrayList<>();
        List<WorldTree.Root> roots = new ArrayList<>();
        // Positions relative to the trunk for now; shifted once the trunk's position is chosen.
        int nb = 8 + r.nextInt(3);
        double a0 = r.nextDouble() * Math.PI * 2;
        double reach = 0;
        for (int i = 0; i < nb; i++) {
            double a = a0 + i * Math.PI * 2 / nb + (r.nextDouble() - 0.5) * 0.5;
            double y0 = topY - height * (0.14 + 0.36 * r.nextDouble());
            double len = 20 + r.nextDouble() * 10;
            double rise = 6 + r.nextDouble() * 8;
            double ca = Math.cos(a), sa = Math.sin(a);
            double mx = ca * len * 0.5, mz = sa * len * 0.5, my = y0 + rise * 0.75;
            double ex = ca * len, ez = sa * len, ey = y0 + rise;
            branches.add(new WorldTree.Branch(0, y0, 0, mx, my, mz, 3.2, 2.0));
            branches.add(new WorldTree.Branch(mx, my, mz, ex, ey, ez, 2.0, 1.0));
            double brx = 8 + r.nextDouble() * 2.5, bry = 4 + r.nextDouble() * 1.5;
            blobs.add(new WorldTree.Blob(ex, ey + 1.5, ez, brx, bry));
            blobs.add(new WorldTree.Blob(mx, my + 2.5, mz, 5.5 + r.nextDouble() * 1.5, 3 + r.nextDouble()));
            reach = Math.max(reach, len + brx * 1.15);
        }
        blobs.add(new WorldTree.Blob(0, topY + 2, 0, 12 + r.nextDouble() * 2, 6 + r.nextDouble() * 1.5));
        reach = Math.max(reach, 14 * 1.15);

        int nr = 6 + r.nextInt(3);
        double ra0 = r.nextDouble() * Math.PI * 2;
        double rootReach = 0;
        for (int i = 0; i < nr; i++) {
            double a = ra0 + i * Math.PI * 2 / nr + (r.nextDouble() - 0.5) * 0.4;
            double len = 14 + r.nextDouble() * 9;
            double drift = (r.nextDouble() - 0.5) * 0.06;
            int pts = 8;
            double[] xs = new double[pts], zs = new double[pts];
            for (int p = 0; p < pts; p++) {
                double d = radius - 2 + len * p / (pts - 1);
                double ap = a + drift * d;
                xs[p] = Math.cos(ap) * d;
                zs[p] = Math.sin(ap) * d;
            }
            roots.add(new WorldTree.Root(xs, zs, 3 + r.nextDouble()));
            rootReach = Math.max(rootReach, radius - 2 + len + 2);
        }
        int zone = (int) Math.ceil(Math.max(reach, rootReach)) + 4;

        int jitter = Math.max(0, half - zone - 24);
        int x = rx * regionBlocks + half + range(r, -jitter, jitter);
        int z = rz * regionBlocks + half + range(r, -jitter, jitter);
        List<WorldTree.Branch> wb = new ArrayList<>(branches.size());
        for (WorldTree.Branch b : branches) {
            wb.add(new WorldTree.Branch(b.x0() + x + 0.5, b.y0(), b.z0() + z + 0.5, b.x1() + x + 0.5, b.y1(),
                    b.z1() + z + 0.5, b.r0(), b.r1()));
        }
        List<WorldTree.Blob> wl = new ArrayList<>(blobs.size());
        for (WorldTree.Blob b : blobs) wl.add(new WorldTree.Blob(b.x() + x + 0.5, b.y(), b.z() + z + 0.5, b.rx(), b.ry()));
        List<WorldTree.Root> wr = new ArrayList<>(roots.size());
        for (WorldTree.Root rt : roots) {
            double[] xs = rt.xs().clone(), zs = rt.zs().clone();
            for (int p = 0; p < xs.length; p++) {
                xs[p] += x + 0.5;
                zs[p] += z + 0.5;
            }
            wr.add(new WorldTree.Root(xs, zs, rt.r0()));
        }
        long id = Hash.of(h, 3);
        SplittableRandom nr2 = new SplittableRandom(id);
        String name = "the " + ADJ[nr2.nextInt(ADJ.length)] + " " + NOUN[nr2.nextInt(NOUN.length)];
        return new WorldTree(id, name, rx, rz, x, z, radius, topRadius, baseY, topY, facing, hollow,
                List.copyOf(wb), List.copyOf(wl), List.copyOf(wr), zone);
    }

    private static int range(SplittableRandom r, int min, int max) {
        return max <= min ? min : min + r.nextInt(max - min + 1);
    }
}
