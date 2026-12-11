package io.github.willywonka125.SignolegisRPG.worldgen;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.logging.Level;
import java.util.stream.Stream;

import org.bukkit.plugin.java.JavaPlugin;

/**
 * TEMPORARY (remove a few versions after 0.5): the world generator used to be its own plugin,
 * SettlementsWorldGen. On the first start after the merge, this copies its files into SignolegisRPG's folder:
 * <ul>
 * <li>plugins/SettlementsWorldGen/data → plugins/SignolegisRPG/worldgen/data (surveys, places)</li>
 * <li>plugins/SettlementsWorldGen/config.yml → plugins/SignolegisRPG/worldgen.yml</li>
 * </ul>
 * Only when SignolegisRPG has neither yet. The old folder is left alone (delete it once everything works).
 */
public final class OldSwgMigration {

	private OldSwgMigration() {
	}

	public static void run(JavaPlugin plugin) {
		File old = new File(plugin.getDataFolder().getParentFile(), "SettlementsWorldGen");
		if (!old.isDirectory()) {
			return;
		}
		File oldData = new File(old, "data");
		File newData = new File(new File(plugin.getDataFolder(), "worldgen"), "data");
		File oldConfig = new File(old, "config.yml");
		File newConfig = new File(plugin.getDataFolder(), WorldGen.CONFIG_FILE);
		try {
			if (oldData.isDirectory() && !newData.exists()) {
				copyTree(oldData.toPath(), newData.toPath());
				plugin.getLogger().info("Copied the old SettlementsWorldGen data into plugins/" + plugin.getName() + "/worldgen/data.");
			}
			if (oldConfig.isFile() && !newConfig.exists()) {
				newConfig.getParentFile().mkdirs();
				Files.copy(oldConfig.toPath(), newConfig.toPath());
				plugin.getLogger().info("Copied the old SettlementsWorldGen config.yml to " + WorldGen.CONFIG_FILE + ".");
			}
		} catch (IOException e) {
			plugin.getLogger().log(Level.SEVERE, "Could not copy the old SettlementsWorldGen files; copy them by hand.", e);
		}
	}

	private static void copyTree(Path from, Path to) throws IOException {
		try (Stream<Path> paths = Files.walk(from)) {
			for (Path p : (Iterable<Path>) paths::iterator) {
				Path target = to.resolve(from.relativize(p).toString());
				if (Files.isDirectory(p)) {
					Files.createDirectories(target);
				} else {
					Files.copy(p, target, StandardCopyOption.COPY_ATTRIBUTES);
				}
			}
		}
	}
}
