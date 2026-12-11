package io.github.willywonka125.SignolegisRPG.worldgen.plan;

import io.github.willywonka125.SignolegisRPG.worldgen.config.GenConfig;
import io.github.willywonka125.SignolegisRPG.worldgen.config.Style;

/**
 * Target ground height across a settlement: the surveyed base height, plus a smoothed copy of the
 * original landscape (so a town on a gentle hillside stays on a gentle hillside) and soft rolling
 * noise, clamped to {@code ±variationMax}. Pure function of the stored survey + config, so every
 * chunk computes the same surface.
 */
public final class SettlementField {
    /** Softening distance for inverse-distance weighting: larger = smoother. */
    private static final double SOFT2 = 40.0 * 40.0;
    private static final double NOISE_SCALE = 44.0;

    /**
     * A level area: a rectangle (x0..x1, z0..z1) or, when {@code radius > 0}, a circle around (x0, z0).
     * Inside it the ground sits at the field height of its centre plus {@code lift}; it blends back to
     * the normal field over {@code blend} blocks.
     */
    public record Flat(int x0, int z0, int x1, int z1, int radius, int lift, int blend) {
        static Flat rect(int x0, int z0, int x1, int z1, int lift, int blend) {
            return new Flat(x0, z0, x1, z1, 0, lift, blend);
        }

        static Flat circle(int x, int z, int radius, int lift, int blend) {
            return new Flat(x, z, x, z, radius, lift, blend);
        }

        double outside(double x, double z) {
            if (radius > 0) return Math.max(0, Math.hypot(x - x0, z - z0) - radius);
            double dx = Math.max(0, Math.max(x0 - x, x - x1)), dz = Math.max(0, Math.max(z0 - z, z - z1));
            return Math.hypot(dx, dz);
        }

        int cx() {
            return (x0 + x1) / 2;
        }

        int cz() {
            return (z0 + z1) / 2;
        }
    }

    private final int base;
    private final int seaLevel;
    private final int maxVar;
    private final double[] px, pz, dev;
    private final long noiseSeed;
    private final double noiseAmp;
    private final java.util.List<Flat> flats;

    private SettlementField(int base, int seaLevel, int maxVar, double[] px, double[] pz, double[] dev,
                            long noiseSeed, double noiseAmp) {
        this(base, seaLevel, maxVar, px, pz, dev, noiseSeed, noiseAmp, java.util.List.of());
    }

    private SettlementField(int base, int seaLevel, int maxVar, double[] px, double[] pz, double[] dev,
                            long noiseSeed, double noiseAmp, java.util.List<Flat> flats) {
        this.base = base;
        this.seaLevel = seaLevel;
        this.maxVar = maxVar;
        this.px = px;
        this.pz = pz;
        this.dev = dev;
        this.noiseSeed = noiseSeed;
        this.noiseAmp = noiseAmp;
        this.flats = flats;
    }

    /** Field with the layout's level areas: a raised castle mound and a level market square. */
    public SettlementField withLayout(SettlementLayout layout) {
        java.util.List<Flat> f = new java.util.ArrayList<>();
        if (layout.castle != null) {
            SettlementLayout.Castle c = layout.castle;
            f.add(Flat.rect(c.x0() - 1, c.z0() - 1, c.x1() + 1, c.z1() + 1, 2, 10));
        }
        if (layout.plaza != null) f.add(Flat.circle(layout.plaza.x(), layout.plaza.z(), layout.plaza.radius() + 1, 0, 6));
        return new SettlementField(base, seaLevel, maxVar, px, pz, dev, noiseSeed, noiseAmp, java.util.List.copyOf(f));
    }

    /**
     * @param grid surveyed samples as {x, z, groundY} triples (may be empty)
     */
    public static SettlementField of(Settlement s, int base, int[] grid, GenConfig cfg) {
        int n = grid.length / 3;
        double[] px = new double[n], pz = new double[n], dev = new double[n];
        for (int i = 0; i < n; i++) {
            px[i] = grid[i * 3] + 0.5;
            pz[i] = grid[i * 3 + 1] + 0.5;
            dev[i] = clamp((grid[i * 3 + 2] - base) * cfg.variationFollow, -cfg.variationMax, cfg.variationMax);
        }
        double styleFactor = switch (s.type().style()) {
            case CITY -> 1.0;
            case TOWN -> 0.8;
            case VILLAGE -> 0.6;
        };
        return new SettlementField(base, cfg.seaLevel, cfg.variationMax, px, pz, dev,
                Hash.of(s.id(), 0xF1E1DL), cfg.variationNoise * styleFactor);
    }

    /** A completely flat field (used when variation is disabled). */
    public static SettlementField flat(int base) {
        return new SettlementField(base, Integer.MIN_VALUE, 0, new double[0], new double[0], new double[0], 0, 0);
    }

    public int base() {
        return base;
    }

    public int at(int x, int z) {
        if (flats.isEmpty()) return natural(x, z);
        double v = natural(x, z);
        for (Flat f : flats) {
            double out = f.outside(x + 0.5, z + 0.5);
            if (out >= f.blend()) continue;
            double target = natural(f.cx(), f.cz()) + f.lift();
            if (out <= 0) return (int) Math.round(target);
            double t = out / f.blend();
            t = t * t * (3 - 2 * t);
            v = target + (v - target) * t;
        }
        return (int) Math.round(v);
    }

    private int natural(int x, int z) {
        double v = 0;
        if (dev.length > 0) {
            double num = 0, den = 0;
            for (int i = 0; i < dev.length; i++) {
                double dx = x - px[i], dz = z - pz[i];
                double w = 1.0 / (dx * dx + dz * dz + SOFT2);
                num += w * dev[i];
                den += w;
            }
            v = num / den;
        }
        if (noiseAmp > 0) v += noiseAmp * noise(x / NOISE_SCALE, z / NOISE_SCALE);
        v = clamp(v, -maxVar, maxVar);
        return Math.max(seaLevel, base + (int) Math.round(v));
    }

    /** Smooth value noise in [-1, 1]. */
    private double noise(double x, double z) {
        int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
        double fx = x - ix, fz = z - iz;
        double sx = fx * fx * (3 - 2 * fx), sz = fz * fz * (3 - 2 * fz);
        double a = corner(ix, iz), b = corner(ix + 1, iz), c = corner(ix, iz + 1), d = corner(ix + 1, iz + 1);
        double top = a + (b - a) * sx, bottom = c + (d - c) * sx;
        return top + (bottom - top) * sz;
    }

    private double corner(int ix, int iz) {
        return Hash.unit(Hash.of(noiseSeed, ix, iz)) * 2 - 1;
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
