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
