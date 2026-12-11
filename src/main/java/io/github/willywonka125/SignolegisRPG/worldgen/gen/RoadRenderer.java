package io.github.willywonka125.SignolegisRPG.worldgen.gen;

import io.github.willywonka125.SignolegisRPG.worldgen.config.GenConfig;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;

/** Paves road columns on land and builds bridges (deck, railings, pillars, ramps) over water. */
public final class RoadRenderer {
    private RoadRenderer() {}

    public enum Surface { ROAD, VILLAGE, TOWN, CITY }

    private static final BlockFace[] DIRS = {BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST};

    public static void render(ChunkCtx ctx, RoadMask m, Surface surface, double integrity, boolean lamps) {
        render(ctx, m, surface, integrity, lamps, null);
    }

    /**
     * @param groundAt optional ground height per chunk-local column (settlement streets use the
     *                 settlement's height field, which can't be fooled by roof overhangs); null = scan
     */
    public static void render(ChunkCtx ctx, RoadMask m, Surface surface, double integrity, boolean lamps,
                              java.util.function.IntBinaryOperator groundAt) {
        render(ctx, m, surface, integrity, lamps, groundAt, false);
    }

    /**
     * @param grade smooth inter-settlement roads over steep ground (cuttings, embankments, tunnels);
     *              off next to settlements, whose surroundings are reshaped
     */
    public static void render(ChunkCtx ctx, RoadMask m, Surface surface, double integrity, boolean lamps,
                              java.util.function.IntBinaryOperator groundAt, boolean grade) {
        if (!m.any) return;
        GenConfig cfg = ctx.cfg;
        Terrain t = ctx.terrain();
        SplittableRandom r = ctx.random(0xB0ADL);
        Build b = new Build(ctx, 1.0, r);
        boolean ruined = integrity < 1;
        // Use the biome, not the ground block: sand on a lake or river bed isn't a desert.
        Palette.Climate climate = Palette.climateOf(ctx.biome(8, cfg.seaLevel, 8));
        boolean desert = climate == Palette.Climate.DESERT || climate == Palette.Climate.BADLANDS;
        boolean stone = surface == Surface.TOWN || surface == Surface.CITY;

        Material deckM = desert ? Material.SMOOTH_SANDSTONE : stone ? Material.STONE_BRICKS : Material.SPRUCE_PLANKS;
        Material railM = desert ? Material.SANDSTONE_WALL : stone ? Material.STONE_BRICK_WALL : Material.SPRUCE_FENCE;
        Material pillarM = desert ? Material.CUT_SANDSTONE : stone ? Material.STONE_BRICKS : Material.STRIPPED_SPRUCE_LOG;
        Material fillM = desert ? Material.SANDSTONE : stone ? Material.STONE_BRICKS : Material.COBBLESTONE;

        // Roads stop at the shore instead of bridging across the sea.
        if (cfg.roadsAvoidOcean && surface == Surface.ROAD) {
            for (int lx = 0; lx < 16; lx++) {
                for (int lz = 0; lz < 16; lz++) {
                    int i = RoadMask.idx(lx, lz);
                    if (m.kind[i] != RoadMask.NONE && t.isWater(lx, lz) && isOcean(ctx, lx, t.waterTop(lx, lz), lz)) {
                        m.kind[i] = RoadMask.NONE;
                    }
                }
            }
        }

        int standardDeck = cfg.seaLevel - 1 + cfg.bridgeDeckOffset;
        boolean[] bridge = new boolean[256];
        int[] deck = new int[256];
        int[] dist = new int[256];
        java.util.Arrays.fill(dist, Integer.MAX_VALUE);
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int i = RoadMask.idx(lx, lz);
                if (m.kind[i] == RoadMask.NONE || groundAt != null || !t.isWater(lx, lz)) continue;
                bridge[i] = true;
                deck[i] = Math.max(standardDeck, t.waterTop(lx, lz) + 2);
                dist[i] = 0;
                queue.add(i);
            }
        }
        // Ramps up to the deck: breadth-first distance from the nearest bridge column.
        while (!queue.isEmpty()) {
            int i = queue.poll();
            int lx = i / 16, lz = i % 16;
            for (BlockFace f : DIRS) {
                int nx = lx + f.getModX(), nz = lz + f.getModZ();
                if (!m.isRoad(nx, nz)) continue;
                int n = RoadMask.idx(nx, nz);
                if (dist[n] != Integer.MAX_VALUE) continue;
                dist[n] = dist[i] + 1;
                deck[n] = deck[i];
                queue.add(n);
            }
        }

        // Graded heights for inter-settlement roads
        RoadProfile[] prof = null;
        if (grade && surface == Surface.ROAD && groundAt == null && cfg.roadGrading && !m.roadList.isEmpty()) {
            int nr = m.roadList.size();
            int[] smin = new int[nr], smax = new int[nr];
            java.util.Arrays.fill(smin, Integer.MAX_VALUE);
            java.util.Arrays.fill(smax, Integer.MIN_VALUE);
            for (int i = 0; i < 256; i++) {
                int ri = m.roadIdx[i] >= 0 ? m.roadIdx[i] : m.isShoulder(i) ? m.shoulderRoad[i] : -1;
                if (ri < 0) continue;
                int s = m.roadIdx[i] >= 0 ? m.along[i] : m.shoulderAlong[i];
                smin[ri] = Math.min(smin[ri], s);
                smax[ri] = Math.max(smax[ri], s);
            }
            prof = new RoadProfile[nr];
            for (int ri = 0; ri < nr; ri++) {
                if (smin[ri] <= smax[ri]) prof[ri] = RoadProfile.of(ctx, m.roadList.get(ri), smin[ri], smax[ri]);
            }
        }
        int[] wgBefore = null;
        if (prof != null && RoadProfile.DIAG && ctx.region instanceof org.bukkit.generator.LimitedRegion lr) {
            wgBefore = new int[256];
            for (int i = 0; i < 256; i++) {
                int lx = i / 16, lz = i % 16;
                wgBefore[i] = lr.getHighestBlockYAt(ctx.baseX + lx, ctx.baseZ + lz, org.bukkit.HeightMap.WORLD_SURFACE_WG);
                if (t.top(lx, lz) - t.ground(lx, lz) >= 3 && !t.isWater(lx, lz)) {
                    RoadProfile.STATS.incrementAndGet(4);
                    if (wgBefore[i] >= t.ground(lx, lz) + 3) RoadProfile.STATS.incrementAndGet(5);
                }
            }
        }
        boolean[] cut = new boolean[256];
        Material lining = desert ? Material.SANDSTONE : Material.STONE_BRICKS;
        BlockData beamX = Blocks.log(desert ? Material.STRIPPED_BIRCH_LOG : Material.SPRUCE_LOG, org.bukkit.Axis.X);
        BlockData beamZ = Blocks.log(desert ? Material.STRIPPED_BIRCH_LOG : Material.SPRUCE_LOG, org.bukkit.Axis.Z);
        BlockData timberPost = Blocks.log(desert ? Material.STRIPPED_BIRCH_LOG : Material.SPRUCE_LOG, org.bukkit.Axis.Y);

        BlockData air = Blocks.of(Material.AIR);
        List<int[]> lampSpots = new ArrayList<>();
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int i = RoadMask.idx(lx, lz);
                if (m.kind[i] == RoadMask.NONE) continue;
                int g = groundAt != null ? groundAt.applyAsInt(lx, lz) : t.ground(lx, lz);
                RoadProfile pr = prof != null && m.roadIdx[i] >= 0 ? prof[m.roadIdx[i]] : null;
                if (bridge[i]) {
                    int y = deck[i];
                    // Ancient bridges keep only their stone: a wooden deck is replaced by rubble.
                    Material deckHere = ruined && Blocks.isPerishable(deckM)
                            ? (r.nextDouble() < 0.5 ? Material.MOSSY_COBBLESTONE : Material.COBBLESTONE) : deckM;
                    if (!ruined || r.nextDouble() < 0.4 + 0.6 * integrity) b.setRaw(lx, y, lz, deckHere);
                    for (int yy = y + 1; yy <= y + 3; yy++) if (!b.type(lx, yy, lz).isAir()) b.setRaw(lx, yy, lz, air);
                    boolean post = Math.floorMod(m.along[i], cfg.bridgePillarSpacing) == 0;
                    if (m.edge[i]) {
                        if (!ruined || (r.nextDouble() < integrity && !Blocks.isPerishable(railM))) {
                            b.setRaw(lx, y + 1, lz, railing(m, bridge, lx, lz, railM));
                        }
                        if (post) {
                            Material pil = ruined && Blocks.isPerishable(pillarM) ? Material.MOSSY_COBBLESTONE : pillarM;
                            for (int yy = y - 1; yy > g; yy--) b.setRaw(lx, yy, lz, pil);
                            if (cfg.bridgeLanterns && !ruined) b.setRaw(lx, y + 2, lz, Blocks.lantern(false));
                        }
                    }
                    continue;
                }
                int s = m.along[i];
                int y = pr != null ? pr.target(s, g) : g;
                if (dist[i] != Integer.MAX_VALUE) y = Math.max(y, deck[i] - dist[i]);
                boolean tunnel = pr != null && dist[i] == Integer.MAX_VALUE && pr.tunnel(s);
                if (pr != null) {
                    if (y != g) RoadProfile.STATS.incrementAndGet(0);
                    if (tunnel) {
                        RoadProfile.STATS.incrementAndGet(3);
                        if (pr.portal(s) && RoadProfile.PORTALS.size() < 40) RoadProfile.PORTALS.add(new int[]{ctx.baseX + lx, y, ctx.baseZ + lz});
                    } else if (y < g) {
                        RoadProfile.STATS.incrementAndGet(1);
                        cut[i] = true;
                    } else if (y > g) {
                        RoadProfile.STATS.incrementAndGet(2);
                    }
                }
                // Shallow fill under a country road is earth; deeper embankments are stone.
                for (int yy = g + 1; yy < y; yy++) {
                    b.setRaw(lx, yy, lz, pr != null && !desert && dist[i] == Integer.MAX_VALUE && y - yy <= 2 ? Material.DIRT : fillM);
                }
                // Foundations under a raised road or a tunnel floor: never leave it over a cave.
                for (int yy = y - 1; yy >= y - 2 && (y > g || tunnel); yy--) {
                    if (!b.type(lx, yy, lz).isSolid()) b.setRaw(lx, yy, lz, fillM);
                }
                if (!ruined || r.nextDouble() < 0.35 + 0.65 * integrity) {
                    b.setRaw(lx, y, lz, surface(surface, m.kind[i], m.edge[i], t.groundType(lx, lz), desert, ruined, r));
                } else if (y > g) {
                    b.setRaw(lx, y, lz, fillM);
                }
                for (int yy = y + 1; yy <= y + 3; yy++) if (!b.type(lx, yy, lz).isAir()) b.setRaw(lx, yy, lz, air);
                if (tunnel) {
                    // Keep the hill above; make the roof sound (no sand, gravel, leaves or cave holes).
                    Material roof = b.type(lx, y + 4, lz);
                    if (pr.portal(s)) b.setRaw(lx, y + 4, lz, lining);
                    else if (Math.floorMod(s, 6) == 0) b.setRaw(lx, y + 4, lz, ruined ? Blocks.of(lining) : m.axisX[i] ? beamZ : beamX);
                    else if (!roof.isSolid() || roof.hasGravity() || Tag.LEAVES.isTagged(roof)) b.setRaw(lx, y + 4, lz, lining);
                    if (!m.edge[i] && Math.floorMod(s, 12) == 0 && !pr.portal(s) && !ruined) {
                        b.setRaw(lx, y + 3, lz, Blocks.lantern(true));
                    }
                } else if (y < g) {
                    // Cutting: open to the sky.
                    for (int yy = Math.max(t.top(lx, lz), g); yy > y + 3; yy--) {
                        if (!b.type(lx, yy, lz).isAir()) b.setRaw(lx, yy, lz, air);
                    }
                } else {
                    // Remove tree trunks over roads (not in settlements: those logs may be timber framing).
                    for (int yy = y + 4; yy <= y + 14 && groundAt == null; yy++) {
                        if (Tag.LOGS.isTagged(b.type(lx, yy, lz))) b.setRaw(lx, yy, lz, air);
                    }
                }
                if (lamps && !ruined && m.kind[i] == RoadMask.MAIN && m.edge[i] && Math.floorMod(m.along[i], 12) == 6) {
                    lampSpots.add(new int[]{lx, y, lz});
                }
            }
        }
        Material lampPost = Material.DARK_OAK_FENCE;
        for (int[] s : lampSpots) {
            for (int yy = 1; yy <= 3; yy++) b.setRaw(s[0], s[1] + yy, s[2], lampPost);
            b.setRaw(s[0], s[1] + 4, s[2], Blocks.lantern(false));
        }
        if (prof != null) shoulders(b, t, m, prof, dist, lining, timberPost, fillM, railM, ruined);
        if (wgBefore != null && ctx.region instanceof org.bukkit.generator.LimitedRegion lr) {
            for (int i = 0; i < 256; i++) {
                if (!cut[i]) continue;
                RoadProfile.STATS.incrementAndGet(6);
                int now = lr.getHighestBlockYAt(ctx.baseX + i / 16, ctx.baseZ + i % 16, org.bukkit.HeightMap.WORLD_SURFACE_WG);
                if (now != wgBefore[i]) RoadProfile.STATS.incrementAndGet(7);
            }
        }
    }

    /**
     * Columns beside a graded road: tunnel walls (lined where the rock is open, timber posts,
     * stone portals), and embankment shoulders (a railing where the drop is three or more).
     * Cutting walls stay natural rock.
     */
    private static void shoulders(Build b, Terrain t, RoadMask m, RoadProfile[] prof, int[] dist, Material lining,
                                  BlockData post, Material fillM, Material railM, boolean ruined) {
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int i = RoadMask.idx(lx, lz);
                if (!m.isShoulder(i)) continue;
                RoadProfile pr = prof[m.shoulderRoad[i]];
                if (pr == null || t.isWater(lx, lz) || nearRamp(m, dist, lx, lz)) continue;
                int s = m.shoulderAlong[i];
                int yc = pr.centre(s);
                if (yc == Terrain.NONE) continue;
                int gs = t.ground(lx, lz);
                if (pr.tunnel(s)) {
                    boolean portal = pr.portal(s), frame = !portal && Math.floorMod(s, 6) == 0;
                    for (int yy = yc + 1; yy <= yc + 4; yy++) {
                        Material cur = b.type(lx, yy, lz);
                        if (portal) b.setRaw(lx, yy, lz, lining);
                        else if (frame && yy <= yc + 3) b.setRaw(lx, yy, lz, ruined ? Blocks.of(lining) : post);
                        else if (!cur.isSolid() || cur.hasGravity() || Tag.LEAVES.isTagged(cur)) b.setRaw(lx, yy, lz, lining);
                    }
                    if (!b.type(lx, yc, lz).isSolid()) b.setRaw(lx, yc, lz, fillM);
                } else if (yc > gs) {
                    int diff = yc - gs;
                    if (diff >= 3) {
                        for (int yy = gs + 1; yy <= yc; yy++) b.setRaw(lx, yy, lz, fillM);
                        boolean ax = m.shoulderAxisX[i];
                        if (!ruined) b.setRaw(lx, yc + 1, lz, Blocks.connected(railM, ax ? BlockFace.EAST : BlockFace.NORTH,
                                ax ? BlockFace.WEST : BlockFace.SOUTH));
                    } else if (diff == 2) {
                        b.setRaw(lx, gs + 1, lz, t.groundType(lx, lz) == Material.SAND ? Material.SAND : Material.GRASS_BLOCK);
                        if (b.type(lx, gs, lz) == Material.GRASS_BLOCK) b.setRaw(lx, gs, lz, Material.DIRT);
                    }
                }
            }
        }
    }

    /** True if a road column next to this one is part of a bridge ramp. */
    private static boolean nearRamp(RoadMask m, int[] dist, int lx, int lz) {
        for (BlockFace f : DIRS) {
            int nx = lx + f.getModX(), nz = lz + f.getModZ();
            if (Build.inChunk(nx, nz) && m.isRoad(nx, nz) && dist[RoadMask.idx(nx, nz)] != Integer.MAX_VALUE) return true;
        }
        return false;
    }

    private static boolean isOcean(ChunkCtx ctx, int lx, int y, int lz) {
        try {
            return ctx.biome(lx, y, lz).getKey().getKey().contains("ocean");
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static BlockData railing(RoadMask m, boolean[] bridge, int lx, int lz, Material railM) {
        List<BlockFace> faces = new ArrayList<>(2);
        int i = RoadMask.idx(lx, lz);
        for (BlockFace f : DIRS) {
            int nx = lx + f.getModX(), nz = lz + f.getModZ();
            if (Build.inChunk(nx, nz)) {
                int n = RoadMask.idx(nx, nz);
                if (bridge[n] && m.edge[n]) faces.add(f);
            } else if (m.axisX[i] == (f == BlockFace.EAST || f == BlockFace.WEST)) {
                faces.add(f); // assume the railing continues into the neighbouring chunk
            }
        }
        return Blocks.connected(railM, faces.toArray(new BlockFace[0]));
    }

    /**
     * Surface block for a road column. Dirt path is 1/16 lower than full blocks, so it's never
     * mixed with them (that looked like potholes): dirt roads are all path, paved roads all full.
     */
    private static Material surface(Surface s, byte kind, boolean edge, Material ground, boolean desert,
                                    boolean ruined, SplittableRandom r) {
        double x = r.nextDouble();
        if (ruined) {
            if (x < 0.3) return Material.MOSSY_COBBLESTONE;
            if (x < 0.5) return Material.GRAVEL;
            if (x < 0.65) return Material.COARSE_DIRT;
            if (x < 0.8) return Material.COBBLESTONE;
            return Tag.DIRT.isTagged(ground) || ground == Material.GRASS_BLOCK ? Material.GRASS_BLOCK : ground;
        }
        if (desert) {
            if (s == Surface.ROAD || s == Surface.VILLAGE) return x < 0.7 ? Material.SMOOTH_SANDSTONE : Material.SANDSTONE;
            return edge ? Material.CUT_SANDSTONE : x < 0.7 ? Material.SMOOTH_SANDSTONE : Material.SANDSTONE;
        }
        return switch (s) {
            case ROAD, VILLAGE -> Material.DIRT_PATH;
            case TOWN -> kind == RoadMask.MAIN
                    ? (x < 0.4 ? Material.COBBLESTONE : x < 0.7 ? Material.STONE_BRICKS : Material.ANDESITE)
                    : (x < 0.45 ? Material.COBBLESTONE : x < 0.65 ? Material.GRAVEL : x < 0.85 ? Material.ANDESITE
                    : Material.STONE);
            // Medieval cobbles: main streets with a dressed-stone gutter at the edges.
            case CITY -> kind == RoadMask.MAIN
                    ? (edge ? Material.STONE_BRICKS : x < 0.6 ? Material.COBBLESTONE : x < 0.8 ? Material.STONE_BRICKS
                    : x < 0.92 ? Material.MOSSY_COBBLESTONE : Material.ANDESITE)
                    : (x < 0.5 ? Material.COBBLESTONE : x < 0.7 ? Material.MOSSY_COBBLESTONE
                    : x < 0.85 ? Material.STONE_BRICKS : Material.ANDESITE);
        };
    }
}
