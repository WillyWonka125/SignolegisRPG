package io.github.willywonka125.SignolegisRPG.worldgen.gen;

import io.github.willywonka125.SignolegisRPG.worldgen.api.AnchorRole;
import io.github.willywonka125.SignolegisRPG.worldgen.api.BlockPos;
import io.github.willywonka125.SignolegisRPG.worldgen.api.PoiKind;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Hash;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.WorldTree;
import org.bukkit.HeightMap;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.CaveVinesPlant;
import org.bukkit.generator.LimitedRegion;
import org.bukkit.loot.LootTables;

/**
 * Draws one chunk's share of a world tree from its plan. Randomness is a function of world
 * position only, so the pieces on either side of a chunk border match. The canopy, branches and
 * roots need nothing but the plan and the chunk's own columns; the trunk's hollow, stair, door
 * and balcony also need the ground height at the trunk's centre, read from the world-generation
 * heightmap (which ignores trees and is identical for every chunk that reads it).
 */
public final class WorldTreeRenderer {
    private WorldTreeRenderer() {}

    private static final BlockData BARK = Blocks.of(Material.MANGROVE_WOOD);
    private static final BlockData INNER = Blocks.of(Material.STRIPPED_MANGROVE_WOOD);
    private static final BlockData PLANKS = Blocks.of(Material.MANGROVE_PLANKS);
    private static final BlockData LEAVES = Blocks.leaves(Material.AZALEA_LEAVES);
    private static final BlockData BLOSSOM = Blocks.leaves(Material.FLOWERING_AZALEA_LEAVES);
    private static final BlockData GLOW = Blocks.of(Material.SHROOMLIGHT);

    public static void render(ChunkCtx ctx, WorldTree t) {
        Recorder rec = ctx.rec;
        rec.siteId = t.id();
        rec.siteName = t.name();
        try {
            Build b = new Build(ctx, 1.0, ctx.random(0x7EEEL));
            Terrain terrain = ctx.terrain();
            int[] ground = new int[256];
            for (int lx = 0; lx < 16; lx++) for (int lz = 0; lz < 16; lz++) ground[lx * 16 + lz] = terrain.ground(lx, lz);
            int floorY = trunkFloor(ctx, t);
            mossyFloor(ctx, t, b, ground);
            roots(ctx, t, b, ground);
            if (floorY != Integer.MIN_VALUE) trunk(ctx, t, b, ground, floorY);
            branches(ctx, t, b);
            canopy(ctx, t, b);
            if (floorY != Integer.MIN_VALUE) {
                interior(ctx, t, b, floorY);
                record(ctx, t, b, floorY);
            }
        } finally {
            rec.siteId = 0;
            rec.siteName = "";
        }
    }

    private static double rnd(ChunkCtx ctx, int wx, int y, int wz, long salt) {
        return Hash.unit(Hash.of(ctx.seed ^ salt, wx, y, wz));
    }

    /**
     * Floor height of the hollow: the ground at the trunk's centre (the water surface in a lake).
     * MIN_VALUE when this chunk doesn't reach the trunk.
     */
    private static int trunkFloor(ChunkCtx ctx, WorldTree t) {
        int x0 = ctx.baseX, z0 = ctx.baseZ;
        double dx = Math.max(0, Math.max(x0 - t.x(), t.x() - (x0 + 15)));
        double dz = Math.max(0, Math.max(z0 - t.z(), t.z() - (z0 + 15)));
        if (Math.hypot(dx, dz) > t.trunkReach()) return Integer.MIN_VALUE;
        if (!(ctx.region instanceof LimitedRegion lr) || !lr.isInRegion(t.x(), ctx.cfg.seaLevel, t.z())) {
            // Deferred or out-of-reach: only draw the trunk when the centre is in this chunk.
            if ((t.x() >> 4) != ctx.cx || (t.z() >> 4) != ctx.cz) return Integer.MIN_VALUE;
            return ctx.terrain().ground(t.x() - ctx.baseX, t.z() - ctx.baseZ);
        }
        int surf = lr.getHighestBlockYAt(t.x(), t.z(), HeightMap.WORLD_SURFACE_WG);
        return Math.max(surf, ctx.cfg.seaLevel - 1);
    }

    // ------------------------------------------------------------------ ground

    /** Moss and azaleas on the ground in the tree's shade. */
    private static void mossyFloor(ChunkCtx ctx, WorldTree t, Build b, int[] ground) {
        double reach = t.radius() + 18;
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int wx = ctx.baseX + lx, wz = ctx.baseZ + lz;
                double d = t.distance(wx + 0.5, wz + 0.5);
                if (d > reach || d < t.radius() - 1) continue;
                int g = ground[lx * 16 + lz];
                Material m = b.type(lx, g, lz);
                if (m != Material.GRASS_BLOCK && m != Material.DIRT && m != Material.PODZOL && m != Material.COARSE_DIRT) continue;
                double fade = 1 - Math.max(0, d - t.radius() - 8) / 10.0;
                double r = rnd(ctx, wx, 0, wz, 0x305L);
                if (r > 0.75 * fade) continue;
                b.setRaw(lx, g, lz, r < 0.55 * fade ? Material.MOSS_BLOCK : Material.PODZOL);
                if (!b.type(lx, g + 1, lz).isAir() && !Blocks.isPlant(b.type(lx, g + 1, lz))) continue;
                double p = rnd(ctx, wx, 1, wz, 0x306L);
                if (p < 0.18) b.setRaw(lx, g + 1, lz, Material.MOSS_CARPET);
                else if (p < 0.21) b.setRaw(lx, g + 1, lz, Material.AZALEA);
                else if (p < 0.23) b.setRaw(lx, g + 1, lz, Material.FLOWERING_AZALEA);
                else if (p < 0.24) b.setRaw(lx, g + 1, lz, Material.GLOW_LICHEN.createBlockData("[down=true]"));
            }
        }
    }

    // ------------------------------------------------------------------ roots

    private static void roots(ChunkCtx ctx, WorldTree t, Build b, int[] ground) {
        for (WorldTree.Root root : t.roots()) {
            double[] xs = root.xs(), zs = root.zs();
            double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, minZ = Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
            for (int i = 0; i < xs.length; i++) {
                minX = Math.min(minX, xs[i]); maxX = Math.max(maxX, xs[i]);
                minZ = Math.min(minZ, zs[i]); maxZ = Math.max(maxZ, zs[i]);
            }
            double pad = root.r0() + 1;
            if (!overlaps(ctx, (int) Math.floor(minX - pad), (int) Math.floor(minZ - pad), (int) Math.ceil(maxX + pad),
                    (int) Math.ceil(maxZ + pad))) continue;
            double total = 0;
            double[] cum = new double[xs.length];
            for (int i = 1; i < xs.length; i++) cum[i] = total += Math.hypot(xs[i] - xs[i - 1], zs[i] - zs[i - 1]);
            for (int lx = 0; lx < 16; lx++) {
                for (int lz = 0; lz < 16; lz++) {
                    double px = ctx.baseX + lx + 0.5, pz = ctx.baseZ + lz + 0.5;
                    double best = Double.MAX_VALUE, along = 0;
                    for (int i = 0; i + 1 < xs.length; i++) {
                        double sx = xs[i + 1] - xs[i], sz = zs[i + 1] - zs[i], l2 = sx * sx + sz * sz;
                        double u = l2 == 0 ? 0 : Math.max(0, Math.min(1, ((px - xs[i]) * sx + (pz - zs[i]) * sz) / l2));
                        double d = Math.hypot(xs[i] + u * sx - px, zs[i] + u * sz - pz);
                        if (d < best) {
                            best = d;
                            along = cum[i] + u * Math.sqrt(l2);
                        }
                    }
                    double f = along / Math.max(1, total);
                    double rr = root.r0() * Math.pow(1 - f, 0.8) + 0.7;
                    if (best > rr) continue;
                    // Half-ellipse cross-section that sinks into the ground towards the tip.
                    double hump = Math.sqrt(rr * rr - best * best) * (1.15 - 0.75 * f);
                    int g = ground[lx * 16 + lz];
                    int top = g + (int) Math.round(hump);
                    for (int y = g - 2; y <= top; y++) b.setRaw(lx, y, lz, BARK);
                    if (f > 0.8 && top >= g && rnd(ctx, ctx.baseX + lx, top, ctx.baseZ + lz, 0x2007L) < 0.3
                            && b.type(lx, top + 1, lz).isAir()) {
                        b.setRaw(lx, top + 1, lz, Material.MANGROVE_ROOTS);
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ trunk

    /** Flare at the foot of the trunk: up to 4.5 blocks wider at the ground. */
    private static double flare(int y, int g) {
        int up = y - g;
        if (up < 0) return 4.5;
        if (up >= 7) return 0;
        double k = 1 - up / 7.0;
        return 4.5 * k * k;
    }

    private static void trunk(ChunkCtx ctx, WorldTree t, Build b, int[] ground, int floorY) {
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int wx = ctx.baseX + lx, wz = ctx.baseZ + lz;
                double d = t.distance(wx + 0.5, wz + 0.5);
                if (d > t.radius() + 5) continue;
                int g = Math.min(ground[lx * 16 + lz], floorY);
                for (int y = g - 3; y <= t.topY(); y++) {
                    double rad = t.radiusAt(y) + flare(y, ground[lx * 16 + lz]);
                    if (d > rad) {
                        if (y > ground[lx * 16 + lz] + 7) break; // above the flare the trunk only narrows
                        continue;
                    }
                    boolean skin = d > rad - 1.3;
                    if (skin && rnd(ctx, wx, y, wz, 0x6100L) < 0.006) b.setRaw(lx, y, lz, GLOW);
                    else b.setRaw(lx, y, lz, BARK);
                }
            }
        }
    }

    /** The hollow, its spiral stair, the doorway, the balcony. */
    private static void interior(ChunkCtx ctx, WorldTree t, Build b, int floorY) {
        int stairs = t.hollow() - 1;              // number of steps
        int balconyY = floorY + stairs;           // stand on balconyY + 1
        int ceiling = balconyY + 3;
        double cx = t.x() + 0.5, cz = t.z() + 0.5;
        double ri = t.hollowRadius(floorY + 1);
        double rs = ri - 1.2;                     // stair centre line
        double dTheta = 1.0 / rs;                 // one block of arc per step
        double theta0 = t.facing() + 0.7;         // first step just beside the doorway
        double thetaEnd = theta0 + stairs * dTheta;
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int wx = ctx.baseX + lx, wz = ctx.baseZ + lz;
                double px = wx + 0.5 - cx, pz = wz + 0.5 - cz;
                double d = Math.hypot(px, pz);
                double theta = Math.atan2(pz, px);
                // Hollow
                if (d <= ri) {
                    double floorR = rnd(ctx, wx, floorY, wz, 0x7100L);
                    b.setRaw(lx, floorY, lz, d < 1.6 ? GLOW : floorR < 0.5 ? Blocks.of(Material.MOSS_BLOCK)
                            : floorR < 0.8 ? Blocks.of(Material.ROOTED_DIRT) : PLANKS);
                    for (int y = floorY + 1; y <= ceiling; y++) b.setRaw(lx, y, lz, Material.AIR);
                    if (d < 1.6 && d > 0.4) b.setRaw(lx, floorY + 1, lz, Material.MOSS_CARPET);
                    // Glow vines from the ceiling over the heart of the hollow.
                    if (d < ri - 2.5 && rnd(ctx, wx, ceiling, wz, 0x7101L) < 0.12) {
                        int len = 2 + (int) (rnd(ctx, wx, ceiling, wz, 0x7102L) * 8);
                        hangVines(b, lx, ceiling, lz, len, ctx, wx, wz);
                    }
                } else if (d <= ri + 1.2) {
                    // Inner wall: stripped wood with a shroomlight sconce here and there.
                    for (int y = floorY + 1; y <= ceiling; y++) {
                        b.setRaw(lx, y, lz, rnd(ctx, wx, y, wz, 0x7103L) < 0.035 ? GLOW : INNER);
                    }
                }
                // Spiral stair along the inner wall
                if (d >= rs - 1.1 && d <= rs + 1.1) {
                    double a = angleFrom(theta0, theta);
                    for (int turn = 0; ; turn++) {
                        int k = (int) Math.floor((a + turn * Math.PI * 2) / dTheta);
                        if (k >= stairs) break;
                        double tang = theta0 + (k + 0.5) * dTheta + Math.PI / 2;
                        BlockFace up = cardinal(Math.cos(tang), Math.sin(tang));
                        b.setRaw(lx, floorY + 1 + k, lz, Blocks.stairs(Material.MANGROVE_STAIRS, up, false));
                        if (k > 0) b.setRaw(lx, floorY + k, lz, PLANKS);
                    }
                }
                // Doorway at the foot, facing outwards
                double fx = Math.cos(t.facing()), fz = Math.sin(t.facing());
                double alongF = px * fx + pz * fz, acrossF = Math.abs(-px * fz + pz * fx);
                if (alongF > ri - 1 && alongF < t.radius() + 6 && acrossF <= 1.6) {
                    int head = acrossF <= 0.6 ? 5 : 4;
                    b.setRaw(lx, floorY, lz, PLANKS);
                    for (int y = floorY + 1; y <= floorY + head; y++) b.setRaw(lx, y, lz, Material.AIR);
                }
                // Door to the balcony at the top of the stair
                double ux = Math.cos(thetaEnd), uz = Math.sin(thetaEnd);
                double alongU = px * ux + pz * uz, acrossU = Math.abs(-px * uz + pz * ux);
                double outer = t.radiusAt(balconyY);
                if (alongU > rs - 1.5 && alongU < outer + 0.8 && acrossU <= 1.1) {
                    b.setRaw(lx, balconyY, lz, PLANKS);
                    for (int y = balconyY + 1; y <= balconyY + 3; y++) b.setRaw(lx, y, lz, Material.AIR);
                }
                // Balcony ring around the outside
                if (d > outer - 0.2 && d <= outer + 3.6) {
                    if (b.type(lx, balconyY, lz).isAir()) b.setRaw(lx, balconyY, lz, PLANKS);
                } else if (d > outer + 3.6 && d <= outer + 4.6) {
                    if (b.type(lx, balconyY, lz).isAir()) b.setRaw(lx, balconyY, lz, PLANKS);
                    if (b.type(lx, balconyY + 1, lz).isAir()) {
                        b.setRaw(lx, balconyY + 1, lz, Blocks.connected(Material.MANGROVE_FENCE));
                    }
                }
            }
        }
    }

    /** Angle from a to b, counter-clockwise, in [0, 2pi). */
    private static double angleFrom(double a, double b) {
        double d = (b - a) % (Math.PI * 2);
        return d < 0 ? d + Math.PI * 2 : d;
    }

    private static BlockFace cardinal(double dx, double dz) {
        if (Math.abs(dx) >= Math.abs(dz)) return dx >= 0 ? BlockFace.EAST : BlockFace.WEST;
        return dz >= 0 ? BlockFace.SOUTH : BlockFace.NORTH;
    }

    // ------------------------------------------------------------------ canopy

    private static boolean overlaps(ChunkCtx ctx, int minX, int minZ, int maxX, int maxZ) {
        return maxX >= ctx.baseX && minX <= ctx.baseX + 15 && maxZ >= ctx.baseZ && minZ <= ctx.baseZ + 15;
    }

    private static void branches(ChunkCtx ctx, WorldTree t, Build b) {
        for (WorldTree.Branch br : t.branches()) {
            if (!overlaps(ctx, br.minX(), br.minZ(), br.maxX(), br.maxZ())) continue;
            double len = Math.hypot(Math.hypot(br.x1() - br.x0(), br.z1() - br.z0()), br.y1() - br.y0());
            int steps = (int) Math.ceil(len * 2);
            for (int i = 0; i <= steps; i++) {
                double f = i / (double) steps;
                double x = br.x0() + (br.x1() - br.x0()) * f, y = br.y0() + (br.y1() - br.y0()) * f;
                double z = br.z0() + (br.z1() - br.z0()) * f, r = br.r0() + (br.r1() - br.r0()) * f;
                int ri = (int) Math.ceil(r);
                for (int bx = (int) Math.floor(x - ri); bx <= (int) Math.floor(x + ri); bx++) {
                    int lx = bx - ctx.baseX;
                    if (lx < 0 || lx > 15) continue;
                    for (int bz = (int) Math.floor(z - ri); bz <= (int) Math.floor(z + ri); bz++) {
                        int lz = bz - ctx.baseZ;
                        if (lz < 0 || lz > 15) continue;
                        for (int by = (int) Math.floor(y - ri); by <= (int) Math.floor(y + ri); by++) {
                            double dx = bx + 0.5 - x, dy = by + 0.5 - y, dz = bz + 0.5 - z;
                            if (dx * dx + dy * dy + dz * dz > r * r) continue;
                            Material m = b.type(lx, by, lz);
                            if (m.isAir() || Tag.LEAVES.isTagged(m) || Blocks.isPlant(m)) b.setRaw(lx, by, lz, BARK);
                        }
                    }
                }
            }
        }
    }

    private static void canopy(ChunkCtx ctx, WorldTree t, Build b) {
        int lowest = Integer.MAX_VALUE, highest = Integer.MIN_VALUE;
        boolean any = false;
        for (WorldTree.Blob bl : t.blobs()) {
            if (!overlaps(ctx, bl.minX(), bl.minZ(), bl.maxX(), bl.maxZ())) continue;
            any = true;
            int y0 = (int) Math.floor(bl.y() - bl.ry() * 1.15), y1 = (int) Math.floor(bl.y() + bl.ry() * 1.15);
            lowest = Math.min(lowest, y0);
            highest = Math.max(highest, y1);
            for (int lx = Math.max(0, bl.minX() - ctx.baseX); lx <= Math.min(15, bl.maxX() - ctx.baseX); lx++) {
                for (int lz = Math.max(0, bl.minZ() - ctx.baseZ); lz <= Math.min(15, bl.maxZ() - ctx.baseZ); lz++) {
                    int wx = ctx.baseX + lx, wz = ctx.baseZ + lz;
                    double dx = (wx + 0.5 - bl.x()) / bl.rx(), dz = (wz + 0.5 - bl.z()) / bl.rx();
                    double h2 = dx * dx + dz * dz;
                    if (h2 > 1.35) continue;
                    for (int y = y0; y <= y1; y++) {
                        double dy = (y + 0.5 - bl.y()) / bl.ry();
                        double d = h2 + dy * dy;
                        double edge = 0.85 + 0.3 * rnd(ctx, wx, y, wz, 0xB10BL);
                        if (d > edge) continue;
                        if (!b.type(lx, y, lz).isAir()) continue;
                        double r = rnd(ctx, wx, y, wz, 0xB10CL);
                        b.setRaw(lx, y, lz, r < 0.025 ? GLOW : r < 0.35 ? BLOSSOM : LEAVES);
                    }
                }
            }
        }
        if (!any) return;
        // Glowing vines hanging from the underside of the canopy.
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int wx = ctx.baseX + lx, wz = ctx.baseZ + lz;
                if (rnd(ctx, wx, 0, wz, 0xB10DL) >= 0.08) continue;
                int bottom = Integer.MIN_VALUE;
                for (int y = highest; y >= lowest; y--) {
                    Material m = b.type(lx, y, lz);
                    if (Tag.LEAVES.isTagged(m)) bottom = y;
                    else if (bottom != Integer.MIN_VALUE && m.isAir()) break;
                }
                if (bottom == Integer.MIN_VALUE) continue;
                int len = 3 + (int) (rnd(ctx, wx, 1, wz, 0xB10EL) * 12);
                hangVines(b, lx, bottom, lz, len, ctx, wx, wz);
            }
        }
    }

    /** Cave vines with glow berries hanging below (lx, fromY, lz), stopping a block above anything solid. */
    private static void hangVines(Build b, int lx, int fromY, int lz, int len, ChunkCtx ctx, int wx, int wz) {
        int room = 0;
        while (room <= len && b.type(lx, fromY - 1 - room, lz).isAir()) room++;
        int n = Math.min(len, room - 1);
        for (int i = 0; i < n; i++) {
            int y = fromY - 1 - i;
            BlockData v = (i == n - 1 ? Material.CAVE_VINES : Material.CAVE_VINES_PLANT).createBlockData();
            if (v instanceof CaveVinesPlant cv) cv.setBerries(rnd(ctx, wx, y, wz, 0xB10FL) < 0.45);
            b.setRaw(lx, y, lz, v);
        }
    }

    // ------------------------------------------------------------------ chest and point of interest

    private static void record(ChunkCtx ctx, WorldTree t, Build b, int floorY) {
        int balconyY = floorY + t.hollow() - 1;
        double outer = t.radiusAt(balconyY);
        double back = t.facing() + Math.PI;
        int chestX = (int) Math.floor(t.x() + 0.5 + Math.cos(back) * (outer + 2));
        int chestZ = (int) Math.floor(t.z() + 0.5 + Math.sin(back) * (outer + 2));
        int clx = chestX - ctx.baseX, clz = chestZ - ctx.baseZ;
        boolean centre = (t.x() >> 4) == ctx.cx && (t.z() >> 4) == ctx.cz;
        if (Build.inChunk(clx, clz)) {
            b.setRaw(clx, balconyY + 1, clz, Blocks.facing(Material.CHEST, cardinal(t.x() - chestX, t.z() - chestZ)));
        }
        if (!centre) {
            if (Build.inChunk(clx, clz)) b.loot(clx, balconyY + 1, clz, LootTables.WOODLAND_MANSION);
            return;
        }
        Recorder rec = ctx.rec;
        double fx = Math.cos(t.facing()), fz = Math.sin(t.facing());
        int ex = (int) Math.floor(t.x() + 0.5 + fx * (t.radius() + 6)), ez = (int) Math.floor(t.z() + 0.5 + fz * (t.radius() + 6));
        int zone = t.zone();
        rec.begin(PoiKind.WORLD_TREE, 0, 0, t.name(),
                new BlockPos(t.x() - zone, floorY - 4, t.z() - zone),
                new BlockPos(t.x() + zone, t.topY() + 12, t.z() + zone),
                new BlockPos(ex, floorY + 1, ez), floorY);
        b.loot(clx, balconyY + 1, clz, LootTables.WOODLAND_MANSION);
        rec.anchor(AnchorRole.QUEST_GIVER, (int) Math.floor(t.x() + 0.5 + fx * 2.5), floorY + 1,
                (int) Math.floor(t.z() + 0.5 + fz * 2.5), "heart of the tree");
        rec.anchor(AnchorRole.NPC, (int) Math.floor(t.x() + 0.5 - fx * 2.5), floorY + 1,
                (int) Math.floor(t.z() + 0.5 - fz * 2.5), "keeper of the tree");
        rec.anchor(AnchorRole.INTERIOR, t.x(), floorY + 1, t.z(), "hollow");
        int lookX = (int) Math.floor(t.x() + 0.5 + fx * (outer + 2)), lookZ = (int) Math.floor(t.z() + 0.5 + fz * (outer + 2));
        rec.anchor(AnchorRole.LOOKOUT, lookX, balconyY + 1, lookZ, "balcony");
        rec.end();
    }
}
