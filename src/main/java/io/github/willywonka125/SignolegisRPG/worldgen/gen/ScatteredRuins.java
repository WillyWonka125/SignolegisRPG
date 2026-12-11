package io.github.willywonka125.SignolegisRPG.worldgen.gen;

import io.github.willywonka125.SignolegisRPG.worldgen.api.AnchorRole;
import io.github.willywonka125.SignolegisRPG.worldgen.api.PoiKind;
import io.github.willywonka125.SignolegisRPG.worldgen.config.Style;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.structure.HouseBuilder;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.structure.TowerBuilder;
import java.util.SplittableRandom;
import org.bukkit.block.BlockFace;
import org.bukkit.loot.LootTables;

/** Lone ruined cottages and watchtowers out in the wilderness. */
public final class ScatteredRuins {
    private ScatteredRuins() {}

    private static final BlockFace[] FACINGS = {BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST};

    /** Build a ruined cottage or tower in this chunk (a planned countryside "ruin" site). */
    public static boolean build(ChunkCtx ctx) {
        SplittableRandom r = ctx.random(0x2E1AL);
        Build b = new Build(ctx, ctx.cfg.scatteredRuinIntegrity, r);
        ctx.rec.ruined = true; // reset by CountrysideRenderer.render
        BlockFace facing = FACINGS[r.nextInt(4)];
        boolean tower = r.nextDouble() < 0.4;
        int size = tower ? 5 : 5 + r.nextInt(3);
        int depth = tower ? 5 : 5 + r.nextInt(3);
        Frame f = Frame.of(4, 4, 4 + size - 1, 4 + depth - 1, facing);
        int y = Plot.floorFor(ctx, f, 0, 0, f.w - 1, f.d - 1);
        if (y == Terrain.NONE) return false;
        Style style = r.nextBoolean() ? Style.VILLAGE : Style.TOWN;
        Palette pal = new Palette(ctx.biome(6, y, 6), style, r);
        if (tower) {
            int h = 8 + r.nextInt(6);
            Plot.prepare(b, f, y, 0, 0, size - 1, size - 1, 1, h + 3, pal.foundation);
            SettlementRenderer.recorded(ctx, PoiKind.RUIN, f, y, h + 2, () -> {
                Plot p = new Plot(b, f, y);
                TowerBuilder.build(p, size, h, pal, LootTables.SIMPLE_DUNGEON);
                p.anchor(AnchorRole.HIDING_SPOT, 1, 1, 1, "ruined tower");
            });
        } else {
            HouseBuilder.Spec spec = HouseBuilder.Spec.home(f.w, f.d, 1, HouseBuilder.Roof.GABLE, false);
            Plot.prepare(b, f, y, 0, 0, f.w - 1, f.d - 1, 1, spec.height() + 1, pal.foundation);
            SettlementRenderer.recorded(ctx, PoiKind.RUIN, f, y, spec.height(),
                    () -> HouseBuilder.build(new Plot(b, f, y), spec, pal, r));
        }
        return true;
    }
}
