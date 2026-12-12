package io.github.willywonka125.SignolegisRPG.worldgen.plan;

import io.github.willywonka125.SignolegisRPG.worldgen.config.GenConfig;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Places the capitols: one in each direction (north, east, south, west) in every zone ring except
 * the first and the last, from the seed alone. Each sits about halfway through its ring, at a
 * seeded angle within its quarter. A capitol takes over the whole settlement region it lands in.
 * Immutable and thread-safe.
 */
public final class CapitolPlanner {

    /** A planned capitol. {@code zone} is the 1-based zone number; {@code dir} 0..3 = N, E, S, W. */
    public record Capitol(int zone, int dir, int regionX, int regionZ, int blockX, int blockZ) {
        public String direction() {
            return DIRS[dir];
        }
    }

    private static final String[] DIRS = {"north", "east", "south", "west"};
    private static final String[] ORDINALS = {"First", "Second", "Third", "Fourth", "Fifth", "Sixth", "Seventh", "Eighth",
            "Ninth", "Tenth", "Eleventh", "Twelfth"};

    private final Map<Long, Capitol> byRegion = new HashMap<>();
    private final List<Capitol> all;

    public CapitolPlanner(long seed, GenConfig cfg) {
        List<Capitol> list = new ArrayList<>();
        double[] from = cfg.zoneFrom;
        if (cfg.capitolsEnabled && from.length >= 3) {
            int regionBlocks = cfg.regionSize * 16;
            // Skip the first zone and the last (endless) one.
            for (int i = 1; i < from.length - 1; i++) {
                double lo = from[i], hi = from[i + 1], span = hi - lo;
                for (int dir = 0; dir < 4; dir++) {
                    long h = Hash.of(seed, 0xCA917L, i, dir);
                    double theta = Math.toRadians(dir * 90 + (Hash.unit(Hash.of(h, 1)) - 0.5) * 70);
                    double dist = (lo + hi) / 2 + (Hash.unit(Hash.of(h, 2)) - 0.5) * 0.3 * span;
                    int x = (int) Math.round(Math.sin(theta) * dist), z = (int) Math.round(-Math.cos(theta) * dist);
                    int rx = Math.floorDiv(x, regionBlocks), rz = Math.floorDiv(z, regionBlocks);
                    long k = key(rx, rz);
                    if (byRegion.containsKey(k)) continue; // tiny zones only
                    Capitol c = new Capitol(i + 1, dir, rx, rz, x, z);
                    byRegion.put(k, c);
                    list.add(c);
                }
            }
        }
        all = List.copyOf(list);
    }

    private static long key(int a, int b) {
        return ((long) a << 32) ^ (b & 0xFFFFFFFFL);
    }

    /** The capitol planned in this settlement region, or null. */
    public Capitol at(int rx, int rz) {
        return byRegion.get(key(rx, rz));
    }

    public List<Capitol> all() {
        return all;
    }

    /** "Aldmere, Capitol of the Second Zone". */
    public static String title(String name, int zone) {
        String ord = zone >= 1 && zone <= ORDINALS.length ? ORDINALS[zone - 1] : zone + "th";
        return name + ", Capitol of the " + ord + " Zone";
    }
}
