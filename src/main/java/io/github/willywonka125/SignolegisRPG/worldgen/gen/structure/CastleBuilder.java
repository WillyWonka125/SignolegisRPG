package io.github.willywonka125.SignolegisRPG.worldgen.gen.structure;

import io.github.willywonka125.SignolegisRPG.worldgen.api.AnchorRole;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.Blocks;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.Frame;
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
 * City castle on a raised mound: curtain wall with round corner towers and walkway, a gatehouse
 * with portcullis facing the market square, a four-storey keep (great hall with throne, lord's
 * chamber, armoury, guard room, battlements and flag), barracks, stables, a well and training
 * dummies. Written in castle-frame coordinates (u across the front, v from the gate inwards); spans
 * several chunks, every chunk writes its share.
 */
public final class CastleBuilder {
    private CastleBuilder() {}

    public static final int WALL_TOP = 9, TOWER_TOP = 14, KEEP_TOP = 20;

    /** Axis-aligned chunk-local frame for a castle-frame rectangle, with its front facing {@code facing}. */
    private static Frame sub(Frame cf, int u0, int v0, int u1, int v1, BlockFace facing) {
        int ax = cf.x(u0, v0), az = cf.z(u0, v0), bx = cf.x(u1, v1), bz = cf.z(u1, v1);
        return Frame.of(Math.min(ax, bx), Math.min(az, bz), Math.max(ax, bx), Math.max(az, bz), facing);
    }

    public static int keepSize(int s) {
        return keepSize(s, false);
    }

    /** A palace's keep is broader: a hall of state rather than a fortress tower. */
    public static int keepSize(int s, boolean palace) {
        return palace ? 19 : s >= 37 ? 13 : 11;
    }

    /** Castle-frame position of the keep door (front centre of the keep). */
    public static int[] keepDoor(int s) {
        return keepDoor(s, false);
    }

    public static int[] keepDoor(int s, boolean palace) {
        int k = keepSize(s, palace);
        return new int[]{s / 2, (s - k) / 2 + 2};
    }

    public static void build(Plot p, int s, Palette pal, boolean villagers, SplittableRandom r) {
        build(p, s, pal, villagers, false, r);
    }

    /**
     * @param palace a capitol's palace: wider keep in pale stone with gilded trim, a throne room
     *               with purple hangings, and formal gardens in the courtyard
     */
    public static void build(Plot p, int s, Palette pal, boolean villagers, boolean palace, SplittableRandom r) {
        int c = s / 2;
        BlockData air = Blocks.of(Material.AIR);
        // Courtyard
        for (int u = 0; u < s; u++)
            for (int v = 0; v < s; v++) {
                double x = r.nextDouble();
                p.set(u, 0, v, x < 0.5 ? Material.COBBLESTONE : x < 0.75 ? Material.GRAVEL : x < 0.9 ? Material.STONE_BRICKS : Material.MOSSY_COBBLESTONE);
            }

        // Curtain wall: two thick, walkway on top, crenellated outer edge, arrow slits
        for (int u = 0; u < s; u++) {
            for (int v = 0; v < s; v++) {
                int ring = Math.min(Math.min(u, v), Math.min(s - 1 - u, s - 1 - v));
                if (ring > 1) continue;
                for (int y = 1; y <= WALL_TOP; y++) p.set(u, y, v, pal.stone(r));
                if (ring == 0) {
                    if ((u + v) % 2 == 0) p.set(u, WALL_TOP + 1, v, pal.stone(r));
                    boolean slit = ((v == 0 || v == s - 1) && u % 4 == 2) || ((u == 0 || u == s - 1) && v % 4 == 2);
                    if (slit) p.set(u, 5, v, air);
                }
            }
        }

        // Gate: 4 wide, 5 high, portcullis raised at the top
        for (int u = c - 2; u <= c + 1; u++) {
            for (int v = 0; v <= 1; v++) {
                for (int y = 1; y <= 5; y++) p.set(u, y, v, air);
                p.set(u, 5, v, Blocks.connected(Material.IRON_BARS, p.f.left(), p.f.right()));
            }
            p.set(u, 6, 0, Material.CHISELED_STONE_BRICKS);
        }

        // Round towers: corners and either side of the gate
        int[][] corners = {{1, 1}, {s - 2, 1}, {1, s - 2}, {s - 2, s - 2}};
        for (int[] t : corners) tower(p, t[0], t[1], 4.2, TOWER_TOP, pal, r);
        tower(p, c - 5, 0, 3.2, TOWER_TOP - 1, pal, r);
        tower(p, c + 4, 0, 3.2, TOWER_TOP - 1, pal, r);
        // Re-open the gate passage through the gate towers' footprint
        for (int u = c - 2; u <= c + 1; u++)
            for (int v = 0; v <= 2; v++) for (int y = 1; y <= 4; y++) p.set(u, y, v, air);

        keep(p, s, pal, palace, r);
        courtyard(p, s, pal, villagers, palace, r);

        p.anchor(AnchorRole.NPC, c + 2, 1, 3, "gate guard");
        p.anchor(AnchorRole.NPC, c - 3, 1, 3, "gate guard");
    }

    private static void tower(Plot p, int tu, int tv, double rad, int top, Palette pal, SplittableRandom r) {
        int ir = (int) Math.ceil(rad);
        for (int u = tu - ir; u <= tu + ir; u++) {
            for (int v = tv - ir; v <= tv + ir; v++) {
                double d = Math.hypot(u - tu, v - tv);
                if (d > rad) continue;
                boolean shell = d >= rad - 1.2;
                for (int y = 1; y <= top; y++) {
                    if (shell) p.set(u, y, v, pal.stone(r));
                    else if (y == WALL_TOP || y == top) p.set(u, y, v, Material.SPRUCE_PLANKS);
                    else p.set(u, y, v, Material.AIR);
                }
                if (shell && (u + v) % 2 == 0) p.set(u, top + 1, v, pal.stone(r));
                if (shell && (top - 4) > 2 && ((u - tu) == 0 || (v - tv) == 0)) p.set(u, top - 4, v, Material.AIR); // slit
            }
        }
        p.set(tu, top - 1, tv, Blocks.lantern(true));
    }

    private static Material keepStone(boolean palace, Palette pal, SplittableRandom r) {
        if (!palace) return pal.stone(r);
        double x = r.nextDouble();
        return x < 0.55 ? Material.SMOOTH_QUARTZ : x < 0.85 ? Material.QUARTZ_BRICKS : Material.CALCITE;
    }

    private static void keep(Plot p, int s, Palette pal, boolean palace, SplittableRandom r) {
        int k = keepSize(s, palace), c = s / 2;
        int u0 = c - k / 2, u1 = u0 + k - 1, v0 = (s - k) / 2 + 2, v1 = v0 + k - 1;
        BlockData trim = Blocks.of(palace ? Material.CHISELED_QUARTZ_BLOCK : Material.CHISELED_STONE_BRICKS);
        Material carpet = palace ? Material.PURPLE_CARPET : Material.RED_CARPET;
        Material hanging = palace ? Material.PURPLE_WALL_BANNER : Material.RED_WALL_BANNER;
        for (int y = 1; y <= KEEP_TOP; y++) {
            boolean floorLine = y % 5 == 0;
            for (int u = u0; u <= u1; u++) {
                for (int v = v0; v <= v1; v++) {
                    boolean edge = u == u0 || u == u1 || v == v0 || v == v1;
                    if (edge) {
                        p.set(u, y, v, floorLine ? trim : Blocks.of(keepStone(palace, pal, r)));
                    } else if (floorLine) {
                        p.set(u, y, v, y == KEEP_TOP ? Material.STONE_BRICKS : Material.DARK_OAK_PLANKS);
                    } else {
                        p.set(u, y, v, Material.AIR);
                    }
                }
            }
        }
        p.fill(u0 + 1, 0, v0 + 1, u1 - 1, 0, v1 - 1, Blocks.of(Material.POLISHED_ANDESITE));
        // Battlements with corner turrets and a flag
        for (int u = u0; u <= u1; u++) {
            for (int v = v0; v <= v1; v++) {
                boolean edge = u == u0 || u == u1 || v == v0 || v == v1;
                boolean corner = (u - u0 <= 1 || u1 - u <= 1) && (v - v0 <= 1 || v1 - v <= 1);
                if (corner) {
                    for (int y = KEEP_TOP + 1; y <= KEEP_TOP + 3; y++) p.set(u, y, v, keepStone(palace, pal, r));
                    if ((u + v) % 2 == 0) p.set(u, KEEP_TOP + 4, v, palace ? Material.GOLD_BLOCK : pal.stone(r));
                } else if (edge && (u + v) % 2 == 0) {
                    p.set(u, KEEP_TOP + 1, v, keepStone(palace, pal, r));
                }
            }
        }
        for (int y = KEEP_TOP + 1; y <= KEEP_TOP + 4; y++) p.set(c, y, v0 + k / 2, Material.SPRUCE_FENCE);
        p.set(c, KEEP_TOP + 5, v0 + k / 2, palace ? Material.PURPLE_BANNER : Material.RED_BANNER);
        // Windows
        BlockData paneFB = Blocks.connected(Material.GLASS_PANE, p.f.left(), p.f.right());
        BlockData paneLR = Blocks.connected(Material.GLASS_PANE, p.f.front(), p.f.back());
        for (int f = 1; f < 4; f++) {
            int y = f * 5 + 3;
            for (int du : new int[]{-3, 3}) {
                p.set(c + du, y, v0, paneFB);
                p.set(c + du, y, v1, paneFB);
                p.set(u0, y, v0 + k / 2 + du, paneLR);
                p.set(u1, y, v0 + k / 2 + du, paneLR);
            }
        }
        // Door with an arch
        p.set(c, 1, v0, Blocks.door(Material.DARK_OAK_DOOR, p.f.back(), false));
        p.set(c, 2, v0, Blocks.door(Material.DARK_OAK_DOOR, p.f.back(), true));
        p.set(c - 1, 3, v0, trim);
        p.set(c, 3, v0, trim);
        p.set(c + 1, 3, v0, trim);
        p.set(c, 0, v0 - 1, Blocks.stairs(Material.STONE_BRICK_STAIRS, p.f.back(), false));
        // Ladder in the back-left corner, through every floor
        for (int y = 1; y <= KEEP_TOP; y++) p.set(u0 + 1, y, v1 - 1, Blocks.facing(Material.LADDER, p.f.front()));

        // Great hall: red runner, throne on a dais, banners, long tables, chandeliers
        for (int v = v0 + 1; v <= v1 - 4; v++) p.set(c, 1, v, carpet);
        for (int u = c - 1; u <= c + 1; u++)
            for (int v = v1 - 3; v <= v1 - 1; v++) p.set(u, 1, v, Material.POLISHED_ANDESITE);
        p.set(c, 2, v1 - 2, Blocks.stairs(Material.DARK_OAK_STAIRS, p.f.back(), false));
        p.set(c - 1, 2, v1 - 2, Material.GOLD_BLOCK);
        p.set(c + 1, 2, v1 - 2, Material.GOLD_BLOCK);
        for (int du : new int[]{-2, 2}) p.set(c + du, 3, v1 - 1, Blocks.facing(hanging, p.f.front()));
        if (palace) {
            // Gilded columns down the throne room and banners along the walls
            for (int v = v0 + 3; v <= v1 - 4; v += 4) {
                for (int du : new int[]{-5, 5}) {
                    for (int y = 1; y <= 4; y++) p.set(c + du, y, v, y == 4 ? Material.GOLD_BLOCK : Material.QUARTZ_PILLAR);
                }
                p.set(u0 + 1, 3, v, Blocks.facing(hanging, p.f.right()));
                p.set(u1 - 1, 3, v, Blocks.facing(hanging, p.f.left()));
            }
        }
        Axis vAxis = p.f.uIsX() ? Axis.Z : Axis.X;
        for (int side : new int[]{-1, 1}) {
            int tu = c + side * 3;
            for (int v = v0 + 2; v <= v1 - 5; v++) {
                p.set(tu, 1, v, Blocks.log(Material.STRIPPED_DARK_OAK_LOG, vAxis));
                p.set(tu - 1, 1, v, Blocks.stairs(Material.SPRUCE_STAIRS, p.f.left(), false));
                p.set(tu + 1, 1, v, Blocks.stairs(Material.SPRUCE_STAIRS, p.f.right(), false));
            }
        }
        for (int v = v0 + 2; v <= v1 - 2; v += 3) p.set(c, 4, v, Blocks.lantern(true));

        // Lord's chamber
        int y2 = 6;
        p.set(u1 - 2, y2, v1 - 3, Blocks.bed(Material.RED_BED, p.f.back(), false));
        p.set(u1 - 2, y2, v1 - 2, Blocks.bed(Material.RED_BED, p.f.back(), true));
        p.set(u1 - 1, y2, v1 - 1, Blocks.facing(Material.CHEST, p.f.front()));
        p.loot(u1 - 1, y2, v1 - 1, LootTables.STRONGHOLD_CORRIDOR);
        p.set(c, y2, v0 + 2, Blocks.facing(Material.LECTERN, p.f.front()));
        for (int u = u0 + 1; u <= u0 + 3; u++) {
            p.set(u, y2, v0 + 1, Material.BOOKSHELF);
            p.set(u, y2 + 1, v0 + 1, Material.BOOKSHELF);
        }
        p.set(c, 9, v0 + k / 2, Blocks.lantern(true));
        // Armoury
        int y3 = 11;
        p.set(u1 - 1, y3, v0 + 1, Material.ANVIL);
        p.set(u1 - 2, y3, v0 + 1, Material.SMITHING_TABLE);
        p.set(u1 - 3, y3, v0 + 1, Material.GRINDSTONE);
        p.set(u1 - 1, y3, v1 - 1, Blocks.facing(Material.CHEST, p.f.front()));
        p.loot(u1 - 1, y3, v1 - 1, LootTables.VILLAGE_WEAPONSMITH);
        p.set(u1 - 2, y3, v1 - 1, Material.BARREL);
        p.set(c, 14, v0 + k / 2, Blocks.lantern(true));
        // Guard room
        int y4 = 16;
        for (int i = 0; i < 3; i++) {
            p.set(u1 - 1 - i * 2, y4, v1 - 3, Blocks.bed(Material.BLUE_BED, p.f.back(), false));
            p.set(u1 - 1 - i * 2, y4, v1 - 2, Blocks.bed(Material.BLUE_BED, p.f.back(), true));
        }
        p.set(c, 19, v0 + k / 2, Blocks.lantern(true));

        p.anchor(AnchorRole.NPC, c, 1, v1 - 4, palace ? "monarch" : "lord");
        p.anchor(AnchorRole.NPC, c + 1, 1, v0 + 2, palace ? "chancellor" : "steward");
        p.anchor(AnchorRole.QUEST_GIVER, c, 1, v0 + 3, palace ? "throne room" : "great hall");
        p.anchor(AnchorRole.LOOKOUT, c + 2, KEEP_TOP + 1, v0 + k / 2, "");
        p.anchor(AnchorRole.HIDING_SPOT, u1 - 1, y3, v1 - 2, "armoury");
    }

    private static void courtyard(Plot p, int s, Palette pal, boolean villagers, boolean palace, SplittableRandom r) {
        int c = s / 2;
        Frame cf = p.f;
        // Barracks along the left inner wall, facing the courtyard
        int bw = Math.min(11, s - 22), bd = 5;
        if (bw >= 7) {
            int bv0 = (s - bw) / 2;
            Frame bf = sub(cf, 3, bv0, 3 + bd - 1, bv0 + bw - 1, cf.right());
            HouseBuilder.Spec spec = HouseBuilder.Spec.home(bf.w, bf.d, 2, HouseBuilder.Roof.GABLE, villagers)
                    .withDecor(true, false);
            HouseBuilder.build(p.withFrame(bf), spec, pal, r);
        }
        // Stables along the right inner wall: open stalls under a lean-to roof
        int sv0 = (s - 9) / 2;
        Frame sf = sub(cf, s - 8, sv0, s - 4, sv0 + 8, cf.left());
        Plot sp = p.withFrame(sf);
        BlockData post = Blocks.log(pal.log, Axis.Y);
        for (int u = 0; u < sf.w; u++) {
            for (int v = 0; v < sf.d; v++) {
                sp.set(u, 0, v, Material.COARSE_DIRT);
                boolean back = v == sf.d - 1, sides = u == 0 || u == sf.w - 1;
                if (back || sides) for (int y = 1; y <= 3; y++) sp.set(u, y, v, back ? Blocks.of(pal.planks) : post);
                else if (v == 0 && u % 3 == 0) for (int y = 1; y <= 3; y++) sp.set(u, y, v, post);
                else if (v > 0 && v < sf.d - 1 && u % 3 == 0) sp.set(u, 1, v, Blocks.connected(pal.fence, sp.f.front(), sp.f.back()));
                sp.set(u, 4, v, Blocks.slab(pal.slab, false));
            }
        }
        sp.set(1, 1, sf.d - 2, Blocks.log(Material.HAY_BLOCK, Axis.Y));
        sp.set(sf.w - 2, 1, sf.d - 2, Material.WATER_CAULDRON);
        if (villagers) {
            sp.spawn(2, 1, 2, EntityType.HORSE);
            sp.spawn(5, 1, 2, EntityType.HORSE);
        }
        if (palace) {
            gardens(p, s, pal, r);
        }
        // Well and training dummies near the gate
        Features.well(p, c - 10, 4, pal);
        for (int du : new int[]{5, 8}) {
            p.set(c + du, 1, 5, pal.fence);
            p.set(c + du, 2, 5, Blocks.log(Material.HAY_BLOCK, Axis.Y));
            p.set(c + du, 3, 5, Blocks.facing(Material.CARVED_PUMPKIN, p.f.front()));
        }
        if (villagers) p.spawn(c + 3, 1, 8, EntityType.IRON_GOLEM);
    }

    /** Formal gardens either side of the approach from the gate to the palace door. */
    private static void gardens(Plot p, int s, Palette pal, SplittableRandom r) {
        int c = s / 2;
        int keepV0 = (s - keepSize(s, true)) / 2 + 2;
        Material[] flowers = {Material.ROSE_BUSH, Material.PEONY, Material.LILAC, Material.ALLIUM, Material.WHITE_TULIP};
        for (int v = 3; v < keepV0 - 2; v++) {
            p.set(c, 0, v, Material.POLISHED_DIORITE); // the approach
            p.set(c - 1, 0, v, Material.POLISHED_DIORITE);
            p.set(c + 1, 0, v, Material.POLISHED_DIORITE);
            for (int side : new int[]{-1, 1}) {
                int hedge = c + side * 3;
                p.set(hedge, 1, v, Blocks.leaves(Material.OAK_LEAVES));
                if (v % 3 == 0) {
                    int fu = c + side * 4;
                    Material f = flowers[r.nextInt(flowers.length)];
                    p.set(fu, 0, v, Material.GRASS_BLOCK);
                    BlockData lower = Blocks.of(f);
                    if (lower instanceof org.bukkit.block.data.Bisected bi) {
                        bi.setHalf(org.bukkit.block.data.Bisected.Half.BOTTOM);
                        p.set(fu, 1, v, lower);
                        BlockData upper = Blocks.of(f);
                        ((org.bukkit.block.data.Bisected) upper).setHalf(org.bukkit.block.data.Bisected.Half.TOP);
                        p.set(fu, 2, v, upper);
                    } else {
                        p.set(fu, 1, v, lower);
                    }
                }
            }
        }
        Features.fountain(p, c - 6, keepV0 - 4, pal);
    }
}
