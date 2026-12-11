package io.github.willywonka125.SignolegisRPG.worldgen.plan;

import static org.junit.jupiter.api.Assertions.*;

import io.github.willywonka125.SignolegisRPG.worldgen.config.GenConfig;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class SettlementFieldTest {

    private static GenConfig config() throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        try (var in = SettlementFieldTest.class.getResourceAsStream("/config.yml")) {
            y.loadFromString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
        }
        return GenConfig.load(y, null);
    }

    private static Settlement city(GenConfig cfg) {
        SettlementPlanner p = new SettlementPlanner(5L, cfg);
        for (int rx = 0; rx < 200; rx++) {
            Settlement s = p.settlementInRegion(rx, 0);
            if (s != null && s.type().name().equals("city")) return s;
        }
        throw new IllegalStateException("no city found");
    }

    @Test
    void staysWithinVariationAndAboveSeaLevel() throws Exception {
        GenConfig cfg = config();
        Settlement s = city(cfg);
        // Steep fake survey: one corner 40 blocks high, another at sea level.
        int cx = s.centerBlockX(), cz = s.centerBlockZ();
        int[] grid = {cx - 80, cz - 80, 110, cx + 80, cz + 80, 60, cx, cz, 72};
        SettlementField f = SettlementField.of(s, 72, grid, cfg);
        int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
        for (int x = cx - 160; x <= cx + 160; x += 3) {
            for (int z = cz - 160; z <= cz + 160; z += 3) {
                int h = f.at(x, z);
                min = Math.min(min, h);
                max = Math.max(max, h);
                assertTrue(h >= cfg.seaLevel);
                assertTrue(Math.abs(h - 72) <= cfg.variationMax);
            }
        }
        assertTrue(max - min >= 4, "expected visible variation, got " + (max - min));
    }

    @Test
    void isSmoothBetweenNeighbouringColumns() throws Exception {
        GenConfig cfg = config();
        Settlement s = city(cfg);
        int cx = s.centerBlockX(), cz = s.centerBlockZ();
        int[] grid = {cx - 64, cz, 90, cx + 64, cz, 66};
        SettlementField f = SettlementField.of(s, 75, grid, cfg);
        for (int x = cx - 150; x < cx + 150; x++) {
            assertTrue(Math.abs(f.at(x, cz) - f.at(x + 1, cz)) <= 1, "cliff at x=" + x);
        }
    }
}
