package io.github.willywonka125.SignolegisRPG.worldgen.survey;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Per-world record of surveyed settlement base heights and of chunks whose population was
 * deferred because their settlement hadn't been surveyed yet. Persisted so heights never change
 * once chosen. Thread-safe: generation threads read heights and add pending chunks.
 */
public final class HeightStore {
    public static final int UNKNOWN = Integer.MIN_VALUE;
    /** Settlement was skipped (mostly water or too mountainous). */
    public static final int CANCELLED = Integer.MIN_VALUE + 1;

    private final File file;
    private final Logger log;
    private final Map<Long, Integer> heights = new ConcurrentHashMap<>();
    /** Survey samples per settlement as {x, z, groundY} triples. */
    private final Map<Long, int[]> grids = new ConcurrentHashMap<>();
    /** Survey samples that were in water, per settlement, as {x, z} pairs (decides the docks). */
    private final Map<Long, int[]> water = new ConcurrentHashMap<>();
    /** Climate (Palette.Climate name) sampled at each settlement's centre during the survey. */
    private final Map<Long, String> climates = new ConcurrentHashMap<>();
    private final Set<Long> pending = ConcurrentHashMap.newKeySet();
    private volatile boolean dirty;

    public HeightStore(File file, Logger log) {
        this.file = file;
        this.log = log;
        load();
    }

    public static long chunkKey(int cx, int cz) {
        return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
    }

    public static int keyX(long key) {
        return (int) (key >> 32);
    }

    public static int keyZ(long key) {
        return (int) key;
    }

    public int height(long settlementId) {
        return heights.getOrDefault(settlementId, UNKNOWN);
    }

    public void setHeight(long settlementId, int y) {
        heights.put(settlementId, y);
        dirty = true;
    }

    public int[] grid(long settlementId) {
        return grids.getOrDefault(settlementId, new int[0]);
    }

    public void setGrid(long settlementId, int[] grid) {
        grids.put(settlementId, grid);
        dirty = true;
    }

    public int[] water(long settlementId) {
        return water.getOrDefault(settlementId, new int[0]);
    }

    public void setWater(long settlementId, int[] xz) {
        water.put(settlementId, xz);
        dirty = true;
    }

    public String climate(long settlementId) {
        return climates.get(settlementId);
    }

    public void setClimate(long settlementId, String climate) {
        climates.put(settlementId, climate);
        dirty = true;
    }

    public void addPending(int cx, int cz) {
        if (pending.add(chunkKey(cx, cz))) dirty = true;
    }

    public boolean removePending(int cx, int cz) {
        boolean r = pending.remove(chunkKey(cx, cz));
        if (r) dirty = true;
        return r;
    }

    public boolean isPending(int cx, int cz) {
        return pending.contains(chunkKey(cx, cz));
    }

    public List<Long> pendingSnapshot() {
        return new ArrayList<>(pending);
    }

    public int pendingCount() {
        return pending.size();
    }

    private void load() {
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection h = y.getConfigurationSection("heights");
        if (h != null) {
            for (String k : h.getKeys(false)) {
                try {
                    heights.put(Long.parseLong(k), h.getInt(k));
                } catch (NumberFormatException ignored) {
                    // skip corrupt entry
                }
            }
        }
        ConfigurationSection cl = y.getConfigurationSection("climates");
        if (cl != null) {
            for (String k : cl.getKeys(false)) {
                try {
                    climates.put(Long.parseLong(k), cl.getString(k));
                } catch (NumberFormatException ignored) {
                    // skip corrupt entry
                }
            }
        }
        ConfigurationSection g = y.getConfigurationSection("grids");
        if (g != null) {
            for (String k : g.getKeys(false)) {
                try {
                    String[] parts = g.getString(k, "").trim().split("[ ,]+");
                    if (parts.length < 3 || parts[0].isEmpty()) continue;
                    int[] arr = new int[parts.length - parts.length % 3];
                    for (int i = 0; i < arr.length; i++) arr[i] = Integer.parseInt(parts[i]);
                    grids.put(Long.parseLong(k), arr);
                } catch (NumberFormatException ignored) {
                    // skip corrupt entry
                }
            }
        }
        ConfigurationSection wa = y.getConfigurationSection("water");
        if (wa != null) {
            for (String k : wa.getKeys(false)) {
                try {
                    String[] parts = wa.getString(k, "").trim().split("[ ,]+");
                    if (parts.length < 2 || parts[0].isEmpty()) continue;
                    int[] arr = new int[parts.length - parts.length % 2];
                    for (int i = 0; i < arr.length; i++) arr[i] = Integer.parseInt(parts[i]);
                    water.put(Long.parseLong(k), arr);
                } catch (NumberFormatException ignored) {
                    // skip corrupt entry
                }
            }
        }
        for (String s : y.getStringList("pending")) {
            String[] p = s.split(",");
            if (p.length == 2) {
                try {
                    pending.add(chunkKey(Integer.parseInt(p[0].trim()), Integer.parseInt(p[1].trim())));
                } catch (NumberFormatException ignored) {
                    // skip corrupt entry
                }
            }
        }
    }

    public void saveIfDirty() {
        if (!dirty) return;
        dirty = false;
        YamlConfiguration y = new YamlConfiguration();
        y.options().setHeader(List.of(
                "SignolegisRPG world generator data. Surveyed settlement base heights (by settlement id) and",
                "chunks waiting to be built. Deleting this file makes settlements be re-surveyed."));
        heights.forEach((id, h) -> y.set("heights." + id, h));
        climates.forEach((id, c) -> y.set("climates." + id, c));
        grids.forEach((id, arr) -> {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i + 2 < arr.length; i += 3) {
                if (sb.length() > 0) sb.append(' ');
                sb.append(arr[i]).append(',').append(arr[i + 1]).append(',').append(arr[i + 2]);
            }
            y.set("grids." + id, sb.toString());
        });
        water.forEach((id, arr) -> {
            if (arr.length < 2) return;
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i + 1 < arr.length; i += 2) {
                if (sb.length() > 0) sb.append(' ');
                sb.append(arr[i]).append(',').append(arr[i + 1]);
            }
            y.set("water." + id, sb.toString());
        });
        List<String> p = new ArrayList<>(pending.size());
        for (long k : pending) p.add(keyX(k) + "," + keyZ(k));
        y.set("pending", p);
        try {
            file.getParentFile().mkdirs();
            y.save(file);
        } catch (IOException e) {
            dirty = true;
            log.log(Level.WARNING, "Could not save " + file, e);
        }
    }
}
