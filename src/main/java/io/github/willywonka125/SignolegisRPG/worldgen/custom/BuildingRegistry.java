package io.github.willywonka125.SignolegisRPG.worldgen.custom;

import io.github.willywonka125.SignolegisRPG.worldgen.config.Style;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * The loaded building definitions: those bundled in the jar (listed in buildings/index.txt) plus any
 * *.yml in the plugin's buildings folder, which win on the same id. Layouts consult this while
 * generating, so changing it only affects chunks generated afterwards.
 */
public final class BuildingRegistry {
    private BuildingRegistry() {}

    /** Most of a settlement's ordinary houses that may be swapped for special buildings. */
    private static final double MAX_SWAP = 0.5;

    private static volatile Map<String, BuildingDef> defs = Map.of();
    private static volatile List<BuildingDef> ordered = List.of();
    /** Id (or file) -> what's wrong with it, from the last load. */
    private static volatile Map<String, String> problems = Map.of();

    /** Testing aid (worldgen.yml buildings.force): half of all ordinary lots become this building. */
    public static volatile String force = "";

    public static Map<String, BuildingDef> all() {
        return defs;
    }

    public static BuildingDef get(String id) {
        return id == null ? null : defs.get(id);
    }

    public static Map<String, String> problems() {
        return problems;
    }

    /** Reads the bundled buildings and then the folder. Never throws: bad files are skipped and reported. */
    public static void load(File folder, Logger log) {
        Map<String, BuildingDef> out = new TreeMap<>();
        Map<String, String> bad = new TreeMap<>();
        try (InputStream in = BuildingRegistry.class.getResourceAsStream("/buildings/index.txt")) {
            if (in != null) {
                BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                for (String line; (line = br.readLine()) != null; ) {
                    line = line.trim();
                    if (line.isEmpty() || line.startsWith("#")) continue;
                    try (InputStream f = BuildingRegistry.class.getResourceAsStream("/buildings/" + line)) {
                        if (f == null) {
                            bad.put(line, "listed in index.txt but missing from the jar");
                            continue;
                        }
                        read(line, new InputStreamReader(f, StandardCharsets.UTF_8), out, bad);
                    }
                }
            }
        } catch (IOException e) {
            log.log(Level.WARNING, "Could not read the bundled buildings", e);
        }
        File[] files = folder == null ? null : folder.listFiles((dir, n) -> n.endsWith(".yml"));
        if (files != null) {
            java.util.Arrays.sort(files);
            for (File file : files) {
                try (java.io.Reader rd = new java.io.InputStreamReader(new java.io.FileInputStream(file), StandardCharsets.UTF_8)) {
                    read(file.getName(), rd, out, bad);
                } catch (IOException e) {
                    bad.put(file.getName(), e.getMessage());
                }
            }
        }
        defs = java.util.Collections.unmodifiableMap(out);
        List<BuildingDef> list = new ArrayList<>(out.values());
        list.sort(Comparator.comparing(BuildingDef::id));
        ordered = List.copyOf(list);
        problems = bad;
        log.info("Loaded " + out.size() + " data-driven buildings" + (bad.isEmpty() ? "" : " (" + bad.size()
                + " files skipped: " + String.join(", ", bad.keySet()) + "; /swg building check shows why)"));
    }

    /** Parses one file's text; used by load and by tests. */
    public static void read(String name, java.io.Reader reader, Map<String, BuildingDef> out, Map<String, String> bad) {
        try {
            YamlConfiguration y = new YamlConfiguration();
            y.load(reader);
            BuildingDef def = BuildingDef.parse(name, y);
            out.put(def.id(), def);
        } catch (BuildingDef.BadBuilding e) {
            bad.put(name, String.join("\n  ", e.problems));
        } catch (Exception e) {
            bad.put(name, "not valid YAML: " + e.getMessage());
        }
    }

    /**
     * Possibly picks a special building for an ordinary lot. Deterministic for the same {@code unit}
     * (a hash of the lot) and counts, so a settlement always plans the same way.
     *
     * @param distFrac distance from the settlement centre as a fraction of its radius
     * @param counts   how many of each building this settlement already has
     */
    public static BuildingDef choose(Style style, double distFrac, double unit, Map<String, Integer> counts) {
        BuildingDef forced = get(force);
        if (forced != null) return unit < 0.5 ? forced : null;
        List<BuildingDef> list = ordered;
        if (list.isEmpty()) return null;
        double total = 0;
        for (BuildingDef b : list) total += eligible(b, style, distFrac, counts);
        if (total <= 0) return null;
        double scale = total > MAX_SWAP ? MAX_SWAP / total : 1;
        double acc = 0;
        for (BuildingDef b : list) {
            acc += eligible(b, style, distFrac, counts) * scale;
            if (unit < acc) return b;
        }
        return null;
    }

    private static double eligible(BuildingDef b, Style style, double distFrac, Map<String, Integer> counts) {
        if (!b.zone().matches(distFrac) || counts.getOrDefault(b.id(), 0) >= b.max()) return 0;
        return b.weight(style);
    }
}
