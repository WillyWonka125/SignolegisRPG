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
 * Plans countryside sites from the seed: one optional site per grid cell (farmsteads, windmills,
 * cottages, wizard's towers, shrines, ...) plus roadside inns spaced along the roads between
 * settlements. Every site occupies one chunk (farmsteads also claim a few neighbouring chunks as
 * fields). Sites never overlap settlements (including their terrain blend), roads, dungeon
 * entrances or each other. Thread-safe.
 */
public final class CountrysidePlanner {

    /** Field chunk kinds around a farmstead. */
    public static final int CROPS = 0, PASTURE = 1, BARN = 2;

    /**
     * @param roadX  for inns: the nearby road point the inn faces (block coords), else NaN
     * @param fields for farmsteads: {cx, cz, kind} of each field chunk
     */
    public record Site(long id, String type, int cx, int cz, String name, double roadX, double roadZ, List<int[]> fields) {
        public int centerX() {
            return cx * 16 + 8;
        }

        public int centerZ() {
            return cz * 16 + 8;
        }
    }

    public record FieldRef(Site site, int kind) {}

    private final long seed;
    private final GenConfig cfg;
    private final SettlementPlanner settlements;
    private final DungeonPlanner dungeons;
    private final Map<Long, Optional<Site>> cells = new ConcurrentHashMap<>();
    private final Map<Long, List<Site>> innsByRoad = new ConcurrentHashMap<>();

    public CountrysidePlanner(long worldSeed, GenConfig cfg, SettlementPlanner settlements, DungeonPlanner dungeons) {
        this.seed = Hash.mix(worldSeed ^ 0xC0B7L ^ cfg.layoutSalt * 0x9E3779B97F4A7C15L);
        this.cfg = cfg;
        this.settlements = settlements;
        this.dungeons = dungeons;
    }

    public GenConfig config() {
        return cfg;
    }

    private static long key(int a, int b) {
        return ((long) a << 32) ^ (b & 0xFFFFFFFFL);
    }

    // ------------------------------------------------------------------ exclusion

    /** Chunk is part of a settlement's terrain influence (plus a little extra room). */
    private boolean nearSettlement(int cx, int cz) {
        int extra = cfg.blendChunks() + 2;
        int crx = Math.floorDiv(cx, cfg.regionSize), crz = Math.floorDiv(cz, cfg.regionSize);
        for (int rx = crx - 1; rx <= crx + 1; rx++) {
            for (int rz = crz - 1; rz <= crz + 1; rz++) {
                Settlement s = settlements.settlementInRegion(rx, rz);
                if (s != null && settlements.near(s, cx, cz, extra)) return true;
            }
        }
        return false;
    }

    private boolean roadThrough(int cx, int cz) {
        double px = cx * 16 + 8, pz = cz * 16 + 8;
        double[] out = new double[4];
        for (Road r : settlements.roadsNear(cx, cz)) {
            r.nearest(px, pz, out);
            if (out[0] < 13 + cfg.roadWidth / 2.0) return true;
        }
        return false;
    }

    private boolean dungeonEntrance(int cx, int cz) {
        for (Dungeon d : dungeons.dungeonsTouchingChunk(cx, cz)) {
            if (!d.surfaceEntrance()) continue;
            Dungeon.Cell e = d.cells().get(d.entrance());
            if (d.cellMinX(e) >> 4 == cx && d.cellMinZ(e) >> 4 == cz) return true;
        }
        return false;
    }

    private boolean blocked(int cx, int cz) {
        return nearSettlement(cx, cz) || settlements.volcanoes().affecting(cx, cz) != null
                || settlements.worldTrees().affecting(cx, cz) != null || roadThrough(cx, cz)
                || dungeonEntrance(cx, cz) || innInChunk(cx, cz) != null;
    }

    // ------------------------------------------------------------------ grid sites

    /** Cheap pre-check: the type the cell would hold, ignoring exclusions (null = empty cell). */
    private String peekType(int gx, int gz) {
        if (!cfg.countrysideEnabled) return null;
        long h = Hash.of(seed, gx, gz);
        if (Hash.unit(Hash.of(h, 1)) >= cfg.countrysideDensity) return null;
        return cfg.pickCountryside(Hash.unit(Hash.of(h, 2)));
    }

    public Site cellSite(int gx, int gz) {
        return cells.computeIfAbsent(key(gx, gz), k -> Optional.ofNullable(planCell(gx, gz))).orElse(null);
    }

    private Site planCell(int gx, int gz) {
        String type = peekType(gx, gz);
        if (type == null) return null;
        long h = Hash.of(seed, gx, gz);
        int C = cfg.countrysideCell;
        int cx = gx * C + Hash.range(Hash.of(h, 3), 1, C - 2);
        int cz = gz * C + Hash.range(Hash.of(h, 4), 1, C - 2);
        if (blocked(cx, cz)) return null;
        long id = Hash.of(h, 5);
        List<int[]> fields = List.of();
        if (type.equals("farmstead")) {
            SplittableRandom r = new SplittableRandom(Hash.of(h, 6));
            List<int[]> nb = new ArrayList<>(8);
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) if (dx != 0 || dz != 0) nb.add(new int[]{cx + dx, cz + dz});
            for (int i = nb.size() - 1; i > 0; i--) {
                int j = r.nextInt(i + 1);
                int[] t = nb.get(i);
                nb.set(i, nb.get(j));
                nb.set(j, t);
            }
            int want = 2 + r.nextInt(3);
            List<int[]> f = new ArrayList<>(want);
            boolean barn = false;
            for (int[] c : nb) {
                if (f.size() >= want) break;
                if (blocked(c[0], c[1])) continue;
                int kind = !barn && r.nextDouble() < 0.35 ? BARN : r.nextDouble() < 0.65 ? CROPS : PASTURE;
                if (kind == BARN) barn = true;
                f.add(new int[]{c[0], c[1], kind});
            }
            fields = List.copyOf(f);
        }
        return new Site(id, type, cx, cz, Names.countryside(type, id), Double.NaN, Double.NaN, fields);
    }

    // ------------------------------------------------------------------ roadside inns

    private static double[] pointAt(Road r, double t) {
        double[] xs = r.xs(), zs = r.zs(), cum = r.cumLen();
        for (int i = 0; i + 1 < xs.length; i++) {
            if (t <= cum[i + 1] || i + 2 == xs.length) {
                double seg = cum[i + 1] - cum[i];
                double f = seg == 0 ? 0 : Math.max(0, Math.min(1, (t - cum[i]) / seg));
                double dx = xs[i + 1] - xs[i], dz = zs[i + 1] - zs[i];
                double len = Math.max(1e-9, Math.hypot(dx, dz));
                return new double[]{xs[i] + dx * f, zs[i] + dz * f, dx / len, dz / len};
            }
        }
        return new double[]{xs[xs.length - 1], zs[zs.length - 1], 1, 0};
    }

    /**
     * Inns along a road that actually get built: when two roads plan an inn in the same chunk
     * (e.g. roads leaving the same gate), only the one with the lowest id is kept.
     */
    public List<Site> inns(Road r) {
        return roadInns(r).stream().filter(this::activeInn).toList();
    }

    private boolean activeInn(Site s) {
        Site w = innInChunk(s.cx(), s.cz());
        return w != null && w.id() == s.id();
    }

    /** All planned inn spots along a road, before resolving chunk collisions. */
    private List<Site> roadInns(Road r) {
        if (!cfg.countrysideEnabled || !cfg.roadsideInns) return List.of();
        long k = r.fromId() * 31 ^ r.toId();
        return innsByRoad.computeIfAbsent(k, kk -> planInns(r));
    }

    private List<Site> planInns(Road r) {
        double len = r.cumLen()[r.cumLen().length - 1];
        long h = Hash.of(seed, r.fromId(), r.toId());
        List<Site> out = new ArrayList<>();
        int i = 0;
        for (double t = 100 + Hash.unit(Hash.of(h, 1)) * cfg.innSpacing * 0.5; t < len - 100; t += cfg.innSpacing, i++) {
            long hi = Hash.of(h, 10 + i);
            if (Hash.unit(hi) >= cfg.innChance) continue;
            double[] p = pointAt(r, t);
            double side = Hash.unit(Hash.of(hi, 1)) < 0.5 ? -1 : 1;
            int sx = (int) Math.floor(p[0] - p[3] * 11 * side), sz = (int) Math.floor(p[1] + p[2] * 11 * side);
            int cx = sx >> 4, cz = sz >> 4;
            if (nearSettlement(cx, cz) || dungeonEntrance(cx, cz) || settlements.volcanoes().affecting(cx, cz) != null
                    || settlements.worldTrees().affecting(cx, cz) != null) continue;
            long id = Hash.of(hi, 2);
            out.add(new Site(id, "inn", cx, cz, Names.inn(id), p[0], p[1], List.of()));
        }
        return List.copyOf(out);
    }

    /** The inn built in this chunk (lowest id among colliding plans), or null. */
    private Site innInChunk(int cx, int cz) {
        Site best = null;
        for (Road r : settlements.roadsNear(cx, cz, 40)) {
            for (Site s : roadInns(r)) {
                if (s.cx() == cx && s.cz() == cz && (best == null || s.id() < best.id())) best = s;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ chunk queries

    /** Sites whose main chunk is this chunk (at most one in practice). */
    public List<Site> sitesInChunk(int cx, int cz) {
        if (!cfg.countrysideEnabled) return List.of();
        List<Site> out = new ArrayList<>(1);
        Site inn = innInChunk(cx, cz);
        if (inn != null) out.add(inn);
        int C = cfg.countrysideCell;
        Site s = cellSite(Math.floorDiv(cx, C), Math.floorDiv(cz, C));
        if (s != null && s.cx() == cx && s.cz() == cz) out.add(s);
        return out;
    }

    /** Farm field claimed by a farmstead, if this chunk is one. */
    public FieldRef fieldAt(int cx, int cz) {
        if (!cfg.countrysideEnabled) return null;
        int C = cfg.countrysideCell;
        Site s = cellSite(Math.floorDiv(cx, C), Math.floorDiv(cz, C));
        if (s == null) return null;
        for (int[] f : s.fields()) if (f[0] == cx && f[1] == cz) return new FieldRef(s, f[2]);
        return null;
    }

    // ------------------------------------------------------------------ search

    /** Sites (grid sites and inns) whose centre is within {@code radius} blocks. */
    public List<Site> sitesNear(int x, int z, int radius) {
        List<Site> out = new ArrayList<>();
        if (!cfg.countrysideEnabled) return out;
        int C = cfg.countrysideCell * 16;
        for (int gx = Math.floorDiv(x - radius, C); gx <= Math.floorDiv(x + radius, C); gx++) {
            for (int gz = Math.floorDiv(z - radius, C); gz <= Math.floorDiv(z + radius, C); gz++) {
                Site s = cellSite(gx, gz);
                if (s != null && Math.hypot(s.centerX() - x, s.centerZ() - z) <= radius) out.add(s);
            }
        }
        java.util.Set<Long> seen = new java.util.HashSet<>();
        for (Site s : innsWithin(x, z, radius)) if (seen.add(s.id())) out.add(s);
        return out;
    }

    private List<Site> innsWithin(int x, int z, int radius) {
        List<Site> out = new ArrayList<>();
        if (!cfg.roadsideInns) return out;
        int R = cfg.regionSize * 16;
        int gap = cfg.roadMaxRegionGap + 1;
        for (int rx = Math.floorDiv(x - radius, R) - gap; rx <= Math.floorDiv(x + radius, R); rx++) {
            for (int rz = Math.floorDiv(z - radius, R) - gap; rz <= Math.floorDiv(z + radius, R); rz++) {
                for (Road r : settlements.roadsFrom(rx, rz)) {
                    for (Site s : inns(r)) {
                        if (Math.hypot(s.centerX() - x, s.centerZ() - z) <= radius) out.add(s);
                    }
                }
            }
        }
        return out;
    }

    /** Nearest site of a type (or any type when null) accepted by the filter, within maxBlocks. */
    public Site nearest(int x, int z, String type, int maxBlocks, Predicate<Site> accept) {
        if (!cfg.countrysideEnabled) return null;
        Site best = null;
        double bestD = Double.MAX_VALUE;
        if (type == null || type.equals("inn")) {
            int R = cfg.regionSize * 16;
            for (int radius = R; radius <= maxBlocks + R; radius += R) {
                for (Site s : innsWithin(x, z, radius)) {
                    double d = Math.hypot(s.centerX() - x, s.centerZ() - z);
                    if (d < bestD && accept.test(s)) {
                        bestD = d;
                        best = s;
                    }
                }
                if (best != null && bestD <= radius) break;
            }
            if (type != null) return best;
        }
        int C = cfg.countrysideCell;
        int gx0 = Math.floorDiv(x >> 4, C), gz0 = Math.floorDiv(z >> 4, C);
        int maxRings = maxBlocks / (C * 16) + 1;
        for (int ring = 0; ring <= maxRings; ring++) {
            for (int gx = gx0 - ring; gx <= gx0 + ring; gx++) {
                for (int gz = gz0 - ring; gz <= gz0 + ring; gz++) {
                    if (Math.max(Math.abs(gx - gx0), Math.abs(gz - gz0)) != ring) continue;
                    String t = peekType(gx, gz);
                    if (t == null || (type != null && !t.equals(type))) continue;
                    Site s = cellSite(gx, gz);
                    if (s == null) continue;
                    double d = Math.hypot(s.centerX() - x, s.centerZ() - z);
                    if (d < bestD && accept.test(s)) {
                        bestD = d;
                        best = s;
                    }
                }
            }
            if (best != null && bestD < (ring - 1) * C * 16.0) break;
        }
        return best;
    }

    /** Find a site by id near a point (ids from this planner are stable). */
    public Site find(long id, int nearX, int nearZ, int radius) {
        for (Site s : sitesNear(nearX, nearZ, radius)) if (s.id() == id) return s;
        return null;
    }
}
