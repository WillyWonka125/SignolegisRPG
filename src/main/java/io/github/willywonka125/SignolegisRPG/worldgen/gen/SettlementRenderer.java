package io.github.willywonka125.SignolegisRPG.worldgen.gen;

import io.github.willywonka125.SignolegisRPG.worldgen.api.AnchorRole;
import io.github.willywonka125.SignolegisRPG.worldgen.api.BlockPos;
import io.github.willywonka125.SignolegisRPG.worldgen.api.PoiKind;
import io.github.willywonka125.SignolegisRPG.worldgen.config.SettlementType;
import io.github.willywonka125.SignolegisRPG.worldgen.config.Style;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.structure.CastleBuilder;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.structure.Features;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.structure.HouseBuilder;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.structure.HouseBuilder.Kind;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.structure.HouseBuilder.Roof;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.structure.HouseBuilder.Spec;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.structure.Landmarks;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.BuildingNames;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Docks;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.structure.TowerBuilder;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.structure.Workshops;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Hash;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Names;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Settlement;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.SettlementField;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.SettlementLayout;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.SettlementLayout.Lot;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.SettlementPlanner;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.EntityType;
import org.bukkit.loot.LootTables;

/**
 * Renders one chunk of a settlement from its {@link SettlementLayout}: every lot touching the chunk
 * (buildings may straddle chunk borders; each chunk writes its share), the streets, the market
 * square, the castle and the town wall. A building's point of interest is recorded only by the
 * chunk that holds its doorstep, so it's recorded exactly once.
 */
public final class SettlementRenderer {
    private SettlementRenderer() {}

    /** A building whose site has been prepared but not yet built. */
    private record Pending(Frame frame, int floorY, PoiKind kind, int height, boolean owner, String name, String feature,
                           Runnable build) {
        Pending(Frame frame, int floorY, PoiKind kind, int height, boolean owner, Runnable build) {
            this(frame, floorY, kind, height, owner, null, "", build);
        }
    }

    /** Build a structure while recording it (bounds, entrance, anchors, chests) as a point of interest. */
    static void recorded(ChunkCtx ctx, PoiKind kind, Frame f, int floorY, int height, Runnable build) {
        recorded(ctx, kind, f, floorY, height, null, "", build);
    }

    /**
     * @param name    the POI's name; null = an inn name for inns, else the current site name
     * @param feature what makes the building recognisable ("red door"), or ""
     */
    static void recorded(ChunkCtx ctx, PoiKind kind, Frame f, int floorY, int height, String name, String feature,
                         Runnable build) {
        int ax = f.x(0, 0), az = f.z(0, 0), bx = f.x(f.w - 1, f.d - 1), bz = f.z(f.w - 1, f.d - 1);
        BlockPos min = new BlockPos(ctx.baseX + Math.min(ax, bx), floorY, ctx.baseZ + Math.min(az, bz));
        BlockPos max = new BlockPos(ctx.baseX + Math.max(ax, bx), floorY + height, ctx.baseZ + Math.max(az, bz));
        BlockPos entrance = new BlockPos(ctx.baseX + f.x(f.w / 2, -1), floorY + 1, ctx.baseZ + f.z(f.w / 2, -1));
        if (name == null) name = kind == PoiKind.INN ? Names.inn(ctx.rec.peekId()) : ctx.rec.siteName;
        ctx.rec.begin(kind, ctx.rec.settlementId, 0, name, feature, min, max, entrance, floorY);
        build.run();
        ctx.rec.end();
    }

    private static void recordedIf(ChunkCtx ctx, boolean owner, PoiKind kind, Frame f, int floorY, int height, Runnable build) {
        if (owner) recorded(ctx, kind, f, floorY, height, build);
        else build.run();
    }

    private static void recordedIf(ChunkCtx ctx, Pending pd) {
        if (pd.owner()) recorded(ctx, pd.kind(), pd.frame(), pd.floorY(), pd.height(), pd.name(), pd.feature(), pd.build());
        else pd.build().run();
    }

    private static BlockFace face(int facing) {
        return switch (facing) {
            case SettlementLayout.SOUTH -> BlockFace.SOUTH;
            case SettlementLayout.EAST -> BlockFace.EAST;
            case SettlementLayout.WEST -> BlockFace.WEST;
            default -> BlockFace.NORTH;
        };
    }

    /**
     * @param field   the settlement's height field (null when terrain levelling is off)
     * @param climate the settlement's climate from its survey (null: use the local biome)
     */
    public static void render(ChunkCtx ctx, Settlement s, SettlementPlanner p, SettlementField field, Palette.Climate climate) {
        render(ctx, s, p, field, climate, null);
    }

    /** @param water the survey's water samples ({x, z} pairs), deciding which dock sites become docks */
    public static void render(ChunkCtx ctx, Settlement s, SettlementPlanner p, SettlementField field, Palette.Climate climate,
                              int[] water) {
        SettlementLayout layout = p.layout(s);
        java.util.Set<Long> docks = Docks.active(layout, water);
        ctx.rec.settlementId = s.id();
        ctx.rec.settlementType = s.type().name();
        SettlementType type = s.type();
        ctx.rec.ruined = type.ruined();
        Style style = type.style();
        double integrity = type.ruined() ? type.integrity() : 1.0;
        Build b = new Build(ctx, integrity, ctx.random(0x1075L));
        Palette.Climate clim = climate != null ? climate
                : Palette.climateOf(ctx.biome(8, field != null ? field.at(ctx.baseX + 8, ctx.baseZ + 8) : ctx.cfg.seaLevel, 8));

        // 1. Lots: prepare every site first, then build, so no site's clearing cuts into a neighbour.
        List<Pending> pending = new ArrayList<>();
        List<int[]> doorVillagers = new ArrayList<>();
        for (Lot lot : layout.lotsTouching(ctx.cx, ctx.cz)) lot(ctx, b, s, lot, field, clim, pending, doorVillagers, docks);
        for (Pending pd : pending) recordedIf(ctx, pd);

        // 1b. Trees, bushes and flowers on the open land
        if (ctx.cfg.greeneryEnabled) Greenery.render(ctx, layout, field, clim);

        // 2. Streets, at the field height (never fooled by roof overhangs)
        RoadMask m = new RoadMask();
        m.streets(layout.streetsTouching(ctx.cx, ctx.cz), ctx.baseX, ctx.baseZ);
        RoadRenderer.Surface surface = switch (style) {
            case VILLAGE -> RoadRenderer.Surface.VILLAGE;
            case TOWN -> RoadRenderer.Surface.TOWN;
            case CITY -> RoadRenderer.Surface.CITY;
        };
        RoadRenderer.render(ctx, m, surface, integrity, ctx.cfg.streetLamps && style != Style.VILLAGE,
                field == null ? null : (lx, lz) -> field.at(ctx.baseX + lx, ctx.baseZ + lz));

        // 3. Market square, castle, town wall
        marketSquare(ctx, b, s, layout, field, clim);
        if (field != null && layout.castle != null) castle(ctx, b, layout.castle, field, clim);
        if (field != null && layout.wall != null) {
            WallRenderer.render(ctx, b, layout.wall, field, new Palette(clim, Style.CITY, new SplittableRandom(s.id())));
        }

        // 4. People: a second villager at some doors, and villagers out walking in the streets
        if (!b.ruined()) {
            for (int[] dv : doorVillagers) spawnVillager(b, dv[0], dv[1], dv[2], dv[3] == 1);
            for (SettlementLayout.Walker w : layout.walkersIn(ctx.cx, ctx.cz)) {
                int lx = w.x() - ctx.baseX, lz = w.z() - ctx.baseZ;
                int y = field != null ? field.at(w.x(), w.z()) : ctx.terrain().ground(lx, lz);
                spawnVillager(b, lx, y + 1, lz, w.child());
            }
        }
    }

    /** Spawn a villager standing at (lx, y, lz) if there's headroom and firm ground. */
    static void spawnVillager(Build b, int lx, int y, int lz, boolean child) {
        if (!Build.inChunk(lx, lz)) return;
        if (!b.type(lx, y, lz).isAir() || !b.type(lx, y + 1, lz).isAir() || !b.type(lx, y - 1, lz).isSolid()) return;
        b.spawnVillager(lx, y, lz, child);
    }

    // ------------------------------------------------------------------ lots

    /** The point-of-interest kind a planned lot is recorded as. */
    /** The kind of the building on a lot (data-driven buildings carry their own). */
    public static PoiKind poiKind(Lot lot) {
        if (lot.prog() == SettlementLayout.Prog.CUSTOM) {
            var def = io.github.willywonka125.SignolegisRPG.worldgen.custom.BuildingRegistry.get(lot.bid());
            return def == null ? PoiKind.HOUSE : def.kind();
        }
        return poiKind(lot.prog());
    }

    public static PoiKind poiKind(SettlementLayout.Prog prog) {
        return switch (prog) {
            case HOUSE, ROW, TOWNHOUSE, COTTAGE, HALF_TIMBERED, WORKSHOP_HOUSE, CUSTOM -> PoiKind.HOUSE;
            case MANOR -> PoiKind.MANOR;
            case CATHEDRAL -> PoiKind.CATHEDRAL;
            case BAKERY -> PoiKind.BAKERY;
            case STABLE -> PoiKind.STABLE;
            case GUARDHOUSE -> PoiKind.GUARDHOUSE;
            case APOTHECARY -> PoiKind.APOTHECARY;
            case DOCK -> PoiKind.DOCK;
            case APARTMENT -> PoiKind.APARTMENT;
            case SHOP -> PoiKind.SHOP;
            case INN -> PoiKind.INN;
            case LIBRARY -> PoiKind.LIBRARY;
            case MARKET -> PoiKind.MARKET_HALL;
            case BLACKSMITH -> PoiKind.BLACKSMITH;
            case BARN -> PoiKind.BARN;
            case WAREHOUSE -> PoiKind.WAREHOUSE;
            case TOWER -> PoiKind.TOWER;
            case FARM -> PoiKind.FARM;
            case CHURCH -> PoiKind.CHURCH;
            case GARDEN -> PoiKind.GARDEN;
            case FIELD -> PoiKind.FARM;
        };
    }

    /** The lot as built: dock sites away from water ({@code docks} lists those near it) become storehouses. */
    public static Lot built(Lot lot, java.util.Set<Long> docks) {
        if (lot.prog() != SettlementLayout.Prog.DOCK || docks.contains(lot.id())) return lot;
        return new Lot(lot.id(), SettlementLayout.Prog.WAREHOUSE, lot.x0(), lot.z0(), lot.x1(), lot.z1(), lot.facing(),
                lot.terraced(), lot.distFrac());
    }

    private static void lot(ChunkCtx ctx, Build b, Settlement s, Lot lot, SettlementField field, Palette.Climate clim,
                            List<Pending> pending, List<int[]> doorVillagers, java.util.Set<Long> docks) {
        Style style = s.type().style();
        Frame f = Frame.of(lot.x0() - ctx.baseX, lot.z0() - ctx.baseZ, lot.x1() - ctx.baseX, lot.z1() - ctx.baseZ,
                face(lot.facing()));
        // Without levelling, only lots fully inside the chunk can agree on a floor height.
        final int fy = field != null ? field.at(lot.centerX(), lot.centerZ()) : Plot.floorFor(ctx, f, 0, 0, f.w - 1, f.d - 1);
        if (fy == Terrain.NONE) return;
        SplittableRandom r = new SplittableRandom(lot.id());
        Palette pal = new Palette(clim, style, new SplittableRandom(lot.id() ^ 0x9A1L));
        int[] door = lot.doorstep();
        boolean owner = door[0] >> 4 == ctx.cx && door[1] >> 4 == ctx.cz;
        int si = io.github.willywonka125.SignolegisRPG.worldgen.config.GenConfig.styleIndex(style);
        boolean vil = !b.ruined() && r.nextDouble() < ctx.cfg.homeVillagerChance[si];
        int w = lot.w(), d = lot.d();
        Lot built = built(lot, docks);
        SettlementLayout.Prog prog = built.prog();
        PoiKind kind = poiKind(built);
        String name = BuildingNames.name(built);
        BuildingNames.Feature feature = BuildingNames.feature(built);
        String featureText = feature == null ? "" : feature.text();
        String[] signLines = BuildingNames.hasSign(built) && !name.isEmpty() ? BuildingNames.signLines(name) : null;

        switch (prog) {
            case CUSTOM -> {
                var def = io.github.willywonka125.SignolegisRPG.worldgen.custom.BuildingRegistry.get(built.bid());
                if (def == null) return;
                int h = def.height() + def.roofRise() + 1;
                Plot.prepare(b, f, fy, 0, 0, w - 1, d - 1, 1, h, pal.foundation);
                clearDoorstep(b, f, fy);
                pending.add(new Pending(f, fy, kind, h, owner, name, "", () ->
                        io.github.willywonka125.SignolegisRPG.worldgen.custom.CustomBuilder.build(new Plot(b, f, fy), def, pal, r, vil,
                                signLines)));
            }
            case HOUSE, ROW, TOWNHOUSE, APARTMENT, SHOP, INN, LIBRARY, WAREHOUSE, CHURCH, COTTAGE, HALF_TIMBERED,
                    WORKSHOP_HOUSE, MANOR, BAKERY, GUARDHOUSE, APOTHECARY -> {
                Spec spec = spec(built, style, pal, vil, r, feature);
                Plot.prepare(b, f, fy, 0, 0, w - 1, d - 1, spec.margin(), spec.height() + 1, pal.foundation);
                clearDoorstep(b, f, fy);
                SplittableRandom fr = new SplittableRandom(Hash.of(lot.id(), 0xFEA8L));
                pending.add(new Pending(f, fy, kind, spec.height(), owner, name, featureText, () -> {
                    Plot pl = new Plot(b, f, fy);
                    HouseBuilder.build(pl, spec, pal, r);
                    HouseBuilder.feature(pl, spec, pal, feature, fr);
                    if (signLines != null) HouseBuilder.signboard(pl, spec, pal, signLines);
                }));
                // Separate random stream: doesn't disturb the building's own randomness.
                long h = Hash.of(lot.id(), 0xD00EL);
                if (vil && Hash.unit(h) < ctx.cfg.doorVillagerChance[si]) {
                    doorVillagers.add(new int[]{door[0] - ctx.baseX, fy + 1, door[1] - ctx.baseZ,
                            Hash.unit(Hash.mix(h)) < ctx.cfg.childVillagerChance ? 1 : 0});
                }
            }
            case CATHEDRAL -> {
                int h = Landmarks.cathedralHeight();
                Plot.prepare(b, f, fy, 0, 0, w - 1, d - 1, 1, h + 1, pal.foundation);
                clearDoorstep(b, f, fy);
                pending.add(new Pending(f, fy, kind, h, owner, name, "", () -> Landmarks.cathedral(new Plot(b, f, fy), w, d, pal,
                        !b.ruined(), r)));
            }
            case STABLE -> {
                int h = Landmarks.stableHeight(w, d);
                Plot.prepare(b, f, fy, 0, 0, w - 1, d - 1, 1, h, pal.foundation);
                clearDoorstep(b, f, fy);
                pending.add(new Pending(f, fy, kind, h, owner, name, "", () -> {
                    Plot pl = new Plot(b, f, fy);
                    Landmarks.stable(pl, w, d, pal, !b.ruined(), r);
                    if (signLines != null) HouseBuilder.signboard(pl, Spec.of(Kind.HOME, w, d, 1, 4, Roof.GABLE, false), pal, signLines);
                }));
            }
            case DOCK -> {
                int h = Landmarks.dockHeight();
                Plot.prepare(b, f, fy, 0, 0, w - 1, d - 1, 1, h, pal.foundation);
                clearDoorstep(b, f, fy);
                pending.add(new Pending(f, fy, kind, h, owner, name, "", () -> {
                    Plot pl = new Plot(b, f, fy);
                    Landmarks.dock(pl, w, d, pal, vil, r);
                    if (signLines != null) HouseBuilder.signboard(pl, Spec.of(Kind.FISHERY, w, Landmarks.DOCK_HUT, 1, 4, Roof.GABLE, false),
                            pal, signLines);
                }));
            }
            case FIELD -> {
                Plot.prepare(b, f, fy, 0, 0, w - 1, d - 1, 0, 6, Material.DIRT);
                pending.add(new Pending(f, fy, kind, 4, owner, () -> Features.field(new Plot(b, f, fy), w, d, pal, r)));
            }
            case TOWER -> {
                int size = Math.min(w, d);
                int h = style == Style.CITY ? 14 + r.nextInt(5) : 10 + r.nextInt(4);
                Plot.prepare(b, f, fy, 0, 0, size - 1, size - 1, 1, h + 3, pal.foundation);
                clearDoorstep(b, f, fy);
                LootTables loot = style == Style.CITY ? LootTables.VILLAGE_ARMORER : LootTables.VILLAGE_WEAPONSMITH;
                pending.add(new Pending(f, fy, kind, h + 2, owner, () -> TowerBuilder.build(new Plot(b, f, fy), size, h, pal, loot)));
            }
            case MARKET -> {
                int h = Workshops.MARKET_TOP + Workshops.steepRise(Math.min(w, d)) + 2;
                Plot.prepare(b, f, fy, 0, 0, w - 1, d - 1, 1, h, pal.foundation);
                pending.add(new Pending(f, fy, kind, h, owner, name, "", () -> Workshops.marketHall(new Plot(b, f, fy), w, d, pal, vil, r)));
            }
            case BLACKSMITH -> {
                int h = 4 + Workshops.steepRise(Math.min(w, d)) + 4;
                Plot.prepare(b, f, fy, 0, 0, w - 1, d - 1, 1, h, pal.foundation);
                clearDoorstep(b, f, fy);
                pending.add(new Pending(f, fy, kind, h, owner, name, "", () -> {
                    Plot pl = new Plot(b, f, fy);
                    Workshops.blacksmith(pl, w, d, pal, vil, r);
                    if (signLines != null) HouseBuilder.signboard(pl, Spec.of(Kind.HOME, w, d, 1, 4, Roof.GABLE, false), pal, signLines);
                }));
            }
            case BARN -> {
                int h = 5 + Workshops.steepRise(w) + 2;
                Plot.prepare(b, f, fy, 0, 0, w - 1, d - 1, 1, h, pal.foundation);
                pending.add(new Pending(f, fy, kind, h, owner, () -> Workshops.barn(new Plot(b, f, fy), w, d, pal, !b.ruined(), r)));
            }
            case FARM -> {
                Plot.prepare(b, f, fy, 0, 0, w - 1, d - 1, 0, 3, Material.DIRT);
                pending.add(new Pending(f, fy, kind, 2, owner, () -> Features.farm(new Plot(b, f, fy), w, d, pal, r)));
            }
            case GARDEN -> {
                Plot.prepare(b, f, fy, 0, 0, w - 1, d - 1, 0, 7, Material.DIRT);
                pending.add(new Pending(f, fy, kind, 7, owner, () -> Features.garden(new Plot(b, f, fy), w, d, pal, r)));
            }
        }
    }

    /** Building spec for a lot. At most three storeys. */
    private static Spec spec(Lot lot, Style style, Palette pal, boolean vil, SplittableRandom r, BuildingNames.Feature feature) {
        int w = lot.w(), d = lot.d();
        Roof pitched = r.nextDouble() < 0.2 ? Roof.HIP : Roof.GABLE;
        Roof roof = pal.preferFlatRoof ? Roof.FLAT : pitched;
        boolean town = style != Style.VILLAGE;
        double chimney = style == Style.CITY ? 0.3 : style == Style.TOWN ? 0.4 : 0.5;
        boolean ch = roof != Roof.FLAT && r.nextDouble() < chimney, sh = r.nextDouble() < 0.6;
        boolean featureChimney = feature != null && feature.type() == BuildingNames.FeatureType.CHIMNEY;
        if (featureChimney) {
            if (roof == Roof.FLAT) roof = Roof.HIP; // a chimney needs a roof to rise from
        } else if (feature != null) {
            ch = false; // keep "the house with the smoking chimney" unambiguous
        }
        Spec spec = baseSpec(lot, style, pal, vil, r, roof, town, ch, sh);
        return featureChimney ? spec.withDecor(true, spec.shutters()) : spec;
    }

    private static Spec baseSpec(Lot lot, Style style, Palette pal, boolean vil, SplittableRandom r, Roof roof, boolean town,
                                 boolean ch, boolean sh) {
        int w = lot.w(), d = lot.d();
        return switch (lot.prog()) {
            case HOUSE -> Spec.home(w, d, style == Style.VILLAGE ? (r.nextDouble() < 0.2 ? 2 : 1) : (r.nextDouble() < 0.6 ? 2 : 1),
                    roof, vil).withDecor(ch, sh).withJetty(town && r.nextDouble() < 0.5).withGableFront(town && r.nextDouble() < 0.3);
            case ROW -> Spec.home(w, d, 2 + (r.nextDouble() < 0.5 ? 1 : 0), pal.preferFlatRoof ? Roof.FLAT : Roof.GABLE, vil)
                    .withGableFront(true).withSideEaves(!lot.terraced()).withJetty(r.nextDouble() < 0.6).withDecor(ch, sh);
            case TOWNHOUSE -> Spec.home(w, d, 2 + (r.nextDouble() < 0.5 ? 1 : 0), roof, vil).withSideEaves(!lot.terraced())
                    .withGableFront(lot.terraced() || r.nextDouble() < 0.4).withJetty(r.nextDouble() < 0.6).withDecor(ch, sh);
            case APARTMENT -> Spec.of(Kind.APARTMENT, w, d, 3, 4, pal.preferFlatRoof ? Roof.FLAT : Roof.GABLE, vil)
                    .withJetty(true).withGableFront(true).withSideEaves(!lot.terraced()).withDecor(ch, sh);
            case SHOP -> Spec.of(Kind.SHOP, w, d, 1 + (r.nextBoolean() ? 1 : 0), 4, roof, vil)
                    .withJetty(town && r.nextDouble() < 0.5).withGableFront(r.nextDouble() < 0.4).withDecor(ch, sh);
            case INN -> Spec.of(Kind.INN, w, d, 2 + (r.nextDouble() < 0.4 ? 1 : 0), 4, roof, vil)
                    .withJetty(town && r.nextDouble() < 0.6).withDecor(true, sh);
            case LIBRARY -> Spec.of(Kind.LIBRARY, w, d, 1 + (r.nextBoolean() ? 1 : 0), 4, roof, vil).withDecor(ch, sh);
            case WAREHOUSE -> Spec.of(Kind.WAREHOUSE, w, d, 1, 6, pal.preferFlatRoof ? Roof.FLAT : Roof.GABLE, false);
            case CHURCH -> Spec.of(Kind.CHURCH, w, d, 1, style == Style.VILLAGE ? 5 : 7, Roof.GABLE, false).withGableFront(true);
            // Low one-storey cottage under a steep roof, chimney and shutters
            case COTTAGE -> Spec.home(w, d, 1, pal.preferFlatRoof ? Roof.FLAT : Roof.GABLE, vil)
                    .withDecor(ch || r.nextDouble() < 0.5, true);
            // Showy timber-framed house: jettied storeys, gable to the street
            case HALF_TIMBERED -> Spec.home(w, d, 2 + (r.nextDouble() < 0.4 ? 1 : 0), pal.preferFlatRoof ? Roof.FLAT : Roof.GABLE, vil)
                    .withJetty(true).withGableFront(true).withSideEaves(!lot.terraced()).withDecor(ch, true);
            case WORKSHOP_HOUSE -> Spec.of(Kind.WORKSHOP, w, d, 2, 4, roof, vil).withJetty(town && r.nextDouble() < 0.4)
                    .withDecor(ch, sh);
            case MANOR -> Spec.of(Kind.MANOR, w, d, style == Style.TOWN ? 2 : 2 + (r.nextDouble() < 0.5 ? 1 : 0), 5,
                    pal.preferFlatRoof ? Roof.FLAT : Roof.HIP, vil).withDecor(ch, true);
            case BAKERY -> Spec.of(Kind.BAKERY, w, d, 1 + (r.nextBoolean() ? 1 : 0), 4, roof, vil)
                    .withJetty(town && r.nextDouble() < 0.4).withDecor(roof != Roof.FLAT, sh);
            case APOTHECARY -> Spec.of(Kind.APOTHECARY, w, d, 1 + (r.nextBoolean() ? 1 : 0), 4, roof, vil)
                    .withGableFront(r.nextDouble() < 0.5).withDecor(ch, sh);
            case GUARDHOUSE -> Spec.of(Kind.GUARDHOUSE, w, d, 2, 4, pal.preferFlatRoof ? Roof.FLAT : Roof.HIP, vil);
            default -> Spec.home(w, d, 1, roof, vil);
        };
    }

    /** Make sure the doorway (one block in front of the wall) isn't buried. */
    private static void clearDoorstep(Build b, Frame f, int floorY) {
        int u = f.w / 2;
        for (int y = floorY + 1; y <= floorY + 3; y++) b.setRaw(f.x(u, -1), y, f.z(u, -1), Material.AIR);
    }

    // ------------------------------------------------------------------ market square

    private static void marketSquare(ChunkCtx ctx, Build b, Settlement s, SettlementLayout layout, SettlementField field,
                                     Palette.Climate clim) {
        SettlementLayout.Plaza pz = layout.plaza;
        if (pz == null) return;
        int R = pz.radius() + 1;
        int x0 = ctx.baseX, z0 = ctx.baseZ;
        if (pz.x() + R + 3 < x0 || pz.x() - R - 3 > x0 + 15 || pz.z() + R + 3 < z0 || pz.z() - R - 3 > z0 + 15) return;
        Style style = s.type().style();
        Palette pal = new Palette(clim, style, new SplittableRandom(s.id() ^ 0x51AL));
        boolean centreHere = pz.x() >> 4 == ctx.cx && pz.z() >> 4 == ctx.cz;
        if (field == null && !centreHere) return; // can't agree on a height across chunks without levelling
        int fy = field != null ? field.at(pz.x(), pz.z()) : ctx.terrain().ground(pz.x() - x0, pz.z() - z0);
        SplittableRandom r = ctx.random(0x5A1EL);
        // Irregular round paving
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int wx = x0 + lx, wz = z0 + lz;
                double dx = wx - pz.x(), dz = wz - pz.z();
                double a = Math.atan2(dz, dx);
                int bucket = (int) Math.floor((a + Math.PI) / (2 * Math.PI) * 12) % 12;
                double edge = R - 1 + 1.5 * Hash.unit(Hash.of(s.id(), 0xED6L, bucket));
                if (Math.hypot(dx, dz) > edge) continue;
                int y = field != null ? field.at(wx, wz) : ctx.terrain().ground(lx, lz);
                double x = r.nextDouble();
                Material m = switch (style) {
                    case VILLAGE -> x < 0.55 ? Material.DIRT_PATH : x < 0.8 ? Material.COARSE_DIRT : Material.GRAVEL;
                    case TOWN -> x < 0.6 ? Material.COBBLESTONE : x < 0.8 ? Material.MOSSY_COBBLESTONE : Material.ANDESITE;
                    case CITY -> x < 0.45 ? Material.COBBLESTONE : x < 0.8 ? Material.STONE_BRICKS
                            : x < 0.92 ? Material.MOSSY_COBBLESTONE : Material.CRACKED_STONE_BRICKS;
                };
                if (pal.preferFlatRoof) m = x < 0.6 ? Material.SMOOTH_SANDSTONE : Material.CUT_SANDSTONE;
                b.setRaw(lx, y, lz, m);
                for (int yy = y + 1; yy <= y + 3; yy++) b.setRaw(lx, yy, lz, Material.AIR);
            }
        }
        // Features in a frame centred on the square
        Frame f = Frame.of(pz.x() - R - x0, pz.z() - R - z0, pz.x() + R - x0, pz.z() + R - z0, BlockFace.NORTH);
        int c = R;
        boolean owner = centreHere;
        Runnable build = () -> {
            Plot p = new Plot(b, f, fy);
            if (style == Style.VILLAGE) Features.well(p, c - 2, c - 2, pal);
            else Features.fountain(p, c, c, pal);
            Features.noticeBoard(p, c, 2, pal);
            int q = Math.max(4, (int) (R * 0.6));
            Features.lamp(p, c - q, c - q, pal.fence);
            Features.lamp(p, c + q, c + q, pal.fence);
            Features.lamp(p, c - q, c + q, pal.fence);
            Features.lamp(p, c + q, c - q, pal.fence);
            if (style != Style.VILLAGE && R >= 9) {
                SplittableRandom rr = new SplittableRandom(s.id() ^ 0x57A1L);
                Features.stall(p, c - q - 1, c - 1, pal, rr);
                Features.stall(p, c + q - 1, c - 1, pal, rr);
                if (style == Style.CITY) Features.stall(p, c - 1, c + q - 1, pal, rr);
            } else if (style == Style.VILLAGE && R >= 7) {
                Features.smallTree(p, c + q, c - q + 1, pal, new SplittableRandom(s.id() ^ 0x7EEL));
            }
            p.anchor(AnchorRole.QUEST_GIVER, c, 1, c + 3, "market square");
            if (!b.ruined()) {
                // A bell is the villagers' meeting point: they gather in the square during the day.
                if (ctx.cfg.squareBell) {
                    p.set(c + 3, 0, 2, pal.stoneBlock);
                    p.set(c + 3, 1, 2, Blocks.facing(Material.BELL, p.f.back()));
                }
                int n = ctx.cfg.squareVillagers[io.github.willywonka125.SignolegisRPG.worldgen.config.GenConfig.styleIndex(style)];
                SplittableRandom vr = new SplittableRandom(s.id() ^ 0x5A11L);
                for (int i = 0; i < n; i++) {
                    double a = (i + vr.nextDouble() * 0.6) * 2 * Math.PI / Math.max(1, n);
                    double rad = R * (0.35 + 0.35 * vr.nextDouble());
                    int u = c + (int) Math.round(Math.cos(a) * rad), v = c + (int) Math.round(Math.sin(a) * rad);
                    spawnVillager(b, f.x(u, v), fy + 1, f.z(u, v), vr.nextDouble() < ctx.cfg.childVillagerChance);
                }
            }
        };
        recordedIf(ctx, owner, PoiKind.PLAZA, f, fy, 6, build);
    }

    // ------------------------------------------------------------------ castle

    private static void castle(ChunkCtx ctx, Build b, SettlementLayout.Castle c, SettlementField field, Palette.Climate clim) {
        int pad = 6;
        int x0 = ctx.baseX, z0 = ctx.baseZ;
        if (c.x1() + pad < x0 || c.x0() - pad > x0 + 15 || c.z1() + pad < z0 || c.z0() - pad > z0 + 15) return;
        int fy = field.at(c.centerX(), c.centerZ());
        int s = c.x1() - c.x0() + 1;
        Frame f = Frame.of(c.x0() - x0, c.z0() - z0, c.x1() - x0, c.z1() - z0, face(c.gateFacing()));
        Palette pal = new Palette(clim, Style.CITY, new SplittableRandom(Hash.of(c.x0(), c.z0(), 0xCA57L)));
        Plot.prepare(b, f, fy, 0, 0, s - 1, s - 1, 5, CastleBuilder.KEEP_TOP + 7, Material.STONE_BRICKS);
        boolean palace = c.palace();
        int[] door = CastleBuilder.keepDoor(s, palace);
        int dwx = x0 + f.x(door[0], door[1]), dwz = z0 + f.z(door[0], door[1]);
        boolean owner = dwx >> 4 == ctx.cx && dwz >> 4 == ctx.cz;
        boolean vil = ctx.cfg.villagerChance > 0;
        SplittableRandom r = new SplittableRandom(Hash.of(c.x0(), c.z0(), 0xC457L));
        Runnable build = () -> CastleBuilder.build(new Plot(b, f, fy), s, pal, vil, palace, r);
        if (owner) {
            int ax = f.x(0, 0), az = f.z(0, 0), bx = f.x(s - 1, s - 1), bz = f.z(s - 1, s - 1);
            ctx.rec.begin(palace ? PoiKind.PALACE : PoiKind.CASTLE, ctx.rec.settlementId, 0, palace ? "The Royal Palace" : "Castle",
                    new BlockPos(x0 + Math.min(ax, bx) - 4, fy, z0 + Math.min(az, bz) - 4),
                    new BlockPos(x0 + Math.max(ax, bx) + 4, fy + CastleBuilder.KEEP_TOP + 5, z0 + Math.max(az, bz) + 4),
                    new BlockPos(x0 + f.x(s / 2, -1), fy + 1, z0 + f.z(s / 2, -1)), fy);
            build.run();
            ctx.rec.end();
        } else {
            build.run();
        }
    }
}
