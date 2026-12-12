package io.github.willywonka125.SignolegisRPG.worldgen.plan;

import io.github.willywonka125.SignolegisRPG.worldgen.plan.SettlementLayout.Lot;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.SettlementLayout.Prog;
import java.util.HashSet;
import java.util.Set;

/**
 * Which of a settlement's dock sites really become docks: those the survey found water near. The
 * rest are built as storehouses. A capitol by water always gets at least one.
 */
public final class Docks {
    private Docks() {}

    /** How close (blocks) surveyed water must be to a dock site. */
    public static final int WATER_REACH = 56;

    /**
     * @param water surveyed water samples as {x, z} pairs (empty when the survey found none or
     *              terrain levelling is off)
     * @return ids of the dock lots that are built as docks
     */
    public static Set<Long> active(SettlementLayout layout, int[] water) {
        Set<Long> out = new HashSet<>();
        if (water == null || water.length < 2) return out;
        Lot nearest = null;
        double nearestD = Double.MAX_VALUE;
        for (Lot l : layout.lots) {
            if (l.prog() != Prog.DOCK) continue;
            double best = Double.MAX_VALUE;
            for (int i = 0; i + 1 < water.length; i += 2) {
                best = Math.min(best, Math.hypot(water[i] - l.centerX(), water[i + 1] - l.centerZ()));
            }
            if (best <= WATER_REACH) out.add(l.id());
            if (best < nearestD) {
                nearestD = best;
                nearest = l;
            }
        }
        if (out.isEmpty() && nearest != null && layout.settlement.type().name().equals("capitol")) out.add(nearest.id());
        return out;
    }
}
