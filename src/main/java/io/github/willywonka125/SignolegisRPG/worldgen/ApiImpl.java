package io.github.willywonka125.SignolegisRPG.worldgen;

import io.github.willywonka125.SignolegisRPG.worldgen.api.AnchorInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.AnchorRole;
import io.github.willywonka125.SignolegisRPG.worldgen.api.BlockPos;
import io.github.willywonka125.SignolegisRPG.worldgen.api.CountrysideInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.CountrysidePlanner;
import io.github.willywonka125.SignolegisRPG.worldgen.api.DungeonInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.LootChestInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.LootContext;
import io.github.willywonka125.SignolegisRPG.worldgen.api.LootResolver;
import io.github.willywonka125.SignolegisRPG.worldgen.api.PlannedBuilding;
import io.github.willywonka125.SignolegisRPG.worldgen.api.PoiInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.PoiKind;
import io.github.willywonka125.SignolegisRPG.worldgen.api.SiteState;
import io.github.willywonka125.SignolegisRPG.worldgen.api.WorldTreeInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.WorldTree;
import io.github.willywonka125.SignolegisRPG.worldgen.api.RoadInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.SettlementInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.SettlementInfo.SettlementStyle;
import io.github.willywonka125.SignolegisRPG.worldgen.api.SettlementInfo.SurveyState;
import io.github.willywonka125.SignolegisRPG.worldgen.api.SettlementsAPI;
import io.github.willywonka125.SignolegisRPG.worldgen.api.VolcanoInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.ChunkCtx;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Volcano;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.VolcanoPlanner;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.SettlementChunkGenerator;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Dungeon;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.DungeonPlanner;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Names;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Road;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Settlement;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.SettlementPlanner;
import io.github.willywonka125.SignolegisRPG.worldgen.survey.HeightStore;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.loot.LootTables;
import org.bukkit.plugin.Plugin;

/** Implementation of the public API on top of the planners and stores. */
final class ApiImpl implements SettlementsAPI, ChunkCtx.LootHook {

    private record Resolver(Plugin owner, LootResolver resolver) {}

    private final WorldGen plugin;
    private final List<Resolver> resolvers = new CopyOnWriteArrayList<>();
    /** Lookups of settlements by id: id -> region key (filled as settlements are converted). */
    private final Map<Long, int[]> settlementRegions = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<Long, int[]> dungeonRegions = new java.util.concurrent.ConcurrentHashMap<>();
    private volatile boolean resolverWarned;

    ApiImpl(WorldGen plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean isManagedWorld(World world) {
        return SettlementChunkGenerator.isOurs(world);
    }

    private SettlementPlanner planner(World w) {
        return plugin.planner(w.getSeed());
    }

    private DungeonPlanner dungeons(World w) {
        return plugin.dungeons(w.getSeed());
    }

    // ---------------------------------------------------------------- conversion

    SettlementInfo info(World w, Settlement s) {
        settlementRegions.put(s.id(), new int[]{s.regionX(), s.regionZ()});
        int r = s.radius();
        SurveyState state;
        OptionalInt base = OptionalInt.empty();
        if (!plugin.genConfig().flatten) {
            state = SurveyState.SURVEYED;
        } else {
            int h = plugin.store(w).height(s.id());
            if (h == HeightStore.UNKNOWN) state = SurveyState.PLANNED;
            else if (h == HeightStore.CANCELLED) state = SurveyState.CANCELLED;
            else {
                state = SurveyState.SURVEYED;
                base = OptionalInt.of(h);
            }
        }
        SettlementStyle style = SettlementStyle.valueOf(s.type().style().name());
        return new SettlementInfo(s.id(), planner(w).name(s), s.type().name(),
                style, s.type().ruined(), w.getUID(), s.centerBlockX(), s.centerBlockZ(), r,
                (s.centerCX() - r) * 16, (s.centerCZ() - r) * 16, (s.centerCX() + r) * 16 + 15, (s.centerCZ() + r) * 16 + 15,
                state, base);
    }

    DungeonInfo info(World w, Dungeon d) {
        dungeonRegions.put(d.id(), new int[]{d.regionX(), d.regionZ()});
        List<DungeonInfo.Room> rooms = new ArrayList<>(d.cells().size());
        List<LootChestInfo> chests = new ArrayList<>();
        List<DungeonInfo.Spawner> spawners = new ArrayList<>();
        BlockPos boss = null;
        int fy = d.floorY();
        for (Dungeon.Cell c : d.cells()) {
            int x0 = d.cellMinX(c), z0 = d.cellMinZ(c);
            rooms.add(new DungeonInfo.Room(c.type().name(), new BlockPos(x0, fy - 1, z0),
                    new BlockPos(x0 + 7, fy + d.height(c.type()), z0 + 7)));
            for (Dungeon.Feature f : c.features()) {
                BlockPos p = new BlockPos(x0 + f.x(), fy + f.y(), z0 + f.z());
                switch (f.type()) {
                    case CHEST -> chests.add(new LootChestInfo(p, lootKey(f.data()), 0, d.id()));
                    case SPAWNER -> spawners.add(new DungeonInfo.Spawner(p, f.data()));
                    case BOSS_SPAWN -> boss = p;
                }
            }
        }
        Dungeon.Cell e = d.cells().get(d.entrance());
        BlockPos entranceRoom = new BlockPos(d.cellMinX(e) + 6, fy, d.cellMinZ(e) + 6);
        if (boss == null) boss = entranceRoom;
        return new DungeonInfo(d.id(), d.name(), d.theme().name(), d.tier(), w.getUID(),
                new BlockPos(d.minX(), d.minY(), d.minZ()), new BlockPos(d.maxX(), d.maxY(), d.maxZ()),
                entranceRoom, d.surfaceEntrance(), boss, List.copyOf(rooms), List.copyOf(chests), List.copyOf(spawners));
    }

    private static String lootKey(String enumName) {
        try {
            return LootTables.valueOf(enumName).getKey().toString();
        } catch (IllegalArgumentException e) {
            return "minecraft:chests/simple_dungeon";
        }
    }

    private static RoadInfo info(Road r) {
        List<RoadInfo.Point> pts = new ArrayList<>(r.xs().length);
        for (int i = 0; i < r.xs().length; i++) pts.add(new RoadInfo.Point(r.xs()[i], r.zs()[i]));
        return new RoadInfo(r.fromId(), r.toId(), List.copyOf(pts), r.cumLen()[r.cumLen().length - 1]);
    }

    // ---------------------------------------------------------------- settlements

    @Override
    public Optional<SettlementInfo> settlementAt(World w, int x, int z) {
        if (!isManagedWorld(w)) return Optional.empty();
        Settlement s = planner(w).settlementContaining(x >> 4, z >> 4);
        return s == null ? Optional.empty() : Optional.of(info(w, s));
    }

    @Override
    public Optional<SettlementInfo> settlement(World w, long id) {
        if (!isManagedWorld(w)) return Optional.empty();
        int[] reg = settlementRegions.get(id);
        if (reg != null) {
            Settlement s = planner(w).settlementInRegion(reg[0], reg[1]);
            if (s != null && s.id() == id) return Optional.of(info(w, s));
        }
        // Unknown id: scan outwards from the origin (ids handed out by this API are always cached above).
        return scanSettlement(w, id, 0, 0, 32);
    }

    @Override
    public Optional<SettlementInfo> settlement(World w, long id, int nearX, int nearZ) {
        if (!isManagedWorld(w)) return Optional.empty();
        int[] reg = settlementRegions.get(id);
        if (reg != null) {
            Settlement s = planner(w).settlementInRegion(reg[0], reg[1]);
            if (s != null && s.id() == id) return Optional.of(info(w, s));
        }
        int R = plugin.genConfig().regionSize * 16;
        return scanSettlement(w, id, Math.floorDiv(nearX, R), Math.floorDiv(nearZ, R), 8);
    }

    private Optional<SettlementInfo> scanSettlement(World w, long id, int rx0, int rz0, int rings) {
        for (int ring = 0; ring <= rings; ring++) {
            for (int rx = rx0 - ring; rx <= rx0 + ring; rx++) {
                for (int rz = rz0 - ring; rz <= rz0 + ring; rz++) {
                    if (Math.max(Math.abs(rx - rx0), Math.abs(rz - rz0)) != ring) continue;
                    Settlement s = planner(w).settlementInRegion(rx, rz);
                    if (s != null && s.id() == id) return Optional.of(info(w, s));
                }
            }
        }
        return Optional.empty();
    }

    @Override
    public List<SettlementInfo> settlementsNear(World w, int x, int z, int radius) {
        if (!isManagedWorld(w)) return List.of();
        int R = plugin.genConfig().regionSize * 16;
        List<SettlementInfo> out = new ArrayList<>();
        for (int rx = Math.floorDiv(x - radius, R); rx <= Math.floorDiv(x + radius, R); rx++) {
            for (int rz = Math.floorDiv(z - radius, R); rz <= Math.floorDiv(z + radius, R); rz++) {
                Settlement s = planner(w).settlementInRegion(rx, rz);
                if (s != null && Math.hypot(s.centerBlockX() - x, s.centerBlockZ() - z) <= radius) out.add(info(w, s));
            }
        }
        out.sort(Comparator.comparingDouble(s -> Math.hypot(s.centerX() - x, s.centerZ() - z)));
        return out;
    }

    @Override
    public Optional<SettlementInfo> nearestSettlement(World w, int x, int z, Predicate<SettlementInfo> filter) {
        if (!isManagedWorld(w)) return Optional.empty();
        Settlement s = planner(w).nearest(x, z, null, 64, c -> filter.test(info(w, c)));
        return s == null ? Optional.empty() : Optional.of(info(w, s));
    }

    @Override
    public CompletableFuture<SettlementInfo> ensureSurveyed(World w, long id) {
        CompletableFuture<SettlementInfo> f = new CompletableFuture<>();
        Runnable task = () -> {
            try {
                Optional<SettlementInfo> si = settlement(w, id);
                if (si.isEmpty()) {
                    f.completeExceptionally(new IllegalArgumentException("Unknown settlement " + id));
                    return;
                }
                int[] reg = settlementRegions.get(id);
                Settlement s = planner(w).settlementInRegion(reg[0], reg[1]);
                if (!plugin.genConfig().flatten) {
                    f.complete(info(w, s));
                    return;
                }
                plugin.surveys().surveyAsync(w, s, h -> {
                    if (h == io.github.willywonka125.SignolegisRPG.worldgen.survey.HeightStore.UNKNOWN) {
                        f.completeExceptionally(new java.util.concurrent.TimeoutException(
                                "Survey of settlement " + id + " timed out waiting for chunks to generate"));
                    } else {
                        f.complete(info(w, s));
                    }
                });
            } catch (RuntimeException e) {
                f.completeExceptionally(e);
            }
        };
        if (Bukkit.isPrimaryThread()) task.run();
        else Bukkit.getScheduler().runTask(plugin.owner(), task);
        return f;
    }

    // ---------------------------------------------------------------- generated

    @Override
    public List<PoiInfo> pois(World w, long settlementId) {
        return isManagedWorld(w) ? plugin.pois(w).forSettlement(settlementId) : List.of();
    }

    @Override
    public List<PoiInfo> poisNear(World w, int x, int y, int z, int radius) {
        return isManagedWorld(w) ? plugin.pois(w).near(x, y, z, radius) : List.of();
    }

    @Override
    public Optional<PoiInfo> poi(World w, long poiId) {
        return isManagedWorld(w) ? Optional.ofNullable(plugin.pois(w).get(poiId)) : Optional.empty();
    }

    @Override
    public List<AnchorInfo> anchorsNear(World w, int x, int y, int z, int radius, AnchorRole role) {
        if (!isManagedWorld(w)) return List.of();
        long r2 = (long) radius * radius;
        List<AnchorInfo> out = new ArrayList<>();
        for (PoiInfo p : plugin.pois(w).near(x, y, z, radius + 48)) {
            for (AnchorInfo a : p.anchors()) {
                if ((role == null || a.role() == role) && a.pos().distanceSquared(x, y, z) <= r2) out.add(a);
            }
        }
        if (role == null || role == AnchorRole.BOSS_SPAWN) {
            for (DungeonInfo d : dungeonsNear(w, x, z, radius + 64)) {
                if (d.bossSpawn().distanceSquared(x, y, z) <= r2) {
                    out.add(new AnchorInfo(AnchorRole.BOSS_SPAWN, d.bossSpawn(), "boss dais", 0));
                }
            }
        }
        // Planned volcano anchors, unless the volcano's POI (which carries them too) was already listed.
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (AnchorInfo a : out) seen.add(a.role() + "@" + a.pos());
        for (VolcanoInfo v : volcanoesNear(w, x, z, radius + 200)) {
            // Same hints as the volcano's point of interest.
            List<AnchorInfo> planned = List.of(new AnchorInfo(AnchorRole.BOSS_SPAWN, v.bossSpawn(), "magma chamber", 0),
                    new AnchorInfo(AnchorRole.QUEST_GIVER, v.shrine(), "rim shrine", 0));
            for (AnchorInfo a : planned) {
                if ((role == null || a.role() == role) && a.pos().distanceSquared(x, y, z) <= r2
                        && seen.add(a.role() + "@" + a.pos())) out.add(a);
            }
        }
        out.sort(Comparator.comparingDouble(a -> a.pos().distanceSquared(x, y, z)));
        return out;
    }

    @Override
    public List<LootChestInfo> lootChestsNear(World w, int x, int y, int z, int radius) {
        if (!isManagedWorld(w)) return List.of();
        long r2 = (long) radius * radius;
        List<LootChestInfo> out = new ArrayList<>();
        for (PoiInfo p : plugin.pois(w).near(x, y, z, radius + 48)) {
            for (LootChestInfo c : p.chests()) if (c.pos().distanceSquared(x, y, z) <= r2) out.add(c);
        }
        for (DungeonInfo d : dungeonsNear(w, x, z, radius + 64)) {
            for (LootChestInfo c : d.chests()) if (c.pos().distanceSquared(x, y, z) <= r2) out.add(c);
        }
        java.util.Set<BlockPos> have = new java.util.HashSet<>();
        for (LootChestInfo c : out) have.add(c.pos());
        for (VolcanoInfo v : volcanoesNear(w, x, z, radius + 200)) {
            for (LootChestInfo c : v.chests()) {
                if (c.pos().distanceSquared(x, y, z) <= r2 && have.add(c.pos())) out.add(c);
            }
        }
        out.sort(Comparator.comparingDouble(c -> c.pos().distanceSquared(x, y, z)));
        return out;
    }

    // ---------------------------------------------------------------- dungeons

    @Override
    public Optional<DungeonInfo> dungeonAt(World w, int x, int y, int z) {
        if (!isManagedWorld(w)) return Optional.empty();
        Dungeon d = dungeons(w).dungeonAt(x, y, z);
        return d == null ? Optional.empty() : Optional.of(info(w, d));
    }

    @Override
    public Optional<DungeonInfo> dungeon(World w, long id) {
        if (!isManagedWorld(w)) return Optional.empty();
        int[] reg = dungeonRegions.get(id);
        if (reg != null) {
            Dungeon d = dungeons(w).dungeonInRegion(reg[0], reg[1]);
            if (d != null && d.id() == id) return Optional.of(info(w, d));
        }
        return scanDungeon(w, id, 0, 0, 48);
    }

    @Override
    public Optional<DungeonInfo> dungeon(World w, long id, int nearX, int nearZ) {
        if (!isManagedWorld(w)) return Optional.empty();
        int[] reg = dungeonRegions.get(id);
        if (reg != null) {
            Dungeon d = dungeons(w).dungeonInRegion(reg[0], reg[1]);
            if (d != null && d.id() == id) return Optional.of(info(w, d));
        }
        int R = plugin.genConfig().dungeonRegion * 16;
        return scanDungeon(w, id, Math.floorDiv(nearX, R), Math.floorDiv(nearZ, R), 8);
    }

    private Optional<DungeonInfo> scanDungeon(World w, long id, int rx0, int rz0, int rings) {
        for (int ring = 0; ring <= rings; ring++) {
            for (int rx = rx0 - ring; rx <= rx0 + ring; rx++) {
                for (int rz = rz0 - ring; rz <= rz0 + ring; rz++) {
                    if (Math.max(Math.abs(rx - rx0), Math.abs(rz - rz0)) != ring) continue;
                    Dungeon d = dungeons(w).dungeonInRegion(rx, rz);
                    if (d != null && d.id() == id) return Optional.of(info(w, d));
                }
            }
        }
        return Optional.empty();
    }

    @Override
    public List<DungeonInfo> dungeonsNear(World w, int x, int z, int radius) {
        if (!isManagedWorld(w)) return List.of();
        List<DungeonInfo> out = new ArrayList<>();
        for (Dungeon d : dungeons(w).dungeonsWithin(x, z, radius)) out.add(info(w, d));
        out.sort(Comparator.comparingDouble(d -> Math.hypot(d.min().x() - x, d.min().z() - z)));
        return out;
    }

    @Override
    public Optional<DungeonInfo> nearestDungeon(World w, int x, int z, Predicate<DungeonInfo> filter) {
        if (!isManagedWorld(w)) return Optional.empty();
        Dungeon d = dungeons(w).nearest(x, z, 64, c -> filter.test(info(w, c)));
        return d == null ? Optional.empty() : Optional.of(info(w, d));
    }

    // ---------------------------------------------------------------- countryside

    CountrysideInfo info(World w, CountrysidePlanner.Site s) {
        return new CountrysideInfo(s.id(), s.type(), s.name(), w.getUID(), s.centerX(), s.centerZ());
    }

    @Override
    public List<CountrysideInfo> countrysideNear(World w, int x, int z, int radius) {
        if (!isManagedWorld(w)) return List.of();
        List<CountrysideInfo> out = new ArrayList<>();
        for (CountrysidePlanner.Site s : plugin.countryside(w.getSeed()).sitesNear(x, z, radius)) out.add(info(w, s));
        out.sort(Comparator.comparingDouble(s -> Math.hypot(s.centerX() - x, s.centerZ() - z)));
        return out;
    }

    @Override
    public Optional<CountrysideInfo> nearestCountryside(World w, int x, int z, Predicate<CountrysideInfo> filter) {
        if (!isManagedWorld(w)) return Optional.empty();
        CountrysidePlanner.Site s = plugin.countryside(w.getSeed()).nearest(x, z, null, 20000, c -> filter.test(info(w, c)));
        return s == null ? Optional.empty() : Optional.of(info(w, s));
    }

    @Override
    public List<PoiInfo> poisOfSite(World w, long siteId) {
        return isManagedWorld(w) ? plugin.pois(w).forSite(siteId) : List.of();
    }

    // ---------------------------------------------------------------- volcanoes

    VolcanoInfo info(World w, Volcano v) {
        List<BlockPos> mouths = new ArrayList<>();
        for (Volcano.Tube t : v.tubes()) mouths.add(new BlockPos(t.mouthX(), t.mouthFloor(), t.mouthZ()));
        List<LootChestInfo> chests = new ArrayList<>();
        List<DungeonInfo.Spawner> spawners = new ArrayList<>();
        for (Volcano.Feature f : v.features()) {
            BlockPos p = new BlockPos(f.x(), f.y(), f.z());
            if (f.type() == Volcano.FeatureType.CHEST) chests.add(new LootChestInfo(p, lootKey(f.data()), 0, 0));
            else spawners.add(new DungeonInfo.Spawner(p, f.data()));
        }
        return new VolcanoInfo(v.id(), v.name(), w.getUID(), new BlockPos(v.x(), v.peakY(), v.z()), v.radius(), v.lavaY(),
                v.tier(), new BlockPos(v.shrineX() + v.shrineOutX(), v.shrineFloorY() + 1, v.shrineZ() + v.shrineOutZ()),
                List.copyOf(mouths), new BlockPos(v.x(), v.bossY(), v.z()), List.copyOf(chests), List.copyOf(spawners));
    }

    private VolcanoPlanner volcanoes(World w) {
        return planner(w).volcanoes();
    }

    @Override
    public Optional<VolcanoInfo> volcanoAt(World w, int x, int z) {
        if (!isManagedWorld(w)) return Optional.empty();
        Volcano v = volcanoes(w).at(x, z);
        return v == null ? Optional.empty() : Optional.of(info(w, v));
    }

    @Override
    public List<VolcanoInfo> volcanoesNear(World w, int x, int z, int radius) {
        if (!isManagedWorld(w)) return List.of();
        List<VolcanoInfo> out = new ArrayList<>();
        for (Volcano v : volcanoes(w).within(x, z, radius)) out.add(info(w, v));
        out.sort(Comparator.comparingDouble(v -> v.distance(x, z)));
        return out;
    }

    @Override
    public Optional<VolcanoInfo> nearestVolcano(World w, int x, int z, int maxBlocks, Predicate<VolcanoInfo> filter) {
        if (!isManagedWorld(w)) return Optional.empty();
        Volcano v = volcanoes(w).nearest(x, z, maxBlocks, c -> filter.test(info(w, c)));
        return v == null ? Optional.empty() : Optional.of(info(w, v));
    }

    // ---------------------------------------------------------------- roads

    @Override
    public List<RoadInfo> roadsNear(World w, int x, int z, int radius) {
        if (!isManagedWorld(w)) return List.of();
        int R = plugin.genConfig().regionSize * 16;
        Map<String, RoadInfo> out = new HashMap<>();
        int gap = plugin.genConfig().roadMaxRegionGap + 1;
        for (int rx = Math.floorDiv(x - radius, R) - gap; rx <= Math.floorDiv(x + radius, R); rx++) {
            for (int rz = Math.floorDiv(z - radius, R) - gap; rz <= Math.floorDiv(z + radius, R); rz++) {
                for (Road r : planner(w).roadsFrom(rx, rz)) {
                    if (r.intersects(x - radius, z - radius, x + radius, z + radius, 0) && roadExists(w, r)) {
                        out.putIfAbsent(r.fromId() + ":" + r.toId(), info(r));
                    }
                }
            }
        }
        return List.copyOf(out.values());
    }

    @Override
    public List<RoadInfo> roadsOf(World w, long settlementId) {
        Optional<SettlementInfo> s = settlement(w, settlementId);
        if (s.isEmpty()) return List.of();
        int reach = plugin.genConfig().regionSize * 16 * (plugin.genConfig().roadMaxRegionGap + 1);
        return roadsNear(w, s.get().centerX(), s.get().centerZ(), reach).stream()
                .filter(r -> r.fromSettlementId() == settlementId || r.toSettlementId() == settlementId)
                .toList();
    }

    private boolean roadExists(World w, Road r) {
        if (!plugin.genConfig().flatten) return true;
        HeightStore store = plugin.store(w);
        return store.height(r.fromId()) != HeightStore.CANCELLED && store.height(r.toId()) != HeightStore.CANCELLED;
    }

    // ---------------------------------------------------------------- site state

    @Override
    public SiteState siteState(World w, long siteId) {
        if (!isManagedWorld(w)) return SiteState.PLANNED;
        if (!plugin.pois(w).forSite(siteId).isEmpty()) return SiteState.BUILT;
        return plugin.sites(w).failed(siteId) ? SiteState.FAILED : SiteState.PLANNED;
    }

    /** How far around a site's buildings still counts as being on the site. */
    static final int SITE_MARGIN = 4;

    @Override
    public Optional<CountrysideInfo> siteAt(World w, int x, int z) {
        if (!isManagedWorld(w)) return Optional.empty();
        CountrysideInfo best = null;
        // Sites live in one chunk; farmstead fields reach a few chunks further.
        for (CountrysidePlanner.Site s : plugin.countryside(w.getSeed()).sitesNear(x, z, 96)) {
            for (PoiInfo p : plugin.pois(w).forSite(s.id())) {
                if (x >= p.min().x() - SITE_MARGIN && x <= p.max().x() + SITE_MARGIN
                        && z >= p.min().z() - SITE_MARGIN && z <= p.max().z() + SITE_MARGIN) {
                    best = info(w, s);
                    break;
                }
            }
            if (best != null) break;
        }
        return Optional.ofNullable(best);
    }

    // ---------------------------------------------------------------- world trees

    WorldTreeInfo info(World w, WorldTree t) {
        PoiInfo poi = null;
        for (PoiInfo p : plugin.pois(w).forSite(t.id())) if (p.kind() == PoiKind.WORLD_TREE) poi = p;
        // The floor is the ground at the trunk centre, known once generated; before that, a sea-level guess.
        int floorY = poi != null ? poi.floorY() : plugin.genConfig().seaLevel;
        double fx = Math.cos(t.facing()), fz = Math.sin(t.facing());
        double cx = t.x() + 0.5, cz = t.z() + 0.5;
        int balconyY = floorY + t.hollow() - 1;
        double outer = t.radiusAt(balconyY);
        BlockPos entrance = new BlockPos((int) Math.floor(cx + fx * (t.radius() + 6)), floorY + 1, (int) Math.floor(cz + fz * (t.radius() + 6)));
        BlockPos heart = new BlockPos((int) Math.floor(cx + fx * 2.5), floorY + 1, (int) Math.floor(cz + fz * 2.5));
        BlockPos keeper = new BlockPos((int) Math.floor(cx - fx * 2.5), floorY + 1, (int) Math.floor(cz - fz * 2.5));
        BlockPos balcony = new BlockPos((int) Math.floor(cx + fx * (outer + 2)), balconyY + 1, (int) Math.floor(cz + fz * (outer + 2)));
        return new WorldTreeInfo(t.id(), t.name(), w.getUID(), new BlockPos(t.x(), floorY + 1, t.z()), t.radius(), t.zone(),
                t.topY(), poi != null, entrance, heart, keeper, balcony);
    }

    @Override
    public Optional<WorldTreeInfo> worldTreeAt(World w, int x, int z) {
        if (!isManagedWorld(w)) return Optional.empty();
        WorldTree t = planner(w).worldTrees().at(x, z);
        return t == null ? Optional.empty() : Optional.of(info(w, t));
    }

    @Override
    public List<WorldTreeInfo> worldTreesNear(World w, int x, int z, int radius) {
        if (!isManagedWorld(w)) return List.of();
        List<WorldTreeInfo> out = new ArrayList<>();
        for (WorldTree t : planner(w).worldTrees().within(x, z, radius)) out.add(info(w, t));
        return out;
    }

    @Override
    public Optional<WorldTreeInfo> nearestWorldTree(World w, int x, int z, int maxBlocks, Predicate<WorldTreeInfo> filter) {
        if (!isManagedWorld(w)) return Optional.empty();
        WorldTree t = planner(w).worldTrees().nearest(x, z, maxBlocks, c -> filter.test(info(w, c)));
        return t == null ? Optional.empty() : Optional.of(info(w, t));
    }

    // ---------------------------------------------------------------- planned buildings

    @Override
    public List<PlannedBuilding> plannedBuildings(World w, long settlementId) {
        if (!isManagedWorld(w)) return List.of();
        int[] reg = settlementRegions.get(settlementId);
        Settlement s = reg == null ? null : planner(w).settlementInRegion(reg[0], reg[1]);
        if (s == null || s.id() != settlementId) {
            Optional<SettlementInfo> si = settlement(w, settlementId);
            if (si.isEmpty()) return List.of();
            reg = settlementRegions.get(settlementId);
            s = planner(w).settlementInRegion(reg[0], reg[1]);
        }
        if (s == null) return List.of();
        io.github.willywonka125.SignolegisRPG.worldgen.plan.SettlementLayout layout = planner(w).layout(s);
        List<PlannedBuilding> out = new ArrayList<>();
        if (layout.plaza != null) out.add(new PlannedBuilding(PoiKind.PLAZA, layout.plaza.x(), layout.plaza.z()));
        if (layout.castle != null) {
            boolean palace = layout.castle.palace();
            out.add(new PlannedBuilding(palace ? PoiKind.PALACE : PoiKind.CASTLE, layout.castle.centerX(), layout.castle.centerZ(),
                    palace ? "The Royal Palace" : "Castle", ""));
        }
        java.util.Set<Long> docks = io.github.willywonka125.SignolegisRPG.worldgen.plan.Docks.active(layout,
                plugin.store(w).water(s.id()));
        for (var g : layout.gates) out.add(new PlannedBuilding(PoiKind.GATEHOUSE, (int) Math.floor(g.x()), (int) Math.floor(g.z())));
        for (var lot : layout.lots) {
            int[] door = lot.doorstep();
            var built = io.github.willywonka125.SignolegisRPG.worldgen.gen.SettlementRenderer.built(lot, docks);
            PoiKind kind = io.github.willywonka125.SignolegisRPG.worldgen.gen.SettlementRenderer.poiKind(built.prog());
            var feature = io.github.willywonka125.SignolegisRPG.worldgen.plan.BuildingNames.feature(built);
            out.add(new PlannedBuilding(kind, door[0], door[1],
                    io.github.willywonka125.SignolegisRPG.worldgen.plan.BuildingNames.name(built), feature == null ? "" : feature.text()));
        }
        return out;
    }

    // ---------------------------------------------------------------- loot hook

    @Override
    public void registerLootResolver(Plugin owner, LootResolver resolver) {
        resolvers.add(new Resolver(owner, resolver));
    }

    @Override
    public void unregisterLootResolvers(Plugin owner) {
        resolvers.removeIf(r -> r.owner() == owner);
    }

    /** Called on generation threads. */
    @Override
    public NamespacedKey resolve(LootContext context) {
        for (Resolver r : resolvers) {
            try {
                NamespacedKey k = r.resolver().resolve(context);
                if (k != null) return k;
            } catch (Throwable t) {
                if (!resolverWarned) {
                    resolverWarned = true;
                    plugin.getLogger().log(Level.WARNING, "Loot resolver from " + r.owner().getName()
                            + " threw (further errors hidden)", t);
                }
            }
        }
        return null;
    }

    boolean hasResolvers() {
        return !resolvers.isEmpty();
    }
}
