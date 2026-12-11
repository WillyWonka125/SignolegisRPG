package io.github.willywonka125.SignolegisRPG.worldgen;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.atomic.LongAdder;

/** Cheap, thread-safe timing counters for the generation pipeline (used by /swg benchmark). */
public final class Metrics {
    private Metrics() {}

    public enum Phase {
        POPULATE_TOTAL, DUNGEONS, TERRAFORM, SETTLEMENT_RENDER, ROADS, COUNTRYSIDE, DEFERRED_BUILD, SURVEY, LAYOUT_PLAN, VOLCANO, WORLD_TREE
    }

    private static final Map<Phase, LongAdder> NANOS = new EnumMap<>(Phase.class);
    private static final Map<Phase, LongAdder> COUNT = new EnumMap<>(Phase.class);

    static {
        for (Phase p : Phase.values()) {
            NANOS.put(p, new LongAdder());
            COUNT.put(p, new LongAdder());
        }
    }

    public static long start() {
        return System.nanoTime();
    }

    public static void stop(Phase p, long start) {
        NANOS.get(p).add(System.nanoTime() - start);
        COUNT.get(p).increment();
    }

    public static long nanos(Phase p) {
        return NANOS.get(p).sum();
    }

    public static long count(Phase p) {
        return COUNT.get(p).sum();
    }

    public static void reset() {
        for (Phase p : Phase.values()) {
            NANOS.get(p).reset();
            COUNT.get(p).reset();
        }
    }
}
