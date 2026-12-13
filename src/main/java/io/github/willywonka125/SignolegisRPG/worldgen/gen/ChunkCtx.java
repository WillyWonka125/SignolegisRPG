package io.github.willywonka125.SignolegisRPG.worldgen.gen;

import io.github.willywonka125.SignolegisRPG.worldgen.api.LootContext;
import io.github.willywonka125.SignolegisRPG.worldgen.config.GenConfig;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Hash;
import java.util.SplittableRandom;
import java.util.logging.Logger;
import org.bukkit.NamespacedKey;
import org.bukkit.RegionAccessor;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.generator.WorldInfo;

/**
 * Everything a renderer needs about the chunk being populated. {@code region} is either the
 * generator's LimitedRegion (normal generation) or the World itself (deferred build of a chunk
 * that generated before its settlement's height was known).
 */
public final class ChunkCtx {

    /** Loot table override chain (registered API resolvers). Must be thread-safe. */
    public interface LootHook {
        NamespacedKey resolve(LootContext context);
    }

    public final RegionAccessor region;
    public final WorldInfo world;
    /** Non-null only for deferred builds on the main thread. */
    public final World liveWorld;
    public final GenConfig cfg;
    public final Logger log;
    public final LootHook lootHook;
    public final Recorder rec;
    public final int cx, cz, baseX, baseZ, minY, maxY;
    public final long seed;
    private Terrain terrain;
    private int scanFloor = Integer.MIN_VALUE;

    public ChunkCtx(RegionAccessor region, WorldInfo world, World liveWorld, GenConfig cfg, Logger log,
                    LootHook lootHook, int cx, int cz) {
        this.region = region;
        this.world = world;
        this.liveWorld = liveWorld;
        this.cfg = cfg;
        this.log = log;
        this.lootHook = lootHook;
        this.cx = cx;
        this.cz = cz;
        this.baseX = cx << 4;
        this.baseZ = cz << 4;
        this.minY = world.getMinHeight();
        this.maxY = world.getMaxHeight();
        this.seed = world.getSeed();
        this.rec = new Recorder(world.getUID(), seed, cx, cz);
    }

    /** Entities to spawn once the whole chunk is built: {lx, y, lz, EntityType, child}. */
    private final java.util.List<Object[]> spawns = new java.util.ArrayList<>();

    public void queueSpawn(int lx, int y, int lz, org.bukkit.entity.EntityType type, boolean child) {
        spawns.add(new Object[]{lx, y, lz, type, child});
    }

    /**
     * Spawns the queued entities now that no later step can build over them. A spot must have free feet and head
     * room and solid ground (up to 2 blocks higher is tried); boats are put where they were asked. Others are dropped.
     */
    public void flushSpawns() {
        boolean warned = false;
        for (Object[] sp : spawns) {
            int lx = (Integer) sp[0], y = (Integer) sp[1], lz = (Integer) sp[2];
            org.bukkit.entity.EntityType type = (org.bukkit.entity.EntityType) sp[3];
            int wx = baseX + lx, wz = baseZ + lz;
            if (!type.name().contains("BOAT")) {
                int found = Integer.MIN_VALUE;
                for (int dy = 0; dy <= 2 && found == Integer.MIN_VALUE; dy++) {
                    int yy = y + dy;
                    if (yy - 1 < minY || yy + 1 >= maxY) continue;
                    org.bukkit.Material feet = region.getType(wx, yy, wz), head = region.getType(wx, yy + 1, wz);
                    org.bukkit.Material floor = region.getType(wx, yy - 1, wz);
                    if (!feet.isSolid() && feet != org.bukkit.Material.LAVA && feet != org.bukkit.Material.WATER
                            && !head.isSolid() && head != org.bukkit.Material.LAVA && floor.isSolid()) found = yy;
                }
                if (found == Integer.MIN_VALUE) continue; // buried or floating: better no villager than a stuck one
                y = found;
            }
            try {
                org.bukkit.Location loc = new org.bukkit.Location(liveWorld, wx + 0.5, y, wz + 0.5);
                org.bukkit.entity.Entity e = region.spawnEntity(loc, type);
                if ((Boolean) sp[4] && e instanceof org.bukkit.entity.Ageable a) a.setBaby();
            } catch (RuntimeException ex) {
                if (!warned) {
                    warned = true;
                    log.log(java.util.logging.Level.WARNING, "Could not spawn " + type + " during generation (further errors hidden)", ex);
                }
            }
        }
        spawns.clear();
    }

    public Terrain terrain() {
        if (terrain == null) terrain = new Terrain(region, baseX, baseZ, minY, maxY, scanFloor);
        return terrain;
    }

    /** Forget the cached terrain after reshaping; rescans start at least at {@code scanFrom}. */
    public void resetTerrain(int scanFrom) {
        terrain = null;
        scanFloor = scanFrom;
    }

    public SplittableRandom random(long salt) {
        return new SplittableRandom(Hash.of(seed, cx, cz, salt));
    }

    public Biome biome(int lx, int y, int lz) {
        return region.getBiome(baseX + lx, y, baseZ + lz);
    }
}
