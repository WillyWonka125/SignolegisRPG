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

/**
 * Buildings that don't share the house shell: the capitol's cathedral, the livery stable and the
 * dock (fishery hut with a pier over a harbour basin). Same conventions as {@link HouseBuilder}:
 * walls in u [0, w) and v [0, d), floor at y = 0, door in the middle of the front wall.
 */
public final class Landmarks {
    private Landmarks() {}

    // ---------------------------------------------------------------- cathedral

    public static final int NAVE_TOP = 12, TOWER_TOP = 24;

    /** Renamed IRON_CHAIN when copper chains arrived. */
    private static final Material CHAIN = Material.matchMaterial("IRON_CHAIN") != null ? Material.matchMaterial("IRON_CHAIN")
            : Material.matchMaterial("CHAIN");

    /** Total height of the cathedral above its floor (spires included). */
    public static int cathedralHeight() {
        return TOWER_TOP + 6;
    }

    /** Stone nave (w >= 11, d >= 17) under a tall roof, twin front towers with spires, rose window. */
    public static void cathedral(Plot p, int w, int d, Palette pal, boolean villager, SplittableRandom r) {
        int c = w / 2;
        BlockData stone = Blocks.of(pal.stoneBlock);
        BlockData trim = Blocks.of(Material.CHISELED_STONE_BRICKS);
        p.fill(0, 0, 0, w - 1, 0, d - 1, Blocks.of(Material.POLISHED_ANDESITE));
        // Walls with buttress pillars every fourth block
        for (int y = 1; y <= NAVE_TOP; y++) {
            for (int u = 0; u < w; u++) {
                for (int v = 0; v < d; v++) {
                    boolean eu = u == 0 || u == w - 1, ev = v == 0 || v == d - 1;
                    if (!eu && !ev) continue;
                    p.set(u, y, v, y == NAVE_TOP || (eu && v % 4 == 0) ? trim : Blocks.of(pal.stone(r)));
                }
            }
        }
        // Tall lancet windows of stained glass along the sides
        Material glass = Material.valueOf(new String[]{"BLUE", "PURPLE", "RED", "YELLOW", "LIGHT_BLUE"}[r.nextInt(5)]
                + "_STAINED_GLASS_PANE");
        BlockData paneLR = Blocks.connected(glass, p.f.front(), p.f.back());
        for (int v = 6; v < d - 2; v += 4) {
            for (int y = 3; y <= 8; y++) {
                p.set(0, y, v, paneLR);
                p.set(w - 1, y, v, paneLR);
            }
        }
        // Rose window over the door, and a round window in the apse wall
        BlockData paneFB = Blocks.connected(glass, p.f.left(), p.f.right());
        for (int du = -2; du <= 2; du++) {
            for (int dy = -2; dy <= 2; dy++) {
                if (du * du + dy * dy > 5) continue;
                p.set(c + du, 9 + dy, 0, paneFB);
                p.set(c + du, 7 + dy, d - 1, paneFB);
            }
        }
        // Arched double-height doorway
        for (int y = 1; y <= 4; y++) p.set(c, y, 0, Material.AIR);
        p.set(c, 1, 0, Blocks.door(Material.DARK_OAK_DOOR, p.f.back(), false));
        p.set(c, 2, 0, Blocks.door(Material.DARK_OAK_DOOR, p.f.back(), true));
        p.set(c - 1, 4, 0, Blocks.stairs(Material.STONE_BRICK_STAIRS, p.f.right(), true));
        p.set(c + 1, 4, 0, Blocks.stairs(Material.STONE_BRICK_STAIRS, p.f.left(), true));
        p.set(c, 0, -1, Blocks.stairs(Material.STONE_BRICK_STAIRS, p.f.back(), false));
        p.set(c, -1, -1, Material.STONE_BRICKS);

        p.anchor(AnchorRole.INTERIOR, c, 1, d / 2, "");
        if (p.b.ruined()) return;

        // Roof: ridge running front to back
        HouseBuilder.gable(p, w, d, NAVE_TOP, false, false, true, pal.roofStairs, pal.roofBlock, stone, trim);
        // Twin towers at the front corners
        for (int tu : new int[]{0, w - 3}) tower(p, tu, pal, r);

        // Nave: pews either side of a carpeted aisle, pillars, chandeliers
        BlockFace front = p.f.front();
        for (int v = 3; v <= d - 6; v += 2) {
            for (int u = 2; u < w - 2; u++) {
                if (Math.abs(u - c) <= 1) continue;
                p.set(u, 1, v, Blocks.stairs(Material.DARK_OAK_STAIRS, front, false));
            }
        }
        for (int v = 1; v < d - 4; v++) p.set(c, 1, v, Material.RED_CARPET);
        for (int v = 4; v < d - 4; v += 4) {
            for (int y = 1; y < NAVE_TOP; y++) {
                p.set(2, y, v, Blocks.of(Material.STONE_BRICK_WALL));
                p.set(w - 3, y, v, Blocks.of(Material.STONE_BRICK_WALL));
            }
            p.set(c, NAVE_TOP - 1, v, Blocks.of(CHAIN));
            p.set(c, NAVE_TOP - 2, v, Blocks.lantern(true));
        }
        // Chancel: raised dais, altar, candles, lectern
        for (int u = 1; u < w - 1; u++)
            for (int v = d - 4; v < d - 1; v++) p.set(u, 1, v, Blocks.slab(Material.POLISHED_ANDESITE_SLAB, false));
        p.set(c, 1, d - 2, Material.CHISELED_STONE_BRICKS);
        p.set(c - 1, 1, d - 2, Material.CHISELED_STONE_BRICKS);
        p.set(c + 1, 1, d - 2, Material.CHISELED_STONE_BRICKS);
        p.set(c, 2, d - 2, Material.CANDLE);
        p.set(c - 1, 2, d - 2, Material.GOLD_BLOCK);
        p.set(c + 1, 2, d - 2, Material.CANDLE);
        p.set(c, 2, d - 4, Blocks.facing(Material.LECTERN, front));
        p.set(1, 2, d - 2, Blocks.facing(Material.CHEST, front));
        p.loot(1, 2, d - 2, LootTables.VILLAGE_TEMPLE);
        p.anchor(AnchorRole.NPC, c, 2, d - 3, "bishop");
        p.anchor(AnchorRole.NPC, c + 2, 1, 2, "priest");
        p.anchor(AnchorRole.QUEST_GIVER, c, 1, 2, "cathedral");
        p.anchor(AnchorRole.LOOKOUT, 1, TOWER_TOP + 1, 1, "");
        if (villager) p.spawn(c, 2, d - 3, EntityType.VILLAGER);
    }

    /** 3x3 stone tower at u0..u0+2 (v 0..2) with a belfry and a spire. */
    private static void tower(Plot p, int u0, Palette pal, SplittableRandom r) {
        for (int y = 1; y <= TOWER_TOP; y++) {
            for (int u = u0; u <= u0 + 2; u++) {
                for (int v = 0; v <= 2; v++) {
                    boolean centre = u == u0 + 1 && v == 1;
                    boolean belfry = y >= TOWER_TOP - 2 && y < TOWER_TOP && !centre && !(u != u0 + 1 && v != 1);
                    p.set(u, y, v, centre && y < TOWER_TOP ? Blocks.of(Material.AIR)
                            : belfry ? Blocks.of(Material.AIR) : Blocks.of(pal.stone(r)));
                }
            }
        }
        BlockFace back = p.f.back(), front = p.f.front(), right = p.f.right(), left = p.f.left();
        for (int u = u0; u <= u0 + 2; u++) {
            p.set(u, TOWER_TOP + 1, 0, Blocks.stairs(pal.roofStairs, back, false));
            p.set(u, TOWER_TOP + 1, 2, Blocks.stairs(pal.roofStairs, front, false));
        }
        p.set(u0, TOWER_TOP + 1, 1, Blocks.stairs(pal.roofStairs, right, false));
        p.set(u0 + 2, TOWER_TOP + 1, 1, Blocks.stairs(pal.roofStairs, left, false));
        for (int y = TOWER_TOP + 1; y <= TOWER_TOP + 3; y++) p.set(u0 + 1, y, 1, pal.roofBlock);
        p.set(u0 + 1, TOWER_TOP + 4, 1, Blocks.of(Material.LIGHTNING_ROD));
        BlockData bell = Blocks.of(Material.BELL);
        if (bell instanceof org.bukkit.block.data.type.Bell b) {
            b.setAttachment(org.bukkit.block.data.type.Bell.Attachment.CEILING);
            b.setFacing(p.f.front());
        }
        p.set(u0 + 1, TOWER_TOP - 2, 1, bell);
    }

    // ---------------------------------------------------------------- stable

    /** Height of the stable above its floor. */
    public static int stableHeight(int w, int d) {
        return 4 + Workshops.steepRise(Math.min(w, d)) + 2;
    }

    /** Livery stable (w >= 9, d >= 8): open stalls along the back, hay loft, a wide door. */
    public static void stable(Plot p, int w, int d, Palette pal, boolean animals, SplittableRandom r) {
        int top = 4, doorU = w / 2;
        BlockData post = Blocks.log(pal.log, Axis.Y);
        BlockData planks = Blocks.of(pal.planks);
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
                    else if (y == 3 && a % 3 == 1 && !ev) p.set(u, y, v, Blocks.of(Material.AIR)); // airy side vents
                    else p.set(u, y, v, a % 3 == 0 ? post : planks);
                }
            }
        }
        for (int u = doorU - 1; u <= doorU + 1; u++) for (int y = 1; y <= 3; y++) p.set(u, y, 0, Material.AIR);
        if (!p.b.ruined()) HouseBuilder.gable(p, w, d, top, w >= d, true, true, pal.roofStairs, pal.roofBlock, planks, post);
        // Stalls: fence dividers off the back wall, with gates
        int stallV = d - 4;
        for (int u = 1; u < w - 1; u++) p.set(u, 1, stallV, u % 3 == 0 ? Blocks.connected(pal.fence, p.f.left(), p.f.right())
                : Blocks.facing(pal.gate, p.f.front()));
        for (int u = 3; u < w - 1; u += 3)
            for (int v = stallV + 1; v < d - 1; v++) p.set(u, 1, v, Blocks.connected(pal.fence, p.f.front(), p.f.back()));
        for (int u = 1; u < w - 1; u += 3) p.set(u, 1, d - 2, Blocks.log(Material.HAY_BLOCK, Axis.Y));
        p.set(w - 2, 1, 1, Material.WATER_CAULDRON);
        p.set(1, 1, 1, Blocks.facing(Material.CHEST, p.f.back()));
        p.loot(1, 1, 1, LootTables.VILLAGE_SAVANNA_HOUSE);
        p.set(1, 2, 1, Blocks.facing(Material.BARREL, p.f.back()));
        p.set(doorU, top - 1, d / 2, Blocks.lantern(true));
        p.anchor(AnchorRole.NPC, doorU, 1, 2, "stablehand");
        p.anchor(AnchorRole.HIDING_SPOT, 1, 2, d - 2, "in the hay");
        if (animals && !p.b.ruined()) {
            for (int u = 2; u < w - 1; u += 3) p.spawn(u, 1, d - 3, EntityType.HORSE);
            p.spawn(doorU, 1, 2, EntityType.VILLAGER);
        }
    }

    // ---------------------------------------------------------------- dock

    /** Depth of the hut part of a dock lot; the pier and basin take the rest. */
    public static final int DOCK_HUT = 6;

    public static int dockHeight() {
        return 4 + 6 + 2;
    }

    /**
     * Fishery hut at the front (street side), and behind it a stone-lined harbour basin with a
     * plank pier and a moored boat. Pier deck at floor level, water one block below.
     */
    public static void dock(Plot p, int w, int d, Palette pal, boolean villager, SplittableRandom r) {
        HouseBuilder.Spec hut = HouseBuilder.Spec.of(HouseBuilder.Kind.FISHERY, w, DOCK_HUT, 1, 4, HouseBuilder.Roof.GABLE,
                villager).withDecor(false, r.nextBoolean());
        HouseBuilder.build(p, hut, pal, r);
        // Back door onto the pier
        p.set(w / 2, 1, DOCK_HUT - 1, Material.AIR);
        p.set(w / 2, 2, DOCK_HUT - 1, Material.AIR);
        int v0 = DOCK_HUT, v1 = d - 1;
        BlockData water = Blocks.of(Material.WATER);
        BlockData edge = Blocks.of(pal.stoneBlock);
        for (int u = 0; u < w; u++) {
            for (int v = v0; v <= v1; v++) {
                boolean rim = u == 0 || u == w - 1 || v == v1 || v == v0;
                for (int y = -4; y <= 0; y++) {
                    if (rim || y == -4) p.setRaw(u, y, v, y == -4 ? Material.GRAVEL : pal.stoneBlock);
                    else p.set(u, y, v, y == 0 ? Blocks.of(Material.AIR) : water);
                }
                if (rim && v != v0) p.set(u, 0, v, edge);
            }
        }
        // Pier down the middle, on posts
        int c = w / 2;
        BlockData post = Blocks.log(pal.log, Axis.Y);
        for (int v = v0; v < v1; v++) {
            p.set(c, 0, v, pal.planks);
            if ((v - v0) % 3 == 2) for (int y = -3; y <= -1; y++) p.set(c, y, v, post);
        }
        p.set(c - 1, 1, v1 - 1, pal.fence);
        p.set(c + 1, 1, v1 - 1, pal.fence);
        p.set(c + 1, 2, v1 - 1, Blocks.lantern(false));
        p.set(c - 1, 1, v0 + 1, Material.BARREL);
        p.anchor(AnchorRole.QUEST_GIVER, c, 1, v0 + 1, "pier");
        p.anchor(AnchorRole.HIDING_SPOT, c, 1, v1 - 1, "end of the pier");
        if (!p.b.ruined()) {
            EntityType boat = boatFor(pal.wood);
            if (boat != null) p.spawn(c - 2, 0, v0 + 3, boat);
        }
    }

    private static EntityType boatFor(String wood) {
        for (String name : new String[]{wood + "_BOAT", "OAK_BOAT", "BOAT"}) {
            try {
                return EntityType.valueOf(name);
            } catch (IllegalArgumentException ignored) {
                // not in this version
            }
        }
        return null;
    }
}
