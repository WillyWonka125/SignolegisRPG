package io.github.willywonka125.SignolegisRPG.worldgen.survey;

import io.github.willywonka125.SignolegisRPG.worldgen.ChunkLoader;
import io.github.willywonka125.SignolegisRPG.worldgen.WorldGen;
import io.github.willywonka125.SignolegisRPG.worldgen.api.DungeonInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.SettlementInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.SettlementsAPI;
import io.github.willywonka125.SignolegisRPG.worldgen.api.event.DungeonEnterEvent;
import io.github.willywonka125.SignolegisRPG.worldgen.api.event.DungeonLeaveEvent;
import io.github.willywonka125.SignolegisRPG.worldgen.api.event.PoiGeneratedEvent;
import io.github.willywonka125.SignolegisRPG.worldgen.api.event.SettlementEnterEvent;
import io.github.willywonka125.SignolegisRPG.worldgen.api.event.SettlementLeaveEvent;
import io.github.willywonka125.SignolegisRPG.worldgen.api.event.SettlementSurveyedEvent;
import io.github.willywonka125.SignolegisRPG.worldgen.api.VolcanoInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.event.VolcanoEnterEvent;
import io.github.willywonka125.SignolegisRPG.worldgen.api.event.VolcanoLeaveEvent;
import org.bukkit.ChatColor;
import io.github.willywonka125.SignolegisRPG.worldgen.config.GenConfig;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.ChunkCtx;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.ChunkPopulation;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.SettlementChunkGenerator;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.Terrain;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Settlement;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.SettlementPlanner;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.IntConsumer;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;

/**
 * Main-thread service that picks each settlement's base height from real terrain.
 *
 * <p>Spigot can't preview terrain before it's generated, so when a player approaches an
 * unsurveyed settlement (or one of its chunks generates), this samples ground height at points
 * across the settlement — one or two chunks per tick — and stores the median as the base height.
 * Settlements that are mostly water or too mountainous are cancelled. Chunks that generated before
 * the survey finished are built afterwards ("deferred builds") when loaded.
 */
public final class SurveyService implements Listener, Runnable, ChunkPopulation.SurveyRequests {

    private record Req(UUID world, int rx, int rz) {}

    private record Deferred(UUID world, int cx, int cz) {}

    private final WorldGen plugin;
    private final ConcurrentLinkedQueue<Req> requests = new ConcurrentLinkedQueue<>();
    private final Set<Req> queued = ConcurrentHashMap.newKeySet();
    private final ArrayDeque<Deferred> deferred = new ArrayDeque<>();
    private final Set<Deferred> deferredSet = new java.util.HashSet<>();
    private Survey current;
    private long ticks;

    public SurveyService(WorldGen plugin) {
        this.plugin = plugin;
    }

    @Override
    public void request(UUID world, Settlement s) {
        Req r = new Req(world, s.regionX(), s.regionZ());
        if (queued.add(r)) requests.add(r);
    }

    public int queuedSurveys() {
        return queued.size();
    }

    public int queuedBuilds() {
        return deferred.size();
    }

    public static boolean isOurs(World w) {
        return SettlementChunkGenerator.isOurs(w);
    }

    // ------------------------------------------------------------------ tick

    @Override
    public void run() {
        ticks++;
        GenConfig cfg = plugin.genConfig();
        try {
            dispatchGenerated();
            if (ticks % 10 == 0) trackPlayers(cfg);
            if (ticks % 1200 == 0) plugin.saveStores();
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Event dispatch error", e);
        }
        if (!cfg.flatten) return;
        try {
            if (ticks % 20 == 0) scanPlayers(cfg);

            if (current == null) current = next();
            if (current != null) {
                current.tickAsync();
                if (current.done()) {
                    finish(current);
                    current = null;
                }
            }

            // At least one deferred build per tick, more only while under budget.
            long until = System.nanoTime() + 8_000_000L;
            while (!deferred.isEmpty() && System.nanoTime() < until) {
                Deferred d = deferred.poll();
                deferredSet.remove(d);
                build(d);
            }
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Survey task error", e);
            if (current != null) current.release();
            current = null;
        }
    }

    // ------------------------------------------------------------------ events

    private void dispatchGenerated() {
        WorldGen.GeneratedPoi g;
        int n = 0;
        while (n++ < 200 && (g = plugin.generatedQueue().poll()) != null) {
            World w = Bukkit.getWorld(g.world());
            if (w != null) Bukkit.getPluginManager().callEvent(new PoiGeneratedEvent(w, g.poi()));
        }
    }

    /** Last settlement / dungeon id each player was in (0 = none). */
    private final java.util.Map<UUID, long[]> where = new java.util.HashMap<>();
    private final java.util.Map<UUID, Object[]> whereInfo = new java.util.HashMap<>();

    private void trackPlayers(GenConfig cfg) {
        SettlementsAPI api = plugin.publicApi();
        Set<UUID> online = new java.util.HashSet<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            online.add(p.getUniqueId());
            World w = p.getWorld();
            SettlementInfo si = null;
            DungeonInfo di = null;
            VolcanoInfo vi = null;
            io.github.willywonka125.SignolegisRPG.worldgen.api.CountrysideInfo ci = null;
            io.github.willywonka125.SignolegisRPG.worldgen.api.WorldTreeInfo ti = null;
            if (isOurs(w)) {
                int x = p.getLocation().getBlockX(), y = p.getLocation().getBlockY(), z = p.getLocation().getBlockZ();
                si = api.settlementAt(w, x, z).filter(SettlementInfo::exists).orElse(null);
                di = api.dungeonAt(w, x, y, z).orElse(null);
                vi = api.volcanoAt(w, x, z).filter(v -> v.onCone(x, z)).orElse(null);
                ci = api.siteAt(w, x, z).orElse(null);
                ti = api.worldTreeAt(w, x, z).orElse(null);
            }
            long[] last = where.computeIfAbsent(p.getUniqueId(), k -> new long[5]);
            Object[] lastInfo = whereInfo.computeIfAbsent(p.getUniqueId(), k -> new Object[5]);
            long cid = ci == null ? 0 : ci.id();
            if (cid != last[3]) {
                if (lastInfo[3] instanceof io.github.willywonka125.SignolegisRPG.worldgen.api.CountrysideInfo old) {
                    Bukkit.getPluginManager().callEvent(new io.github.willywonka125.SignolegisRPG.worldgen.api.event.SiteLeaveEvent(p, old));
                }
                if (ci != null) Bukkit.getPluginManager().callEvent(new io.github.willywonka125.SignolegisRPG.worldgen.api.event.SiteEnterEvent(p, ci));
                last[3] = cid;
                lastInfo[3] = ci;
            }
            long tid = ti == null ? 0 : ti.id();
            if (tid != last[4]) {
                if (lastInfo[4] instanceof io.github.willywonka125.SignolegisRPG.worldgen.api.WorldTreeInfo old) {
                    Bukkit.getPluginManager().callEvent(new io.github.willywonka125.SignolegisRPG.worldgen.api.event.WorldTreeLeaveEvent(p, old));
                }
                if (ti != null) Bukkit.getPluginManager().callEvent(new io.github.willywonka125.SignolegisRPG.worldgen.api.event.WorldTreeEnterEvent(p, ti));
                last[4] = tid;
                lastInfo[4] = ti;
            }
            long vid = vi == null ? 0 : vi.id();
            if (vid != last[2]) {
                if (lastInfo[2] instanceof VolcanoInfo old) Bukkit.getPluginManager().callEvent(new VolcanoLeaveEvent(p, old));
                if (vi != null) {
                    Bukkit.getPluginManager().callEvent(new VolcanoEnterEvent(p, vi));
                    if (cfg.titleOnVolcanoEnter) p.sendTitle(ChatColor.GOLD + vi.name(), ChatColor.GRAY + "Volcano", 10, 50, 15);
                }
                last[2] = vid;
                lastInfo[2] = vi;
            }
            long sid = si == null ? 0 : si.id(), did = di == null ? 0 : di.id();
            if (sid != last[0]) {
                if (lastInfo[0] instanceof SettlementInfo old) Bukkit.getPluginManager().callEvent(new SettlementLeaveEvent(p, old));
                if (si != null) {
                    Bukkit.getPluginManager().callEvent(new SettlementEnterEvent(p, si));
                    if (cfg.titleOnSettlementEnter) p.sendTitle(ChatColor.WHITE + si.name(), ChatColor.GRAY + si.type(), 10, 50, 15);
                }
                last[0] = sid;
                lastInfo[0] = si;
            }
            if (did != last[1]) {
                if (lastInfo[1] instanceof DungeonInfo old) Bukkit.getPluginManager().callEvent(new DungeonLeaveEvent(p, old));
                if (di != null) {
                    Bukkit.getPluginManager().callEvent(new DungeonEnterEvent(p, di));
                    if (cfg.titleOnDungeonEnter) p.sendTitle(ChatColor.DARK_RED + di.name(), ChatColor.GRAY + "Tier " + di.tier(), 10, 50, 15);
                }
                last[1] = did;
                lastInfo[1] = di;
            }
        }
        // Players who left the server
        for (java.util.Iterator<UUID> it = where.keySet().iterator(); it.hasNext(); ) {
            UUID id = it.next();
            if (!online.contains(id)) {
                it.remove();
                whereInfo.remove(id);
            }
        }
    }

    @EventHandler
    public void onQuit(org.bukkit.event.player.PlayerQuitEvent e) {
        Object[] info = whereInfo.remove(e.getPlayer().getUniqueId());
        where.remove(e.getPlayer().getUniqueId());
        if (info == null) return;
        if (info[0] instanceof SettlementInfo s) Bukkit.getPluginManager().callEvent(new SettlementLeaveEvent(e.getPlayer(), s));
        if (info[1] instanceof DungeonInfo d) Bukkit.getPluginManager().callEvent(new DungeonLeaveEvent(e.getPlayer(), d));
        if (info.length > 2 && info[2] instanceof VolcanoInfo v) Bukkit.getPluginManager().callEvent(new VolcanoLeaveEvent(e.getPlayer(), v));
        if (info.length > 3 && info[3] instanceof io.github.willywonka125.SignolegisRPG.worldgen.api.CountrysideInfo c) {
            Bukkit.getPluginManager().callEvent(new io.github.willywonka125.SignolegisRPG.worldgen.api.event.SiteLeaveEvent(e.getPlayer(), c));
        }
        if (info.length > 4 && info[4] instanceof io.github.willywonka125.SignolegisRPG.worldgen.api.WorldTreeInfo t) {
            Bukkit.getPluginManager().callEvent(new io.github.willywonka125.SignolegisRPG.worldgen.api.event.WorldTreeLeaveEvent(e.getPlayer(), t));
        }
    }

    // ------------------------------------------------------------------ surveys

    private void scanPlayers(GenConfig cfg) {
        for (World w : Bukkit.getWorlds()) {
            if (!isOurs(w) || w.getPlayers().isEmpty()) continue;
            SettlementPlanner planner = plugin.planner(w.getSeed());
            HeightStore store = plugin.store(w);
            int range = w.getViewDistance() + cfg.surveyRange;
            for (Player p : w.getPlayers()) {
                int pcx = p.getLocation().getBlockX() >> 4, pcz = p.getLocation().getBlockZ() >> 4;
                int crx = Math.floorDiv(pcx, cfg.regionSize), crz = Math.floorDiv(pcz, cfg.regionSize);
                for (int rx = crx - 1; rx <= crx + 1; rx++) {
                    for (int rz = crz - 1; rz <= crz + 1; rz++) {
                        Settlement s = planner.settlementInRegion(rx, rz);
                        if (s == null || store.height(s.id()) != HeightStore.UNKNOWN) continue;
                        int d = Math.max(Math.abs(pcx - s.centerCX()), Math.abs(pcz - s.centerCZ()))
                                - s.radius() - cfg.blendChunks();
                        if (d <= range) request(w.getUID(), s);
                    }
                }
            }
        }
    }

    private Survey next() {
        Req r;
        while ((r = requests.poll()) != null) {
            World w = Bukkit.getWorld(r.world());
            if (w == null) {
                queued.remove(r);
                continue;
            }
            Settlement s = plugin.planner(w.getSeed()).settlementInRegion(r.rx(), r.rz());
            if (s == null || plugin.store(w).height(s.id()) != HeightStore.UNKNOWN) {
                queued.remove(r);
                if (s != null) enqueueLoadedPending(w, s);
                continue;
            }
            return new Survey(w, s, r);
        }
        return null;
    }

    /**
     * Survey a settlement immediately. Blocks the main thread while up to 25 chunks generate, so
     * only {@link io.github.willywonka125.SignolegisRPG.worldgen.Benchmark} uses it; everything
     * else uses {@link #surveyAsync}.
     */
    public int surveyNow(World w, Settlement s) {
        HeightStore store = plugin.store(w);
        int h = store.height(s.id());
        if (h != HeightStore.UNKNOWN) return h;
        Survey sv = new Survey(w, s, new Req(w.getUID(), s.regionX(), s.regionZ()));
        while (!sv.done()) sv.step();
        finish(sv);
        if (current != null && current.s.id() == s.id()) {
            current.release();
            current = null;
        }
        return store.height(s.id());
    }

    /**
     * Survey a settlement without blocking: its sample chunks load through {@link ChunkLoader}
     * (generated off the main thread), and {@code done} gets the base height, or
     * {@link HeightStore#CANCELLED}. If a chunk doesn't load in time, {@code done} gets
     * {@link HeightStore#UNKNOWN} and nothing is stored. {@code done} runs on the main thread.
     */
    public void surveyAsync(World w, Settlement s, IntConsumer done) {
        HeightStore store = plugin.store(w);
        int h = store.height(s.id());
        if (h != HeightStore.UNKNOWN) {
            done.accept(h);
            return;
        }
        Survey sv = new Survey(w, s, new Req(w.getUID(), s.regionX(), s.regionZ()));
        int[] left = {sv.points.size()};
        boolean[] timedOut = {false};
        Runnable complete = () -> {
            if (timedOut[0]) {
                done.accept(HeightStore.UNKNOWN);
                return;
            }
            // A background survey or another command may have finished this one meanwhile.
            if (store.height(s.id()) == HeightStore.UNKNOWN) {
                finish(sv);
                if (current != null && current.s.id() == s.id()) {
                    current.release();
                    current = null;
                }
            }
            done.accept(store.height(s.id()));
        };
        if (left[0] == 0) {
            complete.run();
            return;
        }
        for (int i = 0; i < sv.points.size(); i++) {
            int idx = i;
            int[] p = sv.points.get(i);
            ChunkLoader.load(plugin.owner(), w, p[0], p[1], ok -> {
                // Sample right away: the chunk may unload again before the others arrive.
                if (ok) {
                    long t0 = io.github.willywonka125.SignolegisRPG.worldgen.Metrics.start();
                    sv.sample(idx);
                    io.github.willywonka125.SignolegisRPG.worldgen.Metrics.stop(io.github.willywonka125.SignolegisRPG.worldgen.Metrics.Phase.SURVEY, t0);
                } else {
                    timedOut[0] = true;
                }
                if (--left[0] == 0) complete.run();
            });
        }
    }

    private void finish(Survey sv) {
        GenConfig cfg = plugin.genConfig();
        int n = sv.samples.size();
        List<Integer> land = new ArrayList<>(n);
        int water = 0;
        int[] grid = new int[n * 3];
        int[] wet = new int[n * 2];
        int gi = 0;
        for (int[] smp : sv.samples) {
            if (smp[3] != Terrain.NONE) {
                wet[water * 2] = smp[0];
                wet[water * 2 + 1] = smp[1];
                water++;
            } else {
                land.add(smp[2]);
                grid[gi++] = smp[0];
                grid[gi++] = smp[1];
                grid[gi++] = smp[2];
            }
        }
        Collections.sort(land);
        int result;
        String why;
        double maxWater = sv.s.type().name().equals("capitol") ? Math.max(cfg.surveyMaxWater, cfg.capitolMaxWater) : cfg.surveyMaxWater;
        if (n == 0 || water > n * maxWater || land.size() < 3) {
            result = HeightStore.CANCELLED;
            why = "mostly water (" + water + "/" + n + " samples)";
        } else {
            int p10 = land.get((int) (land.size() * 0.1));
            int p50 = land.get(land.size() / 2);
            int p90 = land.get(Math.min(land.size() - 1, (int) (land.size() * 0.9)));
            if (p90 - p10 > cfg.maxRelief) {
                result = HeightStore.CANCELLED;
                why = "too hilly (relief " + (p90 - p10) + " > " + cfg.maxRelief + ")";
            } else {
                result = Math.max(p50, cfg.seaLevel);
                why = "base Y " + result + " (relief " + (p90 - p10) + ", " + n + " samples)";
            }
        }
        HeightStore store = plugin.store(sv.world);
        store.setGrid(sv.s.id(), java.util.Arrays.copyOf(grid, gi));
        if (water > 0) store.setWater(sv.s.id(), java.util.Arrays.copyOf(wet, water * 2));
        try {
            int by = result == HeightStore.CANCELLED ? cfg.seaLevel : result;
            store.setClimate(sv.s.id(), io.github.willywonka125.SignolegisRPG.worldgen.gen.Palette.climateOf(
                    sv.world.getBiome(sv.s.centerBlockX(), by, sv.s.centerBlockZ())).name());
        } catch (RuntimeException ignored) {
            // biome lookup failed: buildings fall back to the local biome
        }
        store.setHeight(sv.s.id(), result);
        queued.remove(sv.req);
        plugin.getLogger().info("Surveyed " + sv.s.type().name() + " at " + sv.s.centerBlockX() + ", "
                + sv.s.centerBlockZ() + ": " + (result == HeightStore.CANCELLED ? "skipped, " : "") + why);
        enqueueLoadedPending(sv.world, sv.s);
        plugin.publicApi().settlementAt(sv.world, sv.s.centerBlockX(), sv.s.centerBlockZ())
                .ifPresent(si -> Bukkit.getPluginManager().callEvent(new SettlementSurveyedEvent(sv.world, si)));
    }

    private void enqueueLoadedPending(World w, Settlement s) {
        SettlementPlanner planner = plugin.planner(w.getSeed());
        int extra = plugin.genConfig().blendChunks();
        for (long key : plugin.store(w).pendingSnapshot()) {
            int cx = HeightStore.keyX(key), cz = HeightStore.keyZ(key);
            if (planner.near(s, cx, cz, extra) && w.isChunkLoaded(cx, cz)) enqueueBuild(w, cx, cz);
        }
    }

    private void enqueueBuild(World w, int cx, int cz) {
        Deferred d = new Deferred(w.getUID(), cx, cz);
        if (deferredSet.add(d)) deferred.add(d);
    }

    private void build(Deferred d) {
        World w = Bukkit.getWorld(d.world());
        if (w == null || !w.isChunkLoaded(d.cx(), d.cz())) return; // stays pending until next load
        HeightStore store = plugin.store(w);
        if (!store.isPending(d.cx(), d.cz())) return;
        ChunkCtx ctx = new ChunkCtx(NoPhysicsRegion.wrap(w), w, w, plugin.genConfig(), plugin.getLogger(),
                plugin.lootHook(), d.cx(), d.cz());
        long t0 = io.github.willywonka125.SignolegisRPG.worldgen.Metrics.start();
        try {
            if (ChunkPopulation.run(ctx, plugin.planner(w.getSeed()), plugin.dungeons(w.getSeed()),
                    plugin.countryside(w.getSeed()), store, this)) {
                store.removePending(d.cx(), d.cz());
                plugin.commit(w, ctx);
            }
        } catch (RuntimeException e) {
            store.removePending(d.cx(), d.cz()); // don't retry a crashing chunk forever
            plugin.getLogger().log(Level.SEVERE, "Deferred build failed at chunk " + d.cx() + "," + d.cz(), e);
        } finally {
            io.github.willywonka125.SignolegisRPG.worldgen.Metrics.stop(io.github.willywonka125.SignolegisRPG.worldgen.Metrics.Phase.DEFERRED_BUILD, t0);
        }
    }

    /** Drops the work waiting for a world that is unloading. */
    @EventHandler(priority = org.bukkit.event.EventPriority.MONITOR, ignoreCancelled = true)
    public void onWorldUnload(org.bukkit.event.world.WorldUnloadEvent e) {
        UUID id = e.getWorld().getUID();
        requests.removeIf(r -> r.world().equals(id));
        queued.removeIf(r -> r.world().equals(id));
        deferred.removeIf(d -> d.world().equals(id));
        deferredSet.removeIf(d -> d.world().equals(id));
        if (current != null && current.world.equals(e.getWorld())) {
            current.release();
            current = null;
        }
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent e) {
        World w = e.getWorld();
        if (!isOurs(w)) return;
        int cx = e.getChunk().getX(), cz = e.getChunk().getZ();
        if (plugin.store(w).isPending(cx, cz)) enqueueBuild(w, cx, cz);
    }

    // ------------------------------------------------------------------ survey state

    private final class Survey {
        final World world;
        final Settlement s;
        final Req req;
        final List<int[]> points = new ArrayList<>();
        final List<int[]> samples = new ArrayList<>();
        boolean[] sampled;
        int remaining;
        boolean ticketsAdded;
        long started;

        Survey(World world, Settlement s, Req req) {
            this.world = world;
            this.s = s;
            this.req = req;
            SettlementPlanner planner = plugin.planner(world.getSeed());
            double[] f = {-1, -0.5, 0, 0.5, 1};
            Set<Long> seen = new java.util.HashSet<>();
            for (double fx : f) {
                for (double fz : f) {
                    int cx = s.centerCX() + (int) Math.round(fx * s.radius());
                    int cz = s.centerCZ() + (int) Math.round(fz * s.radius());
                    if (planner.contains(s, cx, cz) && seen.add(HeightStore.chunkKey(cx, cz))) points.add(new int[]{cx, cz});
                }
            }
            sampled = new boolean[points.size()];
            remaining = points.size();
        }

        boolean done() {
            return remaining == 0;
        }

        /**
         * Background mode: ask the server to load the sample chunks with plugin tickets (it generates
         * them on its worker threads without blocking a tick), and sample those that have loaded.
         * After a timeout, the rest are loaded synchronously.
         */
        void tickAsync() {
            long t0 = io.github.willywonka125.SignolegisRPG.worldgen.Metrics.start();
            try {
                if (!ticketsAdded) {
                    ticketsAdded = true;
                    started = ticks;
                    for (int i = 0; i < points.size(); i++) {
                        int[] p = points.get(i);
                        if (world.isChunkLoaded(p[0], p[1])) continue;
                        world.addPluginChunkTicket(p[0], p[1], plugin.owner());
                    }
                }
                boolean timedOut = ticks - started > 600;
                int syncBudget = 1;
                for (int i = 0; i < points.size(); i++) {
                    if (sampled[i]) continue;
                    int[] p = points.get(i);
                    if (world.isChunkLoaded(p[0], p[1])) {
                        sample(i);
                    } else if (timedOut && syncBudget-- > 0) {
                        world.getChunkAt(p[0], p[1]);
                        sample(i);
                    }
                }
            } finally {
                io.github.willywonka125.SignolegisRPG.worldgen.Metrics.stop(io.github.willywonka125.SignolegisRPG.worldgen.Metrics.Phase.SURVEY, t0);
            }
        }

        /** Drop any chunk tickets still held (survey abandoned). */
        void release() {
            if (!ticketsAdded) return;
            for (int i = 0; i < points.size(); i++) {
                if (!sampled[i]) world.removePluginChunkTicket(points.get(i)[0], points.get(i)[1], plugin.owner());
            }
        }

        /** Immediate mode (commands, API): sample the next point, generating its chunk if needed. */
        void step() {
            long t0 = io.github.willywonka125.SignolegisRPG.worldgen.Metrics.start();
            try {
                for (int i = 0; i < points.size(); i++) {
                    if (sampled[i]) continue;
                    int[] p = points.get(i);
                    world.getChunkAt(p[0], p[1]);
                    sample(i);
                    return;
                }
            } finally {
                io.github.willywonka125.SignolegisRPG.worldgen.Metrics.stop(io.github.willywonka125.SignolegisRPG.worldgen.Metrics.Phase.SURVEY, t0);
            }
        }

        private void sample(int i) {
            sampled[i] = true;
            remaining--;
            int[] p = points.get(i);
            if (ticketsAdded) world.removePluginChunkTicket(p[0], p[1], plugin.owner());
            int[] out = new int[2];
            int[][] offs = {{4, 4}, {11, 11}, {4, 11}, {11, 4}};
            for (int[] o : offs) {
                int x = p[0] * 16 + o[0], z = p[1] * 16 + o[1];
                Terrain.scanColumn(world, x, z, world.getMinHeight(), world.getMaxHeight(), Integer.MIN_VALUE, out);
                // Ignore puddles: only count water deeper than one block.
                boolean water = out[1] != Terrain.NONE && out[1] - out[0] >= 2;
                samples.add(new int[]{x, z, out[0], water ? out[1] : Terrain.NONE});
            }
        }
    }
}
