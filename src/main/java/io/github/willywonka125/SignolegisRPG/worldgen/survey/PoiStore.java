package io.github.willywonka125.SignolegisRPG.worldgen.survey;

import io.github.willywonka125.SignolegisRPG.worldgen.api.AnchorInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.AnchorRole;
import io.github.willywonka125.SignolegisRPG.worldgen.api.BlockPos;
import io.github.willywonka125.SignolegisRPG.worldgen.api.LootChestInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.PoiInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.PoiKind;
import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Generated points of interest of one world, persisted as one YAML file per 512-block region in
 * {@code data/<world>/pois/} plus a compact {@code index.txt} (id, region, settlement, site).
 *
 * <p>Memory stays flat as the world grows: only the index is kept in memory permanently; region
 * contents are loaded on demand and the least recently used regions are evicted after saving.
 * Thread-safe.
 */
public final class PoiStore {
    private static final int REGION = 512;
    /** Region files kept in memory at most (after each save). */
    private static final int MAX_LOADED = 48;

    private static final class Region {
        final Map<Long, PoiInfo> pois = new ConcurrentHashMap<>();
        volatile long lastUse;
        volatile boolean dirty;
    }

    private final File dir;
    private final UUID worldId;
    private final Logger log;
    private final Map<Long, Region> loaded = new ConcurrentHashMap<>();
    private final Set<Long> knownRegions = ConcurrentHashMap.newKeySet();
    private final Map<Long, Long> regionOf = new ConcurrentHashMap<>();
    private final Map<Long, Set<Long>> bySettlement = new ConcurrentHashMap<>();
    private final Map<Long, Set<Long>> bySite = new ConcurrentHashMap<>();
    private volatile boolean indexDirty;
    private final java.util.concurrent.atomic.AtomicLong clock = new java.util.concurrent.atomic.AtomicLong();

    public PoiStore(File dir, UUID worldId, Logger log) {
        this.dir = dir;
        this.worldId = worldId;
        this.log = log;
        loadIndex();
    }

    private static long regionKey(int x, int z) {
        return ((long) Math.floorDiv(x, REGION) << 32) ^ (Math.floorDiv(z, REGION) & 0xFFFFFFFFL);
    }

    private File regionFile(long rk) {
        return new File(dir, "r." + (int) (rk >> 32) + "." + (int) rk + ".yml");
    }

    private Region region(long rk) {
        Region r = loaded.get(rk);
        if (r == null) {
            synchronized (this) {
                r = loaded.get(rk);
                if (r == null) {
                    r = new Region();
                    File f = regionFile(rk);
                    if (f.exists()) readRegion(f, r);
                    loaded.put(rk, r);
                }
            }
        }
        r.lastUse = clock.incrementAndGet();
        return r;
    }

    private void index(PoiInfo p, long rk) {
        regionOf.put(p.id(), rk);
        knownRegions.add(rk);
        if (p.settlementId() != 0) bySettlement.computeIfAbsent(p.settlementId(), k -> ConcurrentHashMap.newKeySet()).add(p.id());
        if (p.siteId() != 0) bySite.computeIfAbsent(p.siteId(), k -> ConcurrentHashMap.newKeySet()).add(p.id());
    }

    /** Add a POI; false if it was already known (e.g. a regenerated chunk records it again). */
    public boolean add(PoiInfo p) {
        if (regionOf.containsKey(p.id())) return false;
        long rk = regionKey(p.entrance().x(), p.entrance().z());
        while (true) {
            Region r = region(rk);
            if (r.pois.putIfAbsent(p.id(), p) != null) return false;
            r.dirty = true;
            // If saveDirty() evicted this region in the meantime, retry into the reloaded one.
            if (loaded.get(rk) == r) break;
        }
        index(p, rk);
        indexDirty = true;
        return true;
    }

    public PoiInfo get(long id) {
        Long rk = regionOf.get(id);
        return rk == null ? null : region(rk).pois.get(id);
    }

    private List<PoiInfo> all(Set<Long> ids) {
        if (ids == null) return List.of();
        List<PoiInfo> out = new ArrayList<>(ids.size());
        for (long id : ids) {
            PoiInfo p = get(id);
            if (p != null) out.add(p);
        }
        return out;
    }

    public List<PoiInfo> forSettlement(long settlementId) {
        return all(bySettlement.get(settlementId));
    }

    public List<PoiInfo> forSite(long siteId) {
        return all(bySite.get(siteId));
    }

    public List<PoiInfo> near(int x, int y, int z, int radius) {
        List<PoiInfo> out = new ArrayList<>();
        long r2 = (long) radius * radius;
        for (int rx = Math.floorDiv(x - radius, REGION); rx <= Math.floorDiv(x + radius, REGION); rx++) {
            for (int rz = Math.floorDiv(z - radius, REGION); rz <= Math.floorDiv(z + radius, REGION); rz++) {
                long rk = ((long) rx << 32) ^ (rz & 0xFFFFFFFFL);
                if (!knownRegions.contains(rk)) continue;
                for (PoiInfo p : region(rk).pois.values()) {
                    if (p.entrance().distanceSquared(x, y, z) <= r2) out.add(p);
                }
            }
        }
        return out;
    }

    /** Every stored POI (loads each region in turn). */
    public List<PoiInfo> all() {
        List<PoiInfo> out = new ArrayList<>(regionOf.size());
        for (long rk : knownRegions) out.addAll(region(rk).pois.values());
        return out;
    }

    public int size() {
        return regionOf.size();
    }

    public int loadedRegions() {
        return loaded.size();
    }

    // ---------------------------------------------------------------- persistence

    private File indexFile() {
        return new File(dir, "index.txt");
    }

    private void loadIndex() {
        File[] files = dir.listFiles((d, n) -> n.startsWith("r.") && n.endsWith(".yml"));
        File idx = indexFile();
        if (idx.exists()) {
            try {
                for (String line : Files.readAllLines(idx.toPath(), StandardCharsets.UTF_8)) {
                    String[] p = line.trim().split(" ");
                    if (p.length < 4) continue;
                    long id = Long.parseLong(p[0]), rk = Long.parseLong(p[1]);
                    long settlement = Long.parseLong(p[2]), site = Long.parseLong(p[3]);
                    regionOf.put(id, rk);
                    knownRegions.add(rk);
                    if (settlement != 0) bySettlement.computeIfAbsent(settlement, k -> ConcurrentHashMap.newKeySet()).add(id);
                    if (site != 0) bySite.computeIfAbsent(site, k -> ConcurrentHashMap.newKeySet()).add(id);
                }
                return;
            } catch (IOException | RuntimeException e) {
                log.log(Level.WARNING, "POI index unreadable, rebuilding it from region files", e);
                regionOf.clear();
                bySettlement.clear();
                bySite.clear();
            }
        }
        // No index yet (data from an older version): read every region once to build it.
        if (files == null) return;
        for (File f : files) {
            Region r = new Region();
            readRegion(f, r);
            String[] parts = f.getName().split("\\.");
            long rk = ((long) Integer.parseInt(parts[1]) << 32) ^ (Integer.parseInt(parts[2]) & 0xFFFFFFFFL);
            for (PoiInfo p : r.pois.values()) index(p, rk);
            knownRegions.add(rk);
        }
        indexDirty = !regionOf.isEmpty();
    }

    /** Save changed regions and the index, then evict the least recently used clean regions. */
    public synchronized void saveDirty() {
        for (Map.Entry<Long, Region> e : loaded.entrySet()) {
            Region r = e.getValue();
            if (!r.dirty) continue;
            r.dirty = false;
            YamlConfiguration y = new YamlConfiguration();
            for (PoiInfo p : r.pois.values()) write(y.createSection("pois." + p.id()), p);
            File f = regionFile(e.getKey());
            try {
                dir.mkdirs();
                y.save(f);
            } catch (IOException ex) {
                r.dirty = true;
                log.log(Level.WARNING, "Could not save " + f, ex);
            }
        }
        if (indexDirty) {
            indexDirty = false;
            try {
                dir.mkdirs();
                try (BufferedWriter w = Files.newBufferedWriter(indexFile().toPath(), StandardCharsets.UTF_8)) {
                    Map<Long, Long> settlementOf = new java.util.HashMap<>(), siteOf = new java.util.HashMap<>();
                    bySettlement.forEach((s, ids) -> ids.forEach(id -> settlementOf.put(id, s)));
                    bySite.forEach((s, ids) -> ids.forEach(id -> siteOf.put(id, s)));
                    for (Map.Entry<Long, Long> e : regionOf.entrySet()) {
                        long id = e.getKey();
                        w.write(id + " " + e.getValue() + " " + settlementOf.getOrDefault(id, 0L) + " " + siteOf.getOrDefault(id, 0L));
                        w.newLine();
                    }
                }
            } catch (IOException ex) {
                indexDirty = true;
                log.log(Level.WARNING, "Could not save POI index", ex);
            }
        }
        if (loaded.size() > MAX_LOADED) {
            List<Map.Entry<Long, Region>> lru = new ArrayList<>(loaded.entrySet());
            lru.sort(Comparator.comparingLong(e -> e.getValue().lastUse));
            for (int i = 0; i < lru.size() - MAX_LOADED; i++) {
                if (!lru.get(i).getValue().dirty) loaded.remove(lru.get(i).getKey());
            }
        }
    }

    private void readRegion(File f, Region r) {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        ConfigurationSection pois = y.getConfigurationSection("pois");
        if (pois == null) return;
        for (String key : pois.getKeys(false)) {
            try {
                PoiInfo p = read(Long.parseLong(key), pois.getConfigurationSection(key));
                if (p != null) r.pois.put(p.id(), p);
            } catch (RuntimeException e) {
                log.log(Level.WARNING, "Skipping corrupt POI " + key + " in " + f.getName(), e);
            }
        }
    }

    private static String pos(BlockPos p) {
        return p.x() + "," + p.y() + "," + p.z();
    }

    private static BlockPos pos(String s) {
        String[] a = s.split(",");
        return new BlockPos(Integer.parseInt(a[0].trim()), Integer.parseInt(a[1].trim()), Integer.parseInt(a[2].trim()));
    }

    private static void write(ConfigurationSection s, PoiInfo p) {
        s.set("kind", p.kind().name());
        if (p.settlementId() != 0) s.set("settlement", p.settlementId());
        if (p.dungeonId() != 0) s.set("dungeon", p.dungeonId());
        if (p.siteId() != 0) s.set("site", p.siteId());
        if (!p.name().isEmpty()) s.set("name", p.name());
        if (!p.feature().isEmpty()) s.set("feature", p.feature());
        s.set("min", pos(p.min()));
        s.set("max", pos(p.max()));
        s.set("entrance", pos(p.entrance()));
        s.set("floor", p.floorY());
        List<String> anchors = new ArrayList<>(p.anchors().size());
        for (AnchorInfo a : p.anchors()) anchors.add(a.role().name() + " " + pos(a.pos()) + (a.hint().isEmpty() ? "" : " " + a.hint()));
        s.set("anchors", anchors);
        List<String> chests = new ArrayList<>(p.chests().size());
        for (LootChestInfo c : p.chests()) chests.add(pos(c.pos()) + " " + c.lootTable());
        s.set("chests", chests);
    }

    private PoiInfo read(long id, ConfigurationSection s) {
        if (s == null) return null;
        PoiKind kind = PoiKind.valueOf(s.getString("kind", "HOUSE"));
        long settlement = s.getLong("settlement", 0), dungeon = s.getLong("dungeon", 0);
        List<AnchorInfo> anchors = new ArrayList<>();
        for (String a : s.getStringList("anchors")) {
            String[] parts = a.split(" ", 3);
            anchors.add(new AnchorInfo(AnchorRole.valueOf(parts[0]), pos(parts[1]), parts.length > 2 ? parts[2] : "", id));
        }
        List<LootChestInfo> chests = new ArrayList<>();
        for (String c : s.getStringList("chests")) {
            String[] parts = c.split(" ", 2);
            chests.add(new LootChestInfo(pos(parts[0]), parts.length > 1 ? parts[1] : "", id, dungeon));
        }
        return new PoiInfo(id, kind, worldId, settlement, dungeon, s.getLong("site", 0), s.getString("name", ""),
                s.getString("feature", ""),
                pos(s.getString("min")), pos(s.getString("max")),
                pos(s.getString("entrance")), s.getInt("floor"), List.copyOf(anchors), List.copyOf(chests));
    }
}
