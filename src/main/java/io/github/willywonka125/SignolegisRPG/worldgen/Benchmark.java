package io.github.willywonka125.SignolegisRPG.worldgen;

import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.worldgen.Metrics.Phase;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Settlement;
import java.io.File;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.scheduler.BukkitRunnable;

/**
 * Generates a square of chunks around the nearest city to (0, 0), a time budget per tick so the
 * server keeps ticking (surveys and deferred builds run as in normal play), then waits for those
 * queues to drain and reports throughput, per-phase costs, tick spikes and memory.
 */
final class Benchmark extends BukkitRunnable {
    private static final long BUDGET_NANOS = 45_000_000L; // per tick

    private final WorldGen plugin;
    private final World world;
    private final CommandSender sender;
    private final boolean exitAfter;
    private final List<int[]> chunks = new ArrayList<>();
    private final int radius, centerCX, centerCZ;
    private int next, lastReport;
    private long startNanos, genDoneNanos, lastTick;
    private long maxTickNanos, spikes, ticks;
    private boolean draining;

    Benchmark(WorldGen plugin, World world, int radius, CommandSender sender, boolean exitAfter) {
        this.plugin = plugin;
        this.world = world;
        this.radius = radius;
        this.sender = sender;
        this.exitAfter = exitAfter;
        int[] c = chooseCentre(plugin, world);
        this.centerCX = c[0];
        this.centerCZ = c[1];
        // Spiral order from the centre outwards
        for (int ring = 0; ring <= radius; ring++) {
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) == ring) chunks.add(new int[]{centerCX + dx, centerCZ + dz});
                }
            }
        }
    }

    /**
     * Centre chunk: -Dswg.benchmark.center=x,z (block coords) if given; otherwise, in a managed world,
     * the nearest city to (0, 0) that survives its survey (falls back to a town). Surveys run before
     * timing starts.
     */
    private static int[] chooseCentre(WorldGen plugin, World world) {
        String prop = System.getProperty("swg.benchmark.center");
        if ("volcano".equalsIgnoreCase(prop)) {
            var v = plugin.planner(world.getSeed()).volcanoes().nearest(0, 0, 100000, x -> true);
            if (v != null) return new int[]{v.x() >> 4, v.z() >> 4};
            prop = null;
        }
        if ("world_tree".equalsIgnoreCase(prop)) {
            var t = plugin.planner(world.getSeed()).worldTrees().nearest(0, 0, 100000, x -> true);
            if (t != null) {
                plugin.getLogger().info("Benchmark centre: " + t.name() + " at " + t.x() + ", " + t.z());
                return new int[]{t.x() >> 4, t.z() >> 4};
            }
            prop = null;
        }
        var planner = plugin.planner(world.getSeed());
        if ("hills".equalsIgnoreCase(prop)) {
            // A road point in mountainous biomes (asked of the biome generator: nothing is generated)
            org.bukkit.block.Biome[] hilly = {org.bukkit.block.Biome.JAGGED_PEAKS, org.bukkit.block.Biome.STONY_PEAKS,
                    org.bukkit.block.Biome.FROZEN_PEAKS, org.bukkit.block.Biome.SNOWY_SLOPES, org.bukkit.block.Biome.GROVE,
                    org.bukkit.block.Biome.WINDSWEPT_HILLS, org.bukkit.block.Biome.WINDSWEPT_FOREST,
                    org.bukkit.block.Biome.WINDSWEPT_GRAVELLY_HILLS, org.bukkit.block.Biome.MEADOW};
            java.util.Set<io.github.willywonka125.SignolegisRPG.worldgen.plan.Road> checked = new java.util.HashSet<>();
            for (int cx = -96; cx <= 96; cx += 8) {
                for (int cz = -96; cz <= 96; cz += 8) {
                    for (var r : planner.roadsNear(cx, cz)) {
                        if (!checked.add(r)) continue;
                        for (double t = 48; t < r.length() - 48; t += 24) {
                            double[] pt = r.at(t);
                            var hit = world.locateNearestBiome(new org.bukkit.Location(world, pt[0], 100, pt[1]), 8, 8, 64, hilly);
                            if (hit != null) {
                                plugin.getLogger().info("Benchmark centre: road in " + hit.getBiome().getKey().getKey()
                                        + " at " + (int) pt[0] + "," + (int) pt[1]);
                                return new int[]{(int) Math.floor(pt[0]) >> 4, (int) Math.floor(pt[1]) >> 4};
                            }
                        }
                    }
                }
            }
            prop = "road";
        }
        if ("road".equalsIgnoreCase(prop)) {
            // Middle of the longest road within ~1000 blocks of the origin
            io.github.willywonka125.SignolegisRPG.worldgen.plan.Road best = null;
            for (int cx = -64; cx <= 64; cx += 8)
                for (int cz = -64; cz <= 64; cz += 8)
                    for (var r : planner.roadsNear(cx, cz)) if (best == null || r.length() > best.length()) best = r;
            if (best != null) {
                double[] mid = best.at(best.length() / 2);
                return new int[]{(int) mid[0] >> 4, (int) mid[1] >> 4};
            }
            prop = null;
        }
        if (prop != null && !prop.contains(",")) {
            // A settlement type name: the nearest one that survives its survey
            final java.util.Set<Long> tried = new java.util.HashSet<>();
            for (int i = 0; i < 6; i++) {
                Settlement s = planner.nearest(0, 0, prop, 64, x -> !tried.contains(x.id()));
                if (s == null) break;
                if (!plugin.isManaged(world) || !plugin.genConfig().flatten
                        || plugin.surveys().surveyNow(world, s) != io.github.willywonka125.SignolegisRPG.worldgen.survey.HeightStore.CANCELLED) {
                    return new int[]{s.centerCX(), s.centerCZ()};
                }
                tried.add(s.id());
            }
            prop = null;
        }
        if (prop != null) {
            String[] p = prop.split(",");
            return new int[]{Integer.parseInt(p[0].trim()) >> 4, Integer.parseInt(p[1].trim()) >> 4};
        }
        if (plugin.isManaged(world) && plugin.genConfig().flatten) {
            java.util.Set<Long> skip = new java.util.HashSet<>();
            for (String type : new String[]{"city", "town"}) {
                for (int i = 0; i < 6; i++) {
                    Settlement s = planner.nearest(0, 0, type, 64, x -> !skip.contains(x.id()));
                    if (s == null) break;
                    if (plugin.surveys().surveyNow(world, s) != io.github.willywonka125.SignolegisRPG.worldgen.survey.HeightStore.CANCELLED) {
                        return new int[]{s.centerCX(), s.centerCZ()};
                    }
                    skip.add(s.id());
                }
            }
        }
        Settlement city = planner.nearest(0, 0, "city", 64);
        return city != null ? new int[]{city.centerCX(), city.centerCZ()} : new int[]{0, 0};
    }

    /** A few public API answers for the benchmarked area (sanity check of the API on a live server). */
    private String apiReport() {
        var api = plugin.publicApi();
        int cx = centerCX * 16 + 8, cz = centerCZ * 16 + 8, half = radius * 16;
        java.util.Map<io.github.willywonka125.SignolegisRPG.worldgen.api.SiteState, Integer> states = new java.util.TreeMap<>();
        for (var c : api.countrysideNear(world, cx, cz, half)) {
            if (Math.abs(c.centerX() - cx) > half || Math.abs(c.centerZ() - cz) > half) continue;
            states.merge(api.siteState(world, c.id()), 1, Integer::sum);
        }
        StringBuilder sb = new StringBuilder("api: countryside sites in area by state " + states + "\n");
        api.settlementAt(world, cx, cz).ifPresent(s -> sb.append("api: ").append(s.name()).append(" planned ")
                .append(api.plannedBuildings(world, s.id()).size()).append(" buildings, kinds ")
                .append(new java.util.TreeSet<>(api.plannedBuildingKinds(world, s.id()))).append("; built POIs ")
                .append(api.pois(world, s.id()).size()).append("; by id near centre: ")
                .append(api.settlement(world, s.id(), cx + 3000, cz).isPresent()).append('\n'));
        api.nearestWorldTree(world, cx, cz, 20000).ifPresent(t -> sb.append("api: nearest world tree ").append(t.name())
                .append(" at ").append(t.center()).append(" generated=").append(t.generated()).append(" heart ")
                .append(t.heart()).append(" balcony ").append(t.balcony()).append(" state ")
                .append(api.siteState(world, t.id())).append('\n'));
        return sb.toString();
    }

    /** Entities seen in the generated chunks (they unload before the report), by type. */
    private final java.util.Map<String, java.util.Set<java.util.UUID>> seen = new java.util.TreeMap<>();

    private final org.bukkit.event.Listener entityCounter = new org.bukkit.event.Listener() {
        @org.bukkit.event.EventHandler
        public void onLoad(org.bukkit.event.world.EntitiesLoadEvent e) {
            if (!e.getWorld().equals(world)) return;
            for (org.bukkit.entity.Entity en : e.getEntities()) {
                String k = en.getType().name();
                if (en instanceof org.bukkit.entity.Ageable a && !a.isAdult()) k += "(child)";
                seen.computeIfAbsent(k, x -> new java.util.HashSet<>()).add(en.getUniqueId());
            }
        }
    };

    void begin() {
        Bukkit.getPluginManager().registerEvents(entityCounter, plugin.owner());
        Metrics.reset();
        System.gc();
        startNanos = System.nanoTime();
        lastTick = startNanos;
        say("Benchmark: generating " + chunks.size() + " chunks (radius " + radius + ") around "
                + (centerCX * 16 + 8) + ", " + (centerCZ * 16 + 8) + " in " + world.getName()
                + (plugin.isManaged(world) ? "" : " [vanilla world: plugin generator not active]"));
        runTaskTimer(plugin.owner(), 1L, 1L);
    }

    @Override
    public void run() {
        long now = System.nanoTime();
        long tick = now - lastTick;
        lastTick = now;
        ticks++;
        maxTickNanos = Math.max(maxTickNanos, tick);
        if (tick > 100_000_000L) spikes++;

        if (!draining) {
            long until = now + BUDGET_NANOS;
            while (next < chunks.size() && System.nanoTime() < until) {
                int[] c = chunks.get(next++);
                world.getChunkAt(c[0], c[1]);
            }
            if (next / 250 != lastReport) {
                lastReport = next / 250;
                say("  ... " + next + "/" + chunks.size());
            }
            if (next >= chunks.size()) {
                draining = true;
                genDoneNanos = System.nanoTime();
            }
            return;
        }
        // Wait for surveys and deferred builds to finish
        if (plugin.surveys().queuedSurveys() > 0 || plugin.surveys().queuedBuilds() > 0
                || (plugin.isManaged(world) && hasLoadedPending())) {
            if (System.nanoTime() - genDoneNanos < 120_000_000_000L) return;
            say("Benchmark: gave up waiting for queues after 120 s");
        }
        cancel();
        report();
    }

    private final java.util.Set<Long> ticketed = new java.util.HashSet<>();

    /**
     * True while chunks of the benchmark square still wait for a deferred build. Unloaded ones are
     * loaded (and held with a ticket) so their builds run, as they would when a player walks up.
     */
    private boolean hasLoadedPending() {
        boolean any = false;
        int loads = 0;
        for (long key : plugin.store(world).pendingSnapshot()) {
            int cx = (int) (key >> 32), cz = (int) key;
            boolean inSquare = Math.abs(cx - centerCX) <= radius && Math.abs(cz - centerCZ) <= radius;
            if (world.isChunkLoaded(cx, cz)) {
                any = true;
            } else if (inSquare && loads < 16) {
                world.addPluginChunkTicket(cx, cz, plugin.owner());
                ticketed.add(key);
                world.getChunkAt(cx, cz);
                loads++;
                any = true;
            }
        }
        if (!any) {
            for (long key : ticketed) world.removePluginChunkTicket((int) (key >> 32), (int) key, plugin.owner());
            ticketed.clear();
        }
        return any;
    }

    private void report() {
        long end = System.nanoTime();
        double wall = (end - startNanos) / 1e9, gen = (genDoneNanos - startNanos) / 1e9;
        System.gc();
        Runtime rt = Runtime.getRuntime();
        long heapUsed = (rt.totalMemory() - rt.freeMemory()) >> 20;
        long poi = plugin.isManaged(world) ? plugin.pois(world).size() : 0;
        StringBuilder sb = new StringBuilder();
        sb.append("=== World generator benchmark ===\n");
        sb.append(String.format("world=%s managed=%s chunks=%d radius=%d%n", world.getName(), plugin.isManaged(world), chunks.size(), radius));
        sb.append(String.format("generation phase: %.1f s (%.1f chunks/s), total incl. queues: %.1f s%n", gen, chunks.size() / gen, wall));
        sb.append(String.format("ticks=%d maxTick=%.0f ms ticks>100ms=%d%n", ticks, maxTickNanos / 1e6, spikes));
        sb.append(String.format("heap after GC: %d MB (max %d MB), loaded chunks: %d, POIs: %d, pending: %d%n", heapUsed,
                rt.maxMemory() >> 20, world.getLoadedChunks().length, poi,
                plugin.isManaged(world) ? plugin.store(world).pendingCount() : 0));
        sb.append(String.format("%-18s %8s %10s %10s%n", "phase", "count", "total ms", "avg ms"));
        for (Phase p : Phase.values()) {
            long n = Metrics.count(p), ns = Metrics.nanos(p);
            sb.append(String.format("%-18s %8d %10.0f %10.3f%n", p, n, ns / 1e6, n == 0 ? 0 : ns / 1e6 / n));
        }
        sb.append(String.format("JVM uptime %.0f s, GC count %d%n", ManagementFactory.getRuntimeMXBean().getUptime() / 1000.0,
                ManagementFactory.getGarbageCollectorMXBeans().stream().mapToLong(g -> Math.max(0, g.getCollectionCount())).sum()));
        org.bukkit.event.HandlerList.unregisterAll(entityCounter);
        java.util.Map<String, Integer> ents = new java.util.TreeMap<>();
        seen.forEach((k, v) -> ents.put(k, v.size()));
        sb.append("entities in generated chunks: ").append(ents).append('\n');
        var st = io.github.willywonka125.SignolegisRPG.worldgen.gen.RoadProfile.STATS;
        sb.append(String.format("roads: graded columns %d (cut %d, raised %d, tunnel %d)%n", st.get(0), st.get(1), st.get(2), st.get(3)));
        sb.append(io.github.willywonka125.SignolegisRPG.worldgen.gen.CaveMouths.report());
        sb.append(apiReport());
        if (io.github.willywonka125.SignolegisRPG.worldgen.gen.RoadProfile.DIAG) {
            sb.append(String.format("WG heightmap check: vegetation columns %d, counted by WG %d; cut columns %d, WG changed by our edits %d%n",
                    st.get(4), st.get(5), st.get(6), st.get(7)));
            synchronized (io.github.willywonka125.SignolegisRPG.worldgen.gen.RoadProfile.PORTALS) {
                for (int[] p : io.github.willywonka125.SignolegisRPG.worldgen.gen.RoadProfile.PORTALS) sb.append("  tunnel portal ").append(p[0]).append(',').append(p[1]).append(',').append(p[2]).append('\n');
            }
        }
        String text = sb.toString();
        for (String line : text.split("\n")) say(line);
        try {
            File out = new File(plugin.getDataFolder(), "benchmark-" + (plugin.isManaged(world) ? "plugin" : "vanilla") + ".txt");
            plugin.getDataFolder().mkdirs();
            Files.writeString(out.toPath(), text);
        } catch (IOException e) {
            say("Could not write benchmark file: " + e.getMessage());
        }
        if (Boolean.getBoolean("swg.benchmark.map")) {
            try {
                int[] slices = new int[0];
                int inspect = 0;
                var v = plugin.planner(world.getSeed()).volcanoes().at(centerCX * 16 + 8, centerCZ * 16 + 8);
                int cx = centerCX * 16 + 8, cz = centerCZ * 16 + 8;
                if (v != null) {
                    cx = v.x();
                    cz = v.z();
                    slices = new int[]{v.chamberLakeY() + 2, v.chamberLakeY() + 8, v.chamberLakeY() + 16, v.chamberLakeY() + 24};
                    inspect = (int) (v.radius() * 0.6);
                    say("Volcano " + v.name() + " at " + v.x() + "," + v.z() + " radius " + v.radius() + " peak " + v.peakY()
                            + " lava " + v.lavaY() + " chamber lake " + v.chamberLakeY() + " shrine " + v.shrineX() + ","
                            + v.shrineFloorY() + "," + v.shrineZ());
                }
                var tree = plugin.planner(world.getSeed()).worldTrees().at(centerCX * 16 + 8, centerCZ * 16 + 8);
                if (tree != null) {
                    cx = tree.x();
                    cz = tree.z();
                    var tp = plugin.pois(world).forSite(tree.id());
                    int floor = tp.isEmpty() ? world.getHighestBlockYAt(cx + tree.radius() + 8, cz) : tp.get(0).floorY();
                    slices = new int[]{floor + 2, floor + 10, floor + tree.hollow(), tree.topY() - 20};
                    say("World tree " + tree.name() + " at " + cx + "," + cz + " radius " + tree.radius() + " top " + tree.topY()
                            + " floor " + floor + " zone " + tree.zone() + (tp.isEmpty() ? " [no POI]" : " POI " + tp.get(0).entrance()));
                }
                File dir = new File(plugin.getDataFolder(), "maps");
                MapDump.dump(world, cx, cz, radius * 16 - 8, dir, inspect, slices);
                // Road profiles through the first tunnels found
                java.util.List<int[]> portals;
                synchronized (io.github.willywonka125.SignolegisRPG.worldgen.gen.RoadProfile.PORTALS) {
                    portals = new java.util.ArrayList<>(io.github.willywonka125.SignolegisRPG.worldgen.gen.RoadProfile.PORTALS);
                }
                int done = 0;
                java.util.Set<Long> seen = new java.util.HashSet<>();
                double[] out = new double[4];
                for (int[] p : portals) {
                    if (done >= 3) break;
                    for (var road : plugin.planner(world.getSeed()).roadsNear(p[0] >> 4, p[2] >> 4)) {
                        road.nearest(p[0] + 0.5, p[2] + 0.5, out);
                        long key = Double.doubleToLongBits(road.xs()[0]) ^ ((long) out[1] / 64);
                        if (out[0] > 3 || !seen.add(key)) continue;
                        MapDump.roadSection(world, road, out[1] - 70, out[1] + 70, new File(dir, "road-section-" + done + ".png"));
                        MapDump.dump(world, p[0], p[2], 40, new File(dir, "tunnel-" + done), 0);
                        say("Road section " + done + " around tunnel portal " + p[0] + "," + p[1] + "," + p[2]);
                        done++;
                        break;
                    }
                }
                say("Wrote maps to " + dir);
            } catch (IOException | RuntimeException e) {
                say("Could not write maps: " + e);
            }
        }
        if (exitAfter) {
            plugin.saveStores();
            Bukkit.getScheduler().runTaskLater(plugin.owner(), Bukkit::shutdown, 20L);
        }
    }

    private void say(String msg) {
        if (sender != null) Chat.send(sender, msg);
        else plugin.getLogger().info(msg);
    }
}
