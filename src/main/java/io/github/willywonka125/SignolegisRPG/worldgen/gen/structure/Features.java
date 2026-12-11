package io.github.willywonka125.SignolegisRPG.worldgen.gen.structure;

import io.github.willywonka125.SignolegisRPG.worldgen.api.AnchorRole;
import io.github.willywonka125.SignolegisRPG.worldgen.config.Style;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.Blocks;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.Palette;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.Plot;
import java.util.SplittableRandom;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.EntityType;

/** Smaller set pieces: plaza, fountain, well, lamps, market stalls, farms. */
public final class Features {
    private Features() {}

    private static final String[] WOOL = {"RED", "WHITE", "YELLOW", "BLUE", "GREEN", "ORANGE", "PURPLE", "CYAN"};

    /** Paved central square with a fountain (town/city) or well (village), lamps and stalls. */
    public static void plaza(Plot p, int w, int d, Style style, Palette pal, boolean villagers, SplittableRandom r) {
        boolean desert = pal.preferFlatRoof;
        for (int u = 0; u < w; u++) {
            for (int v = 0; v < d; v++) {
                double x = r.nextDouble();
                Material m;
                if (desert) m = x < 0.6 ? Material.SMOOTH_SANDSTONE : Material.CUT_SANDSTONE;
                else if (style == Style.CITY) m = x < 0.45 ? Material.COBBLESTONE : x < 0.8 ? Material.STONE_BRICKS
                        : x < 0.92 ? Material.MOSSY_COBBLESTONE : Material.CRACKED_STONE_BRICKS;
                else if (style == Style.TOWN) m = x < 0.6 ? Material.COBBLESTONE : x < 0.8 ? Material.MOSSY_COBBLESTONE : Material.ANDESITE;
                else m = x < 0.6 ? Material.DIRT_PATH : x < 0.85 ? Material.GRAVEL : Material.COARSE_DIRT;
                p.set(u, 0, v, m);
            }
        }
        int cu = w / 2, cv = d / 2;
        if (style == Style.VILLAGE) well(p, cu - 2, cv - 2, pal);
        else fountain(p, cu, cv, pal);

        Material post = pal.fence;
        lamp(p, cu - 4, cv - 4, post);
        lamp(p, cu + 4, cv + 4, post);
        lamp(p, cu - 4, cv + 4, post);
        lamp(p, cu + 4, cv - 4, post);

        noticeBoard(p, cu, 1, pal);
        p.anchor(AnchorRole.QUEST_GIVER, cu, 1, cv + 3, "plaza");

        if (style != Style.VILLAGE && w >= 12 && d >= 12) {
            stall(p, 0, 0, pal, r);
            stall(p, w - 3, d - 3, pal, r);
            if (style == Style.CITY) {
                stall(p, w - 3, 0, pal, r);
                stall(p, 0, d - 3, pal, r);
            }
        }
        if (villagers && !p.b.ruined()) {
            p.spawn(cu + 2, 1, cv + 3, EntityType.VILLAGER);
            if (style != Style.VILLAGE) p.spawn(cu - 3, 1, cv - 2, EntityType.VILLAGER);
        }
    }

    /**
     * Roofed wooden notice board, 3 wide, facing the back of the frame (towards the plaza centre).
     * Its front face is a good place for item frames / signs; the NOTICE_BOARD anchor is where a
     * reader stands.
     */
    public static void noticeBoard(Plot p, int cu, int v, Palette pal) {
        BlockData post = Blocks.log(Material.SPRUCE_LOG, org.bukkit.Axis.Y);
        for (int y = 1; y <= 3; y++) {
            p.set(cu - 2, y, v, post);
            p.set(cu + 2, y, v, post);
        }
        for (int u = cu - 1; u <= cu + 1; u++) {
            p.set(u, 2, v, Material.SPRUCE_PLANKS);
            p.set(u, 3, v, Material.SPRUCE_PLANKS);
            p.set(u, 1, v, Material.AIR);
        }
        for (int u = cu - 2; u <= cu + 2; u++) p.set(u, 4, v, Blocks.slab(Material.SPRUCE_SLAB, false));
        p.anchor(AnchorRole.NOTICE_BOARD, cu, 1, v + 1, "facing:" + p.f.back());
    }

    /** 5x5 fountain centred on (cu, cv). */
    public static void fountain(Plot p, int cu, int cv, Palette pal) {
        BlockData stone = Blocks.of(pal.stoneBlock);
        for (int u = cu - 2; u <= cu + 2; u++) {
            for (int v = cv - 2; v <= cv + 2; v++) {
                p.set(u, 0, v, stone);
                boolean ring = Math.abs(u - cu) == 2 || Math.abs(v - cv) == 2;
                if (ring) p.set(u, 1, v, Blocks.slab(pal.stoneBlock == Material.STONE_BRICKS ? Material.STONE_BRICK_SLAB
                        : pal.stoneBlock == Material.CUT_SANDSTONE ? Material.CUT_SANDSTONE_SLAB
                        : pal.stoneBlock == Material.CUT_RED_SANDSTONE ? Material.CUT_RED_SANDSTONE_SLAB
                        : Material.COBBLESTONE_SLAB, false));
                else if (!(u == cu && v == cv)) {
                    p.set(u, 0, v, p.b.ruined() ? Material.MOSSY_COBBLESTONE : Material.WATER);
                }
            }
        }
        for (int y = 0; y <= 2; y++) p.set(cu, y, cv, stone);
        p.set(cu, 3, cv, Blocks.lantern(false));
    }

    /** 4x4 well with its corner at (u0, v0). */
    public static void well(Plot p, int u0, int v0, Palette pal) {
        BlockData stone = Blocks.of(pal.stoneBlock);
        for (int u = u0; u < u0 + 4; u++) {
            for (int v = v0; v < v0 + 4; v++) {
                boolean ring = u == u0 || v == v0 || u == u0 + 3 || v == v0 + 3;
                for (int y = -4; y <= 0; y++) {
                    if (ring || y == -4) p.set(u, y, v, stone);
                    else p.set(u, y, v, p.b.ruined() && y == 0 ? Material.AIR : Material.WATER);
                }
                if (ring) p.set(u, 1, v, stone);
                p.set(u, 4, v, Blocks.slab(pal.slab, false));
            }
        }
        for (int u : new int[]{u0, u0 + 3}) {
            for (int v : new int[]{v0, v0 + 3}) {
                p.set(u, 2, v, pal.fence);
                p.set(u, 3, v, pal.fence);
            }
        }
    }

    public static void lamp(Plot p, int u, int v, Material post) {
        for (int y = 1; y <= 3; y++) p.set(u, y, v, post);
        p.set(u, 4, v, Blocks.lantern(false));
    }

    /** 3x3 market stall with a striped canopy, corner at (u0, v0). */
    public static void stall(Plot p, int u0, int v0, Palette pal, SplittableRandom r) {
        Material a = Material.valueOf(WOOL[r.nextInt(WOOL.length)] + "_WOOL");
        Material b = Material.WHITE_WOOL;
        for (int du = 0; du < 3; du++) {
            for (int dv = 0; dv < 3; dv++) {
                boolean corner = du != 1 && dv != 1;
                if (corner) {
                    p.set(u0 + du, 1, v0 + dv, pal.fence);
                    p.set(u0 + du, 2, v0 + dv, pal.fence);
                }
                p.set(u0 + du, 3, v0 + dv, du % 2 == 0 ? a : b);
            }
        }
        p.set(u0 + 1, 1, v0, Material.BARREL);
        p.set(u0 + 1, 1, v0 + 2, r.nextBoolean() ? Material.HAY_BLOCK : Material.CRAFTING_TABLE);
    }

    private static final Material[] FLOWERS = {
            Material.POPPY, Material.DANDELION, Material.OXEYE_DAISY, Material.CORNFLOWER, Material.AZURE_BLUET,
            Material.ALLIUM, Material.LILY_OF_THE_VALLEY
    };

    /** Small hand-built tree (fits in a 5x5 area centred on u, v). */
    public static void smallTree(Plot p, int u, int v, Palette pal, SplittableRandom r) {
        int h = 4 + r.nextInt(2);
        BlockData leaves = Blocks.leaves(pal.leaves);
        for (int y = h - 1; y <= h + 1; y++) {
            int rad = y == h + 1 ? 1 : 2;
            for (int du = -rad; du <= rad; du++) {
                for (int dv = -rad; dv <= rad; dv++) {
                    if (Math.abs(du) == rad && Math.abs(dv) == rad && (rad == 2 || y == h + 1)) continue;
                    p.set(u + du, y, v + dv, leaves);
                }
            }
        }
        p.set(u, h + 2, v, leaves);
        for (int y = 1; y <= h; y++) p.set(u, y, v, pal.log);
        p.set(u, 0, v, Material.DIRT);
    }

    /** Grassy park or garden on an empty lot: trees, flowers, a bench and a lamp. */
    public static void park(Plot p, int w, int d, Palette pal, boolean bench, SplittableRandom r) {
        if (w < 5 || d < 5) return;
        boolean grass = p.b.type(p.f.x(w / 2, d / 2), p.y0, p.f.z(w / 2, d / 2)) == Material.GRASS_BLOCK;
        int trees = Math.min(3, (w * d) / 40 + 1);
        for (int i = 0; i < trees; i++) {
            int u = 2 + r.nextInt(Math.max(1, w - 4)), v = 2 + r.nextInt(Math.max(1, d - 4));
            smallTree(p, u, v, pal, r);
        }
        if (grass) {
            for (int u = 0; u < w; u++) {
                for (int v = 0; v < d; v++) {
                    if (r.nextDouble() < 0.1 && p.b.type(p.f.x(u, v), p.y0 + 1, p.f.z(u, v)).isAir()) {
                        p.set(u, 1, v, FLOWERS[r.nextInt(FLOWERS.length)]);
                    }
                }
            }
        }
        if (bench) {
            int u = w / 2;
            p.set(u - 1, 1, 0, Blocks.stairs(pal.stairs, p.f.back(), false));
            p.set(u, 1, 0, Blocks.stairs(pal.stairs, p.f.back(), false));
            lamp(p, u + 2, 0, pal.fence);
        }
    }

    /** Fenced back garden: flowers, a vegetable patch or herbs, sometimes a fruit tree or beehive. */
    public static void garden(Plot p, int w, int d, Palette pal, SplittableRandom r) {
        BlockFace L = p.f.left(), R = p.f.right(), F = p.f.front(), B = p.f.back();
        for (int u = 0; u < w; u++) {
            for (int v = 0; v < d; v++) {
                boolean eu = u == 0 || u == w - 1, ev = v == 0 || v == d - 1;
                p.set(u, 0, v, Material.GRASS_BLOCK);
                if (eu || ev) {
                    BlockData fence;
                    if (eu && ev) fence = Blocks.connected(pal.fence, u == 0 ? R : L, v == 0 ? B : F);
                    else if (ev) fence = Blocks.connected(pal.fence, L, R);
                    else fence = Blocks.connected(pal.fence, F, B);
                    if (v == 0 && u == w / 2) fence = Blocks.facing(pal.gate, F);
                    p.set(u, 1, v, fence);
                }
            }
        }
        boolean tree = w >= 5 && d >= 5 && r.nextDouble() < 0.5;
        for (int u = 1; u < w - 1; u++) {
            for (int v = 1; v < d - 1; v++) {
                if (tree && u == w / 2 && v == d / 2) continue;
                double x = r.nextDouble();
                if (v == d - 2 && x < 0.6) {
                    p.set(u, 0, v, Blocks.farmland());
                    p.set(u, 1, v, Blocks.crop(r.nextBoolean() ? Material.CARROTS : Material.POTATOES, 0.4 + 0.6 * r.nextDouble()));
                } else if (x < 0.25) {
                    p.set(u, 1, v, FLOWERS[r.nextInt(FLOWERS.length)]);
                } else if (x < 0.4) {
                    p.set(u, 1, v, Material.SHORT_GRASS);
                }
            }
        }
        if (tree) smallTree(p, w / 2, d / 2, pal, r);
        else if (r.nextDouble() < 0.3) p.set(1, 1, 1, Blocks.facing(Material.BEEHIVE, F));
        else p.set(1, 1, 1, Material.COMPOSTER);
    }

    /**
     * Open-country field around a hamlet, filling the frame (w x d, floor at y = 0, gate at the
     * front): crop strips, a pumpkin or melon patch, a fenced pasture with animals, an orchard or a
     * hay meadow with haystacks. Never reads blocks before deciding what to place, so a field
     * straddling a chunk border is drawn identically on both sides.
     */
    public static void field(Plot p, int w, int d, Palette pal, SplittableRandom r) {
        double kind = r.nextDouble();
        boolean dry = pal.climate == Palette.Climate.DESERT || pal.climate == Palette.Climate.BADLANDS;
        BlockFace F = p.f.front();
        if (kind < 0.2) {
            pasture(p, w, d, pal, r);
            p.anchor(AnchorRole.NPC, w / 2, 1, 1, "herder");
            return;
        }
        // Border: hedge, fence or a bare headland path; the opening is in the middle of the front.
        double bk = r.nextDouble();
        int border = bk < 0.45 ? 1 : bk < 0.75 ? 2 : 0;
        if (dry && border == 1) border = 2;
        Material hedge = switch (pal.climate) {
            case TAIGA, SNOWY -> Material.SPRUCE_LEAVES;
            case BIRCH -> Material.BIRCH_LEAVES;
            case DARK -> Material.DARK_OAK_LEAVES;
            default -> Material.OAK_LEAVES;
        };
        for (int u = 0; u < w; u++) {
            for (int v = 0; v < d; v++) {
                boolean eu = u == 0 || u == w - 1, ev = v == 0 || v == d - 1;
                if (!eu && !ev) continue;
                p.set(u, 0, v, Material.COARSE_DIRT);
                boolean gap = v == 0 && Math.abs(u - w / 2) <= (border == 2 ? 0 : 1);
                if (border == 1 && !gap) p.set(u, 1, v, Blocks.leaves(hedge));
                else if (border == 2) {
                    BlockData fence;
                    if (eu && ev) fence = Blocks.connected(pal.fence, u == 0 ? p.f.right() : p.f.left(), v == 0 ? p.f.back() : F);
                    else if (ev) fence = Blocks.connected(pal.fence, p.f.left(), p.f.right());
                    else fence = Blocks.connected(pal.fence, F, p.f.back());
                    p.set(u, 1, v, gap ? Blocks.facing(pal.gate, F) : fence);
                } else {
                    p.set(u, 0, v, Material.DIRT_PATH);
                }
            }
        }
        if (kind < 0.62) crops(p, w, d, pal, r);
        else if (kind < 0.74) pumpkins(p, w, d, r);
        else if (kind < 0.86 && !dry) orchard(p, w, d, pal, r);
        else meadow(p, w, d, r);
        p.anchor(AnchorRole.NPC, w / 2, 1, 1, "farmer");
    }

    private static final Material[] CROPS = {Material.WHEAT, Material.WHEAT, Material.CARROTS, Material.POTATOES, Material.BEETROOTS};

    /** Strips of crops (2-4 kinds) with irrigation ditches; sometimes a scarecrow. */
    private static void crops(Plot p, int w, int d, Palette pal, SplittableRandom r) {
        int strips = 1 + r.nextInt(3);
        Material[] kinds = new Material[strips];
        for (int i = 0; i < strips; i++) kinds[i] = CROPS[r.nextInt(CROPS.length)];
        int inner = w - 2;
        int scareU = -1, scareV = -1;
        if (r.nextDouble() < 0.4 && w > 6 && d > 6) {
            scareU = 2 + r.nextInt(w - 4);
            scareV = 2 + r.nextInt(d - 4);
        }
        for (int u = 1; u < w - 1; u++) {
            Material crop = kinds[Math.min(strips - 1, (u - 1) * strips / Math.max(1, inner))];
            for (int v = 1; v < d - 1; v++) {
                double g = r.nextDouble();
                if (waterRow(v, d)) {
                    p.set(u, 0, v, p.b.ruined() ? Material.COARSE_DIRT : Material.WATER);
                } else if (u == scareU && v == scareV) {
                    p.set(u, 0, v, Material.COARSE_DIRT);
                    p.set(u, 1, v, pal.fence);
                    p.set(u, 2, v, Blocks.log(Material.HAY_BLOCK, org.bukkit.Axis.Y));
                    p.set(u, 3, v, Blocks.facing(Material.CARVED_PUMPKIN, p.f.front()));
                } else {
                    p.set(u, 0, v, Blocks.farmland());
                    p.set(u, 1, v, Blocks.crop(crop, 0.35 + 0.65 * g));
                }
            }
        }
    }

    /** Water ditch rows: one across the middle of short fields, every 9 rows in long ones. */
    private static boolean waterRow(int v, int d) {
        return d - 2 <= 9 ? v == d / 2 : (v - 1) % 9 == 4;
    }

    private static void pumpkins(Plot p, int w, int d, SplittableRandom r) {
        boolean melon = r.nextDouble() < 0.35;
        Material stem = melon ? Material.MELON_STEM : Material.PUMPKIN_STEM, fruit = melon ? Material.MELON : Material.PUMPKIN;
        for (int u = 1; u < w - 1; u++) {
            for (int v = 1; v < d - 1; v++) {
                double g = r.nextDouble();
                switch (u % 3) {
                    case 1 -> {
                        if (waterRow(v, d)) {
                            p.set(u, 0, v, Material.WATER);
                        } else {
                            p.set(u, 0, v, Blocks.farmland());
                            p.set(u, 1, v, Blocks.crop(stem, 0.6 + 0.4 * g));
                        }
                    }
                    case 2 -> {
                        p.set(u, 0, v, Material.GRASS_BLOCK);
                        if (g < 0.4) p.set(u, 1, v, fruit);
                    }
                    default -> p.set(u, 0, v, Material.COARSE_DIRT);
                }
            }
        }
    }

    /** Fenced grazing with a few animals, a trough and hay. */
    private static void pasture(Plot p, int w, int d, Palette pal, SplittableRandom r) {
        BlockFace L = p.f.left(), R = p.f.right(), F = p.f.front(), B = p.f.back();
        for (int u = 0; u < w; u++) {
            for (int v = 0; v < d; v++) {
                boolean eu = u == 0 || u == w - 1, ev = v == 0 || v == d - 1;
                double g = r.nextDouble();
                p.set(u, 0, v, Material.GRASS_BLOCK);
                if (eu || ev) {
                    BlockData fence;
                    if (eu && ev) fence = Blocks.connected(pal.fence, u == 0 ? R : L, v == 0 ? B : F);
                    else if (ev) fence = Blocks.connected(pal.fence, L, R);
                    else fence = Blocks.connected(pal.fence, F, B);
                    if (v == 0 && u == w / 2) fence = Blocks.facing(pal.gate, F);
                    p.set(u, 1, v, fence);
                } else if (g < 0.25) {
                    p.set(u, 1, v, Material.SHORT_GRASS);
                }
            }
        }
        p.set(1, 1, d - 2, Material.WATER_CAULDRON);
        p.set(2, 1, d - 2, Blocks.log(Material.HAY_BLOCK, org.bukkit.Axis.Y));
        if (p.b.ruined()) return;
        EntityType[] kinds = {EntityType.SHEEP, EntityType.SHEEP, EntityType.COW, EntityType.PIG, EntityType.GOAT};
        EntityType animal = pal.climate == Palette.Climate.SNOWY ? EntityType.GOAT : kinds[r.nextInt(kinds.length - 1)];
        int n = 2 + r.nextInt(3);
        for (int i = 0; i < n; i++) p.spawn(2 + r.nextInt(Math.max(1, w - 4)), 1, 2 + r.nextInt(Math.max(1, d - 4)), animal);
    }

    /** Rows of small fruit trees (some in blossom) on grass with wildflowers. */
    private static void orchard(Plot p, int w, int d, Palette pal, SplittableRandom r) {
        Material log, leaf;
        switch (pal.climate) {
            case CHERRY -> { log = Material.CHERRY_LOG; leaf = Material.CHERRY_LEAVES; }
            case BIRCH -> { log = Material.BIRCH_LOG; leaf = Material.BIRCH_LEAVES; }
            case TAIGA, SNOWY -> { log = Material.SPRUCE_LOG; leaf = Material.SPRUCE_LEAVES; }
            case SAVANNA -> { log = Material.ACACIA_LOG; leaf = Material.ACACIA_LEAVES; }
            case JUNGLE -> { log = Material.JUNGLE_LOG; leaf = Material.JUNGLE_LEAVES; }
            default -> { log = Material.OAK_LOG; leaf = Material.OAK_LEAVES; }
        }
        for (int u = 1; u < w - 1; u++) {
            for (int v = 1; v < d - 1; v++) {
                double g = r.nextDouble();
                p.set(u, 0, v, Material.GRASS_BLOCK);
                if (g < 0.08) p.set(u, 1, v, FLOWERS[r.nextInt(FLOWERS.length)]);
                else if (g < 0.25) p.set(u, 1, v, Material.SHORT_GRASS);
            }
        }
        for (int u = 2; u <= w - 3; u += 4) {
            for (int v = 3; v <= d - 3; v += 4) {
                int h = 3 + r.nextInt(2);
                boolean blossom = r.nextDouble() < 0.35;
                for (int y = h; y <= h + 1; y++) {
                    for (int du = -2; du <= 2; du++) {
                        for (int dv = -2; dv <= 2; dv++) {
                            int m = Math.abs(du) + Math.abs(dv);
                            if (m > (y == h ? 2 : 1) || (Math.abs(du) == 2 && dv != 0) || (Math.abs(dv) == 2 && du != 0)) continue;
                            if (u + du < 1 || u + du > w - 2 || v + dv < 1 || v + dv > d - 2) continue;
                            Material lm = blossom && r.nextDouble() < 0.4 ? Material.FLOWERING_AZALEA_LEAVES : leaf;
                            p.set(u + du, y, v + dv, Blocks.leaves(lm));
                        }
                    }
                }
                p.set(u, h + 2, v, Blocks.leaves(leaf));
                for (int y = 1; y <= h; y++) p.set(u, y, v, log);
                p.set(u, 0, v, Material.DIRT);
            }
        }
    }

    /** Hay meadow: long grass and haystacks. */
    private static void meadow(Plot p, int w, int d, SplittableRandom r) {
        for (int u = 1; u < w - 1; u++) {
            for (int v = 1; v < d - 1; v++) {
                double g = r.nextDouble();
                p.set(u, 0, v, Material.GRASS_BLOCK);
                if (g < 0.3) p.set(u, 1, v, Material.SHORT_GRASS);
                else if (g < 0.36) p.set(u, 1, v, FLOWERS[r.nextInt(FLOWERS.length)]);
            }
        }
        int stacks = 1 + r.nextInt(3);
        for (int i = 0; i < stacks; i++) {
            int u = 2 + r.nextInt(Math.max(1, w - 5)), v = 2 + r.nextInt(Math.max(1, d - 5));
            BlockData hay = Blocks.log(Material.HAY_BLOCK, org.bukkit.Axis.Y);
            p.set(u, 1, v, hay);
            p.set(u + 1, 1, v, hay);
            p.set(u, 1, v + 1, hay);
            p.set(u + 1, 1, v + 1, hay);
            p.set(u, 2, v, hay);
            p.anchor(AnchorRole.HIDING_SPOT, u + 1, 1, v - 1, "haystack");
        }
    }

    /** Fenced crop field occupying the whole frame (w x d), floor at y = 0. */
    public static void farm(Plot p, int w, int d, Palette pal, SplittableRandom r) {
        Material crop = switch (r.nextInt(4)) {
            case 0 -> Material.CARROTS;
            case 1 -> Material.POTATOES;
            case 2 -> Material.BEETROOTS;
            default -> Material.WHEAT;
        };
        int waterV = d / 2;
        BlockFace L = p.f.left(), R = p.f.right(), F = p.f.front(), B = p.f.back();
        for (int u = 0; u < w; u++) {
            for (int v = 0; v < d; v++) {
                boolean edgeU = u == 0 || u == w - 1, edgeV = v == 0 || v == d - 1;
                if (edgeU || edgeV) {
                    p.set(u, 0, v, Material.DIRT);
                    BlockData fence;
                    if (edgeU && edgeV) {
                        fence = Blocks.connected(pal.fence, u == 0 ? R : L, v == 0 ? B : F);
                    } else if (edgeV) {
                        fence = Blocks.connected(pal.fence, L, R);
                    } else {
                        fence = Blocks.connected(pal.fence, F, B);
                    }
                    if (edgeV && v == 0 && u == w / 2) fence = Blocks.facing(pal.gate, F);
                    p.set(u, 1, v, fence);
                } else if (v == waterV) {
                    p.set(u, 0, v, p.b.ruined() ? Material.COARSE_DIRT : Material.WATER);
                } else {
                    p.set(u, 0, v, Blocks.farmland());
                    p.set(u, 1, v, Blocks.crop(crop, 0.3 + 0.7 * r.nextDouble()));
                }
            }
        }
        if (w > 3 && d > 3) {
            p.set(1, 0, 1, Material.COARSE_DIRT);
            p.set(1, 1, 1, Material.COMPOSTER);
        }
    }
}
