package io.github.willywonka125.SignolegisRPG.worldgen.gen;

import io.github.willywonka125.SignolegisRPG.worldgen.api.AnchorRole;
import io.github.willywonka125.SignolegisRPG.worldgen.api.PoiKind;
import io.github.willywonka125.SignolegisRPG.worldgen.config.Style;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.structure.Features;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.structure.HouseBuilder;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.structure.HouseBuilder.Kind;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.structure.HouseBuilder.Roof;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.structure.HouseBuilder.Spec;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.structure.Workshops;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.CountrysidePlanner;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.CountrysidePlanner.FieldRef;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.CountrysidePlanner.Site;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import org.bukkit.Axis;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.EntityType;
import org.bukkit.loot.LootTables;

/**
 * Builds countryside sites: roadside inns, farmsteads and their fields, windmills, woodcutter's
 * cottages, wizard's towers, shrines, lookouts, stone circles, graveyards, mines, bandit camps and
 * ruins. Everything stays inside the site's chunk; pieces avoid road columns and each other.
 */
public final class CountrysideRenderer {
    private CountrysideRenderer() {}

    private static final BlockFace[] FACES = {BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST};

    /** A placed frame and its floor height. */
    private record Placed(Frame f, int y) {}

    /** Chunk-local occupancy: road columns and already-placed pieces. */
    private static final class Occ {
        final boolean[] used = new boolean[256];
        private CaveMouths caves;

        /** Vanilla cave entrances around this chunk (computed on first use). */
        CaveMouths caves(ChunkCtx ctx) {
            if (caves == null) caves = new CaveMouths(ctx);
            return caves;
        }

        Occ(RoadMask roads) {
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    if (roads.isRoad(x, z) || roads.isShoulder(RoadMask.idx(x, z))) used[x * 16 + z] = true;
                }
            }
        }

        boolean free(int x0, int z0, int x1, int z1) {
            for (int x = Math.max(0, x0); x <= Math.min(15, x1); x++)
                for (int z = Math.max(0, z0); z <= Math.min(15, z1); z++) if (used[x * 16 + z]) return false;
            return true;
        }

        void take(Frame f, int margin) {
            int ax = f.x(-margin, -margin), az = f.z(-margin, -margin);
            int bx = f.x(f.w - 1 + margin, f.d - 1 + margin), bz = f.z(f.w - 1 + margin, f.d - 1 + margin);
            for (int x = Math.max(0, Math.min(ax, bx)); x <= Math.min(15, Math.max(ax, bx)); x++)
                for (int z = Math.max(0, Math.min(az, bz)); z <= Math.min(15, Math.max(az, bz)); z++) used[x * 16 + z] = true;
        }
    }

    private static Frame frameAt(int x0, int z0, int w, int d, BlockFace f) {
        boolean ns = f == BlockFace.NORTH || f == BlockFace.SOUTH;
        int sx = ns ? w : d, sz = ns ? d : w;
        return Frame.of(x0, z0, x0 + sx - 1, z0 + sz - 1, f);
    }

    /** Keep sites this far (beyond their margin) from vanilla cave entrances. */
    private static final int CAVE_CLEARANCE = 3;

    /**
     * Find a spot for a w x d footprint (plus margin) inside the chunk that avoids roads and other
     * pieces and has buildable ground. Spots on or beside a vanilla cave entrance are skipped: a
     * foundation would plug the mouth under the building and leave a trench running out of it.
     * Faces {@code facing} if given (else any), and prefers the front closest to (tx, tz) when given.
     */
    private static Placed place(ChunkCtx ctx, Occ occ, int w, int d, int m, BlockFace facing, SplittableRandom r,
                                double tx, double tz) {
        List<double[]> cands = new ArrayList<>();
        BlockFace[] faces = facing != null ? new BlockFace[]{facing} : FACES;
        for (int fi = 0; fi < faces.length; fi++) {
            BlockFace f = faces[fi];
            boolean ns = f == BlockFace.NORTH || f == BlockFace.SOUTH;
            int sx = ns ? w : d, sz = ns ? d : w;
            for (int x0 = m; x0 + sx - 1 + m <= 15; x0++) {
                for (int z0 = m; z0 + sz - 1 + m <= 15; z0++) {
                    if (!occ.free(x0 - m, z0 - m, x0 + sx - 1 + m, z0 + sz - 1 + m)) continue;
                    double score;
                    if (Double.isNaN(tx)) {
                        score = r.nextDouble();
                    } else {
                        Frame fr = frameAt(x0, z0, w, d, f);
                        double fx = ctx.baseX + fr.x(w / 2, -1) + 0.5, fz = ctx.baseZ + fr.z(w / 2, -1) + 0.5;
                        score = Math.hypot(fx - tx, fz - tz);
                    }
                    cands.add(new double[]{score, x0, z0, fi});
                }
            }
        }
        cands.sort((a, b) -> Double.compare(a[0], b[0]));
        int tries = 0;
        boolean caveSkipped = false, groundOk = false;
        CaveMouths.STATS.incrementAndGet(4);
        for (int i = 0; i < cands.size() && tries < 16; i++) {
            double[] c = cands.get(i);
            Frame fr = frameAt((int) c[1], (int) c[2], w, d, faces[(int) c[3]]);
            int k = m + CAVE_CLEARANCE;
            int ax = fr.x(-k, -k), az = fr.z(-k, -k), bx = fr.x(fr.w - 1 + k, fr.d - 1 + k), bz = fr.z(fr.w - 1 + k, fr.d - 1 + k);
            if (occ.caves(ctx).near(ax, az, bx, bz)) {
                occ.caves(ctx).rejected(w + "x" + d + " site piece", ax, az, bx, bz);
                if (!caveSkipped && Plot.floorFor(ctx, fr, 0, 0, fr.w - 1, fr.d - 1) != Terrain.NONE) groundOk = true;
                caveSkipped = true;
                continue;
            }
            tries++;
            int y = Plot.floorFor(ctx, fr, 0, 0, fr.w - 1, fr.d - 1);
            if (y != Terrain.NONE) return new Placed(fr, y);
        }
        if (caveSkipped && groundOk) CaveMouths.STATS.incrementAndGet(5);
        return null;
    }

    private static Palette palette(ChunkCtx ctx, Style style, SplittableRandom r) {
        return new Palette(ctx.biome(8, ctx.terrain().ground(8, 8), 8), style, r);
    }

    private static boolean villager(ChunkCtx ctx, SplittableRandom r) {
        return r.nextDouble() < ctx.cfg.villagerChance;
    }

    private static BlockFace faceToward(ChunkCtx ctx, double tx, double tz) {
        double dx = tx - (ctx.baseX + 8), dz = tz - (ctx.baseZ + 8);
        return Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? BlockFace.EAST : BlockFace.WEST) : (dz > 0 ? BlockFace.SOUTH : BlockFace.NORTH);
    }

    // ------------------------------------------------------------------ dispatch

    public static void render(ChunkCtx ctx, Site site, RoadMask roads) {
        SplittableRandom r = ctx.random(site.id());
        Occ occ = new Occ(roads);
        ctx.rec.siteId = site.id();
        ctx.rec.siteName = site.name();
        int before = ctx.rec.pois().size();
        try {
            switch (site.type()) {
                case "inn" -> inn(ctx, site, roads, occ, r);
                case "farmstead" -> farmstead(ctx, occ, r);
                case "windmill" -> windmill(ctx, occ, r);
                case "cottage" -> cottage(ctx, occ, r);
                case "wizard_tower" -> wizardTower(ctx, occ, r);
                case "shrine" -> shrine(ctx, occ, r);
                case "lookout" -> lookout(ctx, occ, r);
                case "stone_circle" -> stoneCircle(ctx, r);
                case "graveyard" -> graveyard(ctx, occ, r);
                case "mine" -> mine(ctx, occ, r);
                case "bandit_camp" -> banditCamp(ctx, occ, r);
                case "ruin" -> ScatteredRuins.build(ctx);
                default -> { }
            }
            // Every builder records its main structure; nothing recorded means it gave up (bad ground).
            if (ctx.rec.pois().size() == before) ctx.rec.siteFailed(site.id());
        } finally {
            ctx.rec.siteId = 0;
            ctx.rec.siteName = "";
            ctx.rec.ruined = false;
        }
    }

    public static void renderField(ChunkCtx ctx, FieldRef field, RoadMask roads) {
        SplittableRandom r = ctx.random(field.site().id() ^ 0xF1E1DL);
        Occ occ = new Occ(roads);
        ctx.rec.siteId = field.site().id();
        ctx.rec.siteName = field.site().name();
        try {
            switch (field.kind()) {
                case CountrysidePlanner.BARN -> fieldBarn(ctx, occ, r);
                case CountrysidePlanner.PASTURE -> pasture(ctx, r);
                default -> crops(ctx, occ, r);
            }
        } finally {
            ctx.rec.siteId = 0;
            ctx.rec.siteName = "";
        }
    }

    // ------------------------------------------------------------------ roadside inn

    private static void inn(ChunkCtx ctx, Site site, RoadMask roads, Occ occ, SplittableRandom r) {
        Palette pal = palette(ctx, Style.TOWN, r);
        Build b = new Build(ctx, 1.0, r);
        Spec spec = Spec.of(Kind.INN, 9, 8, 2, 4, pal.preferFlatRoof ? Roof.FLAT : Roof.GABLE, villager(ctx, r))
                .withJetty(r.nextDouble() < 0.5).withDecor(true, true);
        BlockFace face = faceToward(ctx, site.roadX(), site.roadZ());
        Placed pl = place(ctx, occ, spec.w(), spec.d(), 1, face, r, site.roadX(), site.roadZ());
        if (pl == null) pl = place(ctx, occ, spec.w(), spec.d(), 1, null, r, site.roadX(), site.roadZ());
        if (pl == null) return;
        Frame f = pl.f();
        int y = pl.y();
        Plot.prepare(b, f, y, 0, 0, f.w - 1, f.d - 1, 1, spec.height() + 1, pal.foundation);
        occ.take(f, 2);
        SettlementRenderer.recorded(ctx, PoiKind.ROADSIDE_INN, f, y, spec.height(),
                () -> HouseBuilder.build(new Plot(b, f, y), spec, pal, r));
        // Path from the door to the road
        int u = f.w / 2;
        for (int v = -2; v >= -16; v--) {
            int lx = f.x(u, v), lz = f.z(u, v);
            if (!Build.inChunk(lx, lz) || roads.isRoad(lx, lz)) break;
            int g = ctx.terrain().ground(lx, lz);
            if (ctx.terrain().isWater(lx, lz)) break;
            b.setRaw(lx, g, lz, Material.DIRT_PATH);
            for (int yy = g + 1; yy <= g + 2; yy++) b.setRaw(lx, yy, lz, Material.AIR);
        }
        // Stable paddock with horses
        Placed pad = place(ctx, occ, 5, 5, 0, null, r, Double.NaN, Double.NaN);
        if (pad != null) {
            Frame pf = pad.f();
            Plot.prepare(b, pf, pad.y(), 0, 0, 4, 4, 0, 3, Material.DIRT);
            occ.take(pf, 1);
            Plot pp = new Plot(b, pf, pad.y());
            fenceRing(pp, 5, 5, pal);
            pp.set(1, 1, 3, Blocks.log(Material.HAY_BLOCK, Axis.Y));
            pp.set(3, 1, 3, Material.WATER_CAULDRON);
            pp.spawn(2, 1, 2, EntityType.HORSE);
        }
    }

    /** Fence around a w x d frame (floor at y 0) with a gate in the front. */
    private static void fenceRing(Plot p, int w, int d, Palette pal) {
        BlockFace L = p.f.left(), R = p.f.right(), F = p.f.front(), B = p.f.back();
        for (int u = 0; u < w; u++) {
            for (int v = 0; v < d; v++) {
                boolean eu = u == 0 || u == w - 1, ev = v == 0 || v == d - 1;
                if (!eu && !ev) continue;
                BlockData fence;
                if (eu && ev) fence = Blocks.connected(pal.fence, u == 0 ? R : L, v == 0 ? B : F);
                else if (ev) fence = Blocks.connected(pal.fence, L, R);
                else fence = Blocks.connected(pal.fence, F, B);
                if (v == 0 && u == w / 2) fence = Blocks.facing(pal.gate, F);
                p.set(u, 1, v, fence);
            }
        }
    }

    // ------------------------------------------------------------------ farmstead

    private static void farmstead(ChunkCtx ctx, Occ occ, SplittableRandom r) {
        Palette pal = palette(ctx, Style.VILLAGE, r);
        Build b = new Build(ctx, 1.0, r);
        Spec spec = Spec.home(7, 6, r.nextDouble() < 0.4 ? 2 : 1, pal.preferFlatRoof ? Roof.FLAT : Roof.GABLE,
                villager(ctx, r)).withDecor(true, r.nextBoolean());
        Placed pl = place(ctx, occ, 7, 6, 1, null, r, Double.NaN, Double.NaN);
        if (pl == null) return;
        Frame f = pl.f();
        Plot.prepare(b, f, pl.y(), 0, 0, 6, 5, 1, spec.height() + 1, pal.foundation);
        occ.take(f, 2);
        SettlementRenderer.recorded(ctx, PoiKind.FARMSTEAD, f, pl.y(), spec.height(), () -> {
            Plot p = new Plot(b, f, pl.y());
            HouseBuilder.build(p, spec, pal, r);
            p.anchor(AnchorRole.NPC, 3, 1, 2, "farmer");
        });
        // Kitchen garden
        Placed g = place(ctx, occ, 6, 5, 0, null, r, Double.NaN, Double.NaN);
        if (g != null) {
            Plot.prepare(b, g.f(), g.y(), 0, 0, 5, 4, 0, 3, Material.DIRT);
            occ.take(g.f(), 1);
            Features.farm(new Plot(b, g.f(), g.y()), 6, 5, pal, r);
        }
        // Chicken run
        Placed run = place(ctx, occ, 4, 4, 0, null, r, Double.NaN, Double.NaN);
        if (run != null) {
            Plot.prepare(b, run.f(), run.y(), 0, 0, 3, 3, 0, 3, Material.DIRT);
            occ.take(run.f(), 1);
            Plot pp = new Plot(b, run.f(), run.y());
            fenceRing(pp, 4, 4, pal);
            pp.set(1, 1, 2, Blocks.log(Material.HAY_BLOCK, Axis.Y));
            pp.spawn(2, 1, 1, EntityType.CHICKEN);
            pp.spawn(2, 1, 2, EntityType.CHICKEN);
        }
        // Beehives with flowers, a haystack, a well
        Placed bees = place(ctx, occ, 3, 2, 0, null, r, Double.NaN, Double.NaN);
        if (bees != null) {
            occ.take(bees.f(), 1);
            Plot pp = new Plot(b, bees.f(), bees.y());
            pp.set(0, 1, 0, Blocks.facing(Material.BEEHIVE, pp.f.front()));
            pp.set(2, 1, 0, Blocks.facing(Material.BEEHIVE, pp.f.front()));
            pp.set(0, 1, 1, Material.CORNFLOWER);
            pp.set(1, 1, 1, Material.POPPY);
            pp.set(2, 1, 1, Material.DANDELION);
        }
        Placed hay = place(ctx, occ, 2, 2, 0, null, r, Double.NaN, Double.NaN);
        if (hay != null) {
            occ.take(hay.f(), 1);
            Plot pp = new Plot(b, hay.f(), hay.y());
            for (int u = 0; u < 2; u++)
                for (int v = 0; v < 2; v++) {
                    pp.set(u, 1, v, Blocks.log(Material.HAY_BLOCK, Axis.Y));
                    if (r.nextBoolean()) pp.set(u, 2, v, Blocks.log(Material.HAY_BLOCK, Axis.Y));
                }
        }
        Placed well = place(ctx, occ, 4, 4, 0, null, r, Double.NaN, Double.NaN);
        if (well != null) {
            Plot.prepare(b, well.f(), well.y(), 0, 0, 3, 3, 0, 5, pal.foundation);
            occ.take(well.f(), 1);
            Features.well(new Plot(b, well.f(), well.y()), 0, 0, pal);
        }
    }

    private static void crops(ChunkCtx ctx, Occ occ, SplittableRandom r) {
        Palette pal = palette(ctx, Style.VILLAGE, r);
        Build b = new Build(ctx, 1.0, r);
        boolean scarecrow = false;
        for (int i = 0; i < 3; i++) {
            Placed found = place(ctx, occ, 13, 5, 0, null, r, Double.NaN, Double.NaN);
            if (found == null) found = place(ctx, occ, 9, 5, 0, null, r, Double.NaN, Double.NaN);
            if (found == null) break;
            Frame f = found.f();
            int fy = found.y();
            Plot.prepare(b, f, fy, 0, 0, f.w - 1, f.d - 1, 0, 3, Material.DIRT);
            occ.take(f, 0);
            boolean scare = !scarecrow;
            scarecrow = true;
            SettlementRenderer.recorded(ctx, PoiKind.FARM_FIELD, f, fy, 3, () -> {
                Plot p = new Plot(b, f, fy);
                Features.farm(p, f.w, f.d, pal, r);
                if (scare) {
                    // Scarecrow: post, hay body, pumpkin head
                    int u = f.w / 2 + 2;
                    p.set(u, 1, 1, pal.fence);
                    p.set(u, 2, 1, Blocks.log(Material.HAY_BLOCK, Axis.Y));
                    p.set(u, 3, 1, Blocks.facing(Material.CARVED_PUMPKIN, p.f.front()));
                    p.set(u - 1, 2, 1, Blocks.connected(pal.fence, p.f.right()));
                    p.set(u + 1, 2, 1, Blocks.connected(pal.fence, p.f.left()));
                    p.anchor(AnchorRole.HIDING_SPOT, 1, 1, 1, "field edge");
                }
            });
        }
    }

    /** Fenced pasture following the terrain, with grazing animals and a trough. */
    private static void pasture(ChunkCtx ctx, SplittableRandom r) {
        Palette pal = palette(ctx, Style.VILLAGE, r);
        Build b = new Build(ctx, 1.0, r);
        Terrain t = ctx.terrain();
        int x0 = 1, z0 = 1, x1 = 14, z1 = 14;
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                if (t.isWater(x, z)) return; // ponds: leave the meadow wild
            }
        }
        if (new CaveMouths(ctx).near(x0, z0, x1, z1)) return; // a fence can't cross a cave mouth
        BlockFace N = BlockFace.NORTH, S = BlockFace.SOUTH, E = BlockFace.EAST, W = BlockFace.WEST;
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                boolean ex = x == x0 || x == x1, ez = z == z0 || z == z1;
                if (!ex && !ez) continue;
                BlockData fence;
                if (ex && ez) fence = Blocks.connected(pal.fence, x == x0 ? E : W, z == z0 ? S : N);
                else if (ez) fence = Blocks.connected(pal.fence, E, W);
                else fence = Blocks.connected(pal.fence, N, S);
                if (z == z0 && x == (x0 + x1) / 2) fence = Blocks.facing(pal.gate, N);
                int g = t.ground(x, z);
                b.setRaw(x, g + 1, z, fence);
                b.setRaw(x, g + 2, z, Material.AIR);
            }
        }
        int cxl = 8, czl = 8, g = t.ground(cxl, czl);
        b.setRaw(cxl, g + 1, czl, Material.WATER_CAULDRON);
        Frame f = Frame.of(x0, z0, x1, z1, BlockFace.NORTH);
        SettlementRenderer.recorded(ctx, PoiKind.FARM_FIELD, f, g, 3, () -> {
            EntityType[] kinds = {EntityType.COW, EntityType.SHEEP, EntityType.SHEEP, EntityType.COW, EntityType.PIG};
            EntityType k = kinds[r.nextInt(kinds.length)];
            for (int i = 0; i < 4; i++) {
                int x = 3 + r.nextInt(10), z = 3 + r.nextInt(10);
                b.spawn(x, t.ground(x, z) + 1, z, k);
            }
            ctx.rec.anchor(AnchorRole.INTERIOR, ctx.baseX + 8, g + 1, ctx.baseZ + 6, "pasture");
        });
    }

    private static void fieldBarn(ChunkCtx ctx, Occ occ, SplittableRandom r) {
        Palette pal = palette(ctx, Style.VILLAGE, r);
        Build b = new Build(ctx, 1.0, r);
        Placed pl = place(ctx, occ, 7, 9, 1, null, r, Double.NaN, Double.NaN);
        if (pl == null) {
            crops(ctx, occ, r);
            return;
        }
        Frame f = pl.f();
        int h = 5 + Workshops.steepRise(7) + 2;
        Plot.prepare(b, f, pl.y(), 0, 0, 6, 8, 1, h, pal.foundation);
        SettlementRenderer.recorded(ctx, PoiKind.BARN, f, pl.y(), h,
                () -> Workshops.barn(new Plot(b, f, pl.y()), 7, 9, pal, true, r));
    }

    // ------------------------------------------------------------------ windmill

    private static void windmill(ChunkCtx ctx, Occ occ, SplittableRandom r) {
        Palette pal = palette(ctx, Style.TOWN, r);
        Build b = new Build(ctx, 1.0, r);
        Placed pl = place(ctx, occ, 7, 7, 2, null, r, Double.NaN, Double.NaN);
        if (pl == null) return;
        Frame f = pl.f();
        int y0 = pl.y(), top = 10;
        Plot.prepare(b, f, y0, 0, 0, 6, 6, 2, top + 8, pal.foundation);
        SettlementRenderer.recorded(ctx, PoiKind.WINDMILL, f, y0, top + 6, () -> {
            Plot p = new Plot(b, f, y0);
            BlockData post = Blocks.log(pal.log, Axis.Y);
            Axis uAxis = p.f.uIsX() ? Axis.X : Axis.Z, vAxis = p.f.uIsX() ? Axis.Z : Axis.X;
            p.fill(0, 0, 0, 6, 0, 6, Blocks.of(Material.COBBLESTONE));
            for (int y = 1; y <= top; y++) {
                for (int u = 0; u < 7; u++) {
                    for (int v = 0; v < 7; v++) {
                        boolean eu = u == 0 || u == 6, ev = v == 0 || v == 6;
                        if (!eu && !ev) continue;
                        BlockData bd;
                        if (y <= 7) bd = Blocks.of(pal.stone(r));                      // stone tower
                        else if (eu && ev) bd = post;                                  // timber cap
                        else if (y == top || y == 8) bd = Blocks.log(pal.log, ev ? uAxis : vAxis);
                        else bd = (ev ? u : v) % 3 == 0 ? post : Blocks.of(pal.wallUpper);
                        p.set(u, y, v, bd);
                    }
                }
            }
            p.fill(1, 5, 1, 5, 5, 5, Blocks.of(pal.floor));
            p.set(3, 1, 0, Blocks.door(pal.door, p.f.back(), false));
            p.set(3, 2, 0, Blocks.door(pal.door, p.f.back(), true));
            p.set(3, 3, 6, Blocks.connected(pal.window, p.f.left(), p.f.right()));
            for (int y = 1; y <= 5; y++) p.set(5, y, 5, Blocks.facing(Material.LADDER, p.f.front()));
            HouseBuilder.hip(p, 7, 7, top, pal.roofStairs, pal.roofBlock);
            // Grain store and millstone
            p.set(1, 1, 1, Blocks.log(Material.HAY_BLOCK, Axis.Y));
            p.set(1, 2, 1, Blocks.log(Material.HAY_BLOCK, Axis.Y));
            p.set(1, 1, 2, Material.BARREL);
            p.set(5, 1, 1, Material.GRINDSTONE);
            p.set(3, 1, 4, Material.STONECUTTER);
            p.set(1, 1, 5, Material.COMPOSTER);
            p.set(3, 4, 3, Blocks.lantern(true));
            p.set(2, 6, 2, Material.BARREL);
            p.set(4, 6, 2, Blocks.facing(Material.CHEST, p.f.front()));
            p.loot(4, 6, 2, LootTables.VILLAGE_PLAINS_HOUSE);
            // Axle and sails in front of the cap
            int ay = 9, au = 3;
            p.set(au, ay, -1, Blocks.log(pal.log, vAxis));
            BlockData spar = Blocks.of(pal.fence);
            BlockData sparH = Blocks.connected(pal.fence, p.f.left(), p.f.right());
            for (int k = 1; k <= 5; k++) {
                p.set(au, ay + k, -2, spar);
                if (k >= 2) p.set(au + 1, ay + k, -2, Material.WHITE_WOOL);
                p.set(au, ay - k, -2, spar);
                if (k >= 2) p.set(au - 1, ay - k, -2, Material.WHITE_WOOL);
                p.set(au - k, ay, -2, sparH);
                if (k >= 2) p.set(au - k, ay + 1, -2, Material.WHITE_WOOL);
                p.set(au + k, ay, -2, sparH);
                if (k >= 2) p.set(au + k, ay - 1, -2, Material.WHITE_WOOL);
            }
            p.set(au, ay, -2, Blocks.log(pal.log, vAxis));
            p.anchor(AnchorRole.NPC, 3, 1, 2, "miller");
            if (villager(ctx, r)) p.spawn(3, 1, 3, EntityType.VILLAGER);
        });
    }

    // ------------------------------------------------------------------ woodcutter's cottage

    private static void cottage(ChunkCtx ctx, Occ occ, SplittableRandom r) {
        Palette pal = palette(ctx, Style.VILLAGE, r);
        Build b = new Build(ctx, 1.0, r);
        int w = 7, d = 5 + r.nextInt(2), top = 4;
        Placed pl = place(ctx, occ, w, d, 1, null, r, Double.NaN, Double.NaN);
        if (pl == null) return;
        Frame f = pl.f();
        int height = top + Workshops.steepRise(d) + 3;
        Plot.prepare(b, f, pl.y(), 0, 0, w - 1, d - 1, 1, height, pal.foundation);
        occ.take(f, 2);
        SettlementRenderer.recorded(ctx, PoiKind.COTTAGE, f, pl.y(), height, () -> {
            Plot p = new Plot(b, f, pl.y());
            Material logM = pal.log;
            Axis uAxis = p.f.uIsX() ? Axis.X : Axis.Z, vAxis = p.f.uIsX() ? Axis.Z : Axis.X;
            p.fill(0, 0, 0, w - 1, 0, d - 1, Blocks.of(pal.planks));
            // Log cabin walls: horizontal logs, corner posts
            for (int y = 1; y <= top; y++) {
                for (int u = 0; u < w; u++) {
                    for (int v = 0; v < d; v++) {
                        boolean eu = u == 0 || u == w - 1, ev = v == 0 || v == d - 1;
                        if (!eu && !ev) continue;
                        p.set(u, y, v, eu && ev ? Blocks.log(logM, Axis.Y) : Blocks.log(logM, ev ? uAxis : vAxis));
                    }
                }
            }
            p.fill(1, top, 1, w - 2, top, d - 2, Blocks.of(pal.planks));
            p.set(w / 2, 1, 0, Blocks.door(pal.door, p.f.back(), false));
            p.set(w / 2, 2, 0, Blocks.door(pal.door, p.f.back(), true));
            p.set(w / 2, 0, -1, Blocks.stairs(pal.stairs, p.f.back(), false));
            BlockData pane = Blocks.connected(pal.window, p.f.left(), p.f.right());
            p.set(1, 2, 0, pane);
            p.set(w - 2, 2, 0, pane);
            p.set(0, 2, d / 2, Blocks.connected(pal.window, p.f.front(), p.f.back()));
            HouseBuilder.gable(p, w, d, top, true, true, true, pal.roofStairs, pal.roofBlock,
                    Blocks.log(logM, uAxis), Blocks.log(logM, Axis.Y));
            // Stone chimney
            int ch = top + Workshops.steepRise(d) + 1;
            for (int y = 1; y <= ch; y++) p.set(w - 1, y, d / 2, pal.stone(r));
            p.set(w - 1, ch + 1, d / 2, Material.CAMPFIRE);
            p.set(w - 2, 1, d / 2, Blocks.facing(Material.FURNACE, p.f.left()));
            // Interior
            p.set(1, 1, d - 3, Blocks.bed(pal.bed, p.f.back(), false));
            p.set(1, 1, d - 2, Blocks.bed(pal.bed, p.f.back(), true));
            p.set(w - 2, 1, d - 2, Blocks.facing(Material.CHEST, p.f.front()));
            p.loot(w - 2, 1, d - 2, LootTables.VILLAGE_TAIGA_HOUSE);
            p.set(w - 3, 1, d - 2, Material.CRAFTING_TABLE);
            p.set(w / 2, top - 1, d / 2, Blocks.lantern(true));
            // Woodpile against the side wall, chopping block and stumps
            for (int v = 1; v < d - 1; v++)
                for (int y = 1; y <= 2; y++) p.set(-1, y, v, Blocks.log(logM, uAxis));
            p.set(w / 2 + 2, 1, -2, Blocks.log(Blocks.wood(pal.wood, "LOG"), Axis.Y));
            p.anchor(AnchorRole.NPC, w / 2, 1, 1, "woodcutter");
            p.anchor(AnchorRole.INTERIOR, w / 2, 1, d / 2, "");
            if (villager(ctx, r)) p.spawn(w / 2, 1, 1, EntityType.VILLAGER);
        });
        // A few stumps around
        for (int i = 0; i < 3; i++) {
            int x = r.nextInt(16), z = r.nextInt(16);
            if (!occ.free(x, z, x, z) || ctx.terrain().isWater(x, z)) continue;
            int g = ctx.terrain().ground(x, z);
            if (b.type(x, g + 1, z).isAir()) b.setRaw(x, g + 1, z, Blocks.log(pal.log, Axis.Y));
        }
    }

    // ------------------------------------------------------------------ wizard's tower

    /** Inside the radius-4 octagon centred on (4, 4)? */
    private static boolean inOct(int u, int v, int rad) {
        int du = Math.abs(u - 4), dv = Math.abs(v - 4);
        return du <= rad && dv <= rad && du + dv <= rad + rad / 2;
    }

    private static void wizardTower(ChunkCtx ctx, Occ occ, SplittableRandom r) {
        Build b = new Build(ctx, 1.0, r);
        Placed pl = place(ctx, occ, 9, 9, 2, null, r, Double.NaN, Double.NaN);
        if (pl == null) return;
        Frame f = pl.f();
        int y0 = pl.y(), top = 24;
        Palette pal = palette(ctx, Style.TOWN, r);
        Plot.prepare(b, f, y0, 0, 0, 8, 8, 2, top + 9, Material.POLISHED_BLACKSTONE_BRICKS);
        SettlementRenderer.recorded(ctx, PoiKind.WIZARD_TOWER, f, y0, top + 8, () -> {
            Plot p = new Plot(b, f, y0);
            Material[] wall = {Material.DEEPSLATE_BRICKS, Material.DEEPSLATE_BRICKS, Material.POLISHED_BLACKSTONE_BRICKS,
                    Material.CRACKED_DEEPSLATE_BRICKS};
            for (int u = 0; u < 9; u++)
                for (int v = 0; v < 9; v++) if (inOct(u, v, 4)) p.set(u, 0, v, Material.POLISHED_DEEPSLATE);
            for (int y = 1; y <= top; y++) {
                boolean trim = y % 6 == 0;
                for (int u = 0; u < 9; u++) {
                    for (int v = 0; v < 9; v++) {
                        if (!inOct(u, v, 4)) continue;
                        boolean edge = !inOct(u, v, 3);
                        if (edge) {
                            boolean window = (y % 6 == 3 || y % 6 == 4) && (u == 4 || v == 4) && !(v == 0 && y < 6);
                            p.set(u, y, v, trim ? Blocks.of(Material.CHISELED_DEEPSLATE)
                                    : window ? Blocks.of(Material.PURPLE_STAINED_GLASS) : Blocks.of(wall[r.nextInt(wall.length)]));
                        } else if (trim) {
                            p.set(u, y, v, Material.DARK_OAK_PLANKS);
                        } else {
                            p.set(u, y, v, Material.AIR);
                        }
                    }
                }
            }
            // Door
            p.set(4, 1, 0, Blocks.door(Material.DARK_OAK_DOOR, p.f.back(), false));
            p.set(4, 2, 0, Blocks.door(Material.DARK_OAK_DOOR, p.f.back(), true));
            p.set(4, 0, -1, Blocks.stairs(Material.POLISHED_BLACKSTONE_BRICK_STAIRS, p.f.back(), false));
            // Ladder up the back wall through every floor
            for (int y = 1; y <= top - 1; y++) p.set(4, y, 7, Blocks.facing(Material.LADDER, p.f.front()));
            // Ground: alchemy lab
            p.set(2, 1, 3, Material.BREWING_STAND);
            p.set(2, 1, 5, Material.BREWING_STAND);
            p.set(6, 1, 3, Material.WATER_CAULDRON);
            p.set(6, 1, 4, Material.BARREL);
            p.set(6, 1, 5, Material.CAULDRON);
            p.set(3, 1, 6, Material.AMETHYST_CLUSTER);
            // Floor 2: library
            for (int u = 1; u < 8; u++) {
                for (int v = 1; v < 8; v++) {
                    if (!inOct(u, v, 3) || inOct(u, v, 2)) continue;
                    if (u == 4 && v == 7) continue; // ladder
                    p.set(u, 7, v, Material.BOOKSHELF);
                    p.set(u, 8, v, Material.BOOKSHELF);
                }
            }
            p.set(4, 7, 4, Blocks.facing(Material.LECTERN, p.f.front()));
            p.set(3, 7, 3, Material.CANDLE);
            // Floor 3: enchanting room (shelves two blocks from the table, gap at the front)
            for (int u = 2; u <= 6; u++) {
                for (int v = 2; v <= 6; v++) {
                    boolean ring = Math.max(Math.abs(u - 4), Math.abs(v - 4)) == 2;
                    if (ring && !(u == 4 && v == 2)) p.set(u, 13, v, Material.BOOKSHELF);
                }
            }
            p.set(4, 13, 4, Material.ENCHANTING_TABLE);
            // Floor 4: the wizard's study
            p.set(2, 19, 3, Blocks.bed(Material.PURPLE_BED, p.f.back(), false));
            p.set(2, 19, 4, Blocks.bed(Material.PURPLE_BED, p.f.back(), true));
            p.set(6, 19, 3, Blocks.facing(Material.CHEST, p.f.left()));
            p.loot(6, 19, 3, LootTables.STRONGHOLD_LIBRARY);
            p.set(6, 19, 5, Material.CARTOGRAPHY_TABLE);
            p.set(4, 19, 2, Material.AMETHYST_CLUSTER);
            for (int k = 1; k <= 4; k++) p.set(4, k * 6 - 1, 4, soulLantern());
            // Spire
            HouseBuilder.hip(p, 9, 9, top + 1, Material.DEEPSLATE_TILE_STAIRS, Material.DEEPSLATE_TILES);
            p.set(4, top + 7, 4, Material.AMETHYST_BLOCK);
            p.set(4, top + 8, 4, Material.END_ROD);
            p.anchor(AnchorRole.NPC, 4, 19, 4, "wizard");
            p.anchor(AnchorRole.QUEST_GIVER, 4, 19, 5, "wizard's study");
            p.anchor(AnchorRole.HIDING_SPOT, 3, 13, 5, "among the tomes");
        });
    }

    private static BlockData soulLantern() {
        BlockData d = Blocks.of(Material.SOUL_LANTERN);
        if (d instanceof org.bukkit.block.data.type.Lantern l) l.setHanging(true);
        return d;
    }

    // ------------------------------------------------------------------ small sites

    private static void shrine(ChunkCtx ctx, Occ occ, SplittableRandom r) {
        Palette pal = palette(ctx, Style.TOWN, r);
        Build b = new Build(ctx, 1.0, r);
        Placed pl = place(ctx, occ, 5, 5, 1, null, r, Double.NaN, Double.NaN);
        if (pl == null) return;
        Frame f = pl.f();
        Plot.prepare(b, f, pl.y(), 0, 0, 4, 4, 1, 9, pal.foundation);
        SettlementRenderer.recorded(ctx, PoiKind.SHRINE, f, pl.y(), 8, () -> {
            Plot p = new Plot(b, f, pl.y());
            p.fill(0, 0, 0, 4, 0, 4, Blocks.of(Material.STONE_BRICKS));
            BlockData post = Blocks.log(pal.log, Axis.Y);
            for (int[] c : new int[][]{{0, 0}, {4, 0}, {0, 4}, {4, 4}}) for (int y = 1; y <= 3; y++) p.set(c[0], y, c[1], post);
            HouseBuilder.hip(p, 5, 5, 4, pal.roofStairs, pal.roofBlock);
            p.set(2, 1, 3, Material.CHISELED_STONE_BRICKS);
            p.set(2, 2, 3, Material.CANDLE);
            p.set(1, 1, 3, Material.DECORATED_POT);
            p.set(3, 1, 3, Material.CANDLE);
            p.set(2, 3, 2, Blocks.lantern(true));
            for (int u = -1; u <= 5; u++) {
                for (int v = -1; v <= 5; v++) {
                    boolean ring = u == -1 || u == 5 || v == -1 || v == 5;
                    if (ring && r.nextDouble() < 0.4 && !(v == -1 && u == 2)) {
                        p.set(u, 1, v, r.nextBoolean() ? Material.POPPY : Material.OXEYE_DAISY);
                    }
                }
            }
            p.anchor(AnchorRole.QUEST_GIVER, 2, 1, 1, "shrine");
            p.anchor(AnchorRole.HIDING_SPOT, 1, 1, 2, "offering pot");
        });
    }

    private static void lookout(ChunkCtx ctx, Occ occ, SplittableRandom r) {
        Palette pal = palette(ctx, Style.VILLAGE, r);
        Build b = new Build(ctx, 1.0, r);
        Placed pl = place(ctx, occ, 5, 5, 1, null, r, Double.NaN, Double.NaN);
        if (pl == null) return;
        Frame f = pl.f();
        int deck = 9;
        Plot.prepare(b, f, pl.y(), 0, 0, 4, 4, 1, deck + 8, pal.foundation);
        SettlementRenderer.recorded(ctx, PoiKind.LOOKOUT, f, pl.y(), deck + 6, () -> {
            Plot p = new Plot(b, f, pl.y());
            BlockData post = Blocks.log(pal.log, Axis.Y);
            for (int[] c : new int[][]{{0, 0}, {4, 0}, {0, 4}, {4, 4}}) for (int y = 1; y <= deck + 3; y++) p.set(c[0], y, c[1], post);
            for (int y = 1; y < deck; y++) p.set(2, y, 1, post);
            for (int y = 1; y <= deck; y++) p.set(2, y, 0, Blocks.facing(Material.LADDER, p.f.front()));
            p.fill(0, deck, 0, 4, deck, 4, Blocks.of(pal.planks));
            p.set(2, deck, 0, Blocks.facing(Material.LADDER, p.f.front()));
            for (int u = 1; u <= 3; u++) {
                p.set(u, deck + 1, 4, Blocks.connected(pal.fence, p.f.left(), p.f.right()));
                if (u != 2) p.set(u, deck + 1, 0, Blocks.connected(pal.fence, p.f.left(), p.f.right()));
            }
            for (int v = 1; v <= 3; v++) {
                p.set(0, deck + 1, v, Blocks.connected(pal.fence, p.f.front(), p.f.back()));
                p.set(4, deck + 1, v, Blocks.connected(pal.fence, p.f.front(), p.f.back()));
            }
            HouseBuilder.hip(p, 5, 5, deck + 4, pal.roofStairs, pal.roofBlock);
            p.set(2, deck + 3, 2, Blocks.lantern(true));
            p.set(3, deck + 1, 3, Material.BARREL);
            p.anchor(AnchorRole.LOOKOUT, 2, deck + 1, 2, "");
            p.anchor(AnchorRole.NPC, 2, deck + 1, 3, "watchman");
        });
    }

    private static void stoneCircle(ChunkCtx ctx, SplittableRandom r) {
        Build b = new Build(ctx, 1.0, r);
        Terrain t = ctx.terrain();
        Frame f = Frame.of(3, 3, 13, 13, BlockFace.NORTH);
        Frame altar = Frame.of(7, 7, 9, 9, BlockFace.NORTH);
        int ay = Plot.floorFor(ctx, altar, 0, 0, 2, 2);
        if (ay == Terrain.NONE) return;
        for (int x = 3; x <= 13; x++) for (int z = 3; z <= 13; z++) if (t.isWater(x, z)) return;
        if (new CaveMouths(ctx).near(3 - CAVE_CLEARANCE, 3 - CAVE_CLEARANCE, 13 + CAVE_CLEARANCE, 13 + CAVE_CLEARANCE)) return;
        Material[] stone = {Material.STONE, Material.ANDESITE, Material.MOSSY_COBBLESTONE, Material.COBBLESTONE, Material.TUFF};
        SettlementRenderer.recorded(ctx, PoiKind.STONE_CIRCLE, f, ay, 6, () -> {
            int n = 9;
            for (int i = 0; i < n; i++) {
                double a = i * 2 * Math.PI / n;
                int x = 8 + (int) Math.round(Math.cos(a) * 5), z = 8 + (int) Math.round(Math.sin(a) * 5);
                int g = t.ground(x, z);
                int h = 2 + r.nextInt(3);
                for (int y = 1; y <= h; y++) b.setRaw(x, g + y, z, stone[r.nextInt(stone.length)]);
                b.setRaw(x, g, z, Material.MOSS_BLOCK);
            }
            Plot.prepare(b, altar, ay, 0, 0, 2, 2, 1, 4, Material.STONE);
            Plot p = new Plot(b, altar, ay);
            p.fill(0, 0, 0, 2, 0, 2, Blocks.of(Material.MOSSY_STONE_BRICKS));
            p.set(1, 1, 1, Material.CHISELED_STONE_BRICKS);
            p.set(1, 2, 1, Material.CANDLE);
            p.set(0, 1, 0, Material.CANDLE);
            p.set(2, 1, 2, Material.CANDLE);
            p.anchor(AnchorRole.QUEST_GIVER, 1, 1, -1, "ritual circle");
            p.anchor(AnchorRole.BOSS_SPAWN, 1, 1, 3, "summoning circle");
        });
    }

    private static void graveyard(ChunkCtx ctx, Occ occ, SplittableRandom r) {
        Palette pal = palette(ctx, Style.TOWN, r);
        Build b = new Build(ctx, 1.0, r);
        Placed pl = place(ctx, occ, 13, 13, 1, null, r, Double.NaN, Double.NaN);
        if (pl == null) pl = place(ctx, occ, 11, 11, 1, null, r, Double.NaN, Double.NaN);
        if (pl == null) return;
        Frame f = pl.f();
        int y0 = pl.y(), n = f.w;
        Spec chapel = Spec.of(Kind.CHURCH, 5, 7, 1, 5, Roof.GABLE, false).withGableFront(true);
        Plot.prepare(b, f, y0, 0, 0, n - 1, n - 1, 0, chapel.height() + 1, pal.foundation);
        SettlementRenderer.recorded(ctx, PoiKind.GRAVEYARD, f, y0, chapel.height(), () -> {
            Plot p = new Plot(b, f, y0);
            // Ground: podzol and coarse dirt with grass
            for (int u = 0; u < n; u++)
                for (int v = 0; v < n; v++) p.set(u, 0, v, r.nextDouble() < 0.3 ? Material.PODZOL : Material.GRASS_BLOCK);
            // Chapel at the back
            int cu = (n - 5) / 2;
            Plot cp = p.withFrame(p.f.sub(cu, n - 8, 5, 7));
            HouseBuilder.build(cp, chapel, pal, r);
            // Graves in rows facing the path
            Material[] heads = {Material.COBBLESTONE_WALL, Material.MOSSY_COBBLESTONE_WALL, Material.STONE_BRICK_WALL,
                    Material.MOSSY_STONE_BRICK_WALL};
            int path = n / 2;
            for (int v = 2; v <= n - 10; v += 3) {
                for (int u = 1; u < n - 1; u += 2) {
                    if (Math.abs(u - path) <= 1) continue;
                    p.set(u, 1, v, heads[r.nextInt(heads.length)]);
                    p.set(u, 0, v - 1, Material.COARSE_DIRT);
                    if (r.nextDouble() < 0.2) p.set(u, 1, v - 1, Material.CANDLE);
                    else if (r.nextDouble() < 0.2) p.set(u, 1, v - 1, Material.DEAD_BUSH);
                }
            }
            for (int v = 0; v < n - 8; v++) p.set(path, 0, v, Material.GRAVEL);
            // Open grave
            p.set(1, 0, n - 9, Material.AIR);
            p.set(1, -1, n - 9, Material.AIR);
            p.set(1, -2, n - 9, Material.COARSE_DIRT);
            // Fence with a lych gate
            fenceRing(p, n, n, pal);
            p.set(path, 1, 0, Blocks.facing(pal.gate, p.f.front()));
            p.anchor(AnchorRole.NPC, path + 1, 1, 2, "gravedigger");
            p.anchor(AnchorRole.BOSS_SPAWN, path, 1, (n - 8) / 2, "restless dead");
            p.anchor(AnchorRole.HIDING_SPOT, 1, -1, n - 9, "open grave");
        });
    }

    private static void mine(ChunkCtx ctx, Occ occ, SplittableRandom r) {
        Palette pal = palette(ctx, Style.VILLAGE, r);
        Build b = new Build(ctx, 1.0, r);
        Placed pl = place(ctx, occ, 7, 7, 1, null, r, Double.NaN, Double.NaN);
        if (pl == null) return;
        Frame f = pl.f();
        int y0 = pl.y();
        int depth = Math.min(20, y0 - ctx.minY - 8);
        if (depth < 8) return;
        Plot.prepare(b, f, y0, 0, 0, 6, 6, 1, 9, pal.foundation);
        SettlementRenderer.recorded(ctx, PoiKind.MINE, f, y0 - depth, depth + 8, () -> {
            Plot p = new Plot(b, f, y0);
            BlockData post = Blocks.log(pal.log, Axis.Y);
            Axis uAxis = p.f.uIsX() ? Axis.X : Axis.Z;
            // Headframe over the shaft at (3, 3)
            for (int[] c : new int[][]{{1, 1}, {5, 1}, {1, 5}, {5, 5}}) for (int y = 1; y <= 6; y++) p.set(c[0], y, c[1], post);
            for (int u = 1; u <= 5; u++) {
                p.set(u, 6, 1, Blocks.log(pal.log, uAxis));
                p.set(u, 6, 5, Blocks.log(pal.log, uAxis));
            }
            for (int u = 1; u <= 5; u++) for (int v = 1; v <= 5; v++) p.set(u, 7, v, Blocks.slab(pal.slab, false));
            p.set(2, 5, 3, Blocks.of(Material.IRON_CHAIN));
            p.set(2, 4, 3, Blocks.lantern(true));
            // Shaft: lined, with a ladder
            for (int y = 0; y >= -depth; y--) {
                for (int u = 2; u <= 4; u++) {
                    for (int v = 2; v <= 4; v++) {
                        p.set(u, y, v, u == 3 && v == 3 ? Blocks.of(Material.AIR) : Blocks.of(pal.planks));
                    }
                }
                p.set(3, y, 3, Blocks.facing(Material.LADDER, p.f.front()));
            }
            for (int y = 1; y <= 2; y++) p.set(3, y, 3, Material.AIR);
            // Chamber at the bottom
            int fy = -depth;
            for (int u = 0; u <= 6; u++) {
                for (int v = 0; v <= 6; v++) {
                    p.set(u, fy - 1, v, Blocks.of(Material.STONE));
                    for (int y = fy; y <= fy + 3; y++) {
                        boolean edge = u == 0 || u == 6 || v == 0 || v == 6;
                        if (edge) {
                            double x = r.nextDouble();
                            p.set(u, y, v, x < 0.08 ? Material.IRON_ORE : x < 0.18 ? Material.COAL_ORE
                                    : x < 0.22 ? Material.COPPER_ORE : x < 0.23 ? Material.GOLD_ORE : Material.STONE);
                        } else {
                            p.set(u, y, v, Material.AIR);
                        }
                    }
                    p.set(u, fy + 4, v, Blocks.of(Material.STONE));
                }
            }
            for (int[] c : new int[][]{{1, 1}, {5, 1}, {1, 5}, {5, 5}}) for (int y = fy; y <= fy + 2; y++) p.set(c[0], y, c[1], post);
            for (int u = 1; u <= 5; u++) {
                p.set(u, fy + 3, 1, Blocks.log(pal.log, uAxis));
                p.set(u, fy + 3, 5, Blocks.log(pal.log, uAxis));
            }
            // Ladder continues down into the chamber against a timber prop
            for (int y = fy; y <= fy + 3; y++) p.set(3, y, 4, post);
            for (int y = fy; y <= fy + 4; y++) p.set(3, y, 3, Blocks.facing(Material.LADDER, p.f.front()));
            // Rails along the far wall
            BlockData rail = Blocks.of(Material.RAIL);
            if (rail instanceof org.bukkit.block.data.Rail rd) {
                rd.setShape(p.f.uIsX() ? org.bukkit.block.data.Rail.Shape.EAST_WEST : org.bukkit.block.data.Rail.Shape.NORTH_SOUTH);
            }
            for (int u = 1; u <= 5; u++) p.set(u, fy, 2, rail);
            p.set(5, fy, 4, Blocks.facing(Material.CHEST, p.f.left()));
            p.loot(5, fy, 4, LootTables.ABANDONED_MINESHAFT);
            p.set(2, fy + 2, 4, Blocks.lantern(true));
            p.set(1, fy + 2, 3, Material.COBWEB);
            // Spoil heap outside
            for (int u = 5; u <= 6; u++) p.set(u, 1, -1, r.nextBoolean() ? Material.GRAVEL : Material.COBBLESTONE);
            p.anchor(AnchorRole.NPC, 3, 1, 0, "miner");
            p.anchor(AnchorRole.HIDING_SPOT, 4, fy, 5, "bottom of the mine");
            p.anchor(AnchorRole.BOSS_SPAWN, 2, fy, 2, "something in the dark");
        });
    }

    private static void banditCamp(ChunkCtx ctx, Occ occ, SplittableRandom r) {
        Palette pal = palette(ctx, Style.VILLAGE, r);
        Build b = new Build(ctx, 1.0, r);
        Placed pl = place(ctx, occ, 12, 12, 1, null, r, Double.NaN, Double.NaN);
        if (pl == null) return;
        Frame f = pl.f();
        int y0 = pl.y();
        Plot.prepare(b, f, y0, 0, 0, 11, 11, 1, 5, Material.DIRT);
        SettlementRenderer.recorded(ctx, PoiKind.BANDIT_CAMP, f, y0, 4, () -> {
            Plot p = new Plot(b, f, y0);
            for (int u = 0; u < 12; u++)
                for (int v = 0; v < 12; v++) p.set(u, 0, v, r.nextDouble() < 0.4 ? Material.COARSE_DIRT : Material.DIRT);
            // Campfire with log seats
            p.set(6, 1, 6, Material.CAMPFIRE);
            Axis uAxis = p.f.uIsX() ? Axis.X : Axis.Z, vAxis = p.f.uIsX() ? Axis.Z : Axis.X;
            p.set(4, 1, 6, Blocks.log(Material.STRIPPED_SPRUCE_LOG, vAxis));
            p.set(8, 1, 6, Blocks.log(Material.STRIPPED_SPRUCE_LOG, vAxis));
            p.set(6, 1, 8, Blocks.log(Material.STRIPPED_SPRUCE_LOG, uAxis));
            // Tents (A-frames of wool)
            String[] wool = {"BROWN", "GRAY", "BLACK", "RED"};
            int[][] tents = {{0, 0}, {8, 0}, {0, 8}};
            for (int i = 0; i < tents.length; i++) {
                Material wm = Material.valueOf(wool[r.nextInt(wool.length)] + "_WOOL");
                int tu = tents[i][0], tv = tents[i][1];
                for (int v = tv; v < tv + 4; v++) {
                    p.set(tu, 1, v, wm);
                    p.set(tu + 2, 1, v, wm);
                    p.set(tu + 1, 2, v, wm);
                }
                p.set(tu + 1, 1, tv + 2, i == 0 ? Blocks.facing(Material.CHEST, p.f.front())
                        : Blocks.bed(Material.BROWN_BED, p.f.back(), false));
                if (i != 0) p.set(tu + 1, 1, tv + 3, Blocks.bed(Material.BROWN_BED, p.f.back(), true));
            }
            p.loot(1, 1, 2, LootTables.PILLAGER_OUTPOST);
            // Weapon rack, practice target, supplies
            p.set(11, 1, 5, pal.fence);
            p.set(11, 1, 6, pal.fence);
            p.set(11, 2, 5, Material.STONECUTTER);
            p.set(11, 1, 2, pal.fence);
            p.set(11, 2, 2, Blocks.log(Material.HAY_BLOCK, Axis.Y));
            p.set(5, 1, 11, Material.BARREL);
            p.set(6, 1, 11, Material.BARREL);
            // Prisoner cage
            for (int u = 8; u <= 10; u++) {
                for (int v = 8; v <= 10; v++) {
                    boolean edge = u == 8 || u == 10 || v == 8 || v == 10;
                    if (edge) {
                        p.set(u, 1, v, Material.IRON_BARS);
                        p.set(u, 2, v, Material.IRON_BARS);
                    }
                    p.set(u, 3, v, Blocks.slab(Material.SPRUCE_SLAB, false));
                }
            }
            p.anchor(AnchorRole.NPC, 5, 1, 5, "bandit");
            p.anchor(AnchorRole.NPC, 7, 1, 7, "bandit");
            p.anchor(AnchorRole.NPC, 5, 1, 7, "bandit");
            p.anchor(AnchorRole.BOSS_SPAWN, 1, 1, 1, "bandit chief");
            p.anchor(AnchorRole.NPC, 9, 1, 9, "prisoner");
            p.anchor(AnchorRole.HIDING_SPOT, 1, 1, 3, "bandit stash");
        });
    }
}
