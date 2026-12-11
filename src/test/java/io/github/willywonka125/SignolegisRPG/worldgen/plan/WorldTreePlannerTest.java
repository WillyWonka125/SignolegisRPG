package io.github.willywonka125.SignolegisRPG.worldgen.plan;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.willywonka125.SignolegisRPG.worldgen.config.GenConfig;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

/** World trees: rare, only in empty regions, never crossed by roads. */
class WorldTreePlannerTest {

    private static SettlementPlanner planner(long seed) throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        try (var in = WorldTreePlannerTest.class.getResourceAsStream("/config.yml")) {
            y.loadFromString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
        }
        return new SettlementPlanner(seed, GenConfig.load(y, null));
    }

    @Test
    void rareAndClearOfSettlementsAndRoads() throws Exception {
        SettlementPlanner p = planner(7L);
        GenConfig cfg = p.config();
        int R = cfg.regionSize * 16;
        int span = 30; // regions per side, centred on 0,0
        List<WorldTree> trees = new ArrayList<>();
        for (int rx = -span / 2; rx < span / 2; rx++) {
            for (int rz = -span / 2; rz < span / 2; rz++) {
                WorldTree t = p.worldTrees().inRegion(rx, rz);
                if (t == null) continue;
                trees.add(t);
                assertNull(p.settlementInRegion(rx, rz), "a world tree shares its region with a settlement");
                assertNull(p.volcanoes().inRegion(rx, rz), "a world tree shares its region with a volcano");
                assertTrue(t.zone() < R / 2, "tree zone too big for a region: " + t.zone());
                assertTrue(t.radius() + 6 <= 16, "trunk too wide for a chunk's reach");
            }
        }
        double area = Math.pow(span * (double) R, 2);
        double perTree = Math.sqrt(area / Math.max(1, trees.size()));
        System.out.println("world trees: " + trees.size() + " in " + (span * R) + "^2 blocks, one per ~" + (int) perTree
                + " blocks; nearest to 0,0: " + trees.stream()
                .min(java.util.Comparator.comparingDouble(t -> Math.hypot(t.x(), t.z())))
                .map(t -> t.name() + " at " + t.x() + "," + t.z()).orElse("none"));
        // Slightly more common than wizard towers (about one per 2600 blocks), still rare.
        assertTrue(perTree > 1500 && perTree < 3000, "spacing " + perTree);
        for (int rx = -span / 2; rx < span / 2; rx++) {
            for (int rz = -span / 2; rz < span / 2; rz++) {
                for (Road r : p.roadsFrom(rx, rz)) {
                    assertTrue(!p.worldTrees().blocksRoad(r), "a road crosses a world tree");
                }
            }
        }
    }
}
