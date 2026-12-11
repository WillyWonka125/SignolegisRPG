package io.github.willywonka125.SignolegisRPG.worldgen.gen.structure;

import io.github.willywonka125.SignolegisRPG.worldgen.api.AnchorRole;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.Blocks;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.Palette;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.Plot;
import java.util.SplittableRandom;
import org.bukkit.Axis;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.EntityType;
import org.bukkit.loot.LootTables;

/** Special-purpose medieval buildings: forge, barn, market hall with guild room, market cross. */
public final class Workshops {
    private Workshops() {}

    /** Roof rise (blocks above the wall top) of a steep gable spanning {@code span}. */
    public static int steepRise(int span) {
        return 2 * ((span + 1) / 2) + 1;
    }

    /** Open-fronted forge (w >= 7, d >= 6): rubble walls on three sides, timber posts at the front. */
    public static void blacksmith(Plot p, int w, int d, Palette pal, boolean villager, SplittableRandom r) {
        BlockData post = Blocks.log(pal.log, Axis.Y);
        Axis uAxis = p.f.uIsX() ? Axis.X : Axis.Z;
        p.fill(0, 0, 0, w - 1, 0, d - 1, Blocks.of(Material.COBBLESTONE));
        for (int y = 1; y <= 4; y++) {
            for (int v = 1; v < d; v++) {
                p.set(0, y, v, pal.stone(r));
                p.set(w - 1, y, v, pal.stone(r));
            }
            for (int u = 1; u < w - 1; u++) p.set(u, y, d - 1, y == 4 ? Blocks.log(pal.log, uAxis) : Blocks.of(pal.stone(r)));
            p.set(0, y, 0, post);
            p.set(w - 1, y, 0, post);
        }
        for (int u = 1; u < w - 1; u++) p.set(u, 4, 0, Blocks.log(pal.log, uAxis));
        p.set(1, 3, 0, Blocks.stairs(pal.stairs, p.f.left(), true));
        p.set(w - 2, 3, 0, Blocks.stairs(pal.stairs, p.f.right(), true));
        if (!p.b.ruined()) {
            HouseBuilder.gable(p, w, d, 4, w >= d, true, true, pal.roofStairs, pal.roofBlock,
                    Blocks.of(pal.wallUpper), post);
            int ch = 4 + steepRise(Math.min(w, d)) + 1;
            for (int y = 1; y <= ch; y++) p.set(1, y, d - 1, pal.stone(r));
            p.set(1, ch + 1, d - 1, Material.CAMPFIRE);
        }
        BlockFace front = p.f.front();
        int v = d - 2;
        p.set(1, 1, v, Blocks.facing(Material.BLAST_FURNACE, front));
        p.set(2, 1, v, Blocks.facing(Material.FURNACE, front));
        p.set(3, 1, v, Material.SMITHING_TABLE);
        if (w > 5) p.set(4, 1, v, Blocks.facing(Material.CHEST, front));
        if (w > 5) p.loot(4, 1, v, r.nextBoolean() ? LootTables.VILLAGE_WEAPONSMITH : LootTables.VILLAGE_TOOLSMITH);
        p.set(w - 2, 1, v, Material.LAVA_CAULDRON);
        p.set(w - 2, 1, v - 1, Material.WATER_CAULDRON);
        p.set(w / 2, 1, 2, Blocks.facing(Material.ANVIL, p.f.right()));
        p.set(1, 1, 2, Material.GRINDSTONE);
        p.set(w / 2, 3, d / 2, Blocks.lantern(true));
        p.anchor(AnchorRole.NPC, w / 2, 1, 1, "blacksmith");
        if (villager && !p.b.ruined()) p.spawn(w / 2, 1, 1, EntityType.VILLAGER);
    }

    /** Tall timber barn (w >= 7, d >= 9) with a wide opening, steep roof, hay and an animal pen. */
    public static void barn(Plot p, int w, int d, Palette pal, boolean animals, SplittableRandom r) {
        int top = 5, doorU = w / 2;
        BlockData planks = Blocks.of(Blocks.wood(pal.wood.equals("DARK_OAK") ? "SPRUCE" : pal.wood, "PLANKS"));
        BlockData post = Blocks.log(pal.log, Axis.Y);
        Axis uAxis = p.f.uIsX() ? Axis.X : Axis.Z, vAxis = p.f.uIsX() ? Axis.Z : Axis.X;
        p.fill(0, 0, 0, w - 1, 0, d - 1, Blocks.of(Material.COARSE_DIRT));
        for (int y = 1; y <= top; y++) {
            for (int u = 0; u < w; u++) {
                for (int v = 0; v < d; v++) {
                    boolean eu = u == 0 || u == w - 1, ev = v == 0 || v == d - 1;
                    if (!eu && !ev) continue;
                    int a = ev ? u : v;
                    if (eu && ev) p.set(u, y, v, post);
                    else if (y == 1) p.set(u, y, v, pal.stone(r));
                    else if (y == top) p.set(u, y, v, Blocks.log(pal.log, ev ? uAxis : vAxis));
                    else p.set(u, y, v, a % 3 == 0 ? post : planks);
                }
            }
        }
        // Wide opening with lintel
        for (int u = doorU - 1; u <= doorU + 1; u++) {
            for (int y = 1; y <= 3; y++) p.set(u, y, 0, Material.AIR);
        }
        if (!p.b.ruined()) HouseBuilder.gable(p, w, d, top, false, true, true, pal.roofStairs, pal.roofBlock, planks, post);
        // Hay stacks at the back
        for (int u = 1; u <= 2; u++)
            for (int v = d - 3; v <= d - 2; v++)
                for (int y = 1; y <= 2; y++) p.set(u, y, v, Blocks.log(Material.HAY_BLOCK, Axis.Y));
        p.set(w - 2, 1, d - 2, Material.COMPOSTER);
        p.set(w - 2, 1, d - 3, Material.WATER_CAULDRON);
        // Pen along the right side
        int pu = w - 3;
        for (int v = 2; v < d - 4; v++) {
            p.set(pu, 1, v, Blocks.connected(pal.fence, p.f.front(), p.f.back()));
        }
        p.set(pu, 1, (d - 4 + 2) / 2, Blocks.facing(pal.gate, p.f.right()));
        p.set(doorU, top - 1, d / 2, Blocks.lantern(true));
        p.anchor(AnchorRole.NPC, doorU - 1, 1, 2, "farmer");
        p.anchor(AnchorRole.HIDING_SPOT, 1, 3, d - 2, "on the hay");
        if (animals && !p.b.ruined()) {
            EntityType[] kinds = {EntityType.COW, EntityType.SHEEP, EntityType.HORSE, EntityType.PIG};
            EntityType k = kinds[r.nextInt(kinds.length)];
            p.spawn(w - 2, 1, 3, k);
            p.spawn(w - 2, 1, 4, k);
        }
    }

    /** Top of the market hall's walls (roof starts here). */
    public static final int MARKET_TOP = 8;

    /**
     * Medieval market hall (w >= 7, d >= 7): an open arcade of timber posts with market stalls,
     * carrying a half-timbered guild room under a steep roof. A ladder leads up.
     */
    public static void marketHall(Plot p, int w, int d, Palette pal, boolean villagers, SplittableRandom r) {
        BlockData post = Blocks.log(pal.log, Axis.Y);
        Axis uAxis = p.f.uIsX() ? Axis.X : Axis.Z, vAxis = p.f.uIsX() ? Axis.Z : Axis.X;
        int top = MARKET_TOP;
        for (int u = 0; u < w; u++)
            for (int v = 0; v < d; v++) p.set(u, 0, v, pal.stone(r));

        // Arcade posts and the guild room floor
        for (int u = 0; u < w; u++) {
            for (int v = 0; v < d; v++) {
                boolean eu = u == 0 || u == w - 1, ev = v == 0 || v == d - 1;
                boolean isPost = (eu && (v % 3 == 0 || v == d - 1)) || (ev && (u % 3 == 0 || u == w - 1));
                if (isPost) for (int y = 1; y <= 3; y++) p.set(u, y, v, post);
                p.set(u, 4, v, eu || ev ? Blocks.log(pal.log, ev ? uAxis : vAxis) : Blocks.of(pal.floor));
            }
        }
        // Ladder up through the floor, against an extra post
        for (int y = 1; y <= 3; y++) p.set(0, y, 1, post);
        for (int y = 1; y <= 4; y++) p.set(1, y, 1, Blocks.facing(Material.LADDER, p.f.right()));

        // Guild room walls: half-timbered
        BlockData paneFB = Blocks.connected(pal.window, p.f.left(), p.f.right());
        BlockData paneLR = Blocks.connected(pal.window, p.f.front(), p.f.back());
        for (int y = 5; y <= top; y++) {
            for (int u = 0; u < w; u++) {
                for (int v = 0; v < d; v++) {
                    boolean eu = u == 0 || u == w - 1, ev = v == 0 || v == d - 1;
                    if (!eu && !ev) continue;
                    int a = ev ? u : v;
                    BlockData bd;
                    if (eu && ev) bd = post;
                    else if (y == top) bd = Blocks.log(pal.log, ev ? uAxis : vAxis);
                    else if (a % 3 == 0) bd = post;
                    else if (y == 6 && a % 3 == 2) bd = ev ? paneFB : paneLR;
                    else bd = Blocks.of(pal.wallUpper);
                    p.set(u, y, v, bd);
                }
            }
        }
        if (!p.b.ruined()) {
            p.fill(1, top, 1, w - 2, top, d - 2, Blocks.of(pal.floor));
            HouseBuilder.gable(p, w, d, top, w >= d, true, true, pal.roofStairs, pal.roofBlock, Blocks.of(pal.wallUpper), post);
        }

        // Guild room: table, ledger, chest
        p.set(w / 2, 5, d / 2, Blocks.facing(Material.LECTERN, p.f.front()));
        p.set(w - 2, 5, d - 2, Blocks.facing(Material.CHEST, p.f.front()));
        p.loot(w - 2, 5, d - 2, LootTables.VILLAGE_CARTOGRAPHER);
        p.set(w / 2, top - 1, d / 2 - 1, Blocks.lantern(true));
        p.anchor(AnchorRole.QUEST_GIVER, w / 2, 5, d / 2 - 1, "guildhall");

        // Market stalls in the arcade
        Material[] goods = {Material.BARREL, Material.HAY_BLOCK, Material.MELON, Material.PUMPKIN, Material.COMPOSTER,
                Material.SMOKER, Material.CARTOGRAPHY_TABLE, Material.LOOM};
        for (int u = 2; u < w - 2; u += 3) {
            for (int v = 2; v < d - 2; v += 3) {
                p.set(u, 1, v, goods[r.nextInt(goods.length)]);
                p.set(u + 1, 1, v, Blocks.stairs(pal.stairs, p.f.front(), true));
                p.set(u, 3, v, Blocks.lantern(true));
            }
        }
        p.anchor(AnchorRole.NPC, w / 2, 1, 1, "merchant");
        p.anchor(AnchorRole.QUEST_GIVER, 1, 1, d / 2, "market");
        if (villagers && !p.b.ruined()) {
            p.spawn(w / 2, 1, 1, EntityType.VILLAGER);
            p.spawn(1, 1, d / 2, EntityType.VILLAGER);
        }
    }

    /** Cobbled square with a stepped market cross, benches, lamps and trees. */
    public static void monument(Plot p, int w, int d, Palette pal, SplittableRandom r) {
        for (int u = 0; u < w; u++)
            for (int v = 0; v < d; v++) p.set(u, 0, v, r.nextDouble() < 0.7 ? Material.COBBLESTONE : pal.stone(r));
        int cu = w / 2, cv = d / 2;
        BlockData stone = Blocks.of(Material.STONE_BRICKS);
        for (int u = cu - 2; u <= cu + 2; u++)
            for (int v = cv - 2; v <= cv + 2; v++) p.set(u, 1, v, Blocks.slab(Material.STONE_BRICK_SLAB, false));
        for (int u = cu - 1; u <= cu + 1; u++)
            for (int v = cv - 1; v <= cv + 1; v++) p.set(u, 1, v, stone);
        p.set(cu, 2, cv, Material.CHISELED_STONE_BRICKS);
        BlockData shaft = Blocks.connected(Material.STONE_BRICK_WALL);
        for (int y = 3; y <= 7; y++) p.set(cu, y, cv, shaft);
        // Cross arms
        p.set(cu - 1, 6, cv, Blocks.connected(Material.STONE_BRICK_WALL, p.f.right()));
        p.set(cu + 1, 6, cv, Blocks.connected(Material.STONE_BRICK_WALL, p.f.left()));
        p.set(cu, 6, cv, Blocks.connected(Material.STONE_BRICK_WALL, p.f.left(), p.f.right()));
        p.anchor(AnchorRole.QUEST_GIVER, cu, 1, cv - 3, "market cross");
        // Benches facing the cross
        BlockFace[] around = {p.f.front(), p.f.back(), p.f.left(), p.f.right()};
        int[][] benches = {{cu, cv - 4}, {cu, cv + 4}, {cu - 4, cv}, {cu + 4, cv}};
        for (int i = 0; i < 4; i++) {
            p.set(benches[i][0], 1, benches[i][1], Blocks.stairs(pal.stairs, around[i], false));
        }
        Features.lamp(p, 1, 1, pal.fence);
        Features.lamp(p, w - 2, d - 2, pal.fence);
        if (w >= 11 && d >= 11) {
            Features.smallTree(p, w - 3, 2, pal, r);
            Features.smallTree(p, 2, d - 3, pal, r);
        }
    }
}
