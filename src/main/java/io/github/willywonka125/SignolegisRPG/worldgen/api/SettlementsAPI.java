package io.github.willywonka125.SignolegisRPG.worldgen.api;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;

/**
 * Public API of SettlementsWorldGen. The full guide is {@code docs/API.md} in the project.
 *
 * <p>Get it with {@link #get()} (or Bukkit's ServicesManager) after SettlementsWorldGen has
 * loaded; add {@code depend: [SettlementsWorldGen]} or {@code softdepend} to your plugin.yml.
 *
 * <p>Two kinds of data:
 * <ul>
 *   <li><b>Planned</b> (settlements and their planned buildings, roads, dungeons, countryside sites,
 *       volcanoes, world trees): computed from the seed, available anywhere, including land nobody
 *       has explored yet. Cheap; safe from any thread.</li>
 *   <li><b>Generated</b> (points of interest: buildings, countryside sites, ruins, dungeon entrances,
 *       volcanoes and world trees, with their quest anchors and loot chests; which sites failed to
 *       build): recorded as chunks generate and saved per world. Listen to
 *       {@link io.github.willywonka125.SignolegisRPG.worldgen.api.event.PoiGeneratedEvent} to react as they appear.</li>
 * </ul>
 *
 * <p>Ids are stable for a world as long as its seed and layout settings don't change. Coordinates
 * are block coordinates. Methods return empty results for worlds that don't use this generator.
 */
public interface SettlementsAPI {

    /** The registered API, or null if SettlementsWorldGen isn't loaded. */
    static SettlementsAPI get() {
        return Bukkit.getServicesManager().load(SettlementsAPI.class);
    }

    /** True when the world uses the SettlementsWorldGen generator. */
    boolean isManagedWorld(World world);

    // ---------------------------------------------------------------- settlements (planned)

    /** The settlement whose outline contains this column. Includes cancelled ones (check {@link SettlementInfo#exists()}). */
    Optional<SettlementInfo> settlementAt(World world, int x, int z);

    /**
     * Settlement by id. Instant for ids this API has handed out since the server started; otherwise
     * it searches about 20,000 blocks around 0,0. Prefer {@link #settlement(World, long, int, int)}
     * with a remembered position.
     */
    Optional<SettlementInfo> settlement(World world, long settlementId);

    /**
     * Settlement by id, searching outward from a remembered position (e.g. its centre, saved with
     * the id) instead of from 0,0. Finds it at any distance from the origin if the hint is within a
     * few thousand blocks.
     */
    Optional<SettlementInfo> settlement(World world, long settlementId, int nearX, int nearZ);

    /** Settlements whose centre is within {@code radius} blocks. */
    List<SettlementInfo> settlementsNear(World world, int x, int z, int radius);

    /** Nearest settlement (by centre) accepted by the filter, searching up to ~64 regions out. */
    Optional<SettlementInfo> nearestSettlement(World world, int x, int z, Predicate<SettlementInfo> filter);

    /**
     * Makes sure a settlement's terrain survey has run (so its base height is known and it won't
     * turn out cancelled later), generating a few chunks if needed. Never blocks: the chunks
     * generate off the main thread, so this can take a few seconds. Completes on the main thread,
     * or fails with a {@link java.util.concurrent.TimeoutException} if the chunks take over 30 s.
     */
    CompletableFuture<SettlementInfo> ensureSurveyed(World world, long settlementId);

    /**
     * The buildings in a settlement's plan (plaza, castle, gatehouses and every lot), known before it
     * generates. A planned building can still be skipped where the ground turns out unsuitable, so
     * treat these as likely, not certain; {@link #pois} lists what was actually built.
     */
    List<PlannedBuilding> plannedBuildings(World world, long settlementId);

    /** The kinds in {@link #plannedBuildings} (same caveat: likely, not certain). */
    default Set<PoiKind> plannedBuildingKinds(World world, long settlementId) {
        return plannedBuildings(world, settlementId).stream().map(PlannedBuilding::kind)
                .collect(Collectors.toUnmodifiableSet());
    }

    // ---------------------------------------------------------------- generated structures

    /** All generated points of interest of a settlement (grows as more of it generates). */
    List<PoiInfo> pois(World world, long settlementId);

    /** Generated points of interest whose entrance is within {@code radius} blocks. */
    List<PoiInfo> poisNear(World world, int x, int y, int z, int radius);

    Optional<PoiInfo> poi(World world, long poiId);

    /** Quest anchors within {@code radius} blocks, optionally filtered by role (null = all). */
    List<AnchorInfo> anchorsNear(World world, int x, int y, int z, int radius, AnchorRole role);

    /** Loot chests within {@code radius} blocks: generated building chests plus planned dungeon and volcano chests. */
    List<LootChestInfo> lootChestsNear(World world, int x, int y, int z, int radius);

    // ---------------------------------------------------------------- dungeons (planned)

    Optional<DungeonInfo> dungeonAt(World world, int x, int y, int z);

    /** Dungeon by id; for unseen ids searches about 15,000 blocks around 0,0 (see the overload). */
    Optional<DungeonInfo> dungeon(World world, long dungeonId);

    /** Dungeon by id, searching outward from a remembered position instead of from 0,0. */
    Optional<DungeonInfo> dungeon(World world, long dungeonId, int nearX, int nearZ);

    /** Dungeons whose centre is within {@code radius} blocks (horizontal distance). */
    List<DungeonInfo> dungeonsNear(World world, int x, int z, int radius);

    Optional<DungeonInfo> nearestDungeon(World world, int x, int z, Predicate<DungeonInfo> filter);

    // ---------------------------------------------------------------- countryside (planned)

    /** Countryside sites whose centre is within {@code radius} blocks. */
    List<CountrysideInfo> countrysideNear(World world, int x, int z, int radius);

    /** Nearest countryside site accepted by the filter (e.g. {@code s -> s.type().equals("inn")}). */
    Optional<CountrysideInfo> nearestCountryside(World world, int x, int z, Predicate<CountrysideInfo> filter);

    /**
     * Generated points of interest of a countryside site, volcano or world tree (empty until
     * generated, or if it couldn't be built).
     */
    List<PoiInfo> poisOfSite(World world, long siteId);

    /**
     * Whether a countryside site (or volcano / world tree) is built, failed to build, or not
     * generated yet. Failures are recorded from v0.10.0 on.
     */
    SiteState siteState(World world, long siteId);

    /**
     * The built countryside site the column is on: inside the horizontal footprint of one of its
     * points of interest (buildings, fields, camp), or within 4 blocks of it. The same rule as
     * {@link io.github.willywonka125.SignolegisRPG.worldgen.api.event.SiteEnterEvent}.
     */
    Optional<CountrysideInfo> siteAt(World world, int x, int z);

    // ---------------------------------------------------------------- volcanoes (planned)

    /** The volcano whose cone or ash ring contains this column. */
    Optional<VolcanoInfo> volcanoAt(World world, int x, int z);

    /** Volcanoes whose crater is within {@code radius} blocks. */
    List<VolcanoInfo> volcanoesNear(World world, int x, int z, int radius);

    /** Nearest volcano accepted by the filter, searching up to {@code maxBlocks} away. */
    Optional<VolcanoInfo> nearestVolcano(World world, int x, int z, int maxBlocks, Predicate<VolcanoInfo> filter);

    // ---------------------------------------------------------------- world trees (planned)

    /** The world tree whose canopy covers this column. */
    Optional<WorldTreeInfo> worldTreeAt(World world, int x, int z);

    /** World trees whose trunk is within {@code radius} blocks, nearest first. */
    List<WorldTreeInfo> worldTreesNear(World world, int x, int z, int radius);

    /** Nearest world tree accepted by the filter, searching up to {@code maxBlocks} away. */
    Optional<WorldTreeInfo> nearestWorldTree(World world, int x, int z, int maxBlocks, Predicate<WorldTreeInfo> filter);

    default Optional<WorldTreeInfo> nearestWorldTree(World world, int x, int z, int maxBlocks) {
        return nearestWorldTree(world, x, z, maxBlocks, t -> true);
    }

    // ---------------------------------------------------------------- roads (planned)

    List<RoadInfo> roadsNear(World world, int x, int z, int radius);

    /** Roads that start or end at this settlement. */
    List<RoadInfo> roadsOf(World world, long settlementId);

    // ---------------------------------------------------------------- hooks

    /**
     * Register a loot table override consulted for every chest generated from now on. Resolvers run
     * in registration order; the first non-null answer wins. See {@link LootResolver} for threading.
     */
    void registerLootResolver(Plugin owner, LootResolver resolver);

    /** Remove all resolvers registered by a plugin (also done automatically when it disables). */
    void unregisterLootResolvers(Plugin owner);
}
