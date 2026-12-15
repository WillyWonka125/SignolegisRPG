package io.github.willywonka125.SignolegisRPG.worldgen.custom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/** Every bundled building file must parse, and index.txt must list exactly the files in the folder. */
class BundledBuildingsTest {
    private static final File DIR = new File("src/main/resources/buildings");

    @Test
    void allBundledBuildingsAreValid() throws Exception {
        Map<String, BuildingDef> defs = new TreeMap<>();
        Map<String, String> bad = new TreeMap<>();
        File[] files = DIR.listFiles((d, n) -> n.endsWith(".yml"));
        assertTrue(files != null && files.length > 0, "no buildings found in " + DIR.getAbsolutePath());
        for (File f : files) {
            try (var rd = new InputStreamReader(Files.newInputStream(f.toPath()), StandardCharsets.UTF_8)) {
                BuildingRegistry.read(f.getName(), rd, defs, bad);
            }
        }
        assertTrue(bad.isEmpty(), "broken buildings: " + bad);
        for (File f : files) {
            String id = f.getName().replace(".yml", "");
            assertTrue(defs.containsKey(id), "file " + f.getName() + " must define id: " + id);
        }
    }

    @Test
    void indexListsEveryFile() throws Exception {
        List<String> listed = new ArrayList<>();
        for (String line : Files.readAllLines(new File(DIR, "index.txt").toPath())) {
            line = line.trim();
            if (!line.isEmpty() && !line.startsWith("#")) listed.add(line);
        }
        List<String> actual = new ArrayList<>();
        for (File f : DIR.listFiles((d, n) -> n.endsWith(".yml"))) actual.add(f.getName());
        listed.sort(null);
        actual.sort(null);
        assertEquals(actual, listed, "index.txt must list exactly the .yml files in the folder");
    }
}
