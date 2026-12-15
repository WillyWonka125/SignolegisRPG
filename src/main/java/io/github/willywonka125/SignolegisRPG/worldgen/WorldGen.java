package io.github.willywonka125.SignolegisRPG.worldgen;

import io.github.willywonka125.SignolegisRPG.worldgen.api.PoiInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.SettlementsAPI;
import io.github.willywonka125.SignolegisRPG.worldgen.config.GenConfig;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.ChunkCtx;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.SettlementChunkGenerator;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.CountrysidePlanner;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.DungeonPlanner;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.SettlementPlanner;
import io.github.willywonka125.SignolegisRPG.worldgen.survey.HeightStore;
import io.github.willywonka125.SignolegisRPG.worldgen.survey.PoiStore;
import io.github.willywonka125.SignolegisRPG.worldgen.survey.SiteStore;
import io.github.willywonka125.SignolegisRPG.worldgen.survey.SurveyService;
import io.github.willywonka125.SignolegisRPG.worldgen.survey.WorldData;
import java.io.File;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.logging.Level;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * The world generator (formerly the SettlementsWorldGen plugin), run inside SignolegisRPG.
 * SignolegisRPG creates it in onLoad (worlds can start generating before onEnable), calls
 * {@link #enable()} and {@link #disable()}, and hands out its generator for "-g SignolegisRPG".
 * Settings are in worldgen.yml; data in plugins/SignolegisRPG/worldgen/.
 */
public final class WorldGen implements Listener {

    /** Name of the settings file in the plugin folder (and in the jar, with the defaults). */
    public static final String CONFIG_FILE = "worldgen.yml";

    private final JavaPlugin owner;
    private final File dataFolder;
    private final File configFile;
    private YamlConfiguration config;

    /** A generated point of interest waiting to be announced on the main thread. */
    public record GeneratedPoi(UUID world, PoiInfo poi) {}

    private volatile GenConfig genConfig;
    /** One planner per (world seed, config generation). Cleared on reload. */
    private final Map<Long, SettlementPlanner> planners = new ConcurrentHashMap<>();
    private final Map<Long, DungeonPlanner> dungeonPlanners = new ConcurrentHashMap<>();
    private final Map<Long, CountrysidePlanner> countrysidePlanners = new ConcurrentHashMap<>();
    private final Map<UUID, HeightStore> stores = new ConcurrentHashMap<>();
    private final Map<UUID, PoiStore> poiStores = new ConcurrentHashMap<>();
    private final Map<UUID, SiteStore> siteStores = new ConcurrentHashMap<>();
    private final Map<UUID, WorldData> worldData = new ConcurrentHashMap<>();
    private final ConcurrentLinkedQueue<GeneratedPoi> generated = new ConcurrentLinkedQueue<>();
    private SurveyService surveys;
    private ApiImpl api;
    private MarkerExport markers;

    /**
     * Call from the owning plugin's onLoad.
     * @param jarFile The plugin's jar (JavaPlugin.getFile()), for preloading classes.
     */
    public WorldGen(JavaPlugin owner, File jarFile) {
        this.owner = owner;
        this.dataFolder = new File(owner.getDataFolder(), "worldgen");
        this.configFile = new File(owner.getDataFolder(), CONFIG_FILE);
        preloadClasses(jarFile);
        if (!configFile.exists()) {
            owner.saveResource(CONFIG_FILE, false);
        }
        reloadGenConfig();
        surveys = new SurveyService(this);
        api = new ApiImpl(this);
        getServer().getServicesManager().register(SettlementsAPI.class, api, owner, ServicePriority.Normal);
    }

    /** The plugin that owns tasks, listeners and chunk tickets. */
    /** Zone ring starts from the main config's progression.zones (places the capitols). */
    private double[] zoneStarts() {
        java.util.List<Double> out = new java.util.ArrayList<>();
        for (java.util.Map<?, ?> m : owner.getConfig().getMapList("progression.zones")) {
            if (m.get("from") instanceof Number n) out.add(n.doubleValue());
        }
        java.util.Collections.sort(out);
        return out.stream().mapToDouble(Double::doubleValue).toArray();
    }

    public Plugin owner() {
        return owner;
    }

    public java.util.logging.Logger getLogger() {
        return owner.getLogger();
    }

    public Server getServer() {
        return owner.getServer();
    }

    /** plugins/SignolegisRPG/worldgen */
    public File getDataFolder() {
        return dataFolder;
    }

    /** worldgen.yml */
    public FileConfiguration getConfig() {
        return config;
    }

    public String getName() {
        return owner.getName();
    }

    public PluginDescriptionFile getDescription() {
        return owner.getDescription();
    }

    public boolean isEnabled() {
        return owner.isEnabled();
    }

    /** Call from the owning plugin's onEnable. */
    public void enable() {
        SwgCommand handler = new SwgCommand(this);
        for (String name : new String[]{"swg", "city"}) {
            PluginCommand cmd = Objects.requireNonNull(owner.getCommand(name));
            cmd.setExecutor(handler);
            cmd.setTabCompleter(handler);
        }
        getServer().getPluginManager().registerEvents(surveys, owner);
        getServer().getPluginManager().registerEvents(this, owner);
        getServer().getScheduler().runTaskTimer(owner, surveys, 1L, 1L);
        getLogger().info("Command teleports load chunks via " + ChunkLoader.mode() + ".");
        markers = new MarkerExport(this);
        getServer().getPluginManager().registerEvents(markers, owner);
        markers.start();
        SettlementPlanner.layoutTimer = ns -> Metrics.stop(Metrics.Phase.LAYOUT_PLAN, System.nanoTime() - ns);
        // Unattended benchmark: -Dswg.benchmark=<radius> runs it on the first world after startup and stops the server.
        Integer bench = Integer.getInteger("swg.benchmark");
        if (bench != null) {
            getServer().getScheduler().runTaskLater(owner, () ->
                    new Benchmark(this, getServer().getWorlds().get(0), bench, null, true).begin(), 100L);
        }
        getLogger().info("World generator ready. Create a world with: /mv create <name> normal -g " + getName());
    }

    /**
     * Load every class in the jar up front. {@code /reload} closes the jar while chunks may still
     * be generating on worker threads; a class first needed after that point would fail with
     * "zip file closed" and crash the server.
     */
    private void preloadClasses(File jarFile) {
        try (java.util.jar.JarFile jar = new java.util.jar.JarFile(jarFile)) {
            var entries = jar.entries();
            while (entries.hasMoreElements()) {
                String name = entries.nextElement().getName();
                if (!name.endsWith(".class") || name.endsWith("module-info.class")) continue;
                try {
                    Class.forName(name.substring(0, name.length() - 6).replace('/', '.'), false, owner.getClass().getClassLoader());
                } catch (Throwable ignored) {
                    // Optional classes may not load; they are not needed for generation.
                }
            }
        } catch (java.io.IOException e) {
            getLogger().log(Level.WARNING, "Could not preload classes", e);
        }
    }

    /** Call from the owning plugin's onDisable. */
    public void disable() {
        saveStores();
        if (markers != null) markers.exportDirtyNow();
        getServer().getServicesManager().unregister(SettlementsAPI.class, api);
    }

    @EventHandler
    public void onPluginDisable(PluginDisableEvent e) {
        if (api != null && e.getPlugin() != owner) api.unregisterLootResolvers(e.getPlugin());
    }

    /** Re-reads worldgen.yml. Only affects chunks generated after the reload. */
    public void reloadGenConfig() {
        io.github.willywonka125.SignolegisRPG.worldgen.custom.BuildingRegistry.load(
                new File(owner.getDataFolder(), "buildings"), getLogger());
        io.github.willywonka125.SignolegisRPG.worldgen.custom.BuildingRegistry.all().values().forEach(def ->
                io.github.willywonka125.SignolegisRPG.worldgen.custom.CustomBuilder.badBlocks(def)
                        .forEach(line -> getLogger().warning("Building " + line)));
        io.github.willywonka125.SignolegisRPG.worldgen.custom.BuildingRegistry.force =
                YamlConfiguration.loadConfiguration(configFile).getString("buildings.force", "").trim();
        config = YamlConfiguration.loadConfiguration(configFile);
        // Add settings introduced by newer plugin versions to an existing worldgen.yml.
        java.io.InputStream defaults = owner.getResource(CONFIG_FILE);
        if (defaults != null) {
            config.setDefaults(YamlConfiguration.loadConfiguration(
                    new java.io.InputStreamReader(defaults, java.nio.charset.StandardCharsets.UTF_8)));
            config.options().copyDefaults(true);
            try {
                config.save(configFile);
            } catch (java.io.IOException e) {
                getLogger().log(Level.WARNING, "Could not save " + CONFIG_FILE, e);
            }
        }
        try {
            genConfig = GenConfig.load(getConfig(), getLogger(), zoneStarts());
        } catch (RuntimeException e) {
            getLogger().log(Level.SEVERE, "Invalid " + CONFIG_FILE + ", keeping previous settings", e);
            if (genConfig == null) {
                genConfig = GenConfig.load(new org.bukkit.configuration.file.YamlConfiguration(), getLogger());
            }
        }
        planners.clear();
        dungeonPlanners.clear();
        countrysidePlanners.clear();
    }

    public GenConfig genConfig() {
        return genConfig;
    }

    public SurveyService surveys() {
        return surveys;
    }

    ApiImpl api() {
        return api;
    }

    MarkerExport markers() {
        return markers;
    }

    public SettlementsAPI publicApi() {
        return api;
    }

    /** Loot hook passed to generation; null when no resolvers are registered (fast path). */
    public ChunkCtx.LootHook lootHook() {
        return api != null && api.hasResolvers() ? api : null;
    }

    public SettlementPlanner planner(WorldInfo info) {
        return planner(info.getSeed());
    }

    public SettlementPlanner planner(long seed) {
        GenConfig cfg = genConfig;
        return planners.compute(seed, (k, existing) ->
                existing != null && existing.config() == cfg ? existing : new SettlementPlanner(seed, cfg));
    }

    public DungeonPlanner dungeons(long seed) {
        GenConfig cfg = genConfig;
        return dungeonPlanners.compute(seed, (k, existing) ->
                existing != null && existing.config() == cfg ? existing : new DungeonPlanner(seed, cfg));
    }

    public CountrysidePlanner countryside(long seed) {
        GenConfig cfg = genConfig;
        return countrysidePlanners.compute(seed, (k, existing) -> existing != null && existing.config() == cfg
                ? existing : new CountrysidePlanner(seed, cfg, planner(seed), dungeons(seed)));
    }

    /**
     * The world's data folder, checked once per world: data left by an earlier world with the same
     * name (different UID or seed) is moved aside so it isn't mistaken for this world's.
     */
    public WorldData worldData(WorldInfo world) {
        return worldData.computeIfAbsent(world.getUID(), id -> WorldData.prepare(new File(getDataFolder(), "data"), world,
                (x, z) -> {
                    var s = planner(world.getSeed()).settlementContaining(Math.floorDiv((int) x, 16), Math.floorDiv((int) z, 16));
                    return s == null ? 0 : s.id();
                }, getLogger()));
    }

    public HeightStore store(WorldInfo world) {
        return stores.computeIfAbsent(world.getUID(), id -> new HeightStore(worldData(world).heights, getLogger()));
    }

    public PoiStore pois(WorldInfo world) {
        return poiStores.computeIfAbsent(world.getUID(), id ->
                new PoiStore(new File(worldData(world).dir, "pois"), world.getUID(), getLogger()));
    }

    /** Countryside sites that couldn't be built, per world. */
    public SiteStore sites(WorldInfo world) {
        return siteStores.computeIfAbsent(world.getUID(), id ->
                new SiteStore(new File(worldData(world).dir, "failed-sites.txt"), getLogger()));
    }

    /**
     * Store a finished chunk's points of interest and failed sites, and queue events for POIs that
     * are new (a regenerated chunk re-records POIs that are already known). Thread-safe.
     */
    public void commit(WorldInfo world, ChunkCtx ctx) {
        if (!ctx.rec.failedSites().isEmpty()) {
            SiteStore sites = sites(world);
            for (long id : ctx.rec.failedSites()) sites.markFailed(id);
        }
        if (ctx.rec.pois().isEmpty()) return;
        PoiStore store = pois(world);
        for (PoiInfo p : ctx.rec.pois()) {
            if (store.add(p)) generated.add(new GeneratedPoi(world.getUID(), p));
        }
    }

    public ConcurrentLinkedQueue<GeneratedPoi> generatedQueue() {
        return generated;
    }

    /** The world has unloaded: save what's known about it and let go of it. */
    public void forgetWorld(UUID world) {
        saveStores();
        stores.remove(world);
        poiStores.remove(world);
        siteStores.remove(world);
        worldData.remove(world);
    }

    /** Deletes the saved survey and place data of a deleted world. Does nothing while the world is loaded. */
    public void deleteWorldData(String name) {
        if (name.isEmpty() || name.contains("..") || name.contains("/") || name.contains("\\")
                || getServer().getWorld(name) != null) {
            return;
        }
        File data = new File(getDataFolder(), "data");
        deleteTree(new File(data, name));
        deleteTree(new File(data, name + ".yml"));
    }

    private void deleteTree(File file) {
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) deleteTree(child);
        }
        if (file.exists() && !file.delete()) getLogger().warning("Could not delete " + file);
    }

    public void saveStores() {
        stores.values().forEach(HeightStore::saveIfDirty);
        poiStores.values().forEach(PoiStore::saveDirty);
        siteStores.values().forEach(SiteStore::saveIfDirty);
        worldData.values().forEach(d -> d.writeMarkerIfNeeded(getLogger()));
    }

    public boolean isManaged(World w) {
        return SettlementChunkGenerator.isOurs(w);
    }

    /** The owning plugin returns this from getDefaultWorldGenerator. */
    public ChunkGenerator generator() {
        return new SettlementChunkGenerator(this);
    }
}
