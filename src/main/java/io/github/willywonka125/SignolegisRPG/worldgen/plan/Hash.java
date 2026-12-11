package io.github.willywonka125.SignolegisRPG.worldgen.plan;

/** Stateless, thread-safe deterministic hashing (SplitMix64 based). */
public final class Hash {
    private Hash() {}

    public static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L;
        z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL;
        return z ^ (z >>> 31);
    }

    public static long of(long seed, long a) {
        return mix(mix(seed) ^ (a * 0x9E3779B97F4A7C15L));
    }

    public static long of(long seed, long a, long b) {
        return mix(of(seed, a) ^ (b * 0xC2B2AE3D27D4EB4FL));
    }

    public static long of(long seed, long a, long b, long c) {
        return mix(of(seed, a, b) ^ (c * 0x165667B19E3779F9L));
    }

    public static long of(long seed, long a, long b, long c, long d) {
        return mix(of(seed, a, b, c) ^ (d * 0x27D4EB2F165667C5L));
    }

    /** Uniform double in [0, 1). */
    public static double unit(long h) {
        return (h >>> 11) * 0x1.0p-53;
    }

    /** Uniform int in [min, max] inclusive. */
    public static int range(long h, int min, int max) {
        if (max <= min) return min;
        return min + (int) Math.floorMod(h, (long) (max - min + 1));
    }
}
