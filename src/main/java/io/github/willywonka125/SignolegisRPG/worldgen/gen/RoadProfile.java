package io.github.willywonka125.SignolegisRPG.worldgen.gen;

import io.github.willywonka125.SignolegisRPG.worldgen.plan.Road;
import org.bukkit.HeightMap;
import org.bukkit.generator.LimitedRegion;

/**
 * Graded height of one road across one chunk. Where the land is steep the road follows a moving
 * average of the ground along its centreline instead of every bump: it cuts through crests, rides
 * embankments across dips and ramps up cliffs, and where it would run deep below the surface it
 * goes through a tunnel.
 *
 * <p>Consistency across chunk borders: heights come from the world-generation heightmap
 * (WORLD_SURFACE_WG), which holds the natural terrain from before any decoration, so it ignores
 * trees and every change this plugin makes. Both chunks either side of a border read the same
 * natural heights within the same window and so agree on the road height. The window must fit
 * in the populator's readable area, which limits how high a cliff the road can climb gently
 * (about the window length).
 */
public final class RoadProfile {
    /** Benchmark diagnostics: also checks that the world-gen heightmap ignores trees and our edits. */
    public static final boolean DIAG = Boolean.getBoolean("swg.benchmark.map") || Boolean.getBoolean("swg.benchmark.wgcheck");
    /**
     * Counters: 0 graded road columns, 1 cut, 2 raised, 3 in tunnels, 4 columns with vegetation
     * checked, 5 of which the WG heightmap counted the vegetation, 6 cut columns re-read after
     * editing, 7 of which the WG heightmap changed.
     */
    public static final java.util.concurrent.atomic.AtomicLongArray STATS = new java.util.concurrent.atomic.AtomicLongArray(8);
    /** First tunnel portals generated: {x, y, z}. */
    public static final java.util.List<int[]> PORTALS = java.util.Collections.synchronizedList(new java.util.ArrayList<>());

    /**
     * Half-width of the averaging window along the road, in blocks. A column's window (plus two
     * positions for tunnel decisions, plus up to three blocks from the column to the centreline)
     * must stay within the populator's 16-block readable border.
     */
    static final int W = 10;
    /** Natural ground at least this far above the road (centreline) makes a tunnel. */
    static final int TUNNEL_DEPTH = 5;

    private final int s0, n;
    private final int[] natural;
    private final boolean[] water;
    private final double[] avg;
    private final double length;
    private final int fadeStart;
    private final boolean tunnels;

    private RoadProfile(int s0, int n, double length, int fadeStart, boolean tunnels) {
        this.s0 = s0;
        this.n = n;
        this.natural = new int[n];
        this.water = new boolean[n];
        this.avg = new double[n];
        this.length = length;
        this.fadeStart = fadeStart;
        this.tunnels = tunnels;
    }

    /**
     * @param sMin first arc position needed (road or shoulder column in this chunk)
     * @param sMax last arc position needed
     * @return the profile, or null when the natural heights can't be read here
     */
    static RoadProfile of(ChunkCtx ctx, Road r, int sMin, int sMax) {
        if (!(ctx.region instanceof LimitedRegion lr)) return null;
        double len = r.length();
        int lo = Math.max(0, sMin - W - 2), hi = (int) Math.min(Math.floor(len), sMax + W + 2);
        if (hi < lo) return null;
        RoadProfile p = new RoadProfile(lo, hi - lo + 1, len, ctx.cfg.blendDistance + 40, ctx.cfg.roadTunnels);
        for (int k = 0; k < p.n; k++) {
            double[] pt = r.at(lo + k);
            int x = (int) Math.floor(pt[0]), z = (int) Math.floor(pt[1]);
            if (!lr.isInRegion(x, ctx.cfg.seaLevel, z)) {
                p.natural[k] = Terrain.NONE;
                continue;
            }
            try {
                int surf = lr.getHighestBlockYAt(x, z, HeightMap.WORLD_SURFACE_WG);
                int floor = lr.getHighestBlockYAt(x, z, HeightMap.OCEAN_FLOOR_WG);
                p.natural[k] = surf;
                p.water[k] = surf > floor;
            } catch (RuntimeException e) {
                p.natural[k] = Terrain.NONE;
            }
        }
        // Moving average over the window (positions with an unreadable sample are left ungraded).
        for (int k = 0; k < p.n; k++) {
            int s = lo + k;
            if (s < sMin - 2 || s > sMax + 2) {
                p.avg[k] = Double.NaN;
                continue;
            }
            double sum = 0;
            int cnt = 0;
            boolean bad = false;
            for (int t = Math.max(0, s - W); t <= Math.min(Math.floor(len), s + W); t++) {
                int v = p.sample(t);
                if (v == Terrain.NONE) {
                    bad = true;
                    break;
                }
                sum += v;
                cnt++;
            }
            p.avg[k] = bad || cnt == 0 ? Double.NaN : sum / cnt;
        }
        return p;
    }

    private int sample(int s) {
        int k = s - s0;
        return k < 0 || k >= n ? Terrain.NONE : natural[k];
    }

    /** 0 near the road's ends (where it meets a settlement's reshaped ground), 1 elsewhere. */
    private double fade(int s) {
        double d = Math.min(s, length - s);
        return Math.max(0, Math.min(1, (d - fadeStart) / 24.0));
    }

    /** Graded road height at arc position s for a column whose current ground is {@code ground}. */
    int target(int s, int ground) {
        int k = s - s0;
        if (k < 0 || k >= n || Double.isNaN(avg[k])) return ground;
        double f = fade(s);
        if (f <= 0) return ground;
        // The average itself: steps of at most one block wherever the land allows, and level across
        // the road's width. On flat or evenly sloping ground it equals the ground.
        return (int) Math.round(ground + f * (avg[k] - ground));
    }

    /** Graded height at the centreline (used for shoulders and tunnel decisions). */
    int centre(int s) {
        int g = sample(s);
        return g == Terrain.NONE ? Terrain.NONE : target(s, g);
    }

    /** Natural ground above the road at the centreline, in blocks (0 if not below ground). */
    int depth(int s) {
        int g = sample(s), c = centre(s);
        if (g == Terrain.NONE || c == Terrain.NONE || water[s - s0]) return 0;
        return Math.max(0, g - c);
    }

    private boolean deep(int s) {
        return fade(s) >= 1 && depth(s) >= TUNNEL_DEPTH;
    }

    /** Through a tunnel here (at least three deep positions in a row). */
    boolean tunnel(int s) {
        return tunnels && deep(s) && (deep(s - 1) || deep(s + 1)) && (deep(s - 1) || deep(s + 2)) && (deep(s + 1) || deep(s - 2));
    }

    /** First or last position of a tunnel (gets a stone portal). */
    boolean portal(int s) {
        return tunnel(s) && (!tunnel(s - 1) || !tunnel(s + 1));
    }
}
