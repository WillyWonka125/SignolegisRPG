package io.github.willywonka125.SignolegisRPG.worldgen.plan;

import static org.junit.jupiter.api.Assertions.*;

import io.github.willywonka125.SignolegisRPG.worldgen.config.GenConfig;
import java.util.HashMap;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class CountrysidePlannerTest {

    private static GenConfig config() throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        try (var in = CountrysidePlannerTest.class.getResourceAsStream("/config.yml")) {
            y.loadFromString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
        }
        return GenConfig.load(y, null);
    }

    private static CountrysidePlanner planner(long seed, GenConfig cfg) {
        SettlementPlanner sp = new SettlementPlanner(seed, cfg);
        return new CountrysidePlanner(seed, cfg, sp, new DungeonPlanner(seed, cfg));
    }

    @Test
    void sitesAvoidSettlementsAndRoads() throws Exception {
        GenConfig cfg = config();
        long seed = 777L;
        SettlementPlanner sp = new SettlementPlanner(seed, cfg);
        CountrysidePlanner cp = new CountrysidePlanner(seed, cfg, sp, new DungeonPlanner(seed, cfg));
        Map<String, Integer> counts = new HashMap<>();
        double[] out = new double[4];
        int C = cfg.countrysideCell;
        for (int gx = -60; gx <= 60; gx++) {
            for (int gz = -60; gz <= 60; gz++) {
                CountrysidePlanner.Site s = cp.cellSite(gx, gz);
                if (s == null) continue;
                counts.merge(s.type(), 1, Integer::sum);
                // Inside its own cell, away from the cell border (room for fields)
                assertEquals(gx, Math.floorDiv(s.cx(), C));
                assertEquals(gz, Math.floorDiv(s.cz(), C));
                // Not inside any settlement's terrain influence
                Settlement own = sp.settlementInRegion(Math.floorDiv(s.cx(), cfg.regionSize), Math.floorDiv(s.cz(), cfg.regionSize));
                if (own != null) assertFalse(sp.near(own, s.cx(), s.cz(), cfg.blendChunks()), "site inside settlement influence");
                // No road through the chunk
                for (Road r : sp.roadsNear(s.cx(), s.cz())) {
                    r.nearest(s.centerX(), s.centerZ(), out);
                    assertTrue(out[0] >= 13, "road through site chunk");
                }
                // Fields are neighbours of the farmstead
                for (int[] f : s.fields()) {
                    assertTrue(Math.abs(f[0] - s.cx()) <= 1 && Math.abs(f[1] - s.cz()) <= 1);
                    assertNotNull(cp.fieldAt(f[0], f[1]));
                }
                assertTrue(cp.sitesInChunk(s.cx(), s.cz()).contains(s));
                assertFalse(s.name().isBlank());
            }
        }
        assertTrue(counts.getOrDefault("farmstead", 0) > 200, counts.toString());
        assertTrue(counts.getOrDefault("cottage", 0) > 100, counts.toString());
        // Exceedingly rare
        assertTrue(counts.getOrDefault("wizard_tower", 0) <= 20, counts.toString());
    }

    @Test
    void innsSitBesideRoads() throws Exception {
        GenConfig cfg = config();
        long seed = 4242L;
        SettlementPlanner sp = new SettlementPlanner(seed, cfg);
        CountrysidePlanner cp = new CountrysidePlanner(seed, cfg, sp, new DungeonPlanner(seed, cfg));
        int inns = 0;
        double[] out = new double[4];
        for (int rx = -6; rx <= 6; rx++) {
            for (int rz = -6; rz <= 6; rz++) {
                for (Road r : sp.roadsFrom(rx, rz)) {
                    for (CountrysidePlanner.Site inn : cp.inns(r)) {
                        inns++;
                        r.nearest(inn.centerX(), inn.centerZ(), out);
                        assertTrue(out[0] < 30, "inn too far from its road: " + out[0]);
                        assertTrue(cp.sitesInChunk(inn.cx(), inn.cz()).stream().anyMatch(s -> s.id() == inn.id()),
                                "inn not discoverable from its chunk");
                        assertFalse(Double.isNaN(inn.roadX()));
                        assertTrue(inn.name().startsWith("The "));
                    }
                }
            }
        }
        assertTrue(inns > 20, "inns " + inns);
    }

    @Test
    void deterministicAndSearchable() throws Exception {
        GenConfig cfg = config();
        CountrysidePlanner a = planner(99L, cfg), b = planner(99L, cfg);
        for (int gx = -10; gx <= 10; gx++) {
            for (int gz = -10; gz <= 10; gz++) {
                CountrysidePlanner.Site sa = a.cellSite(gx, gz), sb = b.cellSite(gx, gz);
                assertEquals(sa == null, sb == null);
                if (sa != null) {
                    assertEquals(sa.id(), sb.id());
                    assertEquals(sa.type(), sb.type());
                    assertEquals(sa.cx(), sb.cx());
                }
            }
        }
        for (String type : GenConfig.COUNTRYSIDE_TYPES) {
            int max = type.equals("wizard_tower") ? 60000 : 20000;
            CountrysidePlanner.Site s = a.nearest(0, 0, type, max, x -> true);
            assertNotNull(s, "no " + type + " found");
            assertEquals(type, s.type());
        }
    }
}
