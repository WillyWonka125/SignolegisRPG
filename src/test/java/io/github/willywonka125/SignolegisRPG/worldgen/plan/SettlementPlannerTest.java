package io.github.willywonka125.SignolegisRPG.worldgen.plan;

import static org.junit.jupiter.api.Assertions.*;

import io.github.willywonka125.SignolegisRPG.worldgen.config.GenConfig;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class SettlementPlannerTest {

    private static GenConfig config() throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        try (var in = SettlementPlannerTest.class.getResourceAsStream("/config.yml")) {
            y.loadFromString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
        }
        return GenConfig.load(y, null);
    }

    @Test
    void configParsesAllTypes() throws Exception {
        GenConfig cfg = config();
        assertEquals(List.of("hamlet", "village", "town", "city", "ruins"),
                cfg.types.stream().map(t -> t.name()).toList());
        assertTrue(cfg.types.get(4).ruined());
    }

    @Test
    void layoutIsDeterministicAcrossInstances() throws Exception {
        GenConfig cfg = config();
        SettlementPlanner a = new SettlementPlanner(12345L, cfg);
        SettlementPlanner b = new SettlementPlanner(12345L, cfg);
        for (int rx = -5; rx <= 5; rx++) {
            for (int rz = -5; rz <= 5; rz++) {
                Settlement sa = a.settlementInRegion(rx, rz), sb = b.settlementInRegion(rx, rz);
                assertEquals(sa == null, sb == null);
                if (sa == null) continue;
                assertEquals(sa.centerCX(), sb.centerCX());
                assertEquals(sa.centerCZ(), sb.centerCZ());
                assertEquals(sa.type().name(), sb.type().name());
                SettlementLayout la = a.layout(sa), lb = b.layout(sb);
                assertEquals(la.lots.size(), lb.lots.size());
                assertEquals(la.streets.size(), lb.streets.size());
                for (int i = 0; i < la.lots.size(); i++) assertEquals(la.lots.get(i), lb.lots.get(i));
            }
        }
    }

    @Test
    void settlementsStayInsideTheirRegion() throws Exception {
        GenConfig cfg = config();
        SettlementPlanner p = new SettlementPlanner(-987654321L, cfg);
        int found = 0;
        for (int rx = -20; rx <= 20; rx++) {
            for (int rz = -20; rz <= 20; rz++) {
                Settlement s = p.settlementInRegion(rx, rz);
                if (s == null) continue;
                found++;
                int r = s.radius();
                assertEquals(rx, Math.floorDiv(s.centerCX() - r - 1, cfg.regionSize));
                assertEquals(rx, Math.floorDiv(s.centerCX() + r + 1, cfg.regionSize));
                assertEquals(rz, Math.floorDiv(s.centerCZ() - r - 1, cfg.regionSize));
                assertEquals(rz, Math.floorDiv(s.centerCZ() + r + 1, cfg.regionSize));
                // The plaza chunk and main street ends are always part of the settlement.
                assertSame(s, p.settlementContaining(s.centerCX(), s.centerCZ()));
                assertSame(s, p.settlementContaining(s.centerCX() + r, s.centerCZ()));
                assertSame(s, p.settlementContaining(s.centerCX() - r, s.centerCZ()));
            }
        }
        // 0.8 chance per region over 1681 regions
        assertTrue(found > 1200 && found < 1500, "found " + found);
    }

    @Test
    void typeMixRoughlyMatchesWeights() throws Exception {
        GenConfig cfg = config();
        SettlementPlanner p = new SettlementPlanner(42L, cfg);
        Map<String, Integer> counts = new HashMap<>();
        int total = 0;
        for (int rx = -40; rx < 40; rx++) {
            for (int rz = -40; rz < 40; rz++) {
                Settlement s = p.settlementInRegion(rx, rz);
                if (s == null) continue;
                counts.merge(s.type().name(), 1, Integer::sum);
                total++;
            }
        }
        double cityShare = counts.getOrDefault("city", 0) / (double) total;
        assertEquals(8.0 / 95, cityShare, 0.02);
    }

    @Test
    void organicLayoutsAreConsistent() throws Exception {
        GenConfig cfg = config();
        SettlementPlanner p = new SettlementPlanner(7L, cfg);
        double[] out = new double[4];
        int cities = 0, castles = 0, walled = 0, churches = 0, townsOrCities = 0;
        for (int rx = -6; rx <= 6; rx++) {
            for (int rz = -6; rz <= 6; rz++) {
                Settlement s = p.settlementInRegion(rx, rz);
                if (s == null) continue;
                SettlementLayout l = p.layout(s);
                var style = s.type().style();
                assertEquals(s.type().mainAxes() == 2 ? 4 : 2, l.gates.size());
                if (style == io.github.willywonka125.SignolegisRPG.worldgen.config.Style.CITY) {
                    cities++;
                    if (l.castle != null) castles++;
                    if (l.wall != null) walled++;
                }
                if (style != io.github.willywonka125.SignolegisRPG.worldgen.config.Style.VILLAGE) {
                    townsOrCities++;
                    if (l.lots.stream().anyMatch(x -> x.prog() == SettlementLayout.Prog.CHURCH)) churches++;
                }
                int buildings = 0;
                for (int i = 0; i < l.lots.size(); i++) {
                    SettlementLayout.Lot a = l.lots.get(i);
                    if (a.prog() != SettlementLayout.Prog.GARDEN && a.prog() != SettlementLayout.Prog.FARM) buildings++;
                    // Every chunk the lot touches belongs to the settlement (so it's levelled)
                    for (int x = a.x0(); x <= a.x1(); x += Math.max(1, a.x1() - a.x0())) {
                        for (int z = a.z0(); z <= a.z1(); z += Math.max(1, a.z1() - a.z0())) {
                            assertTrue(p.contains(s, x >> 4, z >> 4), "lot outside settlement");
                        }
                    }
                    // No street runs through a lot
                    for (SettlementLayout.Street st : l.streets) {
                        if (!st.touches(a.x0(), a.z0(), a.x1(), a.z1())) continue;
                        for (int x = a.x0(); x <= a.x1(); x++) {
                            for (int z = a.z0(); z <= a.z1(); z++) {
                                st.nearest(x + 0.5, z + 0.5, out);
                                assertTrue(out[0] > st.width() / 2 - 0.01, "street through lot");
                            }
                        }
                    }
                    // Lots never overlap
                    for (int j = i + 1; j < l.lots.size(); j++) {
                        SettlementLayout.Lot b = l.lots.get(j);
                        boolean overlap = a.x0() <= b.x1() && b.x0() <= a.x1() && a.z0() <= b.z1() && b.z0() <= a.z1();
                        assertFalse(overlap, "overlapping lots");
                    }
                    // Never on the town wall
                    if (l.wall != null) assertTrue(l.wall.distance(a.centerX() + 0.5, a.centerZ() + 0.5) > 3, "lot on the wall");
                    // And never in the castle
                    if (l.castle != null) {
                        boolean inCastle = a.x0() <= l.castle.x1() && l.castle.x0() <= a.x1()
                                && a.z0() <= l.castle.z1() && l.castle.z0() <= a.z1();
                        assertFalse(inCastle, "lot inside castle");
                    }
                }
                // Dense: plenty of buildings for the area
                int r2 = s.radius() * s.radius();
                int minBuildings = switch (style) {
                    case VILLAGE -> 4;
                    case TOWN -> Math.max(10, (int) (1.2 * r2));
                    case CITY -> 2 * r2;
                };
                assertTrue(buildings >= minBuildings, s.type().name() + " r" + s.radius() + " has only " + buildings + " buildings");
            }
        }
        assertTrue(cities > 0 && castles == cities, "castles " + castles + "/" + cities);
        assertTrue(walled * 2 >= cities, "walls " + walled + "/" + cities);
        assertTrue(churches * 10 >= townsOrCities * 7, "churches " + churches + "/" + townsOrCities);
    }

    @Test
    void roadsConnectGates() throws Exception {
        GenConfig cfg = config();
        SettlementPlanner p = new SettlementPlanner(99L, cfg);
        int roads = 0;
        for (int rx = -5; rx <= 5; rx++) {
            for (int rz = -5; rz <= 5; rz++) {
                for (Road r : p.roadsFrom(rx, rz)) {
                    roads++;
                    Settlement a = p.settlementInRegion(rx, rz);
                    double[] g = p.gate(a, 0, 0); // just sanity: gate lies on settlement edge chunk
                    assertNotNull(g);
                    // Road starts at a gate of its owner settlement, inside the owner's region.
                    int startCX = Math.floorDiv((int) Math.floor(r.xs()[0]), 16);
                    int startCZ = Math.floorDiv((int) Math.floor(r.zs()[0]), 16);
                    assertSame(a, p.settlementContaining(startCX, startCZ));
                    // And it can be found from a chunk along the way.
                    int mid = r.xs().length / 2;
                    int mcx = Math.floorDiv((int) Math.floor(r.xs()[mid]), 16);
                    int mcz = Math.floorDiv((int) Math.floor(r.zs()[mid]), 16);
                    assertTrue(p.roadsNear(mcx, mcz).contains(r), "road not discoverable from its own chunk");
                }
            }
        }
        assertTrue(roads > 50, "roads " + roads);
    }
}
