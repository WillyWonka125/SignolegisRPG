package io.github.willywonka125.SignolegisRPG.worldgen.plan;

import static org.junit.jupiter.api.Assertions.*;

import io.github.willywonka125.SignolegisRPG.worldgen.config.GenConfig;
import io.github.willywonka125.SignolegisRPG.worldgen.config.Style;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Dungeon.Cell;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Dungeon.Feature;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Dungeon.RoomType;
import java.util.ArrayDeque;
import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class DungeonPlannerTest {

    private static GenConfig config() throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        try (var in = DungeonPlannerTest.class.getResourceAsStream("/config.yml")) {
            y.loadFromString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
        }
        return GenConfig.load(y, null);
    }

    @Test
    void dungeonsAreWellFormed() throws Exception {
        GenConfig cfg = config();
        DungeonPlanner p = new DungeonPlanner(1234L, cfg);
        int found = 0;
        for (int rx = -15; rx <= 15; rx++) {
            for (int rz = -15; rz <= 15; rz++) {
                Dungeon d = p.dungeonInRegion(rx, rz);
                if (d == null) continue;
                found++;
                // Chunk aligned and inside its region
                assertEquals(0, Math.floorMod(d.originX(), 16));
                assertEquals(0, Math.floorMod(d.originZ(), 16));
                int R = cfg.dungeonRegion * 16;
                assertEquals(rx, Math.floorDiv(d.minX(), R));
                assertEquals(rx, Math.floorDiv(d.maxX(), R));
                assertEquals(rz, Math.floorDiv(d.minZ(), R));
                assertEquals(rz, Math.floorDiv(d.maxZ(), R));
                assertTrue(d.floorY() >= cfg.dungeonMinY && d.floorY() <= cfg.dungeonMaxY);
                assertTrue(d.tier() >= 1 && d.tier() <= 5);
                assertNotEquals(d.entrance(), d.boss());
                assertEquals(RoomType.ENTRANCE, d.cells().get(d.entrance()).type());
                assertEquals(RoomType.BOSS, d.cells().get(d.boss()).type());
                assertTrue(d.cells().stream().anyMatch(c -> c.type() == RoomType.SPAWNER));
                assertAllConnected(d);
                for (Cell c : d.cells()) {
                    for (Feature f : c.features()) {
                        // Features sit inside the room, away from walls and doorways.
                        assertTrue(f.x() >= 1 && f.x() <= 6 && f.z() >= 1 && f.z() <= 6, "feature on wall");
                        assertFalse((f.x() == 3 || f.x() == 4) && (f.z() == 1 || f.z() == 6)
                                && f.type() == Dungeon.FeatureType.CHEST, "chest in doorway line");
                    }
                }
                // Planner is a pure function of the seed.
                Dungeon again = new DungeonPlanner(1234L, cfg).dungeonInRegion(rx, rz);
                assertEquals(d.id(), again.id());
                assertEquals(d.name(), again.name());
                assertEquals(d.floorY(), again.floorY());
            }
        }
        assertTrue(found > 300, "found " + found); // 0.6 of 961 regions
    }

    private static void assertAllConnected(Dungeon d) {
        int n = d.cells().size();
        boolean[] seen = new boolean[n];
        ArrayDeque<Integer> q = new ArrayDeque<>(List.of(d.entrance()));
        seen[d.entrance()] = true;
        int count = 1;
        int[] dx = {0, 0, 1, -1}, dz = {-1, 1, 0, 0}, opp = {1, 0, 3, 2};
        while (!q.isEmpty()) {
            Cell c = d.cells().get(q.poll());
            for (int k = 0; k < 4; k++) {
                if (!c.open()[k]) continue;
                int nx = c.gx() + dx[k], nz = c.gz() + dz[k];
                assertTrue(nx >= 0 && nx < d.cellsX() && nz >= 0 && nz < d.cellsZ(), "opening leads outside");
                Cell nb = d.cell(nx, nz);
                assertTrue(nb.open()[opp[k]], "one-way opening");
                int ni = nx * d.cellsZ() + nz;
                if (!seen[ni]) {
                    seen[ni] = true;
                    count++;
                    q.add(ni);
                }
            }
        }
        assertEquals(n, count, "unreachable rooms");
    }

    @Test
    void namesAreDeterministicAndVaried() {
        assertEquals(Names.settlement(42, Style.TOWN, false), Names.settlement(42, Style.TOWN, false));
        assertTrue(Names.settlement(42, Style.TOWN, true).startsWith("Ruins of "));
        java.util.Set<String> names = new java.util.HashSet<>();
        for (long i = 0; i < 200; i++) names.add(Names.settlement(Hash.mix(i), Style.VILLAGE, false));
        assertTrue(names.size() > 150, "too many duplicate names: " + names.size());
        assertFalse(Names.dungeon(7, true).isBlank());
    }
}
