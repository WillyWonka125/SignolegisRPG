package io.github.willywonka125.SignolegisRPG.worldgen.gen;

import io.github.willywonka125.SignolegisRPG.worldgen.api.AnchorRole;
import io.github.willywonka125.SignolegisRPG.worldgen.api.BlockPos;
import io.github.willywonka125.SignolegisRPG.worldgen.api.PoiKind;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Hash;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Volcano;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import org.bukkit.Axis;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Tag;
import org.bukkit.block.Biome;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Orientable;
import org.bukkit.block.data.type.Campfire;
import org.bukkit.loot.LootTables;

/**
 * Renders the part of a volcano inside the current chunk: the cone (cutting or filling the land
 * towards the planned height), crater lava lake, ash ring, lava tubes, magma chamber, rim shrine,
 * loot and spawners.
 *
 * <p>Heights come from {@link Volcano#surface}: inside the inner cone they're exact (the land is
 * cut or filled to them), further out the cone only ever raises the land, so neighbouring chunks
 * always agree.
 */
public final class VolcanoRenderer {
    private VolcanoRenderer() {}

    private static final Map<String, Optional<Biome>> BIOMES = new ConcurrentHashMap<>();
    private static volatile boolean warnedBiome;

    private static final BlockFace[] FACES = {BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST};

    public static void render(ChunkCtx ctx, Volcano v) {
        Recorder rec = ctx.rec;
        rec.volcanoId = v.id();
        rec.dungeonTier = v.tier();
        rec.siteId = v.id();
        rec.siteName = v.name();
        try {
            Build b = new Build(ctx, 1.0, ctx.random(0x7015L));
            int[] h = sculpt(ctx, v, b);
            cleanSpill(ctx, v);
            paintBiome(ctx, v, h);
            chamber(ctx, v, b, h);
            tubes(ctx, v, b, h);
            chamberFeatures(ctx, v, b);
            surfaceFeatures(ctx, v, b, h);
            shrine(ctx, v, b, h);
            features(ctx, v, b);
        } finally {
            rec.volcanoId = 0;
            rec.dungeonTier = 0;
            rec.dungeonRoom = null;
            rec.siteId = 0;
            rec.siteName = "";
        }
    }

    private static double rnd(ChunkCtx ctx, int wx, int y, int wz, long salt) {
        return Hash.unit(Hash.of(ctx.seed ^ salt, wx, y, wz));
    }

    private static boolean chunkNear(ChunkCtx ctx, double px, double pz, double reach) {
        double nx = Math.max(ctx.baseX, Math.min(px, ctx.baseX + 15)), nz = Math.max(ctx.baseZ, Math.min(pz, ctx.baseZ + 15));
        return (nx - px) * (nx - px) + (nz - pz) * (nz - pz) <= reach * reach;
    }

    // ------------------------------------------------------------------ cone

    /** @return final surface height per column (lx * 16 + lz) */
    private static int[] sculpt(ChunkCtx ctx, Volcano v, Build b) {
        Terrain t = ctx.terrain();
        int[] out = new int[256];
        double R = v.radius();
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int i = lx * 16 + lz, wx = ctx.baseX + lx, wz = ctx.baseZ + lz;
                int g = t.ground(lx, lz);
                out[i] = g;
                double dn = v.normDist(wx, wz);
                if (dn > R * Volcano.ZONE) continue;
                int hp = (int) Math.floor(v.surface(wx, wz) + 0.5);
                int target;
                if (dn < R * Volcano.CUT) {
                    target = hp;
                } else if (dn < R * Volcano.BLEND_END) {
                    double f = Volcano.smooth((dn - R * Volcano.CUT) / (R * (Volcano.BLEND_END - Volcano.CUT)));
                    target = (int) Math.round(hp * (1 - f) + Math.max(g, hp) * f);
                } else if (dn < R * Volcano.SKIRT) {
                    target = Math.max(g, hp);
                } else {
                    target = g;
                }
                target = Math.max(ctx.minY + 4, Math.min(ctx.maxY - 4, target));
                if (target == g && dn >= R * Volcano.CUT) {
                    if (ctx.cfg.volcanoAshRing) ash(ctx, b, v, t, lx, lz, wx, wz, dn);
                    continue;
                }
                out[i] = target;
                column(ctx, v, b, t, lx, lz, wx, wz, g, target, dn);
            }
        }
        return out;
    }

    private static void column(ChunkCtx ctx, Volcano v, Build b, Terrain t, int lx, int lz, int wx, int wz,
                               int g, int target, double dn) {
        boolean crater = dn < v.craterRadius();
        double tt = v.slopeT(dn);
        double gully = crater ? 0 : v.gullyness(wx, wz);
        boolean nearLava = crater && target <= v.lavaY() + 1;
        int wt = t.waterTop(lx, lz);
        int top = Math.max(t.top(lx, lz), wt == Terrain.NONE ? Integer.MIN_VALUE : wt);
        // Fill between the old ground and the new skin
        for (int y = g + 1; y <= target - 4; y++) b.setRaw(lx, y, lz, fill(ctx, wx, y, wz));
        // Skin: four layers of volcanic rock
        for (int y = Math.max(ctx.minY + 1, target - 3); y <= target; y++) {
            b.setRaw(lx, y, lz, skin(ctx, wx, y, wz, target - y, tt, gully, crater, nearLava));
        }
        // Above: lava in the crater, sea water around an island, else air
        for (int y = target + 1; y <= Math.max(top, crater ? v.lavaY() : top); y++) {
            Material m;
            if (crater && y <= v.lavaY()) m = Material.LAVA;
            else if (wt != Terrain.NONE && y <= wt && target < wt) m = Material.WATER;
            else m = Material.AIR;
            b.setRaw(lx, y, lz, m);
        }
    }

    private static Material fill(ChunkCtx ctx, int wx, int y, int wz) {
        double r = rnd(ctx, wx, y, wz, 0xF111L);
        return r < 0.5 ? Material.STONE : r < 0.75 ? Material.TUFF : r < 0.9 ? Material.BLACKSTONE : Material.BASALT;
    }

    private static Material skin(ChunkCtx ctx, int wx, int y, int wz, int depth, double tt, double gully,
                                 boolean crater, boolean nearLava) {
        double n = Volcano.noise(ctx.seed ^ 0xA5L, wx / 7.0, wz / 7.0);
        double r = rnd(ctx, wx, y, wz, 0x5C1L);
        if (depth > 0) {
            if (crater || tt < 0.5) return n > 0 ? Material.BLACKSTONE : Material.BASALT;
            return n > 0.2 ? Material.TUFF : Material.STONE;
        }
        if (crater) {
            if (nearLava) return r < 0.55 ? Material.MAGMA_BLOCK : Material.BLACKSTONE;
            return n > 0 ? Material.BLACKSTONE : Material.BASALT;
        }
        if (gully > 0.45 && tt < 0.65) {
            if (r < 0.55 * gully) return Material.MAGMA_BLOCK;
            return n > 0.2 ? Material.BLACKSTONE : Material.BASALT;
        }
        if (tt < 0.3) {
            if (r < 0.05) return Material.MAGMA_BLOCK;
            if (n > 0.3) return Material.BLACKSTONE;
            if (n < -0.35) return Material.TUFF;
            return Material.BASALT;
        }
        if (tt < 0.65) {
            if (n > 0.4) return Material.BLACKSTONE;
            if (n < -0.1) return Material.TUFF;
            return n < 0.15 ? Material.SMOOTH_BASALT : Material.BASALT;
        }
        if (n > 0.45) return Material.BASALT;
        if (n > 0.1) return Material.TUFF;
        if (n < -0.5) return Material.ANDESITE;
        return Material.COARSE_DIRT;
    }

    /** Scorched land around the cone: ashen ground, dead plants, leafless charred trees. */
    private static void ash(ChunkCtx ctx, Build b, Volcano v, Terrain t, int lx, int lz, int wx, int wz, double dn) {
        double R = v.radius();
        double p = 1 - Volcano.smooth((dn - R * 0.85) / (R * 0.6));
        if (p <= 0 || t.isWater(lx, lz)) return;
        int g = t.ground(lx, lz), top = t.top(lx, lz);
        double n = Volcano.noise(ctx.seed ^ 0xA54L, wx / 9.0, wz / 9.0) * 0.5 + 0.5;
        boolean patch = n < p * 1.15;
        Material ground = t.groundType(lx, lz);
        boolean soil = switch (ground) {
            case GRASS_BLOCK, DIRT, PODZOL, MYCELIUM, MOSS_BLOCK, ROOTED_DIRT, COARSE_DIRT -> true;
            default -> false;
        };
        Material newGround = null;
        if (patch && soil) {
            double r = rnd(ctx, wx, g, wz, 0xA5AL);
            newGround = r < 0.18 ? Material.TUFF : r < 0.26 ? Material.BASALT : Material.COARSE_DIRT;
            b.setRaw(lx, g, lz, newGround);
        }
        for (int y = top; y > g; y--) {
            Material m = b.type(lx, y, lz);
            if (m.isAir()) continue;
            if (Tag.LEAVES.isTagged(m) || m == Material.RED_MUSHROOM_BLOCK || m == Material.BROWN_MUSHROOM_BLOCK) {
                if (rnd(ctx, wx, y, wz, 0xA5BL) < p * 1.1) b.setRaw(lx, y, lz, Material.AIR);
            } else if (Tag.LOGS.isTagged(m)) {
                if (p > 0.35 && m != Material.DARK_OAK_LOG) {
                    Axis axis = Axis.Y;
                    if (ctx.region.getBlockData(ctx.baseX + lx, y, ctx.baseZ + lz) instanceof Orientable o) axis = o.getAxis();
                    b.setRaw(lx, y, lz, Blocks.log(Material.DARK_OAK_LOG, axis));
                }
            } else if (patch && !m.isSolid() && m != Material.SNOW && m != Material.WATER && m != Material.LAVA) {
                boolean bush = y == g + 1 && newGround == Material.COARSE_DIRT && rnd(ctx, wx, y, wz, 0xA5CL) < 0.08;
                b.setRaw(lx, y, lz, bush ? Material.DEAD_BUSH : Material.AIR);
            }
        }
    }

    private static boolean vegetation(Material m) {
        if (Tag.LEAVES.isTagged(m) || Tag.LOGS.isTagged(m) || Tag.FLOWERS.isTagged(m)) return true;
        return switch (m) {
            case WATER, LAVA, FIRE, SOUL_FIRE, AIR, CAVE_AIR, VOID_AIR -> false;
            case VINE, LEAF_LITTER, MOSS_CARPET, BEE_NEST, BROWN_MUSHROOM_BLOCK, RED_MUSHROOM_BLOCK, MUSHROOM_STEM,
                 COCOA, SWEET_BERRY_BUSH -> true;
            default -> Tag.REPLACEABLE.isTagged(m);
        };
    }

    /**
     * Neighbouring chunks place their trees after this chunk was populated, so canopies can spill onto
     * an already finished cone. When a chunk is populated, clear tree parts and plants above the
     * planned surface in the neighbouring columns of the inner cone (where nothing grows).
     */
    private static void cleanSpill(ChunkCtx ctx, Volcano v) {
        if (!(ctx.region instanceof org.bukkit.generator.LimitedRegion lr)) return;
        int m = Math.min(6, lr.getBuffer());
        if (!loggedBuffer) {
            loggedBuffer = true;
            if (ctx.cfg.debug || Boolean.getBoolean("swg.benchmark.map")) ctx.log.info("Populator region buffer: " + lr.getBuffer());
        }
        double cut = v.radius() * Volcano.CUT, blend = v.radius() * Volcano.BLEND_END;
        for (int wx = ctx.baseX - m; wx < ctx.baseX + 16 + m; wx++) {
            for (int wz = ctx.baseZ - m; wz < ctx.baseZ + 16 + m; wz++) {
                if (wx >= ctx.baseX && wx < ctx.baseX + 16 && wz >= ctx.baseZ && wz < ctx.baseZ + 16) continue;
                double dn = v.normDist(wx, wz);
                if (dn >= blend) continue;
                // Inner cone: nothing grows. Blend ring: trees stand scorched and leafless.
                boolean leavesOnly = dn >= cut;
                int hp = v.plannedHeight(wx, wz);
                try {
                    if (!lr.isInRegion(wx, hp, wz)) continue;
                    // Neighbours' heightmaps can be stale here, so also scan a tree's height above the cone.
                    int top = Math.max(lr.getHighestBlockYAt(wx, wz, org.bukkit.HeightMap.WORLD_SURFACE), hp + 32);
                    for (int y = Math.min(top, ctx.maxY - 1); y > hp; y--) {
                        Material mt = lr.getType(wx, y, wz);
                        boolean clear = leavesOnly ? Tag.LEAVES.isTagged(mt) || mt == Material.RED_MUSHROOM_BLOCK
                                || mt == Material.BROWN_MUSHROOM_BLOCK : vegetation(mt);
                        if (clear) lr.setType(wx, y, wz, Material.AIR);
                    }
                } catch (RuntimeException e) {
                    if (!warnedSpill) {
                        warnedSpill = true;
                        ctx.log.log(Level.WARNING, "Could not clear neighbouring vegetation at " + wx + "," + wz + " (further errors hidden)", e);
                    }
                }
            }
        }
    }

    private static volatile boolean loggedBuffer, warnedSpill;

    // ------------------------------------------------------------------ biome

    private static Biome biome(String key) {
        return BIOMES.computeIfAbsent(key, k -> {
            try {
                return Optional.ofNullable(Registry.BIOME.get(NamespacedKey.minecraft(k)));
            } catch (RuntimeException e) {
                return Optional.empty();
            }
        }).orElse(null);
    }

    /** Ash-filled air (and magma cubes) over the cone: paints the configured biome. */
    private static void paintBiome(ChunkCtx ctx, Volcano v, int[] h) {
        String key = ctx.cfg.volcanoBiome;
        if (key == null) return;
        Biome biome = biome(key);
        if (biome == null) {
            if (!warnedBiome) {
                warnedBiome = true;
                ctx.log.warning("volcanoes.biome: unknown biome '" + key + "', leaving biomes unchanged");
            }
            return;
        }
        try {
            for (int lx = 0; lx < 16; lx += 4) {
                for (int lz = 0; lz < 16; lz += 4) {
                    int wx = ctx.baseX + lx + 2, wz = ctx.baseZ + lz + 2;
                    double dn = v.normDist(wx, wz);
                    if (dn > v.radius() * 0.98) continue;
                    int top = h[(lx + 2) * 16 + lz + 2];
                    int from = dn < v.chamberRadius() + 4 ? v.chamberBottomY() - 4 : top - 16;
                    from = Math.max(ctx.minY, from) & ~3;
                    int to = Math.min(ctx.maxY - 1, Math.max(top, v.peakY()) + 48);
                    for (int y = from; y <= to; y += 4) ctx.region.setBiome(ctx.baseX + lx, y, ctx.baseZ + lz, biome);
                }
            }
        } catch (RuntimeException e) {
            if (!warnedBiome) {
                warnedBiome = true;
                ctx.log.log(Level.WARNING, "Could not set volcano biome (further errors hidden)", e);
            }
        }
    }

    // ------------------------------------------------------------------ underground

    private static Material shell(ChunkCtx ctx, int wx, int y, int wz) {
        return rnd(ctx, wx, y, wz, 0x5E11L) < 0.6 ? Material.BASALT : Material.BLACKSTONE;
    }

    private static void chamber(ChunkCtx ctx, Volcano v, Build b, int[] h) {
        int reach = v.chamberReach();
        if (!chunkNear(ctx, v.x(), v.z(), reach)) return;
        int y0 = v.chamberBottomY() - 3, y1 = v.chamberCeilingY() + 3, lake = v.chamberLakeY();
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int wx = ctx.baseX + lx, wz = ctx.baseZ + lz;
                double dx = wx + 0.5 - v.x(), dz = wz + 0.5 - v.z();
                if (dx * dx + dz * dz > (double) reach * reach) continue;
                int surf = h[lx * 16 + lz];
                for (int y = y0; y <= y1; y++) {
                    if (v.inChamber(wx, y, wz, 0)) {
                        b.setRaw(lx, y, lz, y <= lake ? Material.LAVA : Material.AIR);
                    } else if (y < surf - 1 && v.inChamber(wx, y, wz, 2.2) && !b.type(lx, y, lz).isSolid()) {
                        b.setRaw(lx, y, lz, shell(ctx, wx, y, wz));
                    }
                }
            }
        }
    }

    private static void tubes(ChunkCtx ctx, Volcano v, Build b, int[] h) {
        double[] q = new double[3];
        for (Volcano.Tube t : v.tubes()) {
            if (t.maxX() < ctx.baseX - 2 || t.minX() > ctx.baseX + 17 || t.maxZ() < ctx.baseZ - 2 || t.minZ() > ctx.baseZ + 17) continue;
            double r = t.radius();
            for (int lx = 0; lx < 16; lx++) {
                for (int lz = 0; lz < 16; lz++) {
                    int wx = ctx.baseX + lx, wz = ctx.baseZ + lz;
                    Volcano.tubeQuery(t, wx + 0.5, wz + 0.5, q);
                    double dist = q[0];
                    if (dist > r + 1.7) continue;
                    int floor = (int) Math.floor(q[1]);
                    int th = Volcano.tubeHeight(t, dist);
                    int surf = h[lx * 16 + lz];
                    if (th >= 0) {
                        for (int y = floor; y <= floor + th; y++) b.setRaw(lx, y, lz, Material.AIR);
                        if (dist <= r - 0.3) {
                            Material fm = rnd(ctx, wx, floor, wz, 0x7F1L) < (dist > 1.4 ? 0.12 : 0.0)
                                    ? Material.MAGMA_BLOCK : rnd(ctx, wx, floor, wz, 0x7F2L) < 0.6 ? Material.BASALT : Material.BLACKSTONE;
                            if (floor - 1 <= surf) {
                                b.setRaw(lx, floor - 1, lz, fm);
                            } else if (floor - 1 - surf <= 2) { // ledge in front of the mouth
                                for (int y = surf + 1; y <= floor - 1; y++) b.setRaw(lx, y, lz, fm);
                            }
                        }
                        if (dist < 0.8 && floor + th + 1 < surf && rnd(ctx, wx, 0, wz, 0x7F3L) < 0.06) {
                            b.setRaw(lx, floor + th + 1, lz, Material.SHROOMLIGHT);
                        }
                    }
                    // Seal caves and aquifers that run into the tube
                    for (int y = floor - 2; y <= floor + 6; y++) {
                        if (y >= surf) break;
                        if (th >= 0 && y >= floor && y <= floor + th) continue;
                        if (y == floor - 1 && dist <= r - 0.3) continue;
                        if (b.type(lx, y, lz).isSolid()) continue;
                        if (v.inChamber(wx, y, wz, 0) || v.inTube(wx, y, wz)) continue;
                        b.setRaw(lx, y, lz, shell(ctx, wx, y, wz));
                    }
                }
            }
        }
    }

    private static void chamberFeatures(ChunkCtx ctx, Volcano v, Build b) {
        int reach = v.chamberReach();
        if (!chunkNear(ctx, v.x(), v.z(), reach)) return;
        int lake = v.chamberLakeY(), bottom = v.chamberBottomY();
        double cx = v.x() + 0.5, cz = v.z() + 0.5;
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int wx = ctx.baseX + lx, wz = ctx.baseZ + lz;
                double px = wx + 0.5, pz = wz + 0.5;
                double d = Math.hypot(px - cx, pz - cz);
                // Central island with a dais
                if (d <= Volcano.ISLAND_RADIUS - 0.3) {
                    for (int y = bottom - 1; y <= lake; y++) b.setRaw(lx, y, lz, Material.BLACKSTONE);
                    b.setRaw(lx, lake + 1, lz, d > Volcano.ISLAND_RADIUS - 1.5 ? Material.POLISHED_BLACKSTONE_BRICKS
                            : rnd(ctx, wx, lake, wz, 0x15L) < 0.2 ? Material.CRACKED_POLISHED_BLACKSTONE_BRICKS : Material.POLISHED_BLACKSTONE);
                    if (Math.abs(wx - v.x()) <= 1 && Math.abs(wz - v.z()) <= 1) {
                        b.setRaw(lx, lake + 2, lz, wx == v.x() && wz == v.z() ? Material.GILDED_BLACKSTONE : Material.POLISHED_BLACKSTONE);
                    }
                }
                // Bridges from the tube ends
                for (Volcano.Bridge br : v.bridges()) {
                    double vx = br.x1() - br.x0(), vz = br.z1() - br.z0();
                    double len2 = vx * vx + vz * vz;
                    double f = len2 == 0 ? 0 : ((px - br.x0()) * vx + (pz - br.z0()) * vz) / len2;
                    if (f < -0.05 || f > 1.05) continue;
                    double qx = br.x0() + vx * f - px, qz = br.z0() + vz * f - pz;
                    if (qx * qx + qz * qz > 1.6 * 1.6) continue;
                    b.setRaw(lx, lake, lz, Material.BLACKSTONE);
                    b.setRaw(lx, lake + 1, lz, rnd(ctx, wx, lake, wz, 0x16L) < 0.25
                            ? Material.CRACKED_POLISHED_BLACKSTONE_BRICKS : Material.POLISHED_BLACKSTONE_BRICKS);
                }
                // Basalt columns rising from the lava
                for (Volcano.Pillar p : v.pillars()) {
                    if (Math.hypot(px - p.x(), pz - p.z()) > p.r()) continue;
                    for (int y = bottom - 1; y <= v.chamberCeilingY() + 1; y++) {
                        if (v.inChamber(wx, y, wz, 0.5)) b.setRaw(lx, y, lz, Material.BASALT);
                    }
                }
                // Glowing ceiling
                if (d < v.chamberRadius() * 1.2) {
                    for (int y = v.chamberCeilingY() + 1; y > lake + 2; y--) {
                        if (v.inChamber(wx, y - 1, wz, 0) && !v.inChamber(wx, y, wz, 0)) {
                            double r = rnd(ctx, wx, y, wz, 0x17L);
                            if (r < 0.05) b.setRaw(lx, y, lz, Material.SHROOMLIGHT);
                            else if (r < 0.14) b.setRaw(lx, y, lz, Material.MAGMA_BLOCK);
                            break;
                        }
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ surface

    private static BlockData signalFire(Material m) {
        BlockData d = Blocks.of(m);
        if (d instanceof Campfire c) {
            c.setSignalFire(true);
            c.setLit(true);
        }
        return d;
    }

    /** Lava pools in the gullies and smoking vents on the upper slopes. */
    private static void surfaceFeatures(ChunkCtx ctx, Volcano v, Build b, int[] h) {
        double R = v.radius();
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int wx = ctx.baseX + lx, wz = ctx.baseZ + lz;
                if ((wx & 3) != 0 || (wz & 3) != 0) continue; // sparse lattice: pools are never adjacent
                double dn = v.normDist(wx, wz);
                if (dn >= R * Volcano.CUT - 3 || dn <= v.craterRadius() + 1) continue;
                if (Math.hypot(wx - v.shrineX(), wz - v.shrineZ()) < 7) continue;
                if (v.tubeDistance(wx, wz) < 7) continue;
                double gl = v.gullyness(wx, wz), tt = v.slopeT(dn);
                int hc = h[lx * 16 + lz];
                double r = rnd(ctx, wx, 1, wz, 0x9011L);
                if (gl > 0.6 && tt < 0.55 && r < 0.45) {
                    int m = Math.min(Math.min(v.plannedHeight(wx + 1, wz), v.plannedHeight(wx - 1, wz)),
                            Math.min(v.plannedHeight(wx, wz + 1), v.plannedHeight(wx, wz - 1)));
                    if (m <= hc && m > hc - 4) {
                        b.setRaw(lx, m - 1, lz, Material.MAGMA_BLOCK);
                        b.setRaw(lx, m, lz, Material.LAVA);
                        for (int y = m + 1; y <= hc; y++) b.setRaw(lx, y, lz, Material.AIR);
                    }
                } else if (gl < 0.3 && tt < 0.45 && r < 0.06) {
                    b.setRaw(lx, hc, lz, Material.MAGMA_BLOCK);
                    b.setRaw(lx, hc + 1, lz, signalFire(Material.CAMPFIRE));
                }
            }
        }
        // A few vents on the crater floor's rim of rock, smoking over the lava
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int wx = ctx.baseX + lx, wz = ctx.baseZ + lz;
                if ((wx % 3) != 0 || (wz % 3) != 0) continue;
                double dn = v.normDist(wx, wz);
                if (dn >= v.craterRadius() - 1) continue;
                int hc = h[lx * 16 + lz];
                if (hc <= v.lavaY() + 1) continue;
                if (rnd(ctx, wx, 2, wz, 0x9012L) < 0.08) b.setRaw(lx, hc + 1, lz, signalFire(Material.CAMPFIRE));
            }
        }
    }

    /** Small blackstone shrine on the crater rim: a quest giver's spot with a view into the crater. */
    private static void shrine(ChunkCtx ctx, Volcano v, Build b, int[] h) {
        int sy = v.shrineFloorY();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                int lx = v.shrineX() + dx - ctx.baseX, lz = v.shrineZ() + dz - ctx.baseZ;
                if (!Build.inChunk(lx, lz)) continue;
                int surf = h[lx * 16 + lz];
                for (int y = surf + 1; y < sy; y++) b.setRaw(lx, y, lz, Material.BLACKSTONE);
                boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                b.setRaw(lx, sy, lz, edge ? Material.POLISHED_BLACKSTONE_BRICKS : Material.POLISHED_BLACKSTONE);
                for (int y = sy + 1; y <= Math.max(sy + 6, surf); y++) b.setRaw(lx, y, lz, Material.AIR);
                h[lx * 16 + lz] = sy;
                if (Math.abs(dx) == 2 && Math.abs(dz) == 2) {
                    b.setRaw(lx, sy + 1, lz, Material.POLISHED_BLACKSTONE_BRICKS);
                    b.setRaw(lx, sy + 2, lz, Blocks.connected(Material.POLISHED_BLACKSTONE_BRICK_WALL));
                    b.setRaw(lx, sy + 3, lz, Material.SOUL_LANTERN);
                } else if (dx == 0 && dz == 0) {
                    b.setRaw(lx, sy + 1, lz, Material.CHISELED_POLISHED_BLACKSTONE);
                    b.setRaw(lx, sy + 2, lz, Material.SOUL_CAMPFIRE);
                }
            }
        }
    }

    // ------------------------------------------------------------------ loot, spawners, POI

    private static void features(ChunkCtx ctx, Volcano v, Build b) {
        boolean centre = (v.x() >> 4) == ctx.cx && (v.z() >> 4) == ctx.cz;
        Recorder rec = ctx.rec;
        if (centre) {
            Volcano.Tube t0 = v.tubes().get(0);
            rec.begin(PoiKind.VOLCANO, 0, 0, v.name(),
                    new BlockPos(v.x() - v.radius(), v.chamberBottomY() - 2, v.z() - v.radius()),
                    new BlockPos(v.x() + v.radius(), v.peakY() + 4, v.z() + v.radius()),
                    new BlockPos(t0.mouthX(), t0.mouthFloor(), t0.mouthZ()), v.chamberLakeY() + 1);
        }
        for (Volcano.Feature f : v.features()) {
            int lx = f.x() - ctx.baseX, lz = f.z() - ctx.baseZ;
            boolean here = Build.inChunk(lx, lz);
            rec.dungeonRoom = f.place();
            if (f.type() == Volcano.FeatureType.CHEST) {
                if (here) b.setRaw(lx, f.y(), lz, Blocks.facing(Material.CHEST, FACES[f.facing()]));
                if (here || centre) b.loot(lx, f.y(), lz, lootTable(f.data()));
            } else if (here) {
                b.spawner(lx, f.y(), lz, f.data());
            }
        }
        if (!centre) return;
        for (int k = 1; k < v.tubes().size(); k++) {
            Volcano.Tube t = v.tubes().get(k);
            rec.anchor(AnchorRole.ENTRANCE, t.mouthX(), t.mouthFloor(), t.mouthZ(), "lava tube " + (k + 1));
        }
        int sy = v.shrineFloorY() + 1;
        rec.anchor(AnchorRole.QUEST_GIVER, v.shrineX() + v.shrineOutX(), sy, v.shrineZ() + v.shrineOutZ(), "rim shrine");
        rec.anchor(AnchorRole.LOOKOUT, v.shrineX() - v.shrineOutX(), sy, v.shrineZ() - v.shrineOutZ(), "crater view");
        rec.anchor(AnchorRole.BOSS_SPAWN, v.x(), v.bossY(), v.z(), "magma chamber");
        for (Volcano.Feature f : v.features()) {
            if (f.type() != Volcano.FeatureType.CHEST || !f.place().equals("TUBE")) continue;
            BlockFace face = FACES[f.facing()];
            rec.anchor(AnchorRole.HIDING_SPOT, f.x() + face.getModX(), f.y(), f.z() + face.getModZ(), "lava tube alcove");
        }
        rec.end();
    }

    private static LootTables lootTable(String name) {
        try {
            return LootTables.valueOf(name);
        } catch (IllegalArgumentException e) {
            return LootTables.RUINED_PORTAL;
        }
    }
}
