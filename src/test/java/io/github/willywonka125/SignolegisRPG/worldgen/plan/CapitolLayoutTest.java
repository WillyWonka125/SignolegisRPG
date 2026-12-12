package io.github.willywonka125.SignolegisRPG.worldgen.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.willywonka125.SignolegisRPG.worldgen.config.GenConfig;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.SettlementLayout.Prog;
import java.util.EnumMap;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class CapitolLayoutTest {

    private static final double[] ZONES = {0, 10000, 20000, 40000, 80000, 170000};

    private static SettlementPlanner planner(long seed) {
        return new SettlementPlanner(seed, GenConfig.load(new YamlConfiguration(), null, ZONES));
    }

    @Test
    void oneCapitolPerDirectionInEachMiddleZone() {
        SettlementPlanner p = planner(42L);
        var all = p.capitols().all();
        assertEquals(16, all.size());
        for (var c : all) {
            assertTrue(c.zone() >= 2 && c.zone() <= 5, "zone " + c.zone());
            double d = Math.hypot(c.blockX(), c.blockZ());
            assertTrue(d >= ZONES[c.zone() - 1] && d < ZONES[c.zone()], "capitol at " + d + " outside zone " + c.zone());
            Settlement s = p.settlementInRegion(c.regionX(), c.regionZ());
            assertNotNull(s);
            assertEquals("capitol", s.type().name());
            assertNull(p.volcanoes().inRegion(c.regionX(), c.regionZ()));
            assertTrue(p.name(s).contains(", Capitol of the "), p.name(s));
        }
        // Found from anywhere, however far
        assertNotNull(p.nearest(0, 0, "capitol", 1));
    }

    @Test
    void noCapitolsWithoutZones() {
        SettlementPlanner p = new SettlementPlanner(42L, GenConfig.load(new YamlConfiguration(), null));
        assertTrue(p.capitols().all().isEmpty());
        assertTrue(p.config().types.stream().noneMatch(t -> t.name().equals("capitol")));
    }

    @Test
    void capitolHasPalaceCathedralManorsAndGates() {
        SettlementPlanner p = planner(7L);
        var c = p.capitols().all().get(0);
        Settlement s = p.settlementInRegion(c.regionX(), c.regionZ());
        SettlementLayout l = p.layout(s);
        assertNotNull(l.castle);
        assertTrue(l.castle.palace());
        assertNotNull(l.wall);
        assertTrue(l.wall.stone());
        assertEquals(8, l.wall.gates().size());
        Map<Prog, Integer> n = new EnumMap<>(Prog.class);
        for (var lot : l.lots) n.merge(lot.prog(), 1, Integer::sum);
        assertEquals(1, n.getOrDefault(Prog.CATHEDRAL, 0), n.toString());
        int manors = n.getOrDefault(Prog.MANOR, 0);
        assertTrue(manors >= 1 && manors <= 3, n.toString());
        for (Prog want : new Prog[]{Prog.BAKERY, Prog.APOTHECARY, Prog.GUARDHOUSE, Prog.STABLE, Prog.DOCK}) {
            assertTrue(n.getOrDefault(want, 0) > 0, "no " + want + " in " + n);
        }
    }

    @Test
    void namesAndFeaturesAreStableAndFitSigns() {
        SettlementPlanner p = planner(7L);
        var c = p.capitols().all().get(1);
        SettlementLayout l = p.layout(p.settlementInRegion(c.regionX(), c.regionZ()));
        int homes = 0;
        for (var lot : l.lots) {
            String name = BuildingNames.name(lot);
            assertEquals(name, BuildingNames.name(lot));
            if (BuildingNames.hasSign(lot.prog())) {
                assertFalse(name.isEmpty(), lot.prog().toString());
                assertEquals(4, BuildingNames.signLines(name).length);
            }
            var f = BuildingNames.feature(lot);
            assertEquals(lot.prog().isHome(), f != null);
            if (f != null) homes++;
        }
        assertTrue(homes > 50);
    }
}
