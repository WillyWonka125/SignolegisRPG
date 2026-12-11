package io.github.willywonka125.SignolegisRPG.worldgen.gen;

import io.github.willywonka125.SignolegisRPG.worldgen.api.BlockPos;
import io.github.willywonka125.SignolegisRPG.worldgen.api.PoiKind;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Dungeon;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Dungeon.Cell;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Dungeon.Feature;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Dungeon.RoomType;
import java.util.SplittableRandom;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.loot.LootTables;

/**
 * Builds the cells of a dungeon that fall inside the current chunk. Cells are 8x8 and chunk-aligned,
 * so every cell lies wholly inside one chunk.
 */
public final class DungeonRenderer {
    private DungeonRenderer() {}

    /** Spiral stair ring around the pillar at cell-local (3, 3). */
    private static final int[][] RING = {{2, 2}, {3, 2}, {4, 2}, {4, 3}, {4, 4}, {3, 4}, {2, 4}, {2, 3}};

    private record Mats(Material[] wall, Material[] floor, Material accent, BlockData light, double webs) {}

    private static Mats mats(Dungeon.Theme t) {
        return t == Dungeon.Theme.DEEP
                ? new Mats(new Material[]{Material.DEEPSLATE_BRICKS, Material.DEEPSLATE_BRICKS, Material.CRACKED_DEEPSLATE_BRICKS,
                Material.DEEPSLATE_TILES},
                new Material[]{Material.POLISHED_DEEPSLATE, Material.DEEPSLATE_TILES, Material.DEEPSLATE_BRICKS},
                Material.CHISELED_DEEPSLATE, soulLantern(), 0.2)
                : new Mats(new Material[]{Material.STONE_BRICKS, Material.STONE_BRICKS, Material.MOSSY_STONE_BRICKS,
                Material.CRACKED_STONE_BRICKS},
                new Material[]{Material.STONE_BRICKS, Material.COBBLESTONE, Material.MOSSY_COBBLESTONE, Material.ANDESITE},
                Material.CHISELED_STONE_BRICKS, Blocks.lantern(true), 0.4);
    }

    private static BlockData soulLantern() {
        BlockData d = Blocks.of(Material.SOUL_LANTERN);
        if (d instanceof org.bukkit.block.data.type.Lantern l) l.setHanging(true);
        return d;
    }

    /**
     * @param surfaceAllowed false when the chunk is part of (or next to) a settlement: no surface
     *                       stairway is built there
     */
    public static void render(ChunkCtx ctx, Dungeon d, boolean surfaceAllowed) {
        Mats m = mats(d.theme());
        Recorder rec = ctx.rec;
        long prevDungeon = rec.dungeonId;
        rec.dungeonId = d.id();
        rec.dungeonTier = d.tier();
        try {
            for (Cell c : d.cells()) {
                int x0 = d.cellMinX(c) - ctx.baseX, z0 = d.cellMinZ(c) - ctx.baseZ;
                if (x0 < 0 || x0 > 15 || z0 < 0 || z0 > 15) continue;
                SplittableRandom r = new SplittableRandom(c.seed());
                Build b = new Build(ctx, 1.0, r);
                rec.dungeonRoom = c.type().name();
                if (c.type() == RoomType.CORRIDOR) corridor(ctx, b, d, c, x0, z0, m, r);
                else room(ctx, b, d, c, x0, z0, m, r, surfaceAllowed);
            }
        } finally {
            rec.dungeonId = prevDungeon;
            rec.dungeonRoom = null;
            rec.dungeonTier = 0;
        }
    }

    private static Material pick(Material[] opts, SplittableRandom r) {
        return opts[r.nextInt(opts.length)];
    }

    private static void corridor(ChunkCtx ctx, Build b, Dungeon d, Cell c, int x0, int z0, Mats m, SplittableRandom r) {
        int fy = d.floorY(), h = d.height(RoomType.CORRIDOR);
        for (int x = 0; x < 8; x++)
            for (int z = 0; z < 8; z++)
                for (int y = fy - 1; y <= fy + h; y++) b.setRaw(x0 + x, y, z0 + z, pick(m.wall(), r));
        carve(b, x0, z0, fy, 3, 4, 3, 4, m, r);
        if (c.openN()) carve(b, x0, z0, fy, 3, 4, 0, 4, m, r);
        if (c.openS()) carve(b, x0, z0, fy, 3, 4, 3, 7, m, r);
        if (c.openE()) carve(b, x0, z0, fy, 3, 7, 3, 4, m, r);
        if (c.openW()) carve(b, x0, z0, fy, 0, 4, 3, 4, m, r);
        if (r.nextDouble() < 0.5) b.setRaw(x0 + 3, fy + 2, z0 + 3, m.light());
        if (r.nextDouble() < m.webs()) b.setRaw(x0 + 4, fy + 2, z0 + 4, Material.COBWEB);
    }

    private static void carve(Build b, int x0, int z0, int fy, int xa, int xb, int za, int zb, Mats m, SplittableRandom r) {
        for (int x = xa; x <= xb; x++) {
            for (int z = za; z <= zb; z++) {
                b.setRaw(x0 + x, fy - 1, z0 + z, pick(m.floor(), r));
                for (int y = fy; y <= fy + 2; y++) b.setRaw(x0 + x, y, z0 + z, Material.AIR);
            }
        }
    }

    private static void room(ChunkCtx ctx, Build b, Dungeon d, Cell c, int x0, int z0, Mats m, SplittableRandom r,
                             boolean surfaceAllowed) {
        int fy = d.floorY(), h = d.height(c.type());
        double breach = ctx.cfg.dungeonCaveBreach;
        for (int x = 0; x < 8; x++) {
            for (int z = 0; z < 8; z++) {
                int lx = x0 + x, lz = z0 + z;
                b.setRaw(lx, fy - 1, lz, pick(m.floor(), r));
                b.setRaw(lx, fy + h, lz, pick(m.wall(), r));
                boolean edge = x == 0 || x == 7 || z == 0 || z == 7;
                for (int y = fy; y < fy + h; y++) {
                    if (!edge) {
                        b.setRaw(lx, y, lz, Material.AIR);
                        continue;
                    }
                    // Where a cave runs into the wall, sometimes leave the gap: caves lead into dungeons.
                    Material orig = b.type(lx, y, lz);
                    if ((orig == Material.AIR || orig == Material.CAVE_AIR) && r.nextDouble() < breach) continue;
                    b.setRaw(lx, y, lz, pick(m.wall(), r));
                }
            }
        }
        // Doorways to neighbouring cells (2 wide, 3 high)
        for (int a = 3; a <= 4; a++) {
            for (int y = fy; y <= fy + 2; y++) {
                if (c.openN()) b.setRaw(x0 + a, y, z0, Material.AIR);
                if (c.openS()) b.setRaw(x0 + a, y, z0 + 7, Material.AIR);
                if (c.openE()) b.setRaw(x0 + 7, y, z0 + a, Material.AIR);
                if (c.openW()) b.setRaw(x0, y, z0 + a, Material.AIR);
            }
        }
        int top = fy + h - 1;
        // Cobwebs in upper corners
        for (int[] k : new int[][]{{1, 1}, {1, 6}, {6, 1}, {6, 6}}) {
            if (r.nextDouble() < m.webs()) b.setRaw(x0 + k[0], top, z0 + k[1], Material.COBWEB);
        }

        switch (c.type()) {
            case BOSS -> {
                for (int[] k : new int[][]{{2, 2}, {2, 5}, {5, 2}, {5, 5}}) {
                    for (int y = fy; y < fy + h; y++) b.setRaw(x0 + k[0], y, z0 + k[1], m.accent());
                    b.setRaw(x0 + k[0], top - 1, z0 + k[1] + (k[1] < 4 ? 1 : -1), m.light());
                }
                for (int x = 3; x <= 4; x++)
                    for (int z = 3; z <= 4; z++) b.setRaw(x0 + x, fy, z0 + z, m.accent());
                b.setRaw(x0 + 4, fy + 1, z0 + 4, Material.CANDLE);
                b.setRaw(x0 + 3, top, z0 + 4, m.light());
            }
            case ENTRANCE -> {
                if (!(d.surfaceEntrance() && surfaceAllowed && stairway(ctx, b, d, x0, z0, m, r))) {
                    b.setRaw(x0 + 3, top, z0 + 3, m.light());
                    b.setRaw(x0 + 1, fy, z0 + 1, Material.SKELETON_SKULL);
                }
            }
            case TREASURE -> {
                b.setRaw(x0 + 3, top, z0 + 3, m.light());
                b.setRaw(x0 + 6, fy, z0 + 1, Material.CANDLE);
                b.setRaw(x0 + 1, fy, z0 + 6, Material.DECORATED_POT);
            }
            case SPAWNER -> {
                b.setRaw(x0 + 4, top, z0 + 4, m.light());
                if (r.nextBoolean()) b.setRaw(x0 + 6, fy, z0 + 6, Material.BONE_BLOCK);
                b.setRaw(x0 + 1, fy, z0 + 1, Material.SKELETON_SKULL);
            }
            default -> { // ROOM
                b.setRaw(x0 + 3, top, z0 + 3, m.light());
                double x = r.nextDouble();
                if (x < 0.4) { // tomb
                    b.setRaw(x0 + 2, fy, z0 + 5, m.accent());
                    b.setRaw(x0 + 3, fy, z0 + 5, m.accent());
                    b.setRaw(x0 + 2, fy + 1, z0 + 5, Material.CANDLE);
                } else if (x < 0.7) { // collapsed shelves
                    b.setRaw(x0 + 1, fy, z0 + 3, Material.BOOKSHELF);
                    b.setRaw(x0 + 1, fy, z0 + 4, Material.BOOKSHELF);
                    b.setRaw(x0 + 1, fy + 1, z0 + 3, Material.COBWEB);
                } else {
                    b.setRaw(x0 + 5, fy, z0 + 5, Material.BONE_BLOCK);
                    b.setRaw(x0 + 2, fy, z0 + 2, Material.SKELETON_SKULL);
                }
            }
        }

        for (Feature f : c.features()) {
            int lx = x0 + f.x(), lz = z0 + f.z(), y = fy + f.y();
            switch (f.type()) {
                case CHEST -> {
                    b.setRaw(lx, y, lz, Blocks.facing(Material.CHEST, f.x() < 4 ? BlockFace.EAST : BlockFace.WEST));
                    b.loot(lx, y, lz, lootTable(f.data()));
                }
                case SPAWNER -> b.spawner(lx, y, lz, f.data());
                default -> { }
            }
        }
    }

    private static LootTables lootTable(String name) {
        try {
            return LootTables.valueOf(name);
        } catch (IllegalArgumentException e) {
            return LootTables.SIMPLE_DUNGEON;
        }
    }

    /**
     * Spiral stair from the entrance room up to a small crypt on the surface.
     *
     * @return false if the surface here is unsuitable (water, too low)
     */
    private static boolean stairway(ChunkCtx ctx, Build b, Dungeon d, int x0, int z0, Mats m, SplittableRandom r) {
        Terrain t = ctx.terrain();
        int fy = d.floorY(), h = d.height(RoomType.ENTRANCE);
        int px = x0 + 3, pz = z0 + 3;
        if (t.isWater(px, pz)) return false;
        int sy = t.ground(px, pz);
        if (sy < fy + h + 3 || sy >= ctx.maxY - 8) return false;

        // Shaft: walled 5x5 column with a central pillar, open around it.
        for (int y = fy; y <= sy; y++) {
            for (int x = 1; x <= 5; x++) {
                for (int z = 1; z <= 5; z++) {
                    boolean border = x == 1 || x == 5 || z == 1 || z == 5;
                    if (border) {
                        if (y >= fy + h) b.setRaw(x0 + x, y, z0 + z, pick(m.wall(), r));
                    } else if (x == 3 && z == 3) {
                        b.setRaw(x0 + x, y, z0 + z, m.accent());
                    } else {
                        b.setRaw(x0 + x, y, z0 + z, Material.AIR);
                    }
                }
            }
        }
        // Steps: one block up per position around the pillar, last step at the surface.
        int kLast = sy - fy + 1;
        for (int k = 1; k <= kLast; k++) {
            int[] pos = RING[k % 8];
            b.setRaw(x0 + pos[0], fy + k - 1, z0 + pos[1], pick(m.wall(), r));
        }
        // Surface crypt: floor over the shaft except where the last steps need headroom.
        int ib = Math.floorMod(kLast - 1, 8), ic = Math.floorMod(kLast - 2, 8), ia = Math.floorMod(kLast, 8);
        for (int i = 0; i < 8; i++) {
            if (i == ib || i == ic || i == ia) continue;
            b.setRaw(x0 + RING[i][0], sy, z0 + RING[i][1], pick(m.floor(), r));
        }
        for (int x = 0; x <= 6; x++)
            for (int z = 0; z <= 6; z++)
                for (int y = sy + 1; y <= sy + 10; y++) b.setRaw(x0 + x, y, z0 + z, Material.AIR);
        Material hutWall = Material.MOSSY_STONE_BRICKS;
        for (int y = sy + 1; y <= sy + 3; y++) {
            for (int x = 1; x <= 5; x++) {
                for (int z = 1; z <= 5; z++) {
                    if (x == 1 || x == 5 || z == 1 || z == 5) b.setRaw(x0 + x, y, z0 + z, r.nextDouble() < 0.3 ? Material.CRACKED_STONE_BRICKS : hutWall);
                }
            }
        }
        for (int x = 1; x <= 5; x++)
            for (int z = 1; z <= 5; z++) b.setRaw(x0 + x, sy + 4, z0 + z, Blocks.slab(Material.STONE_BRICK_SLAB, false));
        // Doorway next to a floored (or final-step) cell: N, S, E, W candidates.
        int[][] doors = {{3, 1, 1, 0, -1}, {3, 5, 5, 0, 1}, {5, 3, 3, 1, 0}, {1, 3, 7, -1, 0}};
        int[] door = doors[0];
        for (int[] dd : doors) {
            if (dd[2] != ib && dd[2] != ic) {
                door = dd;
                break;
            }
        }
        b.setRaw(x0 + door[0], sy + 1, z0 + door[1], Material.AIR);
        b.setRaw(x0 + door[0], sy + 2, z0 + door[1], Material.AIR);
        b.setRaw(x0 + door[0], sy + 3, z0 + door[1], Material.CHISELED_STONE_BRICKS);
        b.setRaw(x0 + 3, sy + 3, z0 + 3, Blocks.lantern(true));

        int ex = ctx.baseX + x0 + door[0] + door[3], ez = ctx.baseZ + z0 + door[1] + door[4];
        ctx.rec.begin(PoiKind.DUNGEON_ENTRANCE, 0, d.id(),
                new BlockPos(ctx.baseX + x0 + 1, fy - 1, ctx.baseZ + z0 + 1),
                new BlockPos(ctx.baseX + x0 + 5, sy + 4, ctx.baseZ + z0 + 5),
                new BlockPos(ex, sy + 1, ez), sy);
        ctx.rec.end();
        return true;
    }
}
