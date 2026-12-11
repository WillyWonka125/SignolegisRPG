package io.github.willywonka125.SignolegisRPG.worldgen.survey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.generator.WorldInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WorldDataTest {
    private static final Logger LOG = Logger.getLogger("test");

    @TempDir
    File root;

    private static WorldInfo world(String name, UUID uid, long seed) {
        return (WorldInfo) Proxy.newProxyInstance(WorldDataTest.class.getClassLoader(), new Class<?>[]{WorldInfo.class},
                (p, m, a) -> switch (m.getName()) {
                    case "getName" -> name;
                    case "getUID" -> uid;
                    case "getSeed" -> seed;
                    default -> throw new UnsupportedOperationException(m.getName());
                });
    }

    /** A POI region file holding one building of the given settlement at x, z. */
    private void legacyPoi(String world, int x, int z, long settlement) throws IOException {
        File dir = new File(root, world + "/pois");
        dir.mkdirs();
        Files.writeString(new File(dir, "r.0.0.yml").toPath(), "pois:\n" + String.join("", java.util.stream.IntStream.range(0, 8)
                .mapToObj(i -> "  '" + (100 + i) + "':\n    kind: HOUSE\n    settlement: " + settlement + "\n    entrance: "
                        + (x + i) + ",70," + z + "\n").toList()));
    }

    private int staleFolders() {
        String[] names = root.list((d, n) -> n.contains(".stale-"));
        return names == null ? 0 : names.length;
    }

    @Test
    void freshWorldGetsMarkerOnceItHasData() throws IOException {
        UUID uid = UUID.randomUUID();
        WorldData d = WorldData.prepare(root, world("w", uid, 5), (x, z) -> 0, LOG);
        d.writeMarkerIfNeeded(LOG);
        assertFalse(new File(d.dir, "world.yml").exists(), "no data yet, so no marker (no folder for vanilla worlds)");
        Files.createDirectories(new File(d.dir, "pois").toPath());
        d.writeMarkerIfNeeded(LOG);
        assertTrue(new File(d.dir, "world.yml").exists());
        // Same world again: kept.
        WorldData.prepare(root, world("w", uid, 5), (x, z) -> 0, LOG);
        assertTrue(new File(root, "w/pois").exists());
        assertEquals(0, staleFolders());
    }

    @Test
    void recreatedWorldWithSameNameMovesOldDataAside() throws IOException {
        WorldData old = WorldData.prepare(root, world("set", UUID.randomUUID(), 5), (x, z) -> 0, LOG);
        Files.createDirectories(new File(old.dir, "pois").toPath());
        Files.writeString(old.heights.toPath(), "heights: {}\n");
        old.writeMarkerIfNeeded(LOG);

        WorldData fresh = WorldData.prepare(root, world("set", UUID.randomUUID(), 5), (x, z) -> 0, LOG);
        assertFalse(fresh.dir.exists(), "old folder moved away");
        assertFalse(fresh.heights.exists(), "old heights moved away");
        String[] moved = root.list((d, n) -> n.startsWith("set.stale-"));
        assertEquals(2, moved.length, "folder and heights file both kept under a stale name");
    }

    @Test
    void differentSeedMovesOldDataAside() throws IOException {
        UUID uid = UUID.randomUUID();
        WorldData old = WorldData.prepare(root, world("w", uid, 5), (x, z) -> 0, LOG);
        Files.createDirectories(old.dir.toPath());
        old.writeMarkerIfNeeded(LOG);
        WorldData.prepare(root, world("w", uid, 6), (x, z) -> 0, LOG);
        assertEquals(1, staleFolders());
    }

    @Test
    void legacyDataIsKeptWhenItMatchesTheSeed() throws IOException {
        legacyPoi("lords", 100, 200, 42L);
        WorldData.prepare(root, world("lords", UUID.randomUUID(), 5), (x, z) -> 42L, LOG);
        assertTrue(new File(root, "lords/pois/r.0.0.yml").exists());
        assertEquals(0, staleFolders());
    }

    @Test
    void legacyDataFromAnotherSeedIsMovedAside() throws IOException {
        legacyPoi("set", 100, 200, 42L);
        WorldData.prepare(root, world("set", UUID.randomUUID(), 5), (x, z) -> 7L, LOG);
        assertFalse(new File(root, "set").exists());
        assertEquals(1, staleFolders());
    }
}
