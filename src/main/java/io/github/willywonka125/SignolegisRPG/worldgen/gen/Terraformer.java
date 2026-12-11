package io.github.willywonka125.SignolegisRPG.worldgen.gen;

import io.github.willywonka125.SignolegisRPG.worldgen.plan.Settlement;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.SettlementField;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.SettlementPlanner;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.HeightMap;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;

/**
 * Levels settlement chunks to the settlement's surveyed base height and slopes the terrain around
 * a settlement back to natural ground.
 */
public final class Terraformer {
    private Terraformer() {}

    /** Depth below the surface in which caves and water pockets are sealed. */
    private static final int SEAL_DEPTH = 8;

    /**
     * Reshape the whole chunk to the settlement's height field: cut hills, fill dips and water,
     * clear trees, seal caves.
     */
    public static void flatten(ChunkCtx ctx, SettlementField field) {
        Build b = new Build(ctx, 1.0, ctx.random(0x7E44L));
        Material def = defaultSurface(ctx, field.base());
        int max = Integer.MIN_VALUE;
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int target = field.at(ctx.baseX + lx, ctx.baseZ + lz);
                shape(ctx, b, lx, lz, target, true, def);
                max = Math.max(max, target);
            }
        }
        ctx.resetTerrain(max + 1);
    }

    /** Slope terrain within {@code cfg.blendDistance} blocks of the settlement towards its height field. */
    public static void blend(ChunkCtx ctx, Settlement s, SettlementPlanner p, SettlementField field) {
        int dist = ctx.cfg.blendDistance;
        if (dist <= 0) return;
        int nb = (dist + 15) / 16;
        List<int[]> rects = new ArrayList<>();
        for (int ncx = ctx.cx - nb; ncx <= ctx.cx + nb; ncx++) {
            for (int ncz = ctx.cz - nb; ncz <= ctx.cz + nb; ncz++) {
                if (p.contains(s, ncx, ncz)) rects.add(new int[]{ncx * 16, ncz * 16, ncx * 16 + 15, ncz * 16 + 15});
            }
        }
        if (rects.isEmpty()) return;
        Build b = new Build(ctx, 1.0, ctx.random(0x7E45L));
        Material def = defaultSurface(ctx, field.base());
        Terrain t = ctx.terrain();
        int maxTarget = Integer.MIN_VALUE;
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                double px = ctx.baseX + lx + 0.5, pz = ctx.baseZ + lz + 0.5;
                double d = Double.MAX_VALUE;
                for (int[] r : rects) {
                    double dx = Math.max(0, Math.max(r[0] - px, px - (r[2] + 1)));
                    double dz = Math.max(0, Math.max(r[1] - pz, pz - (r[3] + 1)));
                    d = Math.min(d, Math.hypot(dx, dz));
                }
                if (d >= dist) continue;
                double f = d / dist;
                double smooth = f * f * (3 - 2 * f);
                int g = t.ground(lx, lz);
                int y = field.at(ctx.baseX + lx, ctx.baseZ + lz);
                int target = (int) Math.round(y + (g - y) * smooth);
                if (target == g && !t.isWater(lx, lz)) continue;
                shape(ctx, b, lx, lz, target, false, def);
                maxTarget = Math.max(maxTarget, target);
            }
        }
        if (maxTarget != Integer.MIN_VALUE) ctx.resetTerrain(maxTarget + 1);
    }

    private static Material defaultSurface(ChunkCtx ctx, int y) {
        return switch (Palette.climateOf(ctx.biome(8, y, 8))) {
            case DESERT -> Material.SAND;
            case BADLANDS -> Material.RED_SAND;
            default -> Material.GRASS_BLOCK;
        };
    }

    private static void shape(ChunkCtx ctx, Build b, int lx, int lz, int target, boolean clearAll, Material def) {
        Terrain t = ctx.terrain();
        int g = t.ground(lx, lz);
        boolean water = t.isWater(lx, lz);
        if (!clearAll && water && target <= t.waterTop(lx, lz)) return; // keep lakes/rivers next to town

        Material gt = t.groundType(lx, lz);
        Material surface = !water && isNaturalSurface(gt) ? gt : def;
        Material subsoil = surface == Material.SAND ? Material.SANDSTONE
                : surface == Material.RED_SAND ? Material.RED_SANDSTONE : Material.DIRT;
        BlockData air = Blocks.of(Material.AIR);

        int top;
        try {
            top = ctx.region.getHighestBlockYAt(ctx.baseX + lx, ctx.baseZ + lz, HeightMap.WORLD_SURFACE);
        } catch (RuntimeException e) {
            top = Math.max(g, target) + 32;
        }
        top = Math.min(ctx.maxY - 1, Math.max(top, water ? t.waterTop(lx, lz) : g));

        // Fill up to the target.
        for (int y = g + 1; y < target; y++) b.setRaw(lx, y, lz, y < target - 3 ? Material.STONE : subsoil);
        b.setRaw(lx, target, lz, surface);

        // Clear above: everything inside settlements; in the blend ring only where we cut or filled water.
        if (clearAll || g > target || water) {
            for (int y = top; y > target; y--) {
                if (!b.type(lx, y, lz).isAir()) b.setRaw(lx, y, lz, air);
            }
        }

        // Make sure the surface rests on solid soil and seal caves just below it.
        for (int y = target - 1; y >= target - 3; y--) {
            if (!Blocks.isGround(b.type(lx, y, lz))) b.setRaw(lx, y, lz, subsoil);
        }
        for (int y = target - 4; y >= target - SEAL_DEPTH && y > ctx.minY; y--) {
            Material m = b.type(lx, y, lz);
            if (m.isAir() || m == Material.WATER || m == Material.LAVA) b.setRaw(lx, y, lz, Material.STONE);
        }
    }

    private static boolean isNaturalSurface(Material m) {
        return switch (m) {
            case GRASS_BLOCK, PODZOL, MYCELIUM, SNOW_BLOCK, MOSS_BLOCK, SAND, RED_SAND, COARSE_DIRT -> true;
            default -> false;
        };
    }
}
