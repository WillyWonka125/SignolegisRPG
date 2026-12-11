package io.github.willywonka125.SignolegisRPG.worldgen.gen;

import io.github.willywonka125.SignolegisRPG.worldgen.plan.SettlementField;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.SettlementLayout;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.SettlementLayout.Green;
import java.util.SplittableRandom;
import org.bukkit.Axis;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;

/**
 * Trees, bushes, shrubs and flowers on the open land of a settlement, in species that suit the
 * climate. Trees are planned with a clear 5x5 patch and drawn from the plan and the height field
 * only, so a crown straddling a chunk border is identical on both sides. Leaves only go into air,
 * so planting never damages a building, lamp or wall.
 */
public final class Greenery {
    private Greenery() {}

    private enum Shape { ROUND, CONE, ACACIA, PALM }

    private record Species(Material log, Material leaves, Shape shape) {}

    private static final Material[] FLOWERS = {
            Material.POPPY, Material.DANDELION, Material.OXEYE_DAISY, Material.CORNFLOWER, Material.AZURE_BLUET,
            Material.ALLIUM, Material.LILY_OF_THE_VALLEY, Material.RED_TULIP, Material.WHITE_TULIP, Material.PINK_TULIP
    };
    private static final Material[] TALL_FLOWERS = {Material.ROSE_BUSH, Material.LILAC, Material.PEONY};

    public static void render(ChunkCtx ctx, SettlementLayout layout, SettlementField field, Palette.Climate clim) {
        Build b = new Build(ctx, 1.0, ctx.random(0x6EE7L));
        for (Green g : layout.greeneryTouching(ctx.cx, ctx.cz)) {
            int lx = g.x() - ctx.baseX, lz = g.z() - ctx.baseZ;
            int reach = g.kind().reach;
            int y;
            if (field != null) {
                y = field.at(g.x(), g.z());
            } else {
                // Without a height field only plants wholly inside this chunk can agree on a height.
                if (!Build.inChunk(lx - reach, lz - reach) || !Build.inChunk(lx + reach, lz + reach)) continue;
                y = ctx.terrain().ground(lx, lz);
                if (ctx.terrain().isWater(lx, lz)) continue;
            }
            SplittableRandom r = new SplittableRandom(g.id());
            switch (g.kind()) {
                case BIG_TREE -> bigTree(b, lx, y, lz, clim, r);
                case TREE, TALL_TREE -> tree(b, lx, y, lz, species(clim, g.kind() == SettlementLayout.GreenKind.TALL_TREE, r), r,
                        g.kind() == SettlementLayout.GreenKind.TALL_TREE);
                case BUSH -> bush(b, lx, y, lz, clim, r);
                case SHRUB -> shrub(b, lx, y, lz, clim, r);
                case FLOWER -> flower(b, lx, y, lz, clim, r);
            }
        }
    }

    private static Species species(Palette.Climate c, boolean tall, SplittableRandom r) {
        double x = r.nextDouble();
        return switch (c) {
            case BIRCH -> new Species(Material.BIRCH_LOG, Material.BIRCH_LEAVES, Shape.ROUND);
            case DARK -> x < 0.7 ? new Species(Material.DARK_OAK_LOG, Material.DARK_OAK_LEAVES, Shape.ROUND)
                    : new Species(Material.OAK_LOG, Material.OAK_LEAVES, Shape.ROUND);
            case TAIGA, SNOWY -> new Species(Material.SPRUCE_LOG, Material.SPRUCE_LEAVES, Shape.CONE);
            case CHERRY -> new Species(Material.CHERRY_LOG, Material.CHERRY_LEAVES, Shape.ROUND);
            case PALE -> new Species(Material.PALE_OAK_LOG, Material.PALE_OAK_LEAVES, Shape.ROUND);
            case SAVANNA -> new Species(Material.ACACIA_LOG, Material.ACACIA_LEAVES, Shape.ACACIA);
            case JUNGLE -> tall ? new Species(Material.JUNGLE_LOG, Material.JUNGLE_LEAVES, Shape.PALM)
                    : new Species(Material.JUNGLE_LOG, Material.JUNGLE_LEAVES, Shape.ROUND);
            case MANGROVE -> new Species(Material.MANGROVE_LOG, Material.MANGROVE_LEAVES, Shape.ROUND);
            case DESERT, BADLANDS -> new Species(Material.JUNGLE_LOG, Material.JUNGLE_LEAVES, Shape.PALM);
            case SWAMP -> new Species(Material.OAK_LOG, Material.OAK_LEAVES, Shape.ROUND);
            case TEMPERATE -> tall ? (x < 0.5 ? new Species(Material.BIRCH_LOG, Material.BIRCH_LEAVES, Shape.ROUND)
                    : new Species(Material.SPRUCE_LOG, Material.SPRUCE_LEAVES, Shape.CONE))
                    : x < 0.7 ? new Species(Material.OAK_LOG, Material.OAK_LEAVES, Shape.ROUND)
                    : new Species(Material.BIRCH_LOG, Material.BIRCH_LEAVES, Shape.ROUND);
        };
    }

    /**
     * Put a leaf block if the spot is air and not at walking height: a crown hanging over a raised
     * doorstep, path or roof edge is trimmed rather than blocking it.
     */
    private static void leaf(Build b, int lx, int y, int lz, BlockData leaves) {
        if (!Build.inChunk(lx, lz) || !b.type(lx, y, lz).isAir()) return;
        for (int d = 1; d <= 2; d++) {
            Material m = b.type(lx, y - d, lz);
            if (m.isSolid() && !Tag.LEAVES.isTagged(m) && !Tag.LOGS.isTagged(m)) return;
        }
        b.setRaw(lx, y, lz, leaves);
    }

    /** Bush leaves: at ground level, only into air. */
    private static void lowLeaf(Build b, int lx, int y, int lz, BlockData leaves) {
        if (Build.inChunk(lx, lz) && b.type(lx, y, lz).isAir()) b.setRaw(lx, y, lz, leaves);
    }

    private static void tree(Build b, int lx, int y, int lz, Species sp, SplittableRandom r, boolean tall) {
        BlockData leaves = Blocks.leaves(sp.leaves());
        BlockData log = Blocks.log(sp.log(), Axis.Y);
        int h;
        switch (sp.shape()) {
            case ROUND -> {
                h = tall ? 7 + r.nextInt(2) : 5 + r.nextInt(2);
                for (int dy = h - (tall ? 2 : 1); dy <= h + 1; dy++) {
                    int rad = dy >= h + 1 || (tall && dy == h - 2) ? 1 : 2;
                    for (int dx = -rad; dx <= rad; dx++) {
                        for (int dz = -rad; dz <= rad; dz++) {
                            boolean corner = Math.abs(dx) == rad && Math.abs(dz) == rad;
                            boolean keep = !corner || (rad == 2 ? r.nextDouble() < 0.25 : r.nextDouble() < 0.5 && dy < h + 1);
                            if (keep) leaf(b, lx + dx, y + dy, lz + dz, leaves);
                        }
                    }
                }
                leaf(b, lx, y + h + 2, lz, leaves);
            }
            case CONE -> {
                h = tall ? 8 + r.nextInt(3) : 6 + r.nextInt(2);
                leaf(b, lx, y + h + 1, lz, leaves);
                for (int dy = h, k = 0; dy >= 2; dy--, k++) {
                    // From the top: two small rings, a wide one, then alternating narrow and wide.
                    int rad = k < 2 ? 1 : k == 2 ? 2 : (k % 2 == 1 ? 1 : 2);
                    boolean diamond = k < 3;
                    for (int dx = -rad; dx <= rad; dx++) {
                        for (int dz = -rad; dz <= rad; dz++) {
                            int m = Math.abs(dx) + Math.abs(dz);
                            if (diamond ? m > rad : (rad == 2 && Math.abs(dx) == 2 && Math.abs(dz) == 2)) continue;
                            leaf(b, lx + dx, y + dy, lz + dz, leaves);
                        }
                    }
                }
            }
            case ACACIA -> {
                h = 4 + r.nextInt(2);
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        if (Math.abs(dx) == 2 && Math.abs(dz) == 2) continue;
                        leaf(b, lx + dx, y + h + 1, lz + dz, leaves);
                        if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1) leaf(b, lx + dx, y + h + 2, lz + dz, leaves);
                    }
                }
            }
            default -> { // PALM: a bare trunk with drooping fronds
                h = 5 + r.nextInt(2);
                leaf(b, lx, y + h + 1, lz, leaves);
                for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    leaf(b, lx + d[0], y + h + 1, lz + d[1], leaves);
                    leaf(b, lx + 2 * d[0], y + h, lz + 2 * d[1], leaves);
                }
                for (int[] d : new int[][]{{1, 1}, {-1, 1}, {1, -1}, {-1, -1}}) leaf(b, lx + d[0], y + h, lz + d[1], leaves);
            }
        }
        if (Build.inChunk(lx, lz)) {
            for (int dy = 1; dy <= h; dy++) b.setRaw(lx, y + dy, lz, log);
            if (b.type(lx, y, lz) == Material.GRASS_BLOCK) b.setRaw(lx, y, lz, Material.DIRT);
        }
    }

    // ------------------------------------------------------------------ full-grown trees

    private enum BigShape { GREAT, WIDE, MEGA_CONE, JUNGLE_GIANT, TALL_BIRCH, BIG_ACACIA, PALM }

    /**
     * A full-grown tree. Everything stays within 4.5 blocks of the trunk's centre, inside the
     * plan's 5-block reach, so every chunk the crown touches draws it. Random numbers are drawn
     * in the same order in every chunk (never depending on what's already in the world), so the
     * halves of a crown on either side of a chunk border match.
     */
    private static void bigTree(Build b, int lx, int y, int lz, Palette.Climate c, SplittableRandom r) {
        double pick = r.nextDouble();
        BigShape shape;
        Material log, leaves;
        switch (c) {
            case TAIGA, SNOWY -> { shape = BigShape.MEGA_CONE; log = Material.SPRUCE_LOG; leaves = Material.SPRUCE_LEAVES; }
            case DARK -> { shape = BigShape.WIDE; log = Material.DARK_OAK_LOG; leaves = Material.DARK_OAK_LEAVES; }
            case PALE -> { shape = BigShape.WIDE; log = Material.PALE_OAK_LOG; leaves = Material.PALE_OAK_LEAVES; }
            case JUNGLE -> { shape = BigShape.JUNGLE_GIANT; log = Material.JUNGLE_LOG; leaves = Material.JUNGLE_LEAVES; }
            case SAVANNA -> { shape = BigShape.BIG_ACACIA; log = Material.ACACIA_LOG; leaves = Material.ACACIA_LEAVES; }
            case DESERT, BADLANDS -> { shape = BigShape.PALM; log = Material.JUNGLE_LOG; leaves = Material.JUNGLE_LEAVES; }
            case BIRCH -> { shape = BigShape.TALL_BIRCH; log = Material.BIRCH_LOG; leaves = Material.BIRCH_LEAVES; }
            case CHERRY -> { shape = BigShape.GREAT; log = Material.CHERRY_LOG; leaves = Material.CHERRY_LEAVES; }
            case MANGROVE -> { shape = BigShape.GREAT; log = Material.MANGROVE_LOG; leaves = Material.MANGROVE_LEAVES; }
            default -> { // temperate, swamp: mostly great oaks, some tall birches and dark oaks
                if (pick < 0.65) { shape = BigShape.GREAT; log = Material.OAK_LOG; leaves = Material.OAK_LEAVES; }
                else if (pick < 0.85) { shape = BigShape.TALL_BIRCH; log = Material.BIRCH_LOG; leaves = Material.BIRCH_LEAVES; }
                else { shape = BigShape.WIDE; log = Material.DARK_OAK_LOG; leaves = Material.DARK_OAK_LEAVES; }
            }
        }
        BlockData lv = Blocks.leaves(leaves);
        BlockData up = Blocks.log(log, Axis.Y);
        Material woodM = Material.matchMaterial(log.name().replace("_LOG", "_WOOD"));
        BlockData wood = Blocks.of(woodM != null ? woodM : log);
        // Trunk centre in block-edge coordinates: 2x2 trunks are centred on the corner at (lx+1, lz+1).
        boolean wideTrunk = shape != BigShape.TALL_BIRCH && shape != BigShape.BIG_ACACIA && shape != BigShape.PALM;
        double cx = lx + (wideTrunk ? 1 : 0.5), cz = lz + (wideTrunk ? 1 : 0.5);
        int h;
        switch (shape) {
            case GREAT -> {
                h = 9 + r.nextInt(4);
                int n = 3 + r.nextInt(2);
                double a0 = r.nextDouble() * Math.PI * 2;
                for (int i = 0; i < n; i++) {
                    double a = a0 + i * Math.PI * 2 / n + (r.nextDouble() - 0.5) * 0.6;
                    int hb = (int) Math.round(h * (0.55 + 0.3 * r.nextDouble()));
                    double len = 1.8 + r.nextDouble() * 0.6;
                    double tx = cx + Math.cos(a) * len, tz = cz + Math.sin(a) * len;
                    branch(b, cx, y + hb, cz, tx, y + hb + 2, tz, wood);
                    blob(b, tx, y + hb + 2.5, tz, 2.3, 1.8, lv, r);
                }
                blob(b, cx, y + h + 1, cz, 3.4, 2.6, lv, r);
            }
            case WIDE -> {
                h = 7 + r.nextInt(3);
                double[] rad = {4.4, 4.4, 3.6, 2.3};
                for (int k = 0; k < rad.length; k++) disc(b, cx, y + h - 1 + k, cz, rad[k], lv, r);
                double a0 = r.nextDouble() * Math.PI * 2;
                for (int i = 0; i < 4; i++) {
                    double a = a0 + i * Math.PI / 2;
                    branch(b, cx, y + h - 2, cz, cx + Math.cos(a) * 2.6, y + h - 1, cz + Math.sin(a) * 2.6, wood);
                }
            }
            case MEGA_CONE -> {
                h = 15 + r.nextInt(5);
                int top = y + h + 1;
                for (int yy = top; yy >= y + 5; yy--) {
                    double t = (top - yy) / (double) (h - 4);
                    double rad = 0.7 + t * 3.7 - ((top - yy) % 3 == 2 ? 0.8 : 0);
                    disc(b, cx, yy, cz, Math.min(4.4, rad), lv, r);
                }
                leaf(b, (int) Math.floor(cx), top + 1, (int) Math.floor(cz), lv);
            }
            case JUNGLE_GIANT -> {
                h = 14 + r.nextInt(4);
                blob(b, cx, y + h + 1, cz, 4.4, 3.0, lv, r);
                double a = r.nextDouble() * Math.PI * 2;
                for (int side = 0; side < 2; side++, a += Math.PI) {
                    int hb = h - 5 - r.nextInt(3);
                    double tx = cx + Math.cos(a) * 2, tz = cz + Math.sin(a) * 2;
                    branch(b, cx, y + hb, cz, tx, y + hb + 1, tz, wood);
                    blob(b, tx, y + hb + 2, tz, 2.4, 1.6, lv, r);
                }
            }
            case TALL_BIRCH -> {
                h = 11 + r.nextInt(4);
                blob(b, cx, y + h - 2, cz, 3.0, 5.0, lv, r);
                leaf(b, lx, y + h + 3, lz, lv);
            }
            case BIG_ACACIA -> {
                h = 5 + r.nextInt(2);
                double a = r.nextDouble() * Math.PI * 2;
                double bx = cx + Math.cos(a) * 1.5, bz = cz + Math.sin(a) * 1.5;
                branch(b, cx, y + h, cz, bx, y + h + 2, bz, wood);
                disc(b, bx, y + h + 3, bz, 3.0, lv, r);
                disc(b, bx, y + h + 4, bz, 1.9, lv, r);
                double ox = cx - Math.cos(a) * 1.2, oz = cz - Math.sin(a) * 1.2;
                branch(b, cx, y + h - 1, cz, ox, y + h, oz, wood);
                disc(b, ox, y + h + 1, oz, 2.4, lv, r);
            }
            default -> { // PALM: a tall one, the full-grown tree of dry lands
                tree(b, lx, y, lz, new Species(log, leaves, Shape.PALM), r, true);
                return;
            }
        }
        // Trunk last: logs win over any leaves drawn into the trunk's columns.
        int[][] cols = wideTrunk ? new int[][]{{0, 0}, {1, 0}, {0, 1}, {1, 1}} : new int[][]{{0, 0}};
        for (int[] o : cols) {
            int tx = lx + o[0], tz = lz + o[1];
            if (!Build.inChunk(tx, tz)) continue;
            for (int dy = 1; dy <= h; dy++) b.setRaw(tx, y + dy, tz, up);
            if (b.type(tx, y, tz) == Material.GRASS_BLOCK) b.setRaw(tx, y, tz, Material.DIRT);
        }
    }

    /** Ellipsoid of leaves with a slightly ragged edge. */
    private static void blob(Build b, double cx, double cy, double cz, double rx, double ry, BlockData lv, SplittableRandom r) {
        for (int x = (int) Math.floor(cx - rx); x <= (int) Math.floor(cx + rx); x++) {
            for (int z = (int) Math.floor(cz - rx); z <= (int) Math.floor(cz + rx); z++) {
                for (int y = (int) Math.floor(cy - ry); y <= (int) Math.floor(cy + ry); y++) {
                    double dx = (x + 0.5 - cx) / rx, dz = (z + 0.5 - cz) / rx, dy = (y + 0.5 - cy) / ry;
                    double d = dx * dx + dy * dy + dz * dz;
                    double edge = 0.8 + 0.25 * r.nextDouble();
                    if (d <= edge) leaf(b, x, y, z, lv);
                }
            }
        }
    }

    /** One flat layer of leaves. */
    private static void disc(Build b, double cx, int y, double cz, double rad, BlockData lv, SplittableRandom r) {
        for (int x = (int) Math.floor(cx - rad); x <= (int) Math.floor(cx + rad); x++) {
            for (int z = (int) Math.floor(cz - rad); z <= (int) Math.floor(cz + rad); z++) {
                double dx = x + 0.5 - cx, dz = z + 0.5 - cz;
                double edge = rad * (0.85 + 0.2 * r.nextDouble());
                if (dx * dx + dz * dz <= edge * edge) leaf(b, x, y, z, lv);
            }
        }
    }

    /** A line of bark blocks; only into air or leaves, never into a building. */
    private static void branch(Build b, double x0, double y0, double z0, double x1, double y1, double z1, BlockData wood) {
        int steps = (int) Math.ceil(Math.max(Math.abs(x1 - x0), Math.max(Math.abs(y1 - y0), Math.abs(z1 - z0))) * 2) + 1;
        for (int i = 0; i <= steps; i++) {
            double t = i / (double) steps;
            int x = (int) Math.floor(x0 + (x1 - x0) * t);
            int y = (int) Math.floor(y0 + (y1 - y0) * t);
            int z = (int) Math.floor(z0 + (z1 - z0) * t);
            if (!Build.inChunk(x, z)) continue;
            Material m = b.type(x, y, z);
            if (m.isAir() || Tag.LEAVES.isTagged(m)) b.setRaw(x, y, z, wood);
        }
    }

    private static void bush(Build b, int lx, int y, int lz, Palette.Climate c, SplittableRandom r) {
        double x = r.nextDouble();
        Material m = switch (c) {
            case DESERT, BADLANDS -> null;
            case TAIGA, SNOWY -> Material.SPRUCE_LEAVES;
            case BIRCH -> Material.BIRCH_LEAVES;
            case SAVANNA -> Material.ACACIA_LEAVES;
            case JUNGLE -> Material.JUNGLE_LEAVES;
            case CHERRY -> x < 0.5 ? Material.CHERRY_LEAVES : Material.FLOWERING_AZALEA_LEAVES;
            case DARK -> Material.DARK_OAK_LEAVES;
            default -> x < 0.45 ? Material.OAK_LEAVES : x < 0.75 ? Material.AZALEA_LEAVES : Material.FLOWERING_AZALEA_LEAVES;
        };
        if (m == null) {
            if (Build.inChunk(lx, lz)) shrub(b, lx, y, lz, c, r);
            return;
        }
        BlockData leaves = Blocks.leaves(m);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                boolean corner = dx != 0 && dz != 0;
                if (!corner || r.nextDouble() < 0.35) lowLeaf(b, lx + dx, y + 1, lz + dz, leaves);
            }
        }
        if (r.nextDouble() < 0.6) lowLeaf(b, lx, y + 2, lz, leaves);
        if (Build.inChunk(lx, lz)) b.setRaw(lx, y + 1, lz, Blocks.log(c == Palette.Climate.TAIGA || c == Palette.Climate.SNOWY
                ? Material.SPRUCE_LOG : Material.OAK_LOG, Axis.Y));
    }

    /**
     * Ground for a one-block plant: the first solid block found near the planned height (nearby
     * buildings may have cut or filled their surroundings).
     */
    private static int soil(Build b, int lx, int y, int lz, boolean sandy) {
        for (int yy = y + 3; yy >= y - 3; yy--) {
            Material m = b.type(lx, yy, lz);
            if (m.isAir()) continue;
            boolean ok = m == Material.GRASS_BLOCK || m == Material.DIRT || m == Material.PODZOL || m == Material.COARSE_DIRT
                    || m == Material.MOSS_BLOCK || m == Material.ROOTED_DIRT
                    || (sandy && (m == Material.SAND || m == Material.RED_SAND || Tag.TERRACOTTA.isTagged(m)));
            return ok && b.type(lx, yy + 1, lz).isAir() ? yy : Terrain.NONE;
        }
        return Terrain.NONE;
    }

    private static void shrub(Build b, int lx, int y, int lz, Palette.Climate c, SplittableRandom r) {
        if (!Build.inChunk(lx, lz)) return;
        boolean dry = c == Palette.Climate.DESERT || c == Palette.Climate.BADLANDS;
        int g = soil(b, lx, y, lz, dry);
        if (g == Terrain.NONE) return;
        double x = r.nextDouble();
        if (dry) {
            b.setRaw(lx, g + 1, lz, Material.DEAD_BUSH);
            return;
        }
        switch (c) {
            case TAIGA, SNOWY -> {
                if (x < 0.45) b.setRaw(lx, g + 1, lz, berries(r));
                else if (x < 0.7) tall(b, lx, g, lz, Material.LARGE_FERN);
                else if (x < 0.85) b.setRaw(lx, g + 1, lz, Material.FERN);
                else b.setRaw(lx, g + 1, lz, Blocks.leaves(Material.SPRUCE_LEAVES));
            }
            case SAVANNA -> {
                if (x < 0.6) tall(b, lx, g, lz, Material.TALL_GRASS);
                else b.setRaw(lx, g + 1, lz, Blocks.leaves(Material.ACACIA_LEAVES));
            }
            default -> {
                if (x < 0.25) b.setRaw(lx, g + 1, lz, Material.AZALEA);
                else if (x < 0.4) b.setRaw(lx, g + 1, lz, Material.FLOWERING_AZALEA);
                else if (x < 0.6) tall(b, lx, g, lz, TALL_FLOWERS[r.nextInt(TALL_FLOWERS.length)]);
                else if (x < 0.8) tall(b, lx, g, lz, r.nextBoolean() ? Material.TALL_GRASS : Material.LARGE_FERN);
                else b.setRaw(lx, g + 1, lz, Blocks.leaves(Material.OAK_LEAVES));
            }
        }
    }

    private static void flower(Build b, int lx, int y, int lz, Palette.Climate c, SplittableRandom r) {
        if (!Build.inChunk(lx, lz)) return;
        boolean dry = c == Palette.Climate.DESERT || c == Palette.Climate.BADLANDS;
        int g = soil(b, lx, y, lz, dry);
        if (g == Terrain.NONE) return;
        Material m = switch (c) {
            case DESERT, BADLANDS -> Material.DEAD_BUSH;
            case CHERRY -> Material.PINK_PETALS;
            case TAIGA, SNOWY -> r.nextBoolean() ? Material.FERN : Material.LILY_OF_THE_VALLEY;
            case SWAMP -> Material.BLUE_ORCHID;
            default -> FLOWERS[r.nextInt(FLOWERS.length)];
        };
        b.setRaw(lx, g + 1, lz, m);
    }

    private static BlockData berries(SplittableRandom r) {
        BlockData d = Material.SWEET_BERRY_BUSH.createBlockData();
        if (d instanceof Ageable a) a.setAge(Math.min(a.getMaximumAge(), 2 + r.nextInt(2)));
        return d;
    }

    /** Two-block plant (tall grass, large fern, rose bush...) on the ground at g, if there's room. */
    private static void tall(Build b, int lx, int g, int lz, Material m) {
        if (!b.type(lx, g + 2, lz).isAir()) {
            b.setRaw(lx, g + 1, lz, m == Material.LARGE_FERN ? Material.FERN : Material.SHORT_GRASS);
            return;
        }
        BlockData lower = m.createBlockData(), upper = m.createBlockData();
        if (lower instanceof Bisected bl && upper instanceof Bisected bu) {
            bl.setHalf(Bisected.Half.BOTTOM);
            bu.setHalf(Bisected.Half.TOP);
        }
        b.setRaw(lx, g + 1, lz, lower);
        b.setRaw(lx, g + 2, lz, upper);
    }
}
