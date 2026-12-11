package io.github.willywonka125.SignolegisRPG.worldgen.gen;

import io.github.willywonka125.SignolegisRPG.worldgen.WorldGen;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.generator.BlockPopulator;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.LimitedRegion;
import org.bukkit.generator.WorldInfo;
import org.bukkit.plugin.Plugin;

/**
 * Runs after vanilla decoration for every new chunk. Only writes inside that chunk.
 *
 * <p>Survives {@code /reload}: a loaded world keeps the generator object it was created with,
 * but the reload disables that plugin instance and closes its jar, so its classes can no longer
 * load. While its own plugin instance is disabled, this hands each chunk to the populator of the
 * plugin instance that is enabled now. The hand-off uses only Bukkit types, because the two
 * instances' classes come from different class loaders.
 */
public final class SettlementPopulator extends BlockPopulator {

    /** How long a chunk waits for the plugin to come back during a reload. */
    private static final long RELOAD_WAIT_MS = 5_000;

    private final WorldGen plugin;
    private final AtomicInteger errors = new AtomicInteger();
    private volatile Plugin successor;
    private volatile List<BlockPopulator> successorPopulators;
    private volatile boolean warnedOrphan;

    public SettlementPopulator(WorldGen plugin) {
        this.plugin = plugin;
    }

    @Override
    public void populate(WorldInfo world, Random random, int cx, int cz, LimitedRegion region) {
        if (world.getEnvironment() != World.Environment.NORMAL) return;
        if (!plugin.isEnabled()) {
            delegate(world, random, cx, cz, region);
            return;
        }
        long t0 = io.github.willywonka125.SignolegisRPG.worldgen.Metrics.start();
        try {
            ChunkCtx ctx = new ChunkCtx(region, world, null, plugin.genConfig(), plugin.getLogger(), plugin.lootHook(), cx, cz);
            if (ChunkPopulation.run(ctx, plugin.planner(world), plugin.dungeons(world.getSeed()),
                    plugin.countryside(world.getSeed()), plugin.store(world), plugin.surveys())) {
                plugin.commit(world, ctx);
            }
        } catch (Throwable t) {
            // Never let one chunk take the server down; a crash here stops the whole server.
            int n = errors.incrementAndGet();
            if (n <= 5 || n % 1000 == 0) {
                plugin.getLogger().log(Level.SEVERE, "Error populating chunk " + cx + "," + cz
                        + " in " + world.getName() + " (error #" + n + ")", t);
            }
        } finally {
            io.github.willywonka125.SignolegisRPG.worldgen.Metrics.stop(io.github.willywonka125.SignolegisRPG.worldgen.Metrics.Phase.POPULATE_TOTAL, t0);
        }
    }

    /**
     * Pass the chunk to the plugin instance that replaced ours. Only Bukkit and JDK classes
     * may be touched here: this plugin's jar may already be closed.
     */
    private void delegate(WorldInfo world, Random random, int cx, int cz, LimitedRegion region) {
        try {
            List<BlockPopulator> pops = successorPopulators(world);
            if (pops == null) {
                if (!warnedOrphan) {
                    warnedOrphan = true;
                    plugin.getLogger().warning("The plugin was disabled while world '" + world.getName()
                            + "' is still loaded; new chunks there get no settlements until the server restarts.");
                }
                return;
            }
            for (BlockPopulator p : pops) {
                if (p != this) p.populate(world, random, cx, cz, region);
            }
        } catch (Throwable t) {
            int n = errors.incrementAndGet();
            if (n <= 5 || n % 1000 == 0) {
                plugin.getLogger().log(Level.SEVERE, "Error populating chunk " + cx + "," + cz
                        + " in " + world.getName() + " after a reload (error #" + n + ")", t);
            }
        }
    }

    private List<BlockPopulator> successorPopulators(WorldInfo world) throws InterruptedException {
        Plugin current = enabledSuccessor();
        if (current == null) {
            // Mid-reload: the new instance loads right after the old one is disabled. Wait for it.
            long deadline = System.currentTimeMillis() + RELOAD_WAIT_MS;
            while (current == null && !warnedOrphan && System.currentTimeMillis() < deadline) {
                Thread.sleep(25);
                current = enabledSuccessor();
            }
            if (current == null) return null;
        }
        if (current != successor || successorPopulators == null) {
            synchronized (this) {
                if (current != successor || successorPopulators == null) {
                    ChunkGenerator gen = current.getDefaultWorldGenerator(world.getName(), null);
                    World w = Bukkit.getWorld(world.getUID());
                    successorPopulators = gen == null ? List.of() : List.copyOf(gen.getDefaultPopulators(w));
                    successor = current;
                    plugin.getLogger().info("World '" + world.getName()
                            + "' was loaded before a reload; its new chunks now use the reloaded plugin.");
                }
            }
        }
        return successorPopulators;
    }

    private Plugin enabledSuccessor() {
        Plugin p = Bukkit.getPluginManager().getPlugin(plugin.getName());
        return p != null && p != plugin.owner() && p.isEnabled() ? p : null;
    }
}
