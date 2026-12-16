package io.github.willywonka125.SignolegisRPG.worldgen.plan;

import io.github.willywonka125.SignolegisRPG.worldgen.config.GenConfig;
import io.github.willywonka125.SignolegisRPG.worldgen.config.Style;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * The full plan of one settlement, derived from the seed only: an organic street network (main
 * streets radiating to gates, ring roads, branching lanes), a market square, building lots facing
 * the streets, and for cities a central castle and curtain wall (towns may get a palisade).
 *
 * <p>Lots may straddle chunk borders: every chunk renders its part of every lot touching it, using
 * only this plan and the settlement's height field, so all parts agree.
 */
public final class SettlementLayout {

    public enum Prog { HOUSE, ROW, TOWNHOUSE, APARTMENT, SHOP, INN, LIBRARY, MARKET, BLACKSMITH, BARN, WAREHOUSE,
        TOWER, FARM, CHURCH, GARDEN, FIELD,
        /** House variants: low thatch-like cottage, showy half-timbered house, house with a workshop. */
        COTTAGE, HALF_TIMBERED, WORKSHOP_HOUSE,
        MANOR, CATHEDRAL, BAKERY, STABLE, GUARDHOUSE, APOTHECARY,
        /** Waterfront fishery with a pier; built as one only where the survey found water nearby. */
        DOCK,
        /** A building defined by a buildings/*.yml file; the lot's {@code bid} says which. */
        CUSTOM;

        /** Homes: the buildings that get a recognisable house feature (red door, flower boxes...). */
        public boolean isHome() {
            return switch (this) {
                case HOUSE, ROW, TOWNHOUSE, COTTAGE, HALF_TIMBERED, WORKSHOP_HOUSE, MANOR -> true;
                default -> false;
            };
        }
    }

    /**
     * Kinds of planting on open ground. {@code reach} is how far the plant may spread from its
     * spot (crown radius): big trees 5, trees 2, bushes 1, the rest stay on their block.
     */
    public enum GreenKind {
        BIG_TREE(5), TREE(2), TALL_TREE(2), BUSH(1), SHRUB(0), FLOWER(0);

        public final int reach;

        GreenKind(int reach) {
            this.reach = reach;
        }
    }

    /** A tree, bush or flower on open ground. */
    public record Green(long id, GreenKind kind, int x, int z) {}

    /** Where a villager out walking stands when the chunk generates. */
    public record Walker(int x, int z, boolean child) {}

    /** Facings (front faces the street). */
    public static final int NORTH = 0, SOUTH = 1, EAST = 2, WEST = 3;

    public record Street(double[] xs, double[] zs, double[] cum, double width, boolean main,
                         int minX, int minZ, int maxX, int maxZ) {

        static Street of(List<double[]> pts, double width, boolean main) {
            double[] xs = new double[pts.size()], zs = new double[pts.size()], cum = new double[pts.size()];
            double x0 = Double.MAX_VALUE, z0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, z1 = -Double.MAX_VALUE;
            for (int i = 0; i < pts.size(); i++) {
                xs[i] = pts.get(i)[0];
                zs[i] = pts.get(i)[1];
                if (i > 0) cum[i] = cum[i - 1] + Math.hypot(xs[i] - xs[i - 1], zs[i] - zs[i - 1]);
                x0 = Math.min(x0, xs[i]);
                z0 = Math.min(z0, zs[i]);
                x1 = Math.max(x1, xs[i]);
                z1 = Math.max(z1, zs[i]);
            }
            int pad = (int) Math.ceil(width) + 1;
            return new Street(xs, zs, cum, width, main, (int) x0 - pad, (int) z0 - pad, (int) x1 + pad, (int) z1 + pad);
        }

        public double length() {
            return cum[cum.length - 1];
        }

        /** @return {x, z, dirX, dirZ} at distance t along the street */
        public double[] at(double t) {
            for (int i = 0; i + 1 < xs.length; i++) {
                if (t <= cum[i + 1] || i + 2 == xs.length) {
                    double seg = cum[i + 1] - cum[i];
                    double f = seg == 0 ? 0 : Math.max(0, Math.min(1, (t - cum[i]) / seg));
                    double dx = xs[i + 1] - xs[i], dz = zs[i + 1] - zs[i], len = Math.max(1e-9, Math.hypot(dx, dz));
                    return new double[]{xs[i] + dx * f, zs[i] + dz * f, dx / len, dz / len};
                }
            }
            return new double[]{xs[0], zs[0], 1, 0};
        }

        /** out = {distance, distance along, dirX, dirZ} to the nearest point. */
        public void nearest(double px, double pz, double[] out) {
            double best2 = Double.MAX_VALUE;
            int bi = 0;
            double bt = 0;
            for (int i = 0; i + 1 < xs.length; i++) {
                double ax = xs[i], az = zs[i], dx = xs[i + 1] - ax, dz = zs[i + 1] - az;
                double len2 = dx * dx + dz * dz;
                double t = len2 == 0 ? 0 : ((px - ax) * dx + (pz - az) * dz) / len2;
                t = t < 0 ? 0 : t > 1 ? 1 : t;
                double ex = px - (ax + t * dx), ez = pz - (az + t * dz);
                double d2 = ex * ex + ez * ez; // squared: no sqrt in the loop
                if (d2 < best2) {
                    best2 = d2;
                    bi = i;
                    bt = t;
                }
            }
            double dx = xs[bi + 1] - xs[bi], dz = zs[bi + 1] - zs[bi], len = Math.sqrt(dx * dx + dz * dz);
            out[0] = Math.sqrt(best2);
            out[1] = cum[bi] + bt * len;
            out[2] = len == 0 ? 1 : dx / len;
            out[3] = len == 0 ? 0 : dz / len;
        }

        public boolean touches(int x0, int z0, int x1, int z1) {
            return maxX >= x0 && minX <= x1 && maxZ >= z0 && minZ <= z1;
        }
    }

    /**
     * A building lot: the wall rectangle (inclusive world coords) and the side facing the street.
     *
     * @param terraced built wall-to-wall with neighbours: no side eaves
     * @param distFrac distance from the centre as a fraction of the settlement radius
     */
    public record Lot(long id, Prog prog, int x0, int z0, int x1, int z1, int facing, boolean terraced, double distFrac,
                      String bid) {
        public Lot(long id, Prog prog, int x0, int z0, int x1, int z1, int facing, boolean terraced, double distFrac) {
            this(id, prog, x0, z0, x1, z1, facing, terraced, distFrac, null);
        }

        public int centerX() {
            return (x0 + x1) / 2;
        }

        public int centerZ() {
            return (z0 + z1) / 2;
        }

        /** Width along the front and depth, given the facing. */
        public int w() {
            return facing == NORTH || facing == SOUTH ? x1 - x0 + 1 : z1 - z0 + 1;
        }

        public int d() {
            return facing == NORTH || facing == SOUTH ? z1 - z0 + 1 : x1 - x0 + 1;
        }

        /** The doorstep (one block in front of the middle of the front wall). */
        public int[] doorstep() {
            return switch (facing) {
                case NORTH -> new int[]{x0 + w() / 2, z0 - 1};
                case SOUTH -> new int[]{x1 - w() / 2, z1 + 1};
                case WEST -> new int[]{x0 - 1, z1 - w() / 2};
                default -> new int[]{x1 + 1, z0 + w() / 2};
            };
        }
    }

    public record Plaza(int x, int z, int radius) {}

    /** Castle curtain wall rectangle; the gate faces {@code gateFacing}. A capitol's is a palace. */
    public record Castle(int x0, int z0, int x1, int z1, int gateFacing, boolean palace) {
        public int centerX() {
            return (x0 + x1) / 2;
        }

        public int centerZ() {
            return (z0 + z1) / 2;
        }
    }

    /** A gate where a street leaves (outward direction). */
    public record Gate(double x, double z, double dirX, double dirZ) {}

    /**
     * Town wall: closed polygon, tower centres, gates (on the polygon).
     *
     * @param stone stone curtain wall (cities) or wooden palisade (towns)
     */
    public record Wall(boolean stone, double[] xs, double[] zs, List<double[]> towers, List<Gate> gates,
                       int minX, int minZ, int maxX, int maxZ) {

        /** Distance from a point to the wall line, and whether the point is outside it. */
        public double distance(double px, double pz) {
            double best2 = Double.MAX_VALUE;
            int n = xs.length;
            for (int i = 0; i < n; i++) {
                int j = i + 1 == n ? 0 : i + 1;
                double ax = xs[i], az = zs[i], dx = xs[j] - ax, dz = zs[j] - az;
                double len2 = dx * dx + dz * dz;
                double t = len2 == 0 ? 0 : ((px - ax) * dx + (pz - az) * dz) / len2;
                t = t < 0 ? 0 : t > 1 ? 1 : t;
                double ex = px - (ax + t * dx), ez = pz - (az + t * dz);
                double d2 = ex * ex + ez * ez;
                if (d2 < best2) best2 = d2;
            }
            return Math.sqrt(best2);
        }

        public boolean inside(double px, double pz) {
            boolean in = false;
            int n = xs.length;
            for (int i = 0, j = n - 1; i < n; j = i++) {
                if ((zs[i] > pz) != (zs[j] > pz) && px < (xs[j] - xs[i]) * (pz - zs[i]) / (zs[j] - zs[i]) + xs[i]) in = !in;
            }
            return in;
        }
    }

    public final Settlement settlement;
    public final List<Street> streets;
    public final List<Lot> lots;
    public final Plaza plaza;
    public final Castle castle;
    public final Wall wall;
    public final List<Gate> gates;
    public final List<Green> greenery;
    public final List<Walker> walkers;
    private final Map<Long, int[]> lotsByChunk;
    private final Map<Long, int[]> greenByChunk;
    private final Map<Long, int[]> walkersByChunk;

    private SettlementLayout(Settlement s, List<Street> streets, List<Lot> lots, Plaza plaza, Castle castle, Wall wall,
                             List<Gate> gates, List<Green> greenery, List<Walker> walkers) {
        this.settlement = s;
        this.streets = List.copyOf(streets);
        this.lots = List.copyOf(lots);
        this.plaza = plaza;
        this.castle = castle;
        this.wall = wall;
        this.gates = List.copyOf(gates);
        this.greenery = List.copyOf(greenery);
        this.walkers = List.copyOf(walkers);
        Map<Long, List<Integer>> idx = new HashMap<>();
        for (int i = 0; i < lots.size(); i++) {
            Lot l = lots.get(i);
            addToIndex(idx, i, l.x0() - 3, l.z0() - 3, l.x1() + 3, l.z1() + 3);
        }
        this.lotsByChunk = freeze(idx);
        idx = new HashMap<>();
        for (int i = 0; i < greenery.size(); i++) {
            Green g = greenery.get(i);
            int r = g.kind().reach;
            addToIndex(idx, i, g.x() - r, g.z() - r, g.x() + r, g.z() + r);
        }
        this.greenByChunk = freeze(idx);
        idx = new HashMap<>();
        for (int i = 0; i < walkers.size(); i++) addToIndex(idx, i, walkers.get(i).x(), walkers.get(i).z(), walkers.get(i).x(), walkers.get(i).z());
        this.walkersByChunk = freeze(idx);
    }

    private static void addToIndex(Map<Long, List<Integer>> idx, int i, int x0, int z0, int x1, int z1) {
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++)
            for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) idx.computeIfAbsent(key(cx, cz), k -> new ArrayList<>()).add(i);
    }

    private static Map<Long, int[]> freeze(Map<Long, List<Integer>> idx) {
        Map<Long, int[]> m = new HashMap<>();
        idx.forEach((k, v) -> m.put(k, v.stream().mapToInt(Integer::intValue).toArray()));
        return m;
    }

    private static long key(int a, int b) {
        return ((long) a << 32) ^ (b & 0xFFFFFFFFL);
    }

    private static <T> List<T> pick(Map<Long, int[]> index, List<T> all, int cx, int cz) {
        int[] ids = index.get(key(cx, cz));
        if (ids == null) return List.of();
        List<T> out = new ArrayList<>(ids.length);
        for (int i : ids) out.add(all.get(i));
        return out;
    }

    /** Lots whose footprint (plus roof/doorstep room) touches the chunk. */
    public List<Lot> lotsTouching(int cx, int cz) {
        return pick(lotsByChunk, lots, cx, cz);
    }

    /** Trees, bushes and flowers whose crown touches the chunk. */
    public List<Green> greeneryTouching(int cx, int cz) {
        return pick(greenByChunk, greenery, cx, cz);
    }

    /** Villagers out walking whose spot is in the chunk. */
    public List<Walker> walkersIn(int cx, int cz) {
        return pick(walkersByChunk, walkers, cx, cz);
    }

    public List<Street> streetsTouching(int cx, int cz) {
        int x0 = cx << 4, z0 = cz << 4;
        List<Street> out = new ArrayList<>();
        for (Street s : streets) if (s.touches(x0, z0, x0 + 15, z0 + 15)) out.add(s);
        return out;
    }

    // ================================================================== generation

    public static SettlementLayout build(Settlement s, SettlementPlanner p, GenConfig cfg) {
        return new Builder(s, p, cfg).run();
    }

    private static final class Builder {
        static final byte FREE = 0, STREET = 1, BUILDING = 2, OUTSIDE = 3, PLAZA = 4, CASTLE = 5, WALL = 6, MARGIN = 7, GARDEN = 8,
                PATH = 9, GREEN = 10;
        final List<Green> greenery = new ArrayList<>();
        final List<Walker> walkers = new ArrayList<>();

        final Settlement s;
        final SettlementPlanner p;
        final GenConfig cfg;
        final Style style;
        final SplittableRandom r;
        final int minX, minZ, W, H;
        final byte[] occ;
        final double cx, cz;
        final int radiusBlocks;
        final List<Street> streets = new ArrayList<>();
        final List<Lot> lots = new ArrayList<>();
        final List<Gate> gates = new ArrayList<>();
        Plaza plaza;
        Castle castle;
        Wall wall;
        boolean hasInn;
        /** Building id for the next committed CUSTOM lot. */
        String pendingBid;
        final java.util.Map<String, Integer> customCounts = new java.util.HashMap<>();
        int lotSeq;
        final boolean capitol;
        /** Manors still to place: 2-3 in a capitol, one (rarely two) in a city, usually one in a town. */
        int manorsLeft;

        Builder(Settlement s, SettlementPlanner p, GenConfig cfg) {
            this.s = s;
            this.p = p;
            this.cfg = cfg;
            this.style = s.type().style();
            this.r = new SplittableRandom(Hash.of(s.id(), 0x1A70L));
            this.capitol = s.type().name().equals("capitol");
            double mr = Hash.unit(Hash.of(s.id(), 0x3A40L));
            manorsLeft = s.type().ruined() ? 0 : capitol ? (mr < 0.5 ? 3 : 2) : switch (style) {
                case CITY -> mr < 0.15 ? 2 : 1;
                case TOWN -> mr < 0.75 ? 1 : 0;
                case VILLAGE -> 0;
            };
            int rr = s.radius();
            minX = (s.centerCX() - rr) * 16;
            minZ = (s.centerCZ() - rr) * 16;
            W = (2 * rr + 1) * 16;
            H = W;
            occ = new byte[W * H];
            cx = s.centerBlockX();
            cz = s.centerBlockZ();
            radiusBlocks = rr * 16 + 8;
            for (int ccx = s.centerCX() - rr; ccx <= s.centerCX() + rr; ccx++) {
                for (int ccz = s.centerCZ() - rr; ccz <= s.centerCZ() + rr; ccz++) {
                    if (p.contains(s, ccx, ccz)) continue;
                    for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) set(ccx * 16 + x, ccz * 16 + z, OUTSIDE);
                }
            }
        }

        byte get(int x, int z) {
            int i = x - minX, j = z - minZ;
            if (i < 0 || j < 0 || i >= W || j >= H) return OUTSIDE;
            return occ[i * H + j];
        }

        void set(int x, int z, byte v) {
            int i = x - minX, j = z - minZ;
            if (i < 0 || j < 0 || i >= W || j >= H) return;
            occ[i * H + j] = v;
        }

        boolean insideSettlement(double x, double z) {
            return p.contains(s, (int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4);
        }

        /** Edge factor of the settlement outline at an angle (same formula as SettlementPlanner.contains). */
        double factor(double angle) {
            double a = (angle / (2 * Math.PI) + 1) % 1.0 * 8;
            int i = (int) a;
            double f = a - i;
            double[] e = s.edgeFactors();
            return e[i % 8] * (1 - f) + e[(i + 1) % 8] * f;
        }

        /** Distance from the centre along an angle that is safely inside the settlement's chunks. */
        double safeRadius(double angle) {
            double rad = Math.max(0.6, factor(angle)) * s.radius() * 16 - 13;
            double dx = Math.cos(angle), dz = Math.sin(angle);
            while (rad > 20 && !insideSettlement(cx + dx * rad, cz + dz * rad)) rad -= 4;
            return Math.max(12, rad);
        }

        SettlementLayout run() {
            double size = s.radius() * 16;
            boolean city = style == Style.CITY;
            boolean walled = city || (style == Style.TOWN && !s.type().ruined()
                    && Hash.unit(Hash.of(s.id(), 0xBA11L)) < cfg.townPalisadeChance);
            walled &= cfg.townWalls && s.radius() >= 4;
            walled |= capitol; // a capitol always has its stone wall

            // Main street directions: cities are axis-aligned so the castle gate faces the square.
            // A capitol adds four diagonal avenues, each with its own gatehouse.
            int nMain = capitol ? 8 : s.type().mainAxes() == 2 ? 4 : 2;
            double rot = city ? 0 : Hash.unit(Hash.of(s.id(), 0x0707L)) * Math.PI / 2;
            double[] angles = new double[nMain];
            for (int k = 0; k < nMain; k++) {
                double base = capitol ? (k < 4 ? k * Math.PI / 2 : (k - 4) * Math.PI / 2 + Math.PI / 4) + Math.PI / 2
                        : rot + (nMain == 4 ? k * Math.PI / 2 : k * Math.PI) + Math.PI / 2;
                double jitter = (city && k == 0) ? 0 : (r.nextDouble() * 2 - 1) * Math.toRadians(capitol ? 8 : 16);
                angles[k] = base + jitter;
            }

            // Castle (cities) and market square
            int plazaR = switch (style) {
                case VILLAGE -> s.radius() <= 3 ? 5 : 7;
                case TOWN -> 9;
                case CITY -> capitol ? 13 : 11;
            };
            if (city && (cfg.cityCastle || capitol)) {
                int hs = capitol ? 24 : (int) Math.max(16, Math.min(22, size * 0.2));
                castle = new Castle((int) cx - hs, (int) cz - hs, (int) cx + hs, (int) cz + hs, SOUTH, capitol);
                for (int x = castle.x0() - 4; x <= castle.x1() + 4; x++)
                    for (int z = castle.z0() - 4; z <= castle.z1() + 4; z++) set(x, z, CASTLE);
                int pzc = castle.z1() + 4 + plazaR + 2;
                plaza = new Plaza((int) cx, pzc, plazaR);
            } else {
                plaza = new Plaza((int) cx, (int) cz, plazaR);
            }
            markCircle(plaza.x(), plaza.z(), plaza.radius() + 1, PLAZA);

            // Wall polygon
            double[] wallR = new double[32];
            if (walled) {
                for (int i = 0; i < 32; i++) wallR[i] = safeRadius(i * 2 * Math.PI / 32) - 7;
                double minNeeded = castle != null ? (castle.x1() - cx) * 1.5 + 24 : plazaR + 30;
                double min = Double.MAX_VALUE;
                for (double v : wallR) min = Math.min(min, v);
                if (min < minNeeded) walled = false;
            }

            // Main streets
            for (int k = 0; k < nMain; k++) {
                double a = angles[k];
                double dx = Math.cos(a), dz = Math.sin(a);
                double start;
                if (castle != null) start = k == 0 ? castle.z1() - cz + 1 : (castle.x1() - cx) * (k >= 4 ? 1.55 : 1.15) + 5;
                else start = 0;
                double end = safeRadius(a) + 6;
                double wr = walled ? wallRadiusAt(wallR, a) : -1;
                List<double[]> pts = new ArrayList<>();
                double[] p0 = {cx + dx * start, cz + dz * start};
                double straight = walled ? Math.max(start + 8, wr - 10) : Math.max(start + 8, end - 10);
                double[] p1 = {cx + dx * straight, cz + dz * straight};
                pts.add(p0);
                wiggle(pts, p0, p1, 3, city ? 0.04 : style == Style.TOWN ? 0.07 : 0.11, Hash.of(s.id(), 40 + k));
                pts.add(p1);
                pts.add(new double[]{cx + dx * end, cz + dz * end});
                double width = style == Style.VILLAGE ? cfg.sideStreetWidth : cfg.mainStreetWidth;
                addStreet(pts, width, true);
                gates.add(new Gate(cx + dx * end, cz + dz * end, dx, dz));
            }

            if (walled) buildWall(wallR, angles, city);

            // Ring roads
            if (style != Style.VILLAGE) {
                double outer = Double.MAX_VALUE;
                for (int k = 0; k < 16; k++) outer = Math.min(outer, safeRadius(k * Math.PI / 8));
                if (walled) for (double v : wallR) outer = Math.min(outer, v - 8);
                List<Double> rings = new ArrayList<>();
                if (castle != null) rings.add((castle.x1() - cx) * 1.42 + 12);
                double ringOuter = outer * (city ? 0.75 : 0.6);
                if (rings.isEmpty() || ringOuter - rings.get(0) > 30) rings.add(ringOuter);
                int ri = 0;
                for (double rho : rings) if (rho > plazaR + 10) ring(rho, Hash.of(s.id(), 70 + ri++));
            }

            // Side lanes off the main streets and rings; in towns and cities, alleys off those lanes.
            double spacing = switch (style) {
                case VILLAGE -> 44;
                case TOWN -> 28;
                case CITY -> 20;
            };
            double density = 0.25 + 0.6 * s.type().streetLineChance();
            int passes = style == Style.VILLAGE ? 1 : 2;
            int from = 0;
            for (int pass = 0; pass < passes; pass++) {
                int to = streets.size();
                for (int i = from; i < to; i++) {
                    Street par = streets.get(i);
                    int side = r.nextBoolean() ? 1 : -1;
                    double sp = spacing * (pass == 0 ? 1 : 1.2);
                    for (double t = 12 + r.nextDouble() * 8; t < par.length() - 8; t += sp * (0.8 + 0.4 * r.nextDouble())) {
                        side = -side;
                        if (r.nextDouble() > density) continue;
                        lane(par, t, side);
                    }
                }
                from = to;
            }

            // Landmarks first, then building frontages
            if (style != Style.VILLAGE || Hash.unit(Hash.of(s.id(), 0xC4A9L)) < 0.4) church();
            docks();
            for (Street st : List.copyOf(streets)) frontage(st);
            if (style != Style.VILLAGE) infill(style == Style.CITY ? 1.0 : 0.55);
            fields(s.type().fields());
            if (cfg.greeneryEnabled) greenery();
            walkers();
            return new SettlementLayout(s, streets, lots, plaza, castle, wall, gates, greenery, walkers);
        }

        // ---------------------------------------------------------------- fields, greenery, people

        /**
         * Fields, pastures and orchards on the free land of the outer ring, gates facing the centre.
         * Separate random streams, so turning fields or greenery on or off leaves the rest of the
         * layout unchanged.
         */
        void fields(double coverage) {
            if (coverage <= 0) return;
            SplittableRandom fr = new SplittableRandom(Hash.of(s.id(), 0xF1E1D5L));
            for (int x = minX + 3; x < minX + W - 3; x += 4) {
                for (int z = minZ + 3; z < minZ + H - 3; z += 4) {
                    if (get(x, z) != FREE || distFrac(x, z) < 0.3 || fr.nextDouble() > coverage) continue;
                    int facing = faceToward(cx - x, cz - z);
                    for (int attempt = 0; attempt < 4; attempt++) {
                        int w = Math.max(6, 9 + fr.nextInt(7) - attempt * 2), d = Math.max(6, 9 + fr.nextInt(7) - attempt * 2);
                        int[] rc = rect(x, z, w, d, facing);
                        if (fits(rc, facing, false)) {
                            commit(Prog.FIELD, rc, facing, false);
                            break;
                        }
                    }
                }
            }
        }

        /** Trees, bushes and flowers on the land left between buildings, streets and fields. */
        void greenery() {
            SplittableRandom gr = new SplittableRandom(Hash.of(s.id(), 0x6EEE7L));
            boolean ruined = s.type().ruined();
            double trees = Math.min(0.9, cfg.greeneryTrees * switch (style) {
                case VILLAGE -> 0.55;
                case TOWN -> 0.45;
                case CITY -> 0.4;
            } * (ruined ? 1.6 : 1));
            double bigShare = cfg.greeneryBigTrees * switch (style) {
                case VILLAGE -> 0.4;
                case TOWN -> 0.3;
                case CITY -> 0.25;
            };
            double shrubs = Math.min(0.85, cfg.greeneryShrubs * (ruined ? 0.6 : 0.45));
            double flowers = Math.min(0.95 - shrubs, cfg.greeneryShrubs * (style == Style.CITY ? 0.2 : 0.3));
            int seq = 0;
            // Trees first: trunks at least 4 apart, so crowns may touch and form small groves.
            for (int x = minX + 2; x < minX + W - 2; x += 4) {
                for (int z = minZ + 2; z < minZ + H - 2; z += 4) {
                    int px = x + gr.nextInt(3) - 1, pz = z + gr.nextInt(3) - 1;
                    double roll = gr.nextDouble(), tall = gr.nextDouble();
                    if (roll >= trees) continue;
                    // A share of full-grown trees: a 2x2 trunk or a branching crown up to 4-5 blocks wide.
                    if (tall < bigShare && bigTreeSpot(px, pz)) {
                        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) if (get(px + dx, pz + dz) == FREE) set(px + dx, pz + dz, GREEN);
                        greenery.add(new Green(Hash.of(s.id(), 0x6EEL, seq++), GreenKind.BIG_TREE, px, pz));
                        continue;
                    }
                    if (!treeSpot(px, pz)) continue;
                    for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) set(px + dx, pz + dz, GREEN);
                    greenery.add(new Green(Hash.of(s.id(), 0x6EEL, seq++),
                            tall < bigShare + (1 - bigShare) * 0.3 ? GreenKind.TALL_TREE : GreenKind.TREE, px, pz));
                }
            }
            // Crowns stay clear of the bushes and flowers planted next.
            for (Green g : List.copyOf(greenery)) {
                int cr = g.kind() == GreenKind.BIG_TREE ? 3 : 2;
                for (int dx = -cr; dx <= cr; dx++) for (int dz = -cr; dz <= cr; dz++) if (get(g.x() + dx, g.z() + dz) == FREE) set(g.x() + dx, g.z() + dz, GREEN);
            }
            // Bushes, shrubs and flowers on a 2-block grid: dense undergrowth wherever land is free.
            for (int x = minX + 2; x < minX + W - 2; x += 2) {
                for (int z = minZ + 2; z < minZ + H - 2; z += 2) {
                    int px = x + gr.nextInt(3) - 1, pz = z + gr.nextInt(3) - 1;
                    double roll = gr.nextDouble();
                    if (get(px, pz) != FREE) continue;
                    GreenKind kind;
                    if (roll < shrubs * 0.4 && clear(px, pz, 1)) kind = GreenKind.BUSH;
                    else if (roll < shrubs) kind = GreenKind.SHRUB;
                    else if (roll < shrubs + flowers) kind = GreenKind.FLOWER;
                    else continue;
                    int reach = kind.reach;
                    for (int dx = -reach; dx <= reach; dx++)
                        for (int dz = -reach; dz <= reach; dz++) set(px + dx, pz + dz, GREEN);
                    greenery.add(new Green(Hash.of(s.id(), 0x6EEL, seq++), kind, px, pz));
                }
            }
        }

        /**
         * A trunk needs free land around it (3x3); its crown may spread over margins, paths, streets
         * and neighbouring crowns (leaves only fill air, and streets clear their own headroom) but not
         * over buildings, walls, the castle or the square.
         */
        boolean treeSpot(int x, int z) {
            if (!clear(x, z, 1)) return false;
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    byte g = get(x + dx, z + dz);
                    if (g == BUILDING || g == WALL || g == CASTLE || g == PLAZA || g == OUTSIDE) return false;
                }
            }
            return true;
        }

        /**
         * A full-grown tree: free land for its 2x2 trunk (5x5 around the spot) and nothing it may not
         * overhang within its 5-block reach.
         */
        boolean bigTreeSpot(int x, int z) {
            if (!clear(x, z, 2)) return false;
            for (int dx = -5; dx <= 5; dx++) {
                for (int dz = -5; dz <= 5; dz++) {
                    if (dx * dx + dz * dz > 30) continue;
                    byte g = get(x + dx, z + dz);
                    if (g == BUILDING || g == WALL || g == CASTLE || g == PLAZA || g == OUTSIDE) return false;
                }
            }
            return true;
        }

        /** True when every cell within {@code r} (square) is free land. */
        boolean clear(int x, int z, int r) {
            for (int dx = -r; dx <= r; dx++)
                for (int dz = -r; dz <= r; dz++) if (get(x + dx, z + dz) != FREE) return false;
            return true;
        }

        /** Spots along the streets for villagers out walking. */
        void walkers() {
            if (s.type().ruined()) return;
            int spacing = cfg.streetVillagerSpacing[GenConfig.styleIndex(style)];
            if (spacing <= 0) return;
            SplittableRandom wr = new SplittableRandom(Hash.of(s.id(), 0x3A1CL));
            for (Street st : streets) {
                for (double t = spacing * (0.3 + 0.7 * wr.nextDouble()); t < st.length() - 2; t += spacing * (0.7 + 0.6 * wr.nextDouble())) {
                    double[] a = st.at(t);
                    double off = (wr.nextDouble() * 2 - 1) * Math.max(0, st.width() / 2 - 1);
                    boolean child = wr.nextDouble() < cfg.childVillagerChance;
                    int x = (int) Math.floor(a[0] - a[3] * off), z = (int) Math.floor(a[1] + a[2] * off);
                    if (get(x, z) == STREET) walkers.add(new Walker(x, z, child));
                }
            }
        }

        /**
         * Pack the insides of blocks with smaller buildings facing the nearest street (back houses,
         * courtyards), within {@code reach} of the settlement radius. Makes city blocks dense.
         */
        void infill(double reach) {
            double[] out = new double[4];
            for (int x = minX + 2; x < minX + W - 2; x += 3) {
                for (int z = minZ + 2; z < minZ + H - 2; z += 3) {
                    if (get(x, z) != FREE) continue;
                    double f = distFrac(x, z);
                    if (f > reach) continue;
                    double best = Double.MAX_VALUE, bx = 0, bz = 0;
                    for (Street st : streets) {
                        if (x < st.minX() - 30 || x > st.maxX() + 30 || z < st.minZ() - 30 || z > st.maxZ() + 30) continue;
                        st.nearest(x + 0.5, z + 0.5, out);
                        if (out[0] < best) {
                            best = out[0];
                            double[] a = st.at(out[1]);
                            bx = a[0];
                            bz = a[1];
                        }
                    }
                    if (best > 26) continue;
                    int facing = faceToward(bx - x, bz - z);
                    double roll = r.nextDouble();
                    Prog prog = style == Style.CITY
                            ? (roll < 0.45 ? Prog.TOWNHOUSE : roll < 0.65 ? Prog.HOUSE : roll < 0.78 ? Prog.HALF_TIMBERED
                            : roll < 0.88 ? Prog.WORKSHOP_HOUSE : Prog.WAREHOUSE)
                            : (roll < 0.5 ? Prog.HOUSE : roll < 0.7 ? Prog.TOWNHOUSE : roll < 0.85 ? Prog.COTTAGE : Prog.HALF_TIMBERED);
                    int[] wd = prog == Prog.WAREHOUSE ? new int[]{9, 8} : new int[]{range(5, 7), range(6, 8)};
                    int[] rc = rect(x, z, wd[0], wd[1], facing);
                    if (fits(rc, facing, false)) commit(prog, rc, facing, false);
                }
            }
        }

        double wallRadiusAt(double[] wallR, double angle) {
            double a = (angle / (2 * Math.PI) + 1) % 1.0 * wallR.length;
            int i = (int) a;
            double f = a - i;
            return wallR[i % wallR.length] * (1 - f) + wallR[(i + 1) % wallR.length] * f;
        }

        void wiggle(List<double[]> out, double[] a, double[] b, int depth, double amp, long h) {
            if (depth == 0) return;
            double dx = b[0] - a[0], dz = b[1] - a[1], len = Math.hypot(dx, dz);
            if (len < 16) return;
            double off = (Hash.unit(h) * 2 - 1) * amp * len;
            double[] m = {(a[0] + b[0]) / 2 - dz / len * off, (a[1] + b[1]) / 2 + dx / len * off};
            wiggle(out, a, m, depth - 1, amp, Hash.mix(h ^ 0x1111L));
            out.add(m);
            wiggle(out, m, b, depth - 1, amp, Hash.mix(h ^ 0x2222L));
        }

        void addStreet(List<double[]> pts, double width, boolean main) {
            if (pts.size() < 2) return;
            Street st = Street.of(pts, width, main);
            if (st.length() < 6) return;
            streets.add(st);
            double half = width / 2 + 0.5;
            double[] out = new double[4];
            for (int x = st.minX(); x <= st.maxX(); x++) {
                for (int z = st.minZ(); z <= st.maxZ(); z++) {
                    byte g = get(x, z);
                    if (g == OUTSIDE || g == CASTLE) continue;
                    st.nearest(x + 0.5, z + 0.5, out);
                    if (out[0] <= half && g != PLAZA && g != WALL) set(x, z, STREET);
                }
            }
        }

        void markCircle(int x0, int z0, int rad, byte v) {
            for (int x = x0 - rad; x <= x0 + rad; x++)
                for (int z = z0 - rad; z <= z0 + rad; z++)
                    if (Math.hypot(x - x0, z - z0) <= rad && get(x, z) != OUTSIDE) set(x, z, v);
        }

        void ring(double rho, long h) {
            int n = 28;
            List<double[]> run = new ArrayList<>();
            for (int i = 0; i <= n; i++) {
                double a = i * 2 * Math.PI / n;
                double rr = rho * (1 + 0.07 * (Hash.unit(Hash.of(h, i % n)) * 2 - 1));
                double x = cx + Math.cos(a) * rr, z = cz + Math.sin(a) * rr;
                byte g = get((int) Math.floor(x), (int) Math.floor(z));
                boolean ok = insideSettlement(x, z) && g != CASTLE && g != WALL;
                if (ok) {
                    run.add(new double[]{x, z});
                } else {
                    if (run.size() >= 2) addStreet(run, cfg.sideStreetWidth, false);
                    run = new ArrayList<>();
                }
            }
            if (run.size() >= 2) addStreet(run, cfg.sideStreetWidth, false);
        }

        /** A lane branching off {@code par} at distance t, turning gently, stopping where it meets another street. */
        void lane(Street par, double t, int side) {
            double[] a = par.at(t);
            double ang = Math.atan2(a[3], a[2]) + side * Math.PI / 2 + (r.nextDouble() * 2 - 1) * Math.toRadians(18);
            double len = switch (style) {
                case VILLAGE -> 20 + r.nextDouble() * 24;
                case TOWN -> 26 + r.nextDouble() * 34;
                case CITY -> 30 + r.nextDouble() * 40;
            };
            List<double[]> pts = new ArrayList<>();
            double x = a[0], z = a[1];
            pts.add(new double[]{x, z});
            double walked = 0, step = 6;
            boolean leftParent = false;
            while (walked < len) {
                ang += (r.nextDouble() * 2 - 1) * Math.toRadians(10);
                double nx = x + Math.cos(ang) * step, nz = z + Math.sin(ang) * step;
                if (!insideSettlement(nx, nz)) break;
                byte g = get((int) Math.floor(nx), (int) Math.floor(nz));
                if (g == CASTLE || g == WALL || g == OUTSIDE) break;
                x = nx;
                z = nz;
                walked += step;
                pts.add(new double[]{x, z});
                if (walked > par.width() + 4) leftParent = true;
                if (leftParent && (g == STREET || g == PLAZA)) break; // joined another street
            }
            if (walked >= 12) addStreet(pts, cfg.sideStreetWidth, false);
        }

        void buildWall(double[] wallR, double[] angles, boolean stone) {
            int n = wallR.length;
            double[] xs = new double[n], zs = new double[n];
            double x0 = Double.MAX_VALUE, z0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, z1 = -Double.MAX_VALUE;
            for (int i = 0; i < n; i++) {
                double a = i * 2 * Math.PI / n;
                xs[i] = cx + Math.cos(a) * wallR[i];
                zs[i] = cz + Math.sin(a) * wallR[i];
                x0 = Math.min(x0, xs[i]);
                z0 = Math.min(z0, zs[i]);
                x1 = Math.max(x1, xs[i]);
                z1 = Math.max(z1, zs[i]);
            }
            List<double[]> towers = new ArrayList<>();
            List<Gate> wg = new ArrayList<>();
            for (double a : angles) {
                double rr = wallRadiusAt(wallR, a);
                wg.add(new Gate(cx + Math.cos(a) * rr, cz + Math.sin(a) * rr, Math.cos(a), Math.sin(a)));
            }
            if (stone) {
                for (int i = 0; i < n; i += 4) {
                    double tx = xs[i], tz = zs[i];
                    boolean nearGate = false;
                    for (Gate g : wg) if (Math.hypot(g.x() - tx, g.z() - tz) < 16) nearGate = true;
                    if (!nearGate) towers.add(new double[]{tx, tz});
                }
                for (Gate g : wg) { // gate towers either side
                    towers.add(new double[]{g.x() - g.dirZ() * 6, g.z() + g.dirX() * 6});
                    towers.add(new double[]{g.x() + g.dirZ() * 6, g.z() - g.dirX() * 6});
                }
            }
            wall = new Wall(stone, xs, zs, List.copyOf(towers), List.copyOf(wg),
                    (int) x0 - 6, (int) z0 - 6, (int) x1 + 6, (int) z1 + 6);
            // Keep a clear band along the wall. Beyond it, suburbs may grow along the roads.
            for (int x = wall.minX(); x <= wall.maxX(); x++) {
                for (int z = wall.minZ(); z <= wall.maxZ(); z++) {
                    if (get(x, z) == OUTSIDE) continue;
                    if (wall.distance(x + 0.5, z + 0.5) <= 4) set(x, z, WALL);
                }
            }
            for (double[] t : towers) markCircle((int) t[0], (int) t[1], 5, WALL);
        }

        // ---------------------------------------------------------------- lots

        double distFrac(double x, double z) {
            return Math.min(1, Math.hypot(x - cx, z - cz) / radiusBlocks);
        }

        /** Wall rect for a lot whose front edge centre is (fx, fz). */
        int[] rect(double fx, double fz, int w, int d, int facing) {
            int x0, z0;
            switch (facing) {
                case NORTH -> {
                    x0 = (int) Math.round(fx - w / 2.0);
                    z0 = (int) Math.round(fz);
                    return new int[]{x0, z0, x0 + w - 1, z0 + d - 1};
                }
                case SOUTH -> {
                    x0 = (int) Math.round(fx - w / 2.0);
                    int z1 = (int) Math.round(fz);
                    return new int[]{x0, z1 - d + 1, x0 + w - 1, z1};
                }
                case WEST -> {
                    z0 = (int) Math.round(fz - w / 2.0);
                    x0 = (int) Math.round(fx);
                    return new int[]{x0, z0, x0 + d - 1, z0 + w - 1};
                }
                default -> {
                    z0 = (int) Math.round(fz - w / 2.0);
                    int x1 = (int) Math.round(fx);
                    return new int[]{x1 - d + 1, z0, x1, z0 + w - 1};
                }
            }
        }

        boolean fits(int[] rc, int facing, boolean terraced) {
            for (int x = rc[0]; x <= rc[2]; x++)
                for (int z = rc[1]; z <= rc[3]; z++) if (get(x, z) != FREE) return false;
            // Roof / doorstep margin: may hang over streets, not over other things.
            boolean ns = facing == NORTH || facing == SOUTH;
            for (int x = rc[0] - 1; x <= rc[2] + 1; x++) {
                for (int z = rc[1] - 1; z <= rc[3] + 1; z++) {
                    boolean inRect = x >= rc[0] && x <= rc[2] && z >= rc[1] && z <= rc[3];
                    if (inRect) continue;
                    boolean side = ns ? (x < rc[0] || x > rc[2]) && z >= rc[1] && z <= rc[3]
                            : (z < rc[1] || z > rc[3]) && x >= rc[0] && x <= rc[2];
                    if (terraced && side) continue;
                    byte g = get(x, z);
                    if (g == BUILDING || g == OUTSIDE || g == CASTLE || g == WALL || g == PLAZA || g == GARDEN) return false;
                }
            }
            return true;
        }

        Lot commit(Prog prog, int[] rc, int facing, boolean terraced) {
            boolean open = prog == Prog.GARDEN || prog == Prog.FARM || prog == Prog.FIELD;
            for (int x = rc[0] - 1; x <= rc[2] + 1; x++) {
                for (int z = rc[1] - 1; z <= rc[3] + 1; z++) {
                    boolean inRect = x >= rc[0] && x <= rc[2] && z >= rc[1] && z <= rc[3];
                    if (inRect) set(x, z, open ? GARDEN : BUILDING);
                    else if (get(x, z) == FREE) set(x, z, MARGIN);
                }
            }
            Lot l = new Lot(Hash.of(s.id(), 0x107L, lotSeq++), prog, rc[0], rc[1], rc[2], rc[3], facing, terraced,
                    distFrac((rc[0] + rc[2]) / 2.0, (rc[1] + rc[3]) / 2.0), pendingBid);
            pendingBid = null;
            lots.add(l);
            if (!open) reservePath(l);
            return l;
        }

        /** Keep the way from a door to the street clear of later buildings and planting. */
        void reservePath(Lot l) {
            int[] d = l.doorstep();
            int dx = l.facing() == EAST ? 1 : l.facing() == WEST ? -1 : 0, dz = l.facing() == SOUTH ? 1 : l.facing() == NORTH ? -1 : 0;
            int x = d[0], z = d[1];
            for (int i = 0; i < 9; i++) {
                x += dx;
                z += dz;
                byte g = get(x, z);
                if (g == FREE || g == MARGIN) set(x, z, PATH);
                else break;
            }
        }

        static int faceToward(double dx, double dz) {
            if (Math.abs(dx) > Math.abs(dz)) return dx > 0 ? EAST : WEST;
            return dz > 0 ? SOUTH : NORTH;
        }

        boolean needChurch;

        /** Church fronting onto the market square; if nothing fits, the first central lot becomes one. */
        void church() {
            Prog prog = capitol ? Prog.CATHEDRAL : Prog.CHURCH;
            int w = capitol ? 13 : 7, d = capitol ? 23 : style == Style.VILLAGE ? 9 : 11;
            for (int ring = 0; ring < (capitol ? 10 : 4); ring++) {
                double reach = plaza.radius() + 2 + ring * 2;
                for (int i = 0; i < 24; i++) {
                    double a = (i + Hash.unit(Hash.of(s.id(), 0xC0L, ring))) * 2 * Math.PI / 24;
                    double fx = plaza.x() + Math.cos(a) * reach, fz = plaza.z() + Math.sin(a) * reach;
                    int facing = faceToward(plaza.x() - fx, plaza.z() - fz);
                    int[] rc = rect(fx, fz, w, d, facing);
                    if (fits(rc, facing, false)) {
                        commit(prog, rc, facing, false);
                        return;
                    }
                }
            }
            needChurch = true;
        }

        /**
         * Dock sites on the outskirts of towns and cities, facing inwards with the pier behind. Only
         * the ones the survey finds water near become docks (the rest are built as storehouses), so a
         * capitol gets candidates all round.
         */
        void docks() {
            if (style == Style.VILLAGE || s.type().ruined()) return;
            int n = capitol ? 8 : style == Style.CITY ? 4 : 3;
            double a0 = Hash.unit(Hash.of(s.id(), 0xD0C5L)) * 2 * Math.PI;
            for (int i = 0; i < n; i++) {
                double a = a0 + i * 2 * Math.PI / n;
                double out = safeRadius(a) - (walled() ? 14 : 4);
                for (double rad = out; rad > out - 40 && rad > radiusBlocks * 0.45; rad -= 3) {
                    double fx = cx + Math.cos(a) * rad, fz = cz + Math.sin(a) * rad;
                    int facing = faceToward(cx - fx, cz - fz);
                    // The front edge is at (fx, fz); the lot (and its pier) reaches outwards from there.
                    int[] rc = rect(fx, fz, 9, 13, facing);
                    if (fits(rc, facing, false)) {
                        commit(Prog.DOCK, rc, facing, false);
                        break;
                    }
                }
            }
        }

        boolean walled() {
            return wall != null;
        }

        Prog pick(double f) {
            double x = r.nextDouble();
            Prog home = r.nextDouble() < 0.45 ? Prog.COTTAGE : Prog.HOUSE;
            return switch (style) {
                case VILLAGE -> f > 0.72
                        ? (x < 0.33 ? Prog.FARM : x < 0.46 ? Prog.BARN : x < 0.52 ? Prog.STABLE : home)
                        : f < 0.35 ? (x < 0.1 ? Prog.SHOP : x < 0.18 ? Prog.BLACKSMITH : x < 0.26 && !hasInn ? Prog.INN
                        : x < 0.31 ? Prog.BAKERY : x < 0.34 ? Prog.APOTHECARY : home)
                        : (x < 0.08 ? Prog.BLACKSMITH : x < 0.15 ? Prog.FARM : x < 0.19 ? Prog.BARN : x < 0.22 ? Prog.WORKSHOP_HOUSE : home);
                case TOWN -> f < 0.4
                        ? (x < 0.18 ? Prog.SHOP : x < 0.26 && !hasInn ? Prog.INN : x < 0.31 ? Prog.LIBRARY : x < 0.35 ? Prog.MARKET
                        : x < 0.41 ? Prog.BAKERY : x < 0.46 ? Prog.APOTHECARY : x < 0.49 ? Prog.GUARDHOUSE
                        : x < 0.72 ? Prog.TOWNHOUSE : x < 0.84 ? Prog.HALF_TIMBERED : Prog.HOUSE)
                        : f < 0.8
                        ? (x < 0.3 ? Prog.HOUSE : x < 0.45 ? Prog.HALF_TIMBERED : x < 0.62 ? Prog.TOWNHOUSE
                        : x < 0.7 ? Prog.WORKSHOP_HOUSE : x < 0.76 ? Prog.BLACKSMITH : x < 0.8 ? Prog.SHOP : x < 0.83 ? Prog.BAKERY
                        : x < 0.86 ? Prog.WAREHOUSE : x < 0.89 ? Prog.STABLE : x < 0.91 ? Prog.TOWER : Prog.HOUSE)
                        : (x < 0.4 ? Prog.HOUSE : x < 0.6 ? Prog.COTTAGE : x < 0.7 ? Prog.FARM : x < 0.78 ? Prog.BARN
                        : x < 0.84 ? Prog.STABLE : x < 0.9 ? Prog.BLACKSMITH : Prog.HOUSE);
                case CITY -> f < 0.45
                        ? (x < 0.3 ? Prog.ROW : x < 0.48 ? Prog.TOWNHOUSE : x < 0.62 ? Prog.SHOP : x < 0.69 && !hasInn ? Prog.INN
                        : x < 0.73 ? Prog.LIBRARY : x < 0.76 ? Prog.MARKET : x < 0.81 ? Prog.BAKERY : x < 0.85 ? Prog.APOTHECARY
                        : x < 0.88 ? Prog.GUARDHOUSE : x < 0.9 ? Prog.WAREHOUSE : x < 0.95 ? Prog.HALF_TIMBERED : Prog.ROW)
                        : (x < 0.32 ? Prog.ROW : x < 0.52 ? Prog.TOWNHOUSE : x < 0.64 ? Prog.APARTMENT : x < 0.7 ? Prog.HALF_TIMBERED
                        : x < 0.76 ? Prog.WORKSHOP_HOUSE : x < 0.81 ? Prog.SHOP : x < 0.86 ? Prog.BLACKSMITH : x < 0.88 ? Prog.BAKERY
                        : x < 0.91 ? Prog.STABLE : x < 0.93 ? Prog.GUARDHOUSE : x < 0.95 ? Prog.WAREHOUSE : x < 0.96 ? Prog.TOWER
                        : Prog.HOUSE);
            };
        }

        int[] dims(Prog prog) {
            boolean v = style == Style.VILLAGE;
            return switch (prog) {
                case HOUSE -> new int[]{range(5, v ? 7 : 8), range(5, v ? 7 : 8)};
                case ROW -> new int[]{range(5, 6), range(7, 9)};
                case TOWNHOUSE -> new int[]{range(6, 8), range(7, 9)};
                case APARTMENT -> new int[]{7, 8};
                case SHOP -> new int[]{range(5, 7), range(6, 7)};
                case INN -> new int[]{9, 8};
                case LIBRARY -> new int[]{7, 7};
                case MARKET -> new int[]{9, 9};
                case BLACKSMITH -> new int[]{7, 6};
                case BARN -> new int[]{7, 9};
                case WAREHOUSE -> new int[]{9, 8};
                case TOWER -> style == Style.CITY ? new int[]{7, 7} : new int[]{5, 5};
                case FARM -> new int[]{range(8, 11), range(6, 8)};
                case CHURCH -> new int[]{7, 11};
                case GARDEN -> new int[]{5, 5};
                case FIELD -> new int[]{range(9, 15), range(9, 15)};
                case COTTAGE -> new int[]{range(5, 7), range(5, 6)};
                case HALF_TIMBERED -> new int[]{range(7, 8), range(7, 9)};
                case WORKSHOP_HOUSE -> new int[]{range(7, 9), range(7, 8)};
                case MANOR -> new int[]{range(13, 15), range(10, 11)};
                case CATHEDRAL -> new int[]{13, 23};
                case BAKERY -> new int[]{7, 7};
                case STABLE -> new int[]{range(9, 11), 8};
                case GUARDHOUSE -> new int[]{9, 8};
                case APOTHECARY -> new int[]{range(5, 7), 7};
                case DOCK -> new int[]{9, 13};
                case CUSTOM -> new int[]{7, 7};
            };
        }

        int range(int a, int b) {
            return b <= a ? a : a + r.nextInt(b - a + 1);
        }

        /** Line a street with buildings on both sides, fronts facing it. */
        void frontage(Street st) {
            double hw = st.width() / 2;
            for (int side = -1; side <= 1; side += 2) {
                double t = 3 + r.nextDouble() * 4;
                int misses = 0;
                while (t < st.length() - 3) {
                    double[] a = st.at(t);
                    double nx = -a[3] * side, nz = a[2] * side;
                    double f = distFrac(a[0], a[1]);
                    Prog prog = needChurch && f < 0.6 ? (capitol ? Prog.CATHEDRAL : Prog.CHURCH)
                            : manorsLeft > 0 && f > 0.2 && f < 0.75 && r.nextDouble() < 0.2 ? Prog.MANOR : pick(f);
                    io.github.willywonka125.SignolegisRPG.worldgen.custom.BuildingDef custom = null;
                    if (prog == Prog.HOUSE || prog == Prog.COTTAGE || prog == Prog.HALF_TIMBERED || prog == Prog.TOWNHOUSE
                            || prog == Prog.WORKSHOP_HOUSE) {
                        custom = io.github.willywonka125.SignolegisRPG.worldgen.custom.BuildingRegistry.choose(style, f,
                                Hash.unit(Hash.of(s.id(), 0xB1D1L, lotSeq)), customCounts);
                        if (custom != null) prog = Prog.CUSTOM;
                    }
                    boolean terraced = prog == Prog.ROW || (style == Style.CITY && prog == Prog.TOWNHOUSE && r.nextBoolean());
                    int[] wd = custom != null ? new int[]{custom.w(), custom.d()} : dims(prog);
                    int facing = faceToward(-nx, -nz);
                    double setback = switch (style) {
                        case CITY -> 1.5;
                        case TOWN -> 1.5 + r.nextInt(2);
                        case VILLAGE -> 2 + r.nextInt(3);
                    };
                    boolean placed = false;
                    for (int attempt = 0; attempt < 2 && !placed; attempt++) {
                        boolean fixed = prog == Prog.CHURCH || prog == Prog.CATHEDRAL || prog == Prog.CUSTOM;
                        int w = attempt == 0 || fixed ? wd[0] : Math.max(5, wd[0] - 2);
                        double off = hw + setback + 0.5;
                        double fx = a[0] + nx * off, fz = a[1] + nz * off;
                        int[] rc = rect(fx, fz, w, wd[1], facing);
                        if (!fits(rc, facing, terraced)) continue;
                        if (prog == Prog.INN) hasInn = true;
                        if (prog == Prog.CHURCH || prog == Prog.CATHEDRAL) needChurch = false;
                        if (prog == Prog.MANOR) manorsLeft--;
                        if (custom != null) {
                            pendingBid = custom.id();
                            customCounts.merge(custom.id(), 1, Integer::sum);
                        }
                        Lot l = commit(prog, rc, facing, terraced);
                        placed = true;
                        boolean homeGarden = (prog == Prog.HOUSE || prog == Prog.TOWNHOUSE || prog == Prog.COTTAGE
                                || prog == Prog.HALF_TIMBERED) && style != Style.CITY && r.nextDouble() < 0.6;
                        if (homeGarden || prog == Prog.MANOR) garden(l);
                        double gap = switch (style) {
                            case CITY -> terraced ? 0 : 1;
                            case TOWN -> 1 + r.nextInt(3);
                            case VILLAGE -> 3 + r.nextInt(5);
                        };
                        t += w + gap + (terraced ? 0 : 2);
                    }
                    if (!placed) {
                        t += 3;
                        if (++misses > 400) break;
                    }
                }
            }
        }

        /** Fenced garden behind a house. */
        void garden(Lot l) {
            int gd = 4 + r.nextInt(3), w = l.w();
            int[] rc = switch (l.facing()) {
                case NORTH -> new int[]{l.x0(), l.z1() + 2, l.x1(), l.z1() + 1 + gd};
                case SOUTH -> new int[]{l.x0(), l.z0() - 1 - gd, l.x1(), l.z0() - 2};
                case WEST -> new int[]{l.x1() + 2, l.z0(), l.x1() + 1 + gd, l.z1()};
                default -> new int[]{l.x0() - 1 - gd, l.z0(), l.x0() - 2, l.z1()};
            };
            if (w >= 4 && fits(rc, l.facing(), false)) commit(Prog.GARDEN, rc, l.facing(), false);
        }
    }
}
