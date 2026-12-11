package io.github.willywonka125.SignolegisRPG.worldgen.survey;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.function.LongBinaryOperator;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.generator.WorldInfo;

/**
 * Where one world's saved data lives, and a check that it really belongs to that world.
 *
 * <p>Data is kept under the world's name ({@code data/<name>/} and {@code data/<name>.yml}), so a
 * world deleted and recreated under the same name would otherwise inherit the old world's points
 * of interest and survey heights. A {@code world.yml} marker records the world's UID and seed;
 * when it doesn't match the world being loaded, the old data is moved aside to
 * {@code data/<name>.stale-<date>} and the world starts fresh.
 *
 * <p>Data written by versions before 0.10.0 has no marker. It is checked against the seed instead:
 * settlement ids are derived from the seed, so stored buildings whose settlement id doesn't match
 * the settlement planned at their position come from a different world.
 */
public final class WorldData {
    public final File dir;
    public final File heights;
    private final File marker;
    private final UUID uid;
    private final long seed;

    private WorldData(File root, WorldInfo world) {
        this.dir = new File(root, world.getName());
        this.heights = new File(root, world.getName() + ".yml");
        this.marker = new File(dir, "world.yml");
        this.uid = world.getUID();
        this.seed = world.getSeed();
    }

    /**
     * Resolve and validate a world's data location.
     *
     * @param settlementAt settlement id planned at a block position (x, z) for this world's seed, or 0
     */
    public static WorldData prepare(File root, WorldInfo world, LongBinaryOperator settlementAt, Logger log) {
        WorldData d = new WorldData(root, world);
        String stale = d.staleReason(settlementAt, log);
        if (stale != null) d.moveAside(root, world.getName(), stale, log);
        return d;
    }

    private boolean hasData() {
        return dir.exists() || heights.exists();
    }

    private String staleReason(LongBinaryOperator settlementAt, Logger log) {
        if (!hasData()) return null;
        if (marker.exists()) {
            YamlConfiguration y = YamlConfiguration.loadConfiguration(marker);
            String u = y.getString("uid", "");
            long s = y.getLong("seed", seed);
            if (!u.equals(uid.toString())) return "it belongs to an earlier world with that name (UID " + u + ")";
            if (s != seed) return "it was made with seed " + s;
            return null;
        }
        // Pre-0.10.0 data: compare stored buildings with the settlements this seed plans.
        int match = 0, miss = 0;
        for (long[] p : samplePois(40)) {
            if (settlementAt.applyAsLong(p[0], p[1]) == p[2]) match++;
            else miss++;
        }
        if (match == 0 && miss >= 5) return "its buildings don't match this world's seed (older data without a world marker)";
        if (match + miss > 0) log.info("Data for world '" + dir.getName() + "' checked against the seed: " + match + " of "
                + (match + miss) + " sampled buildings match; keeping it.");
        return null;
    }

    /** Up to {@code max} stored settlement buildings as {x, z, settlementId}. */
    private List<long[]> samplePois(int max) {
        List<long[]> out = new ArrayList<>();
        File[] regions = new File(dir, "pois").listFiles((f, n) -> n.startsWith("r.") && n.endsWith(".yml"));
        if (regions == null) return out;
        for (File f : regions) {
            var pois = YamlConfiguration.loadConfiguration(f).getConfigurationSection("pois");
            if (pois == null) continue;
            for (String key : pois.getKeys(false)) {
                var s = pois.getConfigurationSection(key);
                long settlement = s == null ? 0 : s.getLong("settlement", 0);
                String e = s == null ? null : s.getString("entrance");
                if (settlement == 0 || e == null) continue;
                String[] a = e.split(",");
                try {
                    out.add(new long[]{Integer.parseInt(a[0].trim()), Integer.parseInt(a[2].trim()), settlement});
                } catch (RuntimeException ignored) {
                    continue;
                }
                if (out.size() >= max) return out;
            }
            if (out.size() >= max / 2) return out; // a couple of regions is plenty
        }
        return out;
    }

    private void moveAside(File root, String name, String reason, Logger log) {
        String tag = name + ".stale-" + new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
        try {
            if (dir.exists()) {
                File stale = new File(root, tag);
                try {
                    Files.move(dir.toPath(), stale.toPath(), StandardCopyOption.ATOMIC_MOVE);
                } catch (IOException folderInUse) {
                    // Windows won't rename a folder another process has open (Explorer, antivirus, a
                    // shell's working directory); its contents can still be moved one by one.
                    Files.createDirectories(stale.toPath());
                    File[] children = dir.listFiles();
                    if (children != null) {
                        for (File c : children) Files.move(c.toPath(), new File(stale, c.getName()).toPath());
                    }
                }
            }
            if (heights.exists()) Files.move(heights.toPath(), new File(root, tag + ".yml").toPath(), StandardCopyOption.ATOMIC_MOVE);
            log.warning("Saved data for world '" + name + "' doesn't belong to it: " + reason + ". Moved it to data/" + tag
                    + " and starting fresh.");
        } catch (IOException e) {
            log.log(Level.SEVERE, "Saved data for world '" + name + "' doesn't belong to it (" + reason
                    + ") but could not be moved aside; using it anyway", e);
        }
    }

    /** Write the UID/seed marker once the world has data of its own. */
    public void writeMarkerIfNeeded(Logger log) {
        if (marker.exists() || !hasData()) return;
        try {
            dir.mkdirs();
            Files.writeString(marker.toPath(), "# Which world this data belongs to (do not edit)\nuid: " + uid
                    + "\nseed: " + seed + "\n", StandardCharsets.UTF_8);
        } catch (IOException e) {
            log.log(Level.WARNING, "Could not write " + marker, e);
        }
    }
}
