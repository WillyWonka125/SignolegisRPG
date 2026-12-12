package io.github.willywonka125.SignolegisRPG.worldgen.plan;

import io.github.willywonka125.SignolegisRPG.worldgen.config.GenConfig;
import io.github.willywonka125.SignolegisRPG.worldgen.config.SettlementType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Decides, from the seed alone, where settlements are, what their street grid looks like, and
 * where roads run between them. Thread-safe; chunk generation may call it from many threads.
 *
 * <p>The world is divided into square regions of {@code regionSize} chunks. Each region holds at
 * most one settlement, kept fully inside the region, so a chunk only ever has to look at its own
 * region to know whether it belongs to a settlement.
 *
 * <p>Streets run along chunk borders: a "V street" occupies the west edge of a chunk, an
 * "H street" the north edge. Each chunk between streets becomes a lot.
 */
public final class SettlementPlanner {

    private static final long SALT_SETTLE = 0x5E77L;
    private static final long SALT_TYPE = 0x7E9EL;
    private static final long SALT_RADIUS = 0x7AD1L;
    private static final long SALT_CX = 0xC0C0L;
    private static final long SALT_CZ = 0xC1C1L;
    private static final long SALT_EDGE = 0xED6EL;
    private static final long SALT_VLINE = 0x1111L;
    private static final long SALT_HLINE = 0x2222L;
    private static final long SALT_VSEG = 0x3333L;
    private static final long SALT_HSEG = 0x4444L;
    private static final long SALT_ROAD = 0x60ADL;

    private final long seed;
    private final GenConfig cfg;
    private final Map<Long, Optional<Settlement>> settlements = new ConcurrentHashMap<>();
    private final Map<Long, List<Road>> roads = new ConcurrentHashMap<>();

    private final VolcanoPlanner volcanoes;
    private final WorldTreePlanner worldTrees;
    private final CapitolPlanner capitols;

    public SettlementPlanner(long worldSeed, GenConfig cfg) {
        this.seed = Hash.mix(worldSeed ^ cfg.layoutSalt * 0x9E3779B97F4A7C15L);
        this.cfg = cfg;
        this.capitols = new CapitolPlanner(seed, cfg);
        this.volcanoes = new VolcanoPlanner(worldSeed, cfg, (rx, rz) -> capitols.at(rx, rz) != null);
        this.worldTrees = new WorldTreePlanner(worldSeed, cfg, (rx, rz) ->
                Hash.unit(Hash.of(seed, rx, rz, SALT_SETTLE)) >= cfg.settlementChance && volcanoes.inRegion(rx, rz) == null
                        && capitols.at(rx, rz) == null);
    }

    /** The capitols (one per direction in each middle zone ring). */
    public CapitolPlanner capitols() {
        return capitols;
    }

    /** The capitol a settlement is, or null. */
    public CapitolPlanner.Capitol capitolOf(Settlement s) {
        return s.type() == cfg.capitolType ? capitols.at(s.regionX(), s.regionZ()) : null;
    }

    /** Display name: "Ashford", "Ruins of Coldmere", "Aldmere, Capitol of the Second Zone". */
    public String name(Settlement s) {
        String base = Names.settlement(s.id(), s.type().style(), s.type().ruined());
        CapitolPlanner.Capitol c = capitolOf(s);
        return c == null ? base : CapitolPlanner.title(base, c.zone());
    }

    public GenConfig config() {
        return cfg;
    }

    /** Volcanoes take over whole settlement regions, so they're planned alongside settlements. */
    public VolcanoPlanner volcanoes() {
        return volcanoes;
    }

    /** World trees take over settlement regions that would otherwise stay empty. */
    public WorldTreePlanner worldTrees() {
        return worldTrees;
    }

    private static long key(int a, int b) {
        return ((long) a << 32) ^ (b & 0xFFFFFFFFL);
    }

    // ------------------------------------------------------------------ settlements

    public Settlement settlementInRegion(int rx, int rz) {
        return settlements.computeIfAbsent(key(rx, rz), k -> Optional.ofNullable(plan(rx, rz))).orElse(null);
    }

    private Settlement plan(int rx, int rz) {
        if (capitols.at(rx, rz) != null) return planCapitol(rx, rz);
        if (Hash.unit(Hash.of(seed, rx, rz, SALT_SETTLE)) >= cfg.settlementChance) return null;
        if (volcanoes.inRegion(rx, rz) != null) return null;
        if (worldTrees.inRegion(rx, rz) != null) return null;
        SettlementType type = cfg.pickType(Hash.unit(Hash.of(seed, rx, rz, SALT_TYPE)));
        int r = Hash.range(Hash.of(seed, rx, rz, SALT_RADIUS), type.minRadius(), type.maxRadius());
        int lo = cfg.edgeMargin + r + 1;
        int hi = cfg.regionSize - 1 - cfg.edgeMargin - r - 1;
        if (hi < lo) { // config made the region too small for this radius; shrink to fit
            r = Math.max(1, (cfg.regionSize - 2 * cfg.edgeMargin) / 2 - 2);
            lo = cfg.edgeMargin + r + 1;
            hi = Math.max(lo, cfg.regionSize - 1 - cfg.edgeMargin - r - 1);
        }
        int ccx = rx * cfg.regionSize + Hash.range(Hash.of(seed, rx, rz, SALT_CX), lo, hi);
        int ccz = rz * cfg.regionSize + Hash.range(Hash.of(seed, rx, rz, SALT_CZ), lo, hi);
        long id = Hash.of(seed, rx, rz);
        double[] edge = new double[8];
        for (int i = 0; i < 8; i++) edge[i] = 0.78 + 0.32 * Hash.unit(Hash.of(id, i, SALT_EDGE));
        return new Settlement(id, rx, rz, ccx, ccz, r, type, edge);
    }

    private Settlement planCapitol(int rx, int rz) {
        SettlementType type = cfg.capitolType;
        int r = Hash.range(Hash.of(seed, rx, rz, SALT_RADIUS), type.minRadius(), type.maxRadius());
        int lo = cfg.edgeMargin + r + 1;
        int hi = Math.max(lo, cfg.regionSize - 1 - cfg.edgeMargin - r - 1);
        int ccx = rx * cfg.regionSize + Hash.range(Hash.of(seed, rx, rz, SALT_CX), lo, hi);
        int ccz = rz * cfg.regionSize + Hash.range(Hash.of(seed, rx, rz, SALT_CZ), lo, hi);
        long id = Hash.of(seed, rx, rz);
        double[] edge = new double[8];
        // Rounder than ordinary settlements: a planned capital inside its walls.
        for (int i = 0; i < 8; i++) edge[i] = 0.9 + 0.12 * Hash.unit(Hash.of(id, i, SALT_EDGE));
        return new Settlement(id, rx, rz, ccx, ccz, r, type, edge);
    }

    public Settlement settlementContaining(int cx, int cz) {
        Settlement s = settlementInRegion(Math.floorDiv(cx, cfg.regionSize), Math.floorDiv(cz, cfg.regionSize));
        return s != null && contains(s, cx, cz) ? s : null;
    }

    /** Within the settlement's bounding square grown by {@code extra} chunks (its terrain influence). */
    public boolean near(Settlement s, int cx, int cz, int extra) {
        int reach = s.radius() + extra;
        return Math.abs(cx - s.centerCX()) <= reach && Math.abs(cz - s.centerCZ()) <= reach;
    }

    public boolean contains(Settlement s, int cx, int cz) {
        int dx = cx - s.centerCX(), dz = cz - s.centerCZ();
        int r = s.radius();
        if (Math.abs(dx) > r || Math.abs(dz) > r) return false;
        if (dz == 0) return true;                               // main east-west street
        if (dx == 0 && s.type().mainAxes() == 2) return true;  // main north-south street
        double d = Math.sqrt(dx * dx + dz * dz);
        if (d <= r * 0.6) return true;
        double a = (Math.atan2(dz, dx) / (2 * Math.PI) + 1) % 1.0 * 8;
        int i = (int) a;
        double f = a - i;
        double[] e = s.edgeFactors();
        double factor = e[i % 8] * (1 - f) + e[(i + 1) % 8] * f;
        return d <= r * factor + 0.25;
    }

    // ------------------------------------------------------------------ streets

    private final Map<Long, SettlementLayout> layouts = new ConcurrentHashMap<>();
    private static final int MAX_LAYOUTS = 64;

    /** Optional hook receiving layout planning times in nanoseconds (benchmarking). */
    public static volatile java.util.function.LongConsumer layoutTimer;

    /** The settlement's height field including its layout's level areas. */
    public SettlementField field(Settlement s, int baseY, int[] grid) {
        return SettlementField.of(s, baseY, grid, cfg).withLayout(layout(s));
    }

    /** The settlement's full street / lot / castle / wall plan (computed once, cached). */
    public SettlementLayout layout(Settlement s) {
        SettlementLayout l = layouts.get(s.id());
        if (l != null) return l;
        // Built outside computeIfAbsent: building a layout may query other settlements.
        long t = System.nanoTime();
        l = SettlementLayout.build(s, this, cfg);
        if (layoutTimer != null) layoutTimer.accept(System.nanoTime() - t);
        SettlementLayout prev = layouts.putIfAbsent(s.id(), l);
        // Bounded cache: layouts are a few hundred KB for a city and cheap to recompute (pure function).
        if (layouts.size() > MAX_LAYOUTS) {
            int drop = layouts.size() - MAX_LAYOUTS / 2;
            for (Long k : layouts.keySet()) {
                if (drop-- <= 0) break;
                if (k != s.id()) layouts.remove(k);
            }
        }
        return prev != null ? prev : l;
    }

    // ------------------------------------------------------------------ roads

    /** Roads whose bounding box touches the given chunk. */
    public List<Road> roadsNear(int cx, int cz) {
        return roadsNear(cx, cz, cfg.roadWidth + 2);
    }

    /** Roads whose bounding box comes within {@code pad} blocks of the chunk. */
    public List<Road> roadsNear(int cx, int cz, int pad) {
        if (!cfg.roadsEnabled) return List.of();
        int crx = Math.floorDiv(cx, cfg.regionSize), crz = Math.floorDiv(cz, cfg.regionSize);
        int x0 = cx * 16, z0 = cz * 16;
        List<Road> out = new ArrayList<>();
        int back = cfg.roadMaxRegionGap + 1;
        for (int rx = crx - back; rx <= crx + 1; rx++) {
            for (int rz = crz - back; rz <= crz + 1; rz++) {
                for (Road r : roadsFrom(rx, rz)) {
                    if (r.intersects(x0, z0, x0 + 15, z0 + 15, pad)) out.add(r);
                }
            }
        }
        return out;
    }

    /** Roads owned by the settlement in this region: towards the east and the south. */
    public List<Road> roadsFrom(int rx, int rz) {
        return roads.computeIfAbsent(key(rx, rz), k -> buildRoads(rx, rz));
    }

    private List<Road> buildRoads(int rx, int rz) {
        Settlement a = settlementInRegion(rx, rz);
        if (a == null || !roadAllowed(a)) return List.of();
        List<Road> list = new ArrayList<>(2);
        for (int dir = 0; dir < 2; dir++) {
            for (int gap = 1; gap <= cfg.roadMaxRegionGap; gap++) {
                int bx = dir == 0 ? rx + gap : rx, bz = dir == 0 ? rz : rz + gap;
                if (volcanoes.inRegion(bx, bz) != null || worldTrees.inRegion(bx, bz) != null) break; // no road across a volcano or tree
                Settlement b = settlementInRegion(bx, bz);
                if (b == null) continue;
                if (roadAllowed(b)) {
                    Road road = buildRoad(a, b);
                    if (!volcanoes.blocksRoad(road) && !worldTrees.blocksRoad(road)) list.add(road);
                }
                break;
            }
        }
        return List.copyOf(list);
    }

    private boolean roadAllowed(Settlement s) {
        return cfg.roadsToRuins || !s.type().ruined();
    }

    private Road buildRoad(Settlement a, Settlement b) {
        double[] ga = gate(a, b.centerBlockX(), b.centerBlockZ());
        double[] gb = gate(b, a.centerBlockX(), a.centerBlockZ());
        double stub = 24;
        List<double[]> pts = new ArrayList<>();
        pts.add(new double[]{ga[0], ga[1]});
        double[] sa = {ga[0] + ga[2] * stub, ga[1] + ga[3] * stub};
        double[] sb = {gb[0] + gb[2] * stub, gb[1] + gb[3] * stub};
        pts.add(sa);
        long h = Hash.of(a.id(), b.id(), SALT_ROAD);
        displace(pts, sa, sb, 4, h);
        pts.add(sb);
        pts.add(new double[]{gb[0], gb[1]});
        double[] xs = new double[pts.size()], zs = new double[pts.size()];
        for (int i = 0; i < pts.size(); i++) {
            xs[i] = pts.get(i)[0];
            zs[i] = pts.get(i)[1];
        }
        return Road.of(xs, zs, a.type().ruined() || b.type().ruined(), a.id(), b.id());
    }

    /** Midpoint displacement: appends interior points between p and q (exclusive). */
    private void displace(List<double[]> out, double[] p, double[] q, int depth, long h) {
        if (depth == 0) return;
        double dx = q[0] - p[0], dz = q[1] - p[1];
        double len = Math.hypot(dx, dz);
        if (len < 24) return;
        double off = (Hash.unit(h) * 2 - 1) * cfg.roadWiggle * len;
        double[] m = {(p[0] + q[0]) / 2 - dz / len * off, (p[1] + q[1]) / 2 + dx / len * off};
        displace(out, p, m, depth - 1, Hash.mix(h ^ 0xA5A5L));
        out.add(m);
        displace(out, m, q, depth - 1, Hash.mix(h ^ 0x5A5AL));
    }

    /**
     * Where a road leaves a settlement heading for (tx, tz): the end of a main street.
     *
     * @return {x, z, outwardDirX, outwardDirZ}
     */
    public double[] gate(Settlement s, double tx, double tz) {
        double dx = tx - s.centerBlockX(), dz = tz - s.centerBlockZ();
        double len = Math.max(1e-9, Math.hypot(dx, dz));
        SettlementLayout.Gate best = null;
        double bestDot = -2;
        for (SettlementLayout.Gate g : layout(s).gates) {
            double dot = (g.dirX() * dx + g.dirZ() * dz) / len;
            if (dot > bestDot) {
                bestDot = dot;
                best = g;
            }
        }
        if (best == null) return new double[]{s.centerBlockX(), s.centerBlockZ(), dx / len, dz / len};
        return new double[]{best.x(), best.z(), best.dirX(), best.dirZ()};
    }

    // ------------------------------------------------------------------ search

    /** Nearest settlement centre to a block position, optionally filtered by type name. */
    public Settlement nearest(int blockX, int blockZ, String typeName, int maxRings) {
        return nearest(blockX, blockZ, typeName, maxRings, s -> true);
    }

    /** Nearest settlement centre accepted by {@code accept}. */
    public Settlement nearest(int blockX, int blockZ, String typeName, int maxRings,
                              java.util.function.Predicate<Settlement> accept) {
        if ("capitol".equalsIgnoreCase(typeName)) { // few and far apart: check them all
            Settlement best = null;
            double bestD = Double.MAX_VALUE;
            for (CapitolPlanner.Capitol c : capitols.all()) {
                Settlement s = settlementInRegion(c.regionX(), c.regionZ());
                if (s == null || !accept.test(s)) continue;
                double d = Math.hypot(s.centerBlockX() - blockX, s.centerBlockZ() - blockZ);
                if (d < bestD) {
                    bestD = d;
                    best = s;
                }
            }
            return best;
        }
        int crx = Math.floorDiv(Math.floorDiv(blockX, 16), cfg.regionSize);
        int crz = Math.floorDiv(Math.floorDiv(blockZ, 16), cfg.regionSize);
        Settlement best = null;
        double bestD = Double.MAX_VALUE;
        for (int ring = 0; ring <= maxRings; ring++) {
            for (int rx = crx - ring; rx <= crx + ring; rx++) {
                for (int rz = crz - ring; rz <= crz + ring; rz++) {
                    if (Math.max(Math.abs(rx - crx), Math.abs(rz - crz)) != ring) continue;
                    Settlement s = settlementInRegion(rx, rz);
                    if (s == null) continue;
                    if (typeName != null && !s.type().name().equalsIgnoreCase(typeName)) continue;
                    if (!accept.test(s)) continue;
                    double d = Math.hypot(s.centerBlockX() - blockX, s.centerBlockZ() - blockZ);
                    if (d < bestD) {
                        bestD = d;
                        best = s;
                    }
                }
            }
            // Anything in a further ring is at least (ring) regions away.
            if (best != null && bestD < ring * cfg.regionSize * 16.0) break;
        }
        return best;
    }
}
