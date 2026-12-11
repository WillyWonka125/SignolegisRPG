package io.github.willywonka125.SignolegisRPG.worldgen.gen;

import io.github.willywonka125.SignolegisRPG.worldgen.WorldGen;
import java.util.List;
import org.bukkit.World;
import org.bukkit.generator.BlockPopulator;
import org.bukkit.generator.ChunkGenerator;

/**
 * Keeps all of vanilla world generation (terrain, caves, biomes, ores, trees, vanilla
 * structures, mobs) and adds settlements, roads and ruins on top via a {@link BlockPopulator}.
 */
public final class SettlementChunkGenerator extends ChunkGenerator {

    private final WorldGen plugin;
    private final SettlementPopulator populator;

    public SettlementChunkGenerator(WorldGen plugin) {
        this.plugin = plugin;
        this.populator = new SettlementPopulator(plugin);
    }

    public WorldGen plugin() {
        return plugin;
    }

    /**
     * True if the world was created with this plugin's generator. Compares class names, not
     * {@code instanceof}: after {@code /reload} a loaded world still holds the generator made by
     * the previous plugin instance, whose class came from a different class loader.
     */
    public static boolean isOurs(World world) {
        ChunkGenerator g = world == null ? null : world.getGenerator();
        return g != null && g.getClass().getName().equals(SettlementChunkGenerator.class.getName());
    }

    // On Spigot 26.3 vanilla noise, caves and bedrock are all part of the surface step.
    @Override
    public boolean shouldGenerateSurface() {
        return true;
    }

    // Paper still runs vanilla terrain noise and caves as their own steps, off unless asked for.
    // Spigot 26.3 deprecated these and ignores them, so turning them on is harmless there.
    @Override
    @SuppressWarnings("deprecation")
    public boolean shouldGenerateNoise() {
        return true;
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean shouldGenerateCaves() {
        return true;
    }

    @Override
    public boolean shouldGenerateDecorations() {
        return true;
    }

    @Override
    public boolean shouldGenerateMobs() {
        return true;
    }

    @Override
    public boolean shouldGenerateStructures() {
        return true;
    }

    @Override
    public List<BlockPopulator> getDefaultPopulators(World world) {
        return List.of(populator);
    }
}
