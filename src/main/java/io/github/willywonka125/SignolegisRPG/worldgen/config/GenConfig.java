package io.github.willywonka125.SignolegisRPG.worldgen.config;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;
import org.bukkit.configuration.ConfigurationSection;

/** Immutable snapshot of config.yml. A new instance is created on every reload. */
public final class GenConfig {

    public final int seaLevel;

    // layout
    public final int regionSize;
    public final double settlementChance;
    public final int edgeMargin;
    public final long layoutSalt;
    public final List<SettlementType> types;
    public final int totalWeight;
    /** Capitols: one per direction in each zone ring but the first and last (see CapitolPlanner). */
    public final boolean capitolsEnabled;
    public final SettlementType capitolType;
    /** Capitols tolerate more water on their site than other settlements (coastal capitals). */
    public final double capitolMaxWater;
    /** Zone ring starts (blocks from 0,0), from the main config's progression.zones; empty = no zones. */
    public final double[] zoneFrom;

    // streets
    public final int mainStreetWidth;
    public final int sideStreetWidth;
    public final boolean streetLamps;
    public final boolean cityCastle;
    public final boolean townWalls;
    public final double townPalisadeChance;

    // roads between settlements
    public final boolean roadsEnabled;
    public final int roadWidth;
    public final int roadMaxRegionGap;
    public final double roadWiggle;
    public final boolean roadsToRuins;
    public final boolean roadsAvoidOcean;
    /** Smooth road gradients with cuttings and embankments where the ground is steep. */
    public final boolean roadGrading;
    /** Tunnel through hills where a road would otherwise be cut deep into them. */
    public final boolean roadTunnels;

    // greenery inside settlements
    public final boolean greeneryEnabled;
    public final double greeneryTrees;
    public final double greeneryShrubs;
    public final double greeneryBigTrees;

    // villagers
    /** Chance that a home gets a villager, per style (village, town, city). */
    public final double[] homeVillagerChance;
    /** Chance of a second villager waiting at the door, per style. */
    public final double[] doorVillagerChance;
    /** Blocks of street per villager out walking (0 = none), per style. */
    public final int[] streetVillagerSpacing;
    /** Villagers around the market square, per style. */
    public final int[] squareVillagers;
    public final double childVillagerChance;
    /** A bell in the market square: villagers gather there during the day. */
    public final boolean squareBell;

    // bridges
    public final int bridgeDeckOffset;
    public final int bridgePillarSpacing;
    public final boolean bridgeLanterns;

    // buildings
    public final int maxSlope;
    public final double maxWaterFraction;
    public final boolean loot;
    public final double villagerChance;

    // scattered ruins
    public final double scatteredRuinChance;
    public final double scatteredRuinIntegrity;

    // terrain levelling
    public final boolean flatten;
    public final int blendDistance;
    public final int maxRelief;
    public final double surveyMaxWater;
    public final int surveyRange;
    public final double variationFollow;
    public final int variationMax;
    public final double variationNoise;

    // dungeons
    public final boolean dungeonsEnabled;
    public final int dungeonRegion;
    public final double dungeonChance;
    public final int dungeonMinY, dungeonMaxY;
    public final int dungeonMinCells, dungeonMaxCells;
    public final double dungeonCaveBreach;
    public final double dungeonSurfaceEntranceChance;
    public final boolean dungeonBossSpawners;

    // countryside
    public final boolean countrysideEnabled;
    public final int countrysideCell;
    public final double countrysideDensity;
    public final java.util.LinkedHashMap<String, Double> countrysideWeights;
    public final double countrysideWeightTotal;
    public final boolean roadsideInns;
    public final int innSpacing;
    public final double innChance;

    // volcanoes
    // world trees
    public final boolean worldTreesEnabled;
    public final int worldTreeSpacing;
    public final double worldTreeChance;

    public final boolean volcanoesEnabled;
    public final int volcanoSpacing;
    public final double volcanoChance;
    public final int volcanoMinRadius, volcanoMaxRadius;
    public final int volcanoMinHeight, volcanoMaxHeight;
    public final int volcanoTubes;
    public final boolean volcanoSpawners;
    public final boolean volcanoAshRing;
    /** Biome key painted on the cone ("basalt_deltas"), or null to keep the original biome. */
    public final String volcanoBiome;

    // messages
    public final boolean titleOnSettlementEnter;
    public final boolean titleOnDungeonEnter;
    public final boolean titleOnVolcanoEnter;

    public final boolean debug;

    /** Countryside site types, as used in config and commands. */
    public static final java.util.List<String> COUNTRYSIDE_TYPES = java.util.List.of(
            "inn", "farmstead", "windmill", "cottage", "wizard_tower", "shrine", "lookout", "stone_circle",
            "graveyard", "mine", "bandit_camp", "ruin");

    private static final java.util.Map<String, Double> DEFAULT_WEIGHTS = java.util.Map.ofEntries(
            java.util.Map.entry("farmstead", 22.0), java.util.Map.entry("windmill", 7.0),
            java.util.Map.entry("cottage", 14.0), java.util.Map.entry("wizard_tower", 0.4),
            java.util.Map.entry("shrine", 9.0), java.util.Map.entry("lookout", 2.0),
            java.util.Map.entry("stone_circle", 5.0), java.util.Map.entry("graveyard", 6.0),
            java.util.Map.entry("mine", 6.0), java.util.Map.entry("bandit_camp", 6.0),
            java.util.Map.entry("ruin", 12.0));

    /** Pick a countryside type (not "inn") from a roll in [0, 1). */
    public String pickCountryside(double roll) {
        double target = roll * countrysideWeightTotal, acc = 0;
        String last = "farmstead";
        for (var e : countrysideWeights.entrySet()) {
            acc += e.getValue();
            last = e.getKey();
            if (target < acc && e.getValue() > 0) return e.getKey();
        }
        return last;
    }

    /** Chunks around a settlement whose terrain is blended towards it. */
    public int blendChunks() {
        return flatten ? (blendDistance + 15) / 16 : 0;
    }

    private GenConfig(ConfigurationSection c, Logger log, double[] zones) {
        seaLevel = c.getInt("sea-level", 63);

        regionSize = clamp(c.getInt("layout.region-size-chunks", 40), 12, 400);
        settlementChance = clamp(c.getDouble("layout.settlement-chance", 0.8), 0, 1);
        edgeMargin = clamp(c.getInt("layout.edge-margin-chunks", 3), 1, 50);
        layoutSalt = c.getLong("layout.salt", 0L);

        List<SettlementType> parsed = new ArrayList<>();
        ConfigurationSection ts = c.getConfigurationSection("settlement-types");
        if (ts != null) {
            for (String key : ts.getKeys(false)) {
                ConfigurationSection t = ts.getConfigurationSection(key);
                if (t == null) continue;
                SettlementType st = parseType(key, t, regionSize, edgeMargin, log);
                if (st.weight() > 0) parsed.add(st);
            }
        }
        if (parsed.isEmpty()) parsed = defaultTypes();
        types = List.copyOf(parsed);
        totalWeight = types.stream().mapToInt(SettlementType::weight).sum();

        zoneFrom = zones == null ? new double[0] : zones.clone();
        capitolsEnabled = c.getBoolean("capitol.enabled", true);
        int capMax = Math.max(1, (regionSize - 2 * edgeMargin) / 2 - 2); // largest radius the planner can centre
        int capHi = clamp(c.getInt("capitol.max-radius", 15), 1, capMax);
        int capLo = clamp(c.getInt("capitol.min-radius", 14), 1, capHi);
        capitolType = new SettlementType("capitol", Style.CITY, 0, capLo, capHi, 1.0, 1.0, 2,
                clamp(c.getDouble("capitol.building-chance", 0.97), 0, 1), false, 1, 0);
        capitolMaxWater = clamp(c.getDouble("capitol.max-water-fraction", 0.55), 0, 1);

        mainStreetWidth = clamp(c.getInt("streets.main-width", 5), 3, 7);
        sideStreetWidth = clamp(c.getInt("streets.side-width", 3), 2, mainStreetWidth);
        streetLamps = c.getBoolean("streets.lamps", true);
        cityCastle = c.getBoolean("fortifications.city-castle", true);
        townWalls = c.getBoolean("fortifications.walls", true);
        townPalisadeChance = clamp(c.getDouble("fortifications.town-palisade-chance", 0.5), 0, 1);

        roadsEnabled = c.getBoolean("roads.enabled", true);
        roadWidth = clamp(c.getInt("roads.width", 3), 1, 7);
        roadMaxRegionGap = clamp(c.getInt("roads.max-region-gap", 2), 1, 3);
        roadWiggle = clamp(c.getDouble("roads.wiggle", 0.18), 0, 0.4);
        roadsToRuins = c.getBoolean("roads.connect-ruins", true);
        roadsAvoidOcean = c.getBoolean("roads.avoid-ocean", true);
        roadGrading = c.getBoolean("roads.grading", true);
        roadTunnels = roadGrading && c.getBoolean("roads.tunnels", true);

        greeneryEnabled = c.getBoolean("greenery.enabled", true);
        greeneryTrees = clamp(c.getDouble("greenery.trees", 1.0), 0, 3);
        greeneryShrubs = clamp(c.getDouble("greenery.shrubs", 1.0), 0, 3);
        greeneryBigTrees = clamp(c.getDouble("greenery.big-trees", 1.0), 0, 2.5);

        bridgeDeckOffset = clamp(c.getInt("bridges.deck-height-above-sea", 3), 1, 12);
        bridgePillarSpacing = clamp(c.getInt("bridges.pillar-spacing", 6), 2, 32);
        bridgeLanterns = c.getBoolean("bridges.lanterns", true);

        maxSlope = clamp(c.getInt("buildings.max-slope", 7), 1, 32);
        maxWaterFraction = clamp(c.getDouble("buildings.max-water-fraction", 0.2), 0, 1);
        loot = c.getBoolean("buildings.loot-chests", true);
        villagerChance = clamp(c.getDouble("buildings.villager-chance", 0.5), 0, 1);
        homeVillagerChance = perStyle(c, "villagers.home-chance", villagerChance, Math.min(1, villagerChance + 0.1),
                Math.min(1, villagerChance + 0.2), 0, 1);
        doorVillagerChance = perStyle(c, "villagers.second-at-door-chance", 0.1, 0.2, 0.3, 0, 1);
        double[] sp = perStyle(c, "villagers.street-spacing", 90, 56, 40, 0, 10000);
        streetVillagerSpacing = new int[]{(int) sp[0], (int) sp[1], (int) sp[2]};
        double[] sq = perStyle(c, "villagers.market-square", 1, 3, 6, 0, 20);
        squareVillagers = new int[]{(int) sq[0], (int) sq[1], (int) sq[2]};
        childVillagerChance = clamp(c.getDouble("villagers.child-chance", 0.2), 0, 1);
        squareBell = c.getBoolean("villagers.market-bell", true);

        scatteredRuinChance = clamp(c.getDouble("scattered-ruins.chance-per-chunk", 0.006), 0, 1);
        scatteredRuinIntegrity = clamp(c.getDouble("scattered-ruins.integrity", 0.45), 0.05, 1);

        flatten = c.getBoolean("terrain.flatten", true);
        // The blend ring must stay inside the settlement's region (see edge-margin-chunks).
        blendDistance = clamp(c.getInt("terrain.blend-distance", 24), 0, edgeMargin * 16);
        maxRelief = clamp(c.getInt("terrain.max-relief", 30), 4, 200);
        surveyMaxWater = clamp(c.getDouble("terrain.max-water-fraction", 0.35), 0, 1);
        surveyRange = clamp(c.getInt("terrain.survey-range-chunks", 8), 0, 32);
        variationFollow = clamp(c.getDouble("terrain.variation.follow-terrain", 0.5), 0, 1);
        variationMax = clamp(c.getInt("terrain.variation.max", 8), 0, 32);
        variationNoise = clamp(c.getDouble("terrain.variation.noise", 3), 0, 16);

        dungeonsEnabled = c.getBoolean("dungeons.enabled", true);
        dungeonRegion = clamp(c.getInt("dungeons.region-size-chunks", 20), 6, 200);
        dungeonChance = clamp(c.getDouble("dungeons.chance", 0.6), 0, 1);
        int dMin = clamp(c.getInt("dungeons.min-y", -40), -2000, 2000);
        int dMax = clamp(c.getInt("dungeons.max-y", 10), -2000, 2000);
        dungeonMinY = Math.min(dMin, dMax);
        dungeonMaxY = Math.max(dMin, dMax);
        int maxFit = Math.max(2, (dungeonRegion - 2) * 16 / 8);
        dungeonMinCells = clamp(c.getInt("dungeons.min-size", 3), 2, Math.min(8, maxFit));
        dungeonMaxCells = clamp(c.getInt("dungeons.max-size", 5), dungeonMinCells, Math.min(8, maxFit));
        dungeonCaveBreach = clamp(c.getDouble("dungeons.cave-breach-chance", 0.5), 0, 1);
        dungeonSurfaceEntranceChance = clamp(c.getDouble("dungeons.surface-entrance-chance", 0.6), 0, 1);
        dungeonBossSpawners = c.getBoolean("dungeons.boss-room-spawners", true);

        countrysideEnabled = c.getBoolean("countryside.enabled", true);
        countrysideCell = clamp(c.getInt("countryside.cell-size-chunks", 6), 4, 64);
        countrysideDensity = clamp(c.getDouble("countryside.density", 0.3), 0, 1);
        java.util.LinkedHashMap<String, Double> w = new java.util.LinkedHashMap<>();
        for (String t : COUNTRYSIDE_TYPES) {
            if (t.equals("inn")) continue; // placed along roads instead
            w.put(t, Math.max(0, c.getDouble("countryside.weights." + t, DEFAULT_WEIGHTS.getOrDefault(t, 5.0))));
        }
        countrysideWeights = w;
        countrysideWeightTotal = w.values().stream().mapToDouble(Double::doubleValue).sum();
        roadsideInns = c.getBoolean("countryside.roadside-inns.enabled", true);
        innSpacing = clamp(c.getInt("countryside.roadside-inns.spacing", 320), 64, 5000);
        innChance = clamp(c.getDouble("countryside.roadside-inns.chance", 0.7), 0, 1);

        worldTreesEnabled = c.getBoolean("world-trees.enabled", true);
        worldTreeSpacing = clamp(c.getInt("world-trees.spacing-regions", 3), 1, 64);
        worldTreeChance = clamp(c.getDouble("world-trees.chance", 0.9), 0, 1);
        volcanoesEnabled = c.getBoolean("volcanoes.enabled", true);
        volcanoSpacing = clamp(c.getInt("volcanoes.spacing-regions", 5), 1, 64);
        volcanoChance = clamp(c.getDouble("volcanoes.chance", 0.6), 0, 1);
        // Cone plus ash ring must fit inside one settlement region.
        int maxFitRadius = Math.max(40, (int) ((regionSize * 8 - 26) / (1.45 * 1.15)));
        volcanoMinRadius = clamp(c.getInt("volcanoes.min-radius", 85), 40, maxFitRadius);
        volcanoMaxRadius = clamp(c.getInt("volcanoes.max-radius", 120), volcanoMinRadius, maxFitRadius);
        if (c.getInt("volcanoes.max-radius", 120) > maxFitRadius && log != null) {
            log.warning("volcanoes.max-radius clamped to " + maxFitRadius + " (increase layout.region-size-chunks for bigger volcanoes)");
        }
        volcanoMinHeight = clamp(c.getInt("volcanoes.min-height", 60), 35, 200);
        volcanoMaxHeight = clamp(c.getInt("volcanoes.max-height", 90), volcanoMinHeight, 200);
        volcanoTubes = clamp(c.getInt("volcanoes.lava-tubes", 3), 1, 4);
        volcanoSpawners = c.getBoolean("volcanoes.spawners", true);
        volcanoAshRing = c.getBoolean("volcanoes.ash-ring", true);
        String vb = c.getString("volcanoes.biome", "basalt_deltas");
        volcanoBiome = vb == null || vb.isBlank() || vb.equalsIgnoreCase("none") ? null : vb.toLowerCase(java.util.Locale.ROOT);

        titleOnSettlementEnter = c.getBoolean("messages.settlement-enter-title", true);
        titleOnDungeonEnter = c.getBoolean("messages.dungeon-enter-title", true);
        titleOnVolcanoEnter = c.getBoolean("messages.volcano-enter-title", true);

        debug = c.getBoolean("debug", false);
    }

    public static GenConfig load(ConfigurationSection c, Logger log) {
        return new GenConfig(c, log, null);
    }

    /** @param zoneFrom zone ring starts in blocks, ascending (places the capitols) */
    public static GenConfig load(ConfigurationSection c, Logger log, double[] zoneFrom) {
        return new GenConfig(c, log, zoneFrom);
    }

    private static SettlementType parseType(String key, ConfigurationSection t, int regionSize, int margin, Logger log) {
        int maxAllowed = Math.max(1, (regionSize - 2 * margin) / 2 - 1);
        int min = clamp(t.getInt("min-radius", 3), 1, maxAllowed);
        int max = clamp(t.getInt("max-radius", min), min, maxAllowed);
        if (t.getInt("max-radius", min) > maxAllowed && log != null) {
            log.warning("settlement-types." + key + ".max-radius clamped to " + maxAllowed
                    + " (increase layout.region-size-chunks for bigger settlements)");
        }
        return new SettlementType(
                key,
                Style.parse(t.getString("style"), Style.VILLAGE),
                Math.max(0, t.getInt("weight", 10)),
                min,
                max,
                clamp(t.getDouble("street-line-chance", 0.3), 0, 1),
                clamp(t.getDouble("street-segment-keep", 0.8), 0, 1),
                clamp(t.getInt("main-axes", 2), 1, 2),
                clamp(t.getDouble("building-chance", 0.8), 0, 1),
                t.getBoolean("ruined", false),
                clamp(t.getDouble("integrity", 0.55), 0.05, 1),
                clamp(t.getDouble("fields", key.equals("hamlet") ? 0.85 : 0), 0, 1));
    }

    private static List<SettlementType> defaultTypes() {
        return List.of(
                new SettlementType("hamlet", Style.VILLAGE, 25, 2, 3, 0.0, 0.8, 1, 0.75, false, 1, 0.85),
                new SettlementType("village", Style.VILLAGE, 30, 3, 5, 0.3, 0.7, 2, 0.8, false, 1, 0),
                new SettlementType("town", Style.TOWN, 20, 5, 7, 0.55, 0.9, 2, 0.85, false, 1, 0),
                new SettlementType("city", Style.CITY, 8, 7, 11, 1.0, 1.0, 2, 0.95, false, 1, 0),
                new SettlementType("ruins", Style.TOWN, 12, 3, 6, 0.5, 0.75, 2, 0.75, true, 0.5, 0));
    }

    public SettlementType pickType(double roll) {
        double target = roll * totalWeight;
        double acc = 0;
        for (SettlementType t : types) {
            acc += t.weight();
            if (target < acc) return t;
        }
        return types.get(types.size() - 1);
    }

    /** A value per style: {@code key.village}, {@code key.town}, {@code key.city}. */
    private static double[] perStyle(ConfigurationSection c, String key, double v, double t, double ci, double lo, double hi) {
        return new double[]{clamp(c.getDouble(key + ".village", v), lo, hi), clamp(c.getDouble(key + ".town", t), lo, hi),
                clamp(c.getDouble(key + ".city", ci), lo, hi)};
    }

    /** Index into the per-style arrays. */
    public static int styleIndex(Style s) {
        return switch (s) {
            case VILLAGE -> 0;
            case TOWN -> 1;
            case CITY -> 2;
        };
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
