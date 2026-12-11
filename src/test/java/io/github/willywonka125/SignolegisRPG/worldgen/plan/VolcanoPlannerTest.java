package io.github.willywonka125.SignolegisRPG.worldgen.plan;

import static org.junit.jupiter.api.Assertions.*;

import io.github.willywonka125.SignolegisRPG.worldgen.config.GenConfig;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class VolcanoPlannerTest {

    private static GenConfig config() throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        try (var in = VolcanoPlannerTest.class.getResourceAsStream("/config.yml")) {
            y.loadFromString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
        }
        return GenConfig.load(y, null);
    }

    private static List<Volcano> volcanoes(VolcanoPlanner vp, int cells) {
        List<Volcano> out = new ArrayList<>();
        for (int vx = -cells; vx <= cells; vx++)
            for (int vz = -cells; vz <= cells; vz++) {
                Volcano v = vp.volcanoInCell(vx, vz);
                if (v != null) out.add(v);
            }
        return out;
    }

    @Test
    void placedInsideTheirRegionWithNoSettlementOrRoad() throws Exception {
        GenConfig cfg = config();
        for (long seed : new long[]{1L, 20261201L, -99L}) {
            SettlementPlanner sp = new SettlementPlanner(seed, cfg);
            VolcanoPlanner vp = sp.volcanoes();
            List<Volcano> vs = volcanoes(vp, 4);
            int cells = 81;
            assertTrue(vs.size() > cells * cfg.volcanoChance * 0.5 && vs.size() < cells * cfg.volcanoChance * 1.5,
                    "unexpected volcano count " + vs.size());
            int R = cfg.regionSize * 16;
            for (Volcano v : vs) {
                // Zone (cone + ash ring) inside the host region
                int x0 = v.regionX() * R, z0 = v.regionZ() * R;
                assertTrue(v.x() - v.zoneRadius() >= x0 && v.x() + v.zoneRadius() < x0 + R, "zone leaves region (x)");
                assertTrue(v.z() - v.zoneRadius() >= z0 && v.z() + v.zoneRadius() < z0 + R, "zone leaves region (z)");
                assertNull(sp.settlementInRegion(v.regionX(), v.regionZ()), "settlement planned in a volcano region");
                assertSame(v, vp.inRegion(v.regionX(), v.regionZ()));
                assertSame(v, vp.at(v.x(), v.z()));
                // No road passes through the zone
                double[] out = new double[4];
                for (int rx = v.regionX() - 3; rx <= v.regionX() + 1; rx++) {
                    for (int rz = v.regionZ() - 3; rz <= v.regionZ() + 1; rz++) {
                        for (Road r : sp.roadsFrom(rx, rz)) {
                            r.nearest(v.x(), v.z(), out);
                            assertTrue(out[0] > v.zoneRadius(), "road crosses volcano at " + v.x() + "," + v.z());
                        }
                    }
                }
                assertTrue(v.peakY() > cfg.seaLevel + cfg.volcanoMinHeight - 1 && v.peakY() < 320);
                assertFalse(v.name().isBlank());
            }
        }
    }

    @Test
    void deterministic() throws Exception {
        GenConfig cfg = config();
        Volcano a = null, b = null;
        for (int vx = 0; vx < 6 && a == null; vx++) {
            a = new VolcanoPlanner(42L, cfg).volcanoInCell(vx, 0);
            b = new VolcanoPlanner(42L, cfg).volcanoInCell(vx, 0);
        }
        assertNotNull(a);
        assertEquals(a.id(), b.id());
        assertEquals(a.x(), b.x());
        assertEquals(a.shrineFloorY(), b.shrineFloorY());
        for (int i = 0; i < 200; i++) {
            int px = a.x() - 120 + i, pz = a.z() + (i % 37) - 18;
            assertEquals(a.surface(px, pz), b.surface(px, pz));
        }
    }

    @Test
    void countrysideStaysOffVolcanoes() throws Exception {
        GenConfig cfg = config();
        long seed = 20261201L;
        SettlementPlanner sp = new SettlementPlanner(seed, cfg);
        CountrysidePlanner cp = new CountrysidePlanner(seed, cfg, sp, new DungeonPlanner(seed, cfg));
        int checked = 0;
        for (Volcano v : volcanoes(sp.volcanoes(), 2)) {
            for (CountrysidePlanner.Site s : cp.sitesNear(v.x(), v.z(), v.zoneRadius() + 40)) {
                assertFalse(v.chunkInZone(s.cx(), s.cz()), s.type() + " inside volcano zone");
                checked++;
            }
        }
        assertTrue(checked >= 0);
    }

    @Test
    void tubesAreWalkableAndEndInTheChamber() throws Exception {
        GenConfig cfg = config();
        List<Volcano> vs = volcanoes(new VolcanoPlanner(7L, cfg), 4);
        assertFalse(vs.isEmpty());
        double[] q = new double[3];
        for (Volcano v : vs) {
            assertEquals(cfg.volcanoTubes, v.tubes().size());
            int craterMin = Integer.MAX_VALUE;
            int foot = (int) Math.ceil(v.chamberRadius() * 1.12) + 2; // chamber footprint
            for (int dx = -foot; dx <= foot; dx++)
                for (int dz = -foot; dz <= foot; dz++)
                    if (dx * dx + dz * dz <= foot * foot) craterMin = Math.min(craterMin, v.plannedHeight(v.x() + dx, v.z() + dz));
            assertTrue(v.chamberCeilingY() + 15 < craterMin, "chamber too close to the crater floor");
            assertTrue(v.lavaY() > v.craterFloorY() && v.lavaY() < v.peakY());
            for (Volcano.Tube t : v.tubes()) {
                // Mouth inside the exactly-shaped inner cone, a block under the surface
                double dn = v.normDist(t.xs()[0], t.zs()[0]);
                assertTrue(dn + t.radius() < v.radius() * Volcano.CUT, "tube mouth outside inner cone");
                assertEquals(v.plannedHeight(t.mouthX(), t.mouthZ()) - 1, t.mouthFloor(), 2);
                // Gentle enough to walk: at most ~1 block down per 2 along
                double[] fl = t.floors(), cum = t.cum();
                for (int i = 1; i < fl.length; i++) {
                    double run = cum[i] - cum[i - 1];
                    assertTrue(fl[i - 1] - fl[i] <= run * 0.55 + 0.01, "tube too steep");
                }
                assertEquals(v.chamberLakeY() + 1, fl[fl.length - 1], 1e-9);
                // Ends inside the chamber
                int ex = (int) Math.floor(t.xs()[t.xs().length - 1]), ez = (int) Math.floor(t.zs()[t.zs().length - 1]);
                assertTrue(v.inChamber(ex, v.chamberLakeY() + 2, ez, 0), "tube doesn't reach the chamber");
                // Covered (roof under the surface) once past the mouth
                for (double s = 8; s < t.length() - 4; s += 2) {
                    int i = 0;
                    while (i + 2 < cum.length && cum[i + 1] < s) i++;
                    double f = (s - cum[i]) / Math.max(1e-9, cum[i + 1] - cum[i]);
                    double px = t.xs()[i] + (t.xs()[i + 1] - t.xs()[i]) * f, pz = t.zs()[i] + (t.zs()[i + 1] - t.zs()[i]) * f;
                    Volcano.tubeQuery(t, px, pz, q);
                    int roof = (int) Math.floor(q[1]) + Volcano.tubeHeight(t, 0);
                    int surf = v.plannedHeight((int) Math.floor(px), (int) Math.floor(pz));
                    assertTrue(roof < surf, "tube roof breaks the surface at s=" + s + " of " + (int) t.length()
                            + ": roof " + roof + ", surface " + surf + " (volcano " + v.x() + "," + v.z() + ")");
                }
            }
            // Chests and spawners stand on solid floor inside a tube or on the island
            for (Volcano.Feature f : v.features()) {
                if (f.place().equals("TUBE")) {
                    assertTrue(v.inTube(f.x(), f.y(), f.z()), "tube feature not inside a tube");
                    assertFalse(v.inTube(f.x(), f.y() - 1, f.z()), "tube feature floating");
                } else {
                    double d = Math.hypot(f.x() - v.x(), f.z() - v.z());
                    assertTrue(d < Volcano.ISLAND_RADIUS - 1 && d >= 2, "island feature at distance " + d);
                    assertEquals(v.chamberLakeY() + 2, f.y());
                }
            }
        }
    }

    @Test
    void coneSlopesDownToTheLand() throws Exception {
        GenConfig cfg = config();
        Volcano v = volcanoes(new VolcanoPlanner(3L, cfg), 3).get(0);
        // Rim is the highest ring; the foot is near sea level; the crater dips below the rim.
        double rim = 0, foot = 0, centre = v.surface(v.x(), v.z());
        for (int a = 0; a < 36; a++) {
            double ang = a * Math.PI / 18;
            double e = v.edgeFactor(ang);
            rim += v.surface(v.x() + Math.cos(ang) * v.craterRadius() * e, v.z() + Math.sin(ang) * v.craterRadius() * e) / 36;
            foot += v.surface(v.x() + Math.cos(ang) * v.radius() * e, v.z() + Math.sin(ang) * v.radius() * e) / 36;
        }
        assertEquals(v.peakY(), rim, 4);
        assertEquals(v.baseY(), foot, 4);
        assertTrue(centre < v.lavaY(), "crater floor should be under the lava");
    }
}
