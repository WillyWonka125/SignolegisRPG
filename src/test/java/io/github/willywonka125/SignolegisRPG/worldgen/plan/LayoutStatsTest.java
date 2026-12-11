package io.github.willywonka125.SignolegisRPG.worldgen.plan;

import io.github.willywonka125.SignolegisRPG.worldgen.config.GenConfig;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

/** Prints layout density statistics (for tuning; always passes). */
class LayoutStatsTest {

    @Test
    void printStats() throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        try (var in = LayoutStatsTest.class.getResourceAsStream("/config.yml")) {
            y.loadFromString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
        }
        GenConfig cfg = GenConfig.load(y, null);
        SettlementPlanner p = new SettlementPlanner(7L, cfg);
        StringBuilder sb = new StringBuilder();
        for (int rx = -6; rx <= 6; rx++) {
            for (int rz = -6; rz <= 6; rz++) {
                Settlement s = p.settlementInRegion(rx, rz);
                if (s == null) continue;
                SettlementLayout l = p.layout(s);
                long buildings = l.lots.stream().filter(x -> x.prog() != SettlementLayout.Prog.GARDEN
                        && x.prog() != SettlementLayout.Prog.FARM).count();
                long builtArea = l.lots.stream().mapToLong(x -> (long) (x.x1() - x.x0() + 1) * (x.z1() - x.z0() + 1)).sum();
                double streetLen = l.streets.stream().mapToDouble(SettlementLayout.Street::length).sum();
                double area = Math.PI * Math.pow(s.radius() * 16, 2);
                sb.append(String.format("%-8s r=%2d lots=%3d buildings=%3d streets=%2d len=%5.0f wall=%s castle=%s cover=%.2f%n",
                        s.type().name(), s.radius(), l.lots.size(), buildings, l.streets.size(), streetLen,
                        l.wall != null, l.castle != null, builtArea / area));
            }
        }
        java.nio.file.Files.writeString(java.nio.file.Path.of("target", "layout-stats.txt"), sb.toString());
    }
}
