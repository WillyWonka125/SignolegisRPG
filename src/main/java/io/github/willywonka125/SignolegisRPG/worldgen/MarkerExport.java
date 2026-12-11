package io.github.willywonka125.SignolegisRPG.worldgen;

import io.github.willywonka125.SignolegisRPG.worldgen.api.AnchorInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.BlockPos;
import io.github.willywonka125.SignolegisRPG.worldgen.api.CountrysideInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.DungeonInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.LootChestInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.PoiInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.RoadInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.SettlementInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.SettlementsAPI;
import io.github.willywonka125.SignolegisRPG.worldgen.api.VolcanoInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.WorldTreeInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.event.PoiGeneratedEvent;
import io.github.willywonka125.SignolegisRPG.worldgen.api.event.SettlementSurveyedEvent;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Settlement;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.SettlementPlanner;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.WorldSaveEvent;

/**
 * Writes {@code swg-markers.json} into each managed world's folder: settlements (with their chunk
 * footprint), roads, countryside sites, dungeons, volcanoes, world trees and every generated point of
 * interest, for the explored area plus a margin. The MC Map Viewer reads it to draw markers, and it
 * travels with the world when the folder is copied or zipped.
 *
 * <p>Exports run off the main thread, at most once per {@code map-markers.interval-seconds} and only
 * when something changed (new POIs, surveys, more region files), on world save, on shutdown and with
 * {@code /swg mapexport}.
 */
final class MarkerExport implements Listener {
    static final String FILE_NAME = "swg-markers.json";
    static final int FORMAT = 1;
    private static final Pattern REGION_FILE = Pattern.compile("r\\.(-?\\d+)\\.(-?\\d+)\\.mca");

    private final WorldGen plugin;
    private final Set<UUID> dirty = ConcurrentHashMap.newKeySet();
    private final Set<UUID> running = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Integer> regionCounts = new ConcurrentHashMap<>();

    /** What one export wrote, for the command's reply. */
    record Result(World world, File file, int settlements, int sites, int pois, int regions) {}

    MarkerExport(WorldGen plugin) {
        this.plugin = plugin;
    }

    boolean enabled() {
        return plugin.getConfig().getBoolean("map-markers.enabled", true);
    }

    void start() {
        long period = Math.max(10, plugin.getConfig().getInt("map-markers.interval-seconds", 60)) * 20L;
        Bukkit.getScheduler().runTaskTimer(plugin.owner(), () -> {
            if (!enabled()) return;
            for (World w : Bukkit.getWorlds()) {
                if (!plugin.isManaged(w)) continue;
                int regions = regionFiles(w.getWorldFolder()).size();
                Integer before = regionCounts.get(w.getUID());
                boolean neverWritten = !new File(w.getWorldFolder(), FILE_NAME).exists();
                if (dirty.contains(w.getUID()) || neverWritten || before == null || before != regions) {
                    exportAsync(w, null);
                }
            }
        }, period, period);
    }

    @EventHandler
    public void onPoi(PoiGeneratedEvent e) {
        dirty.add(e.getWorld().getUID());
    }

    @EventHandler
    public void onSurvey(SettlementSurveyedEvent e) {
        dirty.add(e.getWorld().getUID());
    }

    @EventHandler
    public void onSave(WorldSaveEvent e) {
        if (enabled() && dirty.contains(e.getWorld().getUID()) && plugin.isManaged(e.getWorld())) {
            exportAsync(e.getWorld(), null);
        }
    }

    /** Write every managed world that changed, on this thread (for shutdown). */
    void exportDirtyNow() {
        if (!enabled()) return;
        for (World w : Bukkit.getWorlds()) {
            if (plugin.isManaged(w) && dirty.contains(w.getUID()) && !running.contains(w.getUID())) {
                try {
                    export(w);
                } catch (Exception ex) {
                    plugin.getLogger().log(Level.WARNING, "Could not write map markers for " + w.getName(), ex);
                }
            }
        }
    }

    /** Export one world off the main thread; {@code done} (if given) is called back on the main thread. */
    void exportAsync(World w, Consumer<Result> done) {
        if (!running.add(w.getUID())) return;
        dirty.remove(w.getUID());
        Bukkit.getScheduler().runTaskAsynchronously(plugin.owner(), () -> {
            Result r = null;
            try {
                r = export(w);
            } catch (Exception ex) {
                dirty.add(w.getUID());
                plugin.getLogger().log(Level.WARNING, "Could not write map markers for " + w.getName(), ex);
            } finally {
                running.remove(w.getUID());
            }
            if (done != null) {
                Result fr = r;
                Bukkit.getScheduler().runTask(plugin.owner(), () -> done.accept(fr));
            }
        });
    }

    // ---------------------------------------------------------------- export

    Result export(World w) throws IOException {
        dirty.remove(w.getUID());
        File folder = w.getWorldFolder();
        Set<Long> explored = regionFiles(folder);
        regionCounts.put(w.getUID(), explored.size());
        int margin = Math.max(0, plugin.getConfig().getInt("map-markers.margin-regions", 1));
        Set<Long> covered = new HashSet<>();
        for (long k : explored) {
            int rx = (int) (k >> 32), rz = (int) k;
            for (int dx = -margin; dx <= margin; dx++)
                for (int dz = -margin; dz <= margin; dz++) covered.add(key(rx + dx, rz + dz));
        }

        SettlementsAPI api = plugin.publicApi();
        SettlementPlanner planner = plugin.planner(w.getSeed());
        Map<Long, SettlementInfo> settlements = new LinkedHashMap<>();
        Map<String, RoadInfo> roads = new LinkedHashMap<>();
        Map<Long, CountrysideInfo> sites = new LinkedHashMap<>();
        Map<Long, DungeonInfo> dungeons = new LinkedHashMap<>();
        Map<Long, VolcanoInfo> volcanoes = new LinkedHashMap<>();
        Map<Long, WorldTreeInfo> trees = new LinkedHashMap<>();
        final int r = 363; // reaches every corner of a 512-block region from its centre
        for (long k : covered) {
            int rx = (int) (k >> 32), rz = (int) k;
            int cx = rx * 512 + 256, cz = rz * 512 + 256;
            for (SettlementInfo s : api.settlementsNear(w, cx, cz, r))
                if (inside(covered, s.centerX(), s.centerZ())) settlements.putIfAbsent(s.id(), s);
            for (CountrysideInfo s : api.countrysideNear(w, cx, cz, r))
                if (inside(covered, s.centerX(), s.centerZ())) sites.putIfAbsent(s.id(), s);
            for (DungeonInfo d : api.dungeonsNear(w, cx, cz, r))
                if (inside(covered, d.entranceRoom().x(), d.entranceRoom().z())) dungeons.putIfAbsent(d.id(), d);
            for (VolcanoInfo v : api.volcanoesNear(w, cx, cz, r))
                if (inside(covered, v.center().x(), v.center().z())) volcanoes.putIfAbsent(v.id(), v);
            for (WorldTreeInfo t : api.worldTreesNear(w, cx, cz, r))
                if (inside(covered, t.center().x(), t.center().z())) trees.putIfAbsent(t.id(), t);
            for (RoadInfo road : api.roadsNear(w, cx, cz, 256))
                roads.putIfAbsent(road.fromSettlementId() + ":" + road.toSettlementId(), road);
        }
        List<PoiInfo> pois = plugin.pois(w).all();

        Json j = new Json();
        j.open('{');
        j.field("format").num(FORMAT);
        j.field("generator").str(plugin.getName() + " " + plugin.getDescription().getVersion());
        j.field("world").str(w.getName());
        j.field("worldId").str(w.getUID().toString());
        j.field("seed").num(w.getSeed());
        j.field("environment").str(w.getEnvironment().name());
        j.field("exported").str(Instant.now().toString());
        j.field("seaLevel").num(plugin.genConfig().seaLevel);

        j.field("settlements").open('[');
        for (SettlementInfo s : settlements.values()) {
            j.item().open('{');
            j.field("id").num(s.id());
            j.field("name").str(s.name());
            j.field("type").str(s.type());
            j.field("style").str(s.style().name());
            j.field("ruined").bool(s.ruined());
            j.field("state").str(s.state().name());
            j.field("x").num(s.centerX());
            j.field("z").num(s.centerZ());
            if (s.baseY().isPresent()) j.field("y").num(s.baseY().getAsInt());
            j.field("radiusChunks").num(s.radiusChunks());
            j.field("min").ints(s.minX(), s.minZ());
            j.field("max").ints(s.maxX(), s.maxZ());
            // footprint as chunk runs [chunkZ, firstChunkX, lastChunkX]
            j.field("chunks").open('[');
            Settlement plan = planner.settlementContaining(Math.floorDiv(s.centerX(), 16), Math.floorDiv(s.centerZ(), 16));
            if (plan != null) {
                int rad = plan.radius();
                for (int cz = plan.centerCZ() - rad; cz <= plan.centerCZ() + rad; cz++) {
                    int run = Integer.MIN_VALUE;
                    for (int cx = plan.centerCX() - rad; cx <= plan.centerCX() + rad + 1; cx++) {
                        boolean in = cx <= plan.centerCX() + rad && planner.contains(plan, cx, cz);
                        if (in && run == Integer.MIN_VALUE) run = cx;
                        else if (!in && run != Integer.MIN_VALUE) {
                            j.item().ints(cz, run, cx - 1);
                            run = Integer.MIN_VALUE;
                        }
                    }
                }
            }
            j.close(']');
            j.close('}');
        }
        j.close(']');

        j.field("roads").open('[');
        for (RoadInfo road : roads.values()) {
            j.item().open('{');
            j.field("from").num(road.fromSettlementId());
            j.field("to").num(road.toSettlementId());
            j.field("length").num(Math.round(road.length()));
            j.field("points").open('[');
            for (RoadInfo.Point p : road.points()) j.item().ints((int) Math.round(p.x()), (int) Math.round(p.z()));
            j.close(']');
            j.close('}');
        }
        j.close(']');

        j.field("sites").open('[');
        for (CountrysideInfo s : sites.values()) {
            j.item().open('{');
            j.field("id").num(s.id());
            j.field("type").str(s.type());
            j.field("name").str(s.name());
            j.field("x").num(s.centerX());
            j.field("z").num(s.centerZ());
            j.field("state").str(api.siteState(w, s.id()).name());
            j.close('}');
        }
        j.close(']');

        j.field("dungeons").open('[');
        for (DungeonInfo d : dungeons.values()) {
            j.item().open('{');
            j.field("id").num(d.id());
            j.field("name").str(d.name());
            j.field("theme").str(d.theme());
            j.field("tier").num(d.tier());
            j.field("min").pos(d.min());
            j.field("max").pos(d.max());
            j.field("entranceRoom").pos(d.entranceRoom());
            j.field("surfaceEntrance").bool(d.surfaceEntrancePlanned());
            j.field("boss").pos(d.bossSpawn());
            j.field("rooms").open('[');
            for (DungeonInfo.Room room : d.rooms()) {
                j.item().open('{');
                j.field("type").str(room.type());
                j.field("min").pos(room.min());
                j.field("max").pos(room.max());
                j.close('}');
            }
            j.close(']');
            j.field("chests").num(d.chests().size());
            j.field("spawners").num(d.spawners().size());
            j.close('}');
        }
        j.close(']');

        j.field("volcanoes").open('[');
        for (VolcanoInfo v : volcanoes.values()) {
            j.item().open('{');
            j.field("id").num(v.id());
            j.field("name").str(v.name());
            j.field("tier").num(v.tier());
            j.field("center").pos(v.center());
            j.field("radius").num(v.radius());
            j.field("lavaLevel").num(v.lavaLevel());
            j.field("shrine").pos(v.shrine());
            j.field("tubes").open('[');
            for (BlockPos p : v.tubeEntrances()) j.item().pos(p);
            j.close(']');
            j.close('}');
        }
        j.close(']');

        j.field("worldTrees").open('[');
        for (WorldTreeInfo t : trees.values()) {
            j.item().open('{');
            j.field("id").num(t.id());
            j.field("name").str(t.name());
            j.field("center").pos(t.center());
            j.field("trunkRadius").num(t.trunkRadius());
            j.field("canopyRadius").num(t.canopyRadius());
            j.field("topY").num(t.topY());
            j.field("generated").bool(t.generated());
            j.field("entrance").pos(t.entrance());
            j.close('}');
        }
        j.close(']');

        j.field("pois").open('[');
        for (PoiInfo p : pois) {
            j.item().open('{');
            j.field("id").num(p.id());
            j.field("kind").str(p.kind().name());
            if (!p.name().isEmpty()) j.field("name").str(p.name());
            if (p.settlementId() != 0) j.field("settlement").num(p.settlementId());
            if (p.siteId() != 0) j.field("site").num(p.siteId());
            if (p.dungeonId() != 0) j.field("dungeon").num(p.dungeonId());
            j.field("min").pos(p.min());
            j.field("max").pos(p.max());
            j.field("entrance").pos(p.entrance());
            j.field("floorY").num(p.floorY());
            if (!p.anchors().isEmpty()) {
                j.field("anchors").open('[');
                for (AnchorInfo a : p.anchors()) {
                    j.item().open('{');
                    j.field("role").str(a.role().name());
                    if (a.hint() != null && !a.hint().isEmpty()) j.field("hint").str(a.hint());
                    j.field("pos").pos(a.pos());
                    j.close('}');
                }
                j.close(']');
            }
            if (!p.chests().isEmpty()) {
                j.field("chests").open('[');
                for (LootChestInfo c : p.chests()) {
                    j.item().open('{');
                    j.field("pos").pos(c.pos());
                    j.field("loot").str(c.lootTable());
                    j.close('}');
                }
                j.close(']');
            }
            j.close('}');
        }
        j.close(']');
        j.close('}');

        File out = new File(folder, FILE_NAME);
        File tmp = new File(folder, FILE_NAME + ".tmp");
        Files.writeString(tmp.toPath(), j.toString(), StandardCharsets.UTF_8);
        Files.move(tmp.toPath(), out.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        return new Result(w, out, settlements.size(), sites.size(), pois.size(), explored.size());
    }

    private static long key(int rx, int rz) {
        return ((long) rx << 32) | (rz & 0xFFFFFFFFL);
    }

    private static boolean inside(Set<Long> covered, int x, int z) {
        return covered.contains(key(Math.floorDiv(x, 512), Math.floorDiv(z, 512)));
    }

    /** Region files of the world's dimensions (any {@code region/} folder below the world folder). */
    static Set<Long> regionFiles(File worldFolder) {
        Set<Long> out = new HashSet<>();
        collect(worldFolder, 0, out);
        return out;
    }

    private static void collect(File dir, int depth, Set<Long> out) {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (!f.isDirectory()) continue;
            String n = f.getName();
            if (n.equals("region")) {
                String[] names = f.list();
                if (names == null) continue;
                for (String name : names) {
                    Matcher m = REGION_FILE.matcher(name);
                    if (m.matches()) out.add(key(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))));
                }
            } else if (depth < 4 && !n.equals("entities") && !n.equals("poi") && !n.equals("data")
                    && !n.equals("playerdata") && !n.equals("players") && !n.equals("datapacks")) {
                collect(f, depth + 1, out);
            }
        }
    }

    // ---------------------------------------------------------------- tiny JSON writer

    private static final class Json {
        private final StringBuilder sb = new StringBuilder(1 << 16);
        private final ArrayList<Boolean> first = new ArrayList<>();

        Json open(char c) {
            sb.append(c);
            first.add(true);
            return this;
        }

        Json close(char c) {
            first.remove(first.size() - 1);
            sb.append(c);
            return this;
        }

        private void sep() {
            int i = first.size() - 1;
            if (i < 0) return;
            if (first.get(i)) first.set(i, false);
            else sb.append(',');
        }

        Json field(String name) {
            sep();
            quote(name);
            sb.append(':');
            return this;
        }

        Json item() {
            sep();
            return this;
        }

        Json str(String s) {
            quote(s == null ? "" : s);
            return this;
        }

        Json num(long v) {
            sb.append(v);
            return this;
        }

        Json bool(boolean v) {
            sb.append(v);
            return this;
        }

        Json ints(int... v) {
            sb.append('[');
            for (int i = 0; i < v.length; i++) {
                if (i > 0) sb.append(',');
                sb.append(v[i]);
            }
            sb.append(']');
            return this;
        }

        Json pos(BlockPos p) {
            return p == null ? nul() : ints(p.x(), p.y(), p.z());
        }

        Json nul() {
            sb.append("null");
            return this;
        }

        private void quote(String s) {
            sb.append('"');
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                switch (c) {
                    case '"' -> sb.append("\\\"");
                    case '\\' -> sb.append("\\\\");
                    case '\n' -> sb.append("\\n");
                    case '\r' -> sb.append("\\r");
                    case '\t' -> sb.append("\\t");
                    default -> {
                        if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                        else sb.append(c);
                    }
                }
            }
            sb.append('"');
        }

        @Override
        public String toString() {
            return sb.toString();
        }
    }
}
