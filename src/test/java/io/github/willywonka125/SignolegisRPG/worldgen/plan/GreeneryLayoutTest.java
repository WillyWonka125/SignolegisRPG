package io.github.willywonka125.SignolegisRPG.worldgen.plan;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.willywonka125.SignolegisRPG.worldgen.config.GenConfig;
import io.github.willywonka125.SignolegisRPG.worldgen.config.Style;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.SettlementLayout.Green;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.SettlementLayout.GreenKind;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.SettlementLayout.Lot;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.SettlementLayout.Prog;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

/** Fields around hamlets, trees on open land, villagers in the streets. */
class GreeneryLayoutTest {

    private static List<SettlementLayout> layouts(SettlementPlanner p) {
        List<SettlementLayout> out = new ArrayList<>();
        for (int rx = -8; rx <= 8; rx++) {
            for (int rz = -8; rz <= 8; rz++) {
                Settlement s = p.settlementInRegion(rx, rz);
                if (s != null) out.add(p.layout(s));
            }
        }
        return out;
    }

    private static SettlementPlanner planner() throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        try (var in = GreeneryLayoutTest.class.getResourceAsStream("/config.yml")) {
            y.loadFromString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
        }
        return new SettlementPlanner(7L, GenConfig.load(y, null));
    }

    private static boolean inside(Lot l, int x, int z, int pad) {
        return x >= l.x0() - pad && x <= l.x1() + pad && z >= l.z0() - pad && z <= l.z1() + pad;
    }

    @Test
    void hamletsHaveFieldsAndTreesStayClear() throws Exception {
        SettlementPlanner p = planner();
        int hamlets = 0, withFields = 0, trees = 0, bigTrees = 0, walkers = 0;
        for (SettlementLayout l : layouts(p)) {
            Settlement s = l.settlement;
            long fields = l.lots.stream().filter(x -> x.prog() == Prog.FIELD).count();
            if (s.type().name().equals("hamlet")) {
                hamlets++;
                if (fields >= 3) withFields++;
            } else {
                assertTrue(fields == 0, "only hamlets get fields by default");
            }
            if (s.type().style() == Style.CITY) assertFalse(l.walkers.isEmpty(), "cities have villagers in the streets");
            walkers += l.walkers.size();
            for (Green g : l.greenery) {
                if (g.kind() != GreenKind.TREE && g.kind() != GreenKind.TALL_TREE && g.kind() != GreenKind.BIG_TREE) continue;
                trees++;
                if (g.kind() == GreenKind.BIG_TREE) bigTrees++;
                // The trunk keeps clear of lots and their margins; the crown never covers a building.
                for (Lot lot : l.lots) {
                    assertFalse(inside(lot, g.x(), g.z(), 2), "trunk too close to a lot in " + s.type().name());
                    boolean building = lot.prog() != Prog.GARDEN && lot.prog() != Prog.FARM && lot.prog() != Prog.FIELD;
                    if (building) assertFalse(inside(lot, g.x(), g.z(), 2), "crown over a building");
                }
                double[] out = new double[4];
                for (SettlementLayout.Street st : l.streets) {
                    st.nearest(g.x() + 0.5, g.z() + 0.5, out);
                    assertTrue(out[0] > st.width() / 2 + 0.5, "trunk on or next to a street");
                }
            }
        }
        assertTrue(hamlets > 0 && withFields * 2 >= hamlets, "most hamlets have fields: " + withFields + "/" + hamlets);
        assertTrue(trees > 50, "trees planted: " + trees);
        assertTrue(bigTrees > 10, "full-grown trees planted: " + bigTrees);
        assertTrue(walkers > 20, "walkers: " + walkers);
    }

    @Test
    void doorPathsStayFree() throws Exception {
        SettlementPlanner p = planner();
        for (SettlementLayout l : layouts(p)) {
            for (Lot lot : l.lots) {
                if (lot.prog() == Prog.GARDEN || lot.prog() == Prog.FARM || lot.prog() == Prog.FIELD) continue;
                int[] d = lot.doorstep();
                for (Lot other : l.lots) {
                    if (other != lot) assertFalse(inside(other, d[0], d[1], 0), "a lot covers another's doorstep");
                }
                for (Green g : l.greenery) {
                    // Tree crowns may hang over a doorstep (leaves start 3+ blocks up); trunks and low plants may not.
                    boolean tree = g.kind() == GreenKind.TREE || g.kind() == GreenKind.TALL_TREE;
                    boolean big = g.kind() == GreenKind.BIG_TREE; // 2x2 trunk at x..x+1, z..z+1
                    int reach = tree ? 0 : big ? 0 : g.kind().reach;
                    int ox = d[0] - g.x(), oz = d[1] - g.z();
                    boolean hit = big ? ox >= 0 && ox <= 1 && oz >= 0 && oz <= 1
                            : Math.abs(ox) <= reach && Math.abs(oz) <= reach;
                    assertFalse(hit, "planting on a doorstep");
                }
            }
        }
    }
}
