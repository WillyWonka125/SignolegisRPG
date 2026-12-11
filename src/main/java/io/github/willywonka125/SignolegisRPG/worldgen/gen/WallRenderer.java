package io.github.willywonka125.SignolegisRPG.worldgen.gen;

import io.github.willywonka125.SignolegisRPG.worldgen.api.AnchorRole;
import io.github.willywonka125.SignolegisRPG.worldgen.api.BlockPos;
import io.github.willywonka125.SignolegisRPG.worldgen.api.PoiKind;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.SettlementField;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.SettlementLayout.Gate;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.SettlementLayout.Wall;
import org.bukkit.Axis;
import org.bukkit.Material;

/**
 * Town walls along the settlement's outline: a crenellated stone curtain wall with round towers and
 * gate arches (cities), or a log palisade with open gateways (towns). Heights follow the
 * settlement's height field column by column, so every chunk agrees.
 */
public final class WallRenderer {
    private WallRenderer() {}

    private static final int STONE_H = 8, TOWER_H = 12, PALISADE_H = 4;

    public static void render(ChunkCtx ctx, Build b, Wall wall, SettlementField field, Palette pal) {
        int x0 = ctx.baseX, z0 = ctx.baseZ;
        if (wall.maxX() < x0 || wall.minX() > x0 + 15 || wall.maxZ() < z0 || wall.minZ() > z0 + 15) return;
        // Most chunks of a walled town are nowhere near the wall: one distance check skips them
        // (half chunk diagonal 11.3 + tower radius and offset < 18).
        if (wall.distance(x0 + 8, z0 + 8) > 18) return;
        Terrain t = ctx.terrain();
        java.util.SplittableRandom r = ctx.random(0x3A11L);
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int wx = x0 + lx, wz = z0 + lz;
                double px = wx + 0.5, pz = wz + 0.5;
                int g = field != null ? field.at(wx, wz) : t.ground(lx, lz);
                if (wall.stone()) {
                    double[] tower = null;
                    double td = Double.MAX_VALUE;
                    for (double[] tw : wall.towers()) {
                        double d = Math.hypot(px - tw[0], pz - tw[1]);
                        if (d < td) {
                            td = d;
                            tower = tw;
                        }
                    }
                    if (tower != null && td <= 3.6) {
                        boolean shell = td >= 2.4;
                        for (int y = g + 1; y <= g + TOWER_H; y++) {
                            b.setRaw(lx, y, lz, shell ? pal.stone(r) : (y == g + TOWER_H || y == g + STONE_H)
                                    ? Material.SPRUCE_PLANKS : Material.AIR);
                        }
                        if (shell && (wx + wz) % 2 == 0) b.setRaw(lx, g + TOWER_H + 1, lz, pal.stone(r));
                        continue;
                    }
                }
                double d = wall.distance(px, pz);
                double thick = wall.stone() ? 1.5 : 0.75;
                if (d > thick) continue;
                Gate gate = gateAt(wall, px, pz, wall.stone() ? 3.0 : 2.5);
                boolean outer = !wall.inside(px, pz);
                if (wall.stone()) {
                    for (int y = g + 1; y <= g + STONE_H; y++) b.setRaw(lx, y, lz, pal.stone(r));
                    if (outer && d > 0.4 && (wx + wz) % 2 == 0) b.setRaw(lx, g + STONE_H + 1, lz, pal.stone(r));
                    if (gate != null) {
                        for (int y = g + 1; y <= g + 4; y++) b.setRaw(lx, y, lz, Material.AIR);
                        b.setRaw(lx, g + 5, lz, Material.CHISELED_STONE_BRICKS);
                    }
                } else {
                    if (gate != null) {
                        for (int y = g + 1; y <= g + PALISADE_H + 1; y++) b.setRaw(lx, y, lz, Material.AIR);
                        continue;
                    }
                    if (b.ruined()) continue; // a wooden palisade rots away completely
                    for (int y = g + 1; y <= g + PALISADE_H; y++) b.setRaw(lx, y, lz, Blocks.log(Material.SPRUCE_LOG, Axis.Y));
                    if ((wx + wz) % 2 == 0) b.setRaw(lx, g + PALISADE_H + 1, lz, Material.SPRUCE_FENCE);
                }
            }
        }
        // Gatehouse points of interest (recorded by the chunk holding the gate centre)
        for (Gate gt : wall.gates()) {
            int gx = (int) Math.floor(gt.x()), gz = (int) Math.floor(gt.z());
            if (gx >> 4 != ctx.cx || gz >> 4 != ctx.cz) continue;
            int g = field != null ? field.at(gx, gz) : t.ground(gx - x0, gz - z0);
            int ox = (int) Math.floor(gt.x() + gt.dirX() * 4), oz = (int) Math.floor(gt.z() + gt.dirZ() * 4);
            int ix = (int) Math.floor(gt.x() - gt.dirX() * 4), iz = (int) Math.floor(gt.z() - gt.dirZ() * 4);
            ctx.rec.begin(PoiKind.GATEHOUSE, ctx.rec.settlementId, 0, "",
                    new BlockPos(gx - 4, g, gz - 4), new BlockPos(gx + 4, g + STONE_H, gz + 4),
                    new BlockPos(ox, g + 1, oz), g);
            ctx.rec.anchor(AnchorRole.NPC, ox, g + 1, oz, "gate guard");
            ctx.rec.anchor(AnchorRole.NPC, ix, g + 1, iz, "gate guard");
            ctx.rec.end();
        }
    }

    private static Gate gateAt(Wall wall, double px, double pz, double half) {
        for (Gate g : wall.gates()) if (Math.hypot(px - g.x(), pz - g.z()) <= half) return g;
        return null;
    }
}
