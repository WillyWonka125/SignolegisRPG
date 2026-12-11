package io.github.willywonka125.SignolegisRPG.worldgen.gen.structure;

import io.github.willywonka125.SignolegisRPG.worldgen.gen.Blocks;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.Palette;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.Plot;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.loot.LootTables;

/** Square stone watchtower with ladder, floors every 5 blocks and battlements. */
public final class TowerBuilder {
    private TowerBuilder() {}

    public static void build(Plot p, int size, int height, Palette pal, LootTables loot) {
        BlockData stone = Blocks.of(pal.stoneBlock);
        BlockData planks = Blocks.of(pal.planks);
        int s = size, c = s / 2, ladderV = s - 2;
        BlockFace front = p.f.front();
        boolean ruin = p.b.ruined();

        p.fill(0, 0, 0, s - 1, 0, s - 1, stone);
        for (int y = 1; y <= height; y++) {
            for (int u = 0; u < s; u++) {
                for (int v = 0; v < s; v++) {
                    boolean wall = u == 0 || v == 0 || u == s - 1 || v == s - 1;
                    if (wall) p.set(u, y, v, stone);
                    else if (!ruin && (y % 5 == 0 || y == height)) p.set(u, y, v, planks);
                }
            }
            // Arrow slits
            if (y % 5 == 3) {
                if (y > 5) p.set(c, y, 0, Material.AIR);
                p.set(c, y, s - 1, Material.AIR);
                p.set(0, y, c, Material.AIR);
                p.set(s - 1, y, c, Material.AIR);
            }
            if (!ruin && y % 5 == 4 && y < height) p.set(c, y, c, Blocks.lantern(true));
        }
        // Ladder against the back wall, through holes in every floor.
        for (int y = 1; y <= height && !ruin; y++) p.set(c, y, ladderV, Blocks.facing(Material.LADDER, front));
        // Battlements
        for (int u = 0; u < s; u++) {
            for (int v = 0; v < s; v++) {
                boolean wall = u == 0 || v == 0 || u == s - 1 || v == s - 1;
                if (wall && (u + v) % 2 == 0) p.set(u, height + 1, v, stone);
            }
        }
        p.set(1, height + 1, 1, Blocks.lantern(false));
        // Door
        p.set(c, 1, 0, Blocks.door(pal.door, p.f.back(), false));
        p.set(c, 2, 0, Blocks.door(pal.door, p.f.back(), true));
        p.set(c, 0, -1, Blocks.stairs(pal.stoneStairs, p.f.back(), false));
        p.fillDown(c, -1, 0, pal.foundation);
        p.anchor(io.github.willywonka125.SignolegisRPG.worldgen.api.AnchorRole.NPC, c, 1, c, "guard");
        if (!ruin) p.anchor(io.github.willywonka125.SignolegisRPG.worldgen.api.AnchorRole.LOOKOUT, c, height + 1, c, "");
        if (loot != null) {
            p.set(1, 1, s - 2, Blocks.facing(Material.CHEST, front));
            p.loot(1, 1, s - 2, loot);
        }
    }
}
