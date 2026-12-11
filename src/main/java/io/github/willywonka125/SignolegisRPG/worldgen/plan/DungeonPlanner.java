package io.github.willywonka125.SignolegisRPG.worldgen.plan;

import io.github.willywonka125.SignolegisRPG.worldgen.config.GenConfig;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Dungeon.Cell;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Dungeon.Feature;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Dungeon.FeatureType;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Dungeon.RoomType;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Places dungeons from the seed alone: at most one per dungeon region, at a fixed depth, with a
 * maze-like room layout (random spanning tree plus a few loops). Thread-safe.
 */
public final class DungeonPlanner {
    private static final int N = 0, S = 1, E = 2, W = 3;
    private static final int[] DX = {0, 0, 1, -1}, DZ = {-1, 1, 0, 0}, OPP = {S, N, W, E};

    private final long seed;
    private final GenConfig cfg;
    private final Map<Long, Optional<Dungeon>> cache = new ConcurrentHashMap<>();

    public DungeonPlanner(long worldSeed, GenConfig cfg) {
        this.seed = Hash.mix(worldSeed ^ 0xD06E0FL ^ cfg.layoutSalt * 0x9E3779B97F4A7C15L);
        this.cfg = cfg;
    }

    public GenConfig config() {
        return cfg;
    }

    public Dungeon dungeonInRegion(int rx, int rz) {
        if (!cfg.dungeonsEnabled) return null;
        long key = ((long) rx << 32) ^ (rz & 0xFFFFFFFFL);
        return cache.computeIfAbsent(key, k -> Optional.ofNullable(plan(rx, rz))).orElse(null);
    }

    private Dungeon plan(int rx, int rz) {
        long h = Hash.of(seed, rx, rz);
        if (Hash.unit(Hash.of(h, 1)) >= cfg.dungeonChance) return null;
        SplittableRandom r = new SplittableRandom(Hash.of(h, 2));
        int cellsX = range(r, cfg.dungeonMinCells, cfg.dungeonMaxCells);
        int cellsZ = range(r, cfg.dungeonMinCells, cfg.dungeonMaxCells);
        int R = cfg.dungeonRegion;
        int sizeX = (cellsX * Dungeon.CELL + 15) / 16, sizeZ = (cellsZ * Dungeon.CELL + 15) / 16;
        int ocx = rx * R + range(r, 1, Math.max(1, R - sizeX - 1));
        int ocz = rz * R + range(r, 1, Math.max(1, R - sizeZ - 1));
        int floorY = range(r, cfg.dungeonMinY, cfg.dungeonMaxY);
        int n = cellsX * cellsZ;

        // Random spanning tree (depth-first maze) over the cell grid.
        boolean[][] open = new boolean[n][4];
        boolean[] seen = new boolean[n];
        ArrayDeque<Integer> stack = new ArrayDeque<>();
        int start = r.nextInt(n);
        seen[start] = true;
        stack.push(start);
        while (!stack.isEmpty()) {
            int c = stack.peek();
            int gx = c / cellsZ, gz = c % cellsZ;
            List<Integer> dirs = new ArrayList<>(4);
            for (int d = 0; d < 4; d++) {
                int nx = gx + DX[d], nz = gz + DZ[d];
                if (nx >= 0 && nx < cellsX && nz >= 0 && nz < cellsZ && !seen[nx * cellsZ + nz]) dirs.add(d);
            }
            if (dirs.isEmpty()) {
                stack.pop();
                continue;
            }
            int d = dirs.get(r.nextInt(dirs.size()));
            int nb = (gx + DX[d]) * cellsZ + (gz + DZ[d]);
            open[c][d] = true;
            open[nb][OPP[d]] = true;
            seen[nb] = true;
            stack.push(nb);
        }
        // A few extra connections so it isn't a pure tree.
        for (int c = 0; c < n; c++) {
            int gx = c / cellsZ, gz = c % cellsZ;
            for (int d : new int[]{S, E}) {
                int nx = gx + DX[d], nz = gz + DZ[d];
                if (nx < cellsX && nz < cellsZ && !open[c][d] && r.nextDouble() < 0.15) {
                    open[c][d] = true;
                    open[nx * cellsZ + nz][OPP[d]] = true;
                }
            }
        }

        // Entrance on the grid edge, boss room furthest away.
        List<Integer> edge = new ArrayList<>();
        for (int c = 0; c < n; c++) {
            int gx = c / cellsZ, gz = c % cellsZ;
            if (gx == 0 || gz == 0 || gx == cellsX - 1 || gz == cellsZ - 1) edge.add(c);
        }
        int entrance = edge.get(r.nextInt(edge.size()));
        int[] dist = new int[n];
        Arrays.fill(dist, -1);
        ArrayDeque<Integer> q = new ArrayDeque<>();
        dist[entrance] = 0;
        q.add(entrance);
        int boss = entrance;
        while (!q.isEmpty()) {
            int c = q.poll();
            if (dist[c] > dist[boss]) boss = c;
            int gx = c / cellsZ, gz = c % cellsZ;
            for (int d = 0; d < 4; d++) {
                if (!open[c][d]) continue;
                int nb = (gx + DX[d]) * cellsZ + (gz + DZ[d]);
                if (dist[nb] < 0) {
                    dist[nb] = dist[c] + 1;
                    q.add(nb);
                }
            }
        }

        int tier = tier(floorY, ocx * 16, ocz * 16);
        boolean deep = floorY < 0;
        RoomType[] types = new RoomType[n];
        int treasures = 0, spawners = 0;
        for (int c = 0; c < n; c++) {
            int deg = 0;
            for (boolean o : open[c]) if (o) deg++;
            RoomType t;
            if (c == entrance) t = RoomType.ENTRANCE;
            else if (c == boss) t = RoomType.BOSS;
            else if (deg == 1) t = treasures < 2 && r.nextDouble() < 0.6 ? RoomType.TREASURE : RoomType.SPAWNER;
            else if (deg >= 3) t = r.nextDouble() < 0.5 ? RoomType.ROOM : RoomType.SPAWNER;
            else {
                double x = r.nextDouble();
                t = x < 0.4 ? RoomType.CORRIDOR : x < 0.75 ? RoomType.ROOM : RoomType.SPAWNER;
            }
            if (t == RoomType.TREASURE) treasures++;
            if (t == RoomType.SPAWNER) spawners++;
            types[c] = t;
        }
        if (spawners == 0) {
            for (int c = 0; c < n; c++) {
                if (types[c] == RoomType.ROOM || types[c] == RoomType.CORRIDOR) {
                    types[c] = RoomType.SPAWNER;
                    break;
                }
            }
        }

        List<Cell> cells = new ArrayList<>(n);
        for (int c = 0; c < n; c++) {
            long cs = Hash.of(h, 100 + c);
            cells.add(new Cell(c / cellsZ, c % cellsZ, types[c], open[c], cs, features(types[c], tier, cs)));
        }
        long id = Hash.of(h, 3);
        return new Dungeon(id, rx, rz, ocx * 16, ocz * 16, floorY, cellsX, cellsZ, List.copyOf(cells), entrance, boss,
                deep ? Dungeon.Theme.DEEP : Dungeon.Theme.CRYPT, tier, Names.dungeon(id, deep),
                Hash.unit(Hash.of(h, 4)) < cfg.dungeonSurfaceEntranceChance);
    }

    private int tier(int floorY, int x, int z) {
        int t = floorY >= 0 ? 1 : floorY >= -20 ? 2 : 3;
        t += (int) (Math.hypot(x, z) / 1500);
        return Math.max(1, Math.min(5, t));
    }

    private List<Feature> features(RoomType t, int tier, long cs) {
        SplittableRandom r = new SplittableRandom(cs);
        List<Feature> f = new ArrayList<>(4);
        switch (t) {
            case SPAWNER -> {
                f.add(new Feature(FeatureType.SPAWNER, 3, 0, 3, mob(tier, r)));
                if (r.nextDouble() < 0.4) f.add(new Feature(FeatureType.CHEST, 1, 0, 6, normalLoot(tier)));
            }
            case TREASURE -> {
                f.add(new Feature(FeatureType.CHEST, 1, 0, 1, treasureLoot(tier)));
                f.add(new Feature(FeatureType.CHEST, 6, 0, 6, normalLoot(tier)));
            }
            case BOSS -> {
                f.add(new Feature(FeatureType.BOSS_SPAWN, 3, 1, 3, ""));
                f.add(new Feature(FeatureType.CHEST, 1, 0, 6, bossLoot(tier)));
                f.add(new Feature(FeatureType.CHEST, 6, 0, 6, treasureLoot(tier)));
                if (cfg.dungeonBossSpawners) {
                    String m = tier >= 5 ? "wither_skeleton" : tier >= 3 ? "skeleton" : "zombie";
                    f.add(new Feature(FeatureType.SPAWNER, 1, 0, 1, m));
                    f.add(new Feature(FeatureType.SPAWNER, 6, 0, 1, m));
                }
            }
            case ROOM -> {
                if (r.nextDouble() < 0.25) f.add(new Feature(FeatureType.CHEST, 6, 0, 1, normalLoot(tier)));
            }
            default -> { }
        }
        return List.copyOf(f);
    }

    private static String mob(int tier, SplittableRandom r) {
        String[][] byTier = {
                {"zombie", "spider"},
                {"zombie", "skeleton", "spider"},
                {"skeleton", "cave_spider", "zombie", "husk"},
                {"skeleton", "cave_spider", "stray"},
                {"stray", "cave_spider", "witch", "skeleton"},
        };
        String[] opts = byTier[tier - 1];
        return opts[r.nextInt(opts.length)];
    }

    private static String normalLoot(int tier) {
        return tier <= 2 ? "SIMPLE_DUNGEON" : tier == 3 ? "ABANDONED_MINESHAFT" : "STRONGHOLD_CORRIDOR";
    }

    private static String treasureLoot(int tier) {
        return switch (tier) {
            case 1 -> "SIMPLE_DUNGEON";
            case 2 -> "ABANDONED_MINESHAFT";
            case 3 -> "STRONGHOLD_CORRIDOR";
            case 4 -> "STRONGHOLD_CROSSING";
            default -> "ANCIENT_CITY";
        };
    }

    private static String bossLoot(int tier) {
        return switch (tier) {
            case 1, 2 -> "BURIED_TREASURE";
            case 3 -> "STRONGHOLD_CROSSING";
            case 4 -> "TRIAL_CHAMBERS_REWARD";
            default -> "ANCIENT_CITY";
        };
    }

    private static int range(SplittableRandom r, int min, int max) {
        return max <= min ? min : min + r.nextInt(max - min + 1);
    }

    // ------------------------------------------------------------------ queries

    public List<Dungeon> dungeonsTouchingChunk(int cx, int cz) {
        int rx = Math.floorDiv(cx, cfg.dungeonRegion), rz = Math.floorDiv(cz, cfg.dungeonRegion);
        List<Dungeon> out = new ArrayList<>(1);
        for (int x = rx - 1; x <= rx; x++) {
            for (int z = rz - 1; z <= rz; z++) {
                Dungeon d = dungeonInRegion(x, z);
                if (d != null && d.intersectsChunk(cx, cz)) out.add(d);
            }
        }
        return out;
    }

    public Dungeon dungeonAt(int x, int y, int z) {
        for (Dungeon d : dungeonsTouchingChunk(x >> 4, z >> 4)) if (d.contains(x, y, z)) return d;
        return null;
    }

    public List<Dungeon> dungeonsWithin(int x, int z, int radius) {
        int R = cfg.dungeonRegion * 16;
        int rx0 = Math.floorDiv(x - radius, R) - 1, rx1 = Math.floorDiv(x + radius, R);
        int rz0 = Math.floorDiv(z - radius, R) - 1, rz1 = Math.floorDiv(z + radius, R);
        List<Dungeon> out = new ArrayList<>();
        for (int rx = rx0; rx <= rx1; rx++) {
            for (int rz = rz0; rz <= rz1; rz++) {
                Dungeon d = dungeonInRegion(rx, rz);
                if (d != null && Math.hypot(d.centerX() - x, d.centerZ() - z) <= radius) out.add(d);
            }
        }
        return out;
    }

    public Dungeon nearest(int x, int z, int maxRings, Predicate<Dungeon> accept) {
        int crx = Math.floorDiv(x >> 4, cfg.dungeonRegion), crz = Math.floorDiv(z >> 4, cfg.dungeonRegion);
        Dungeon best = null;
        double bestD = Double.MAX_VALUE;
        for (int ring = 0; ring <= maxRings; ring++) {
            for (int rx = crx - ring; rx <= crx + ring; rx++) {
                for (int rz = crz - ring; rz <= crz + ring; rz++) {
                    if (Math.max(Math.abs(rx - crx), Math.abs(rz - crz)) != ring) continue;
                    Dungeon d = dungeonInRegion(rx, rz);
                    if (d == null || !accept.test(d)) continue;
                    double dd = Math.hypot(d.centerX() - x, d.centerZ() - z);
                    if (dd < bestD) {
                        bestD = dd;
                        best = d;
                    }
                }
            }
            if (best != null && bestD < ring * cfg.dungeonRegion * 16.0) break;
        }
        return best;
    }
}
