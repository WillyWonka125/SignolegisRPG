package io.github.willywonka125.SignolegisRPG.integration.places;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import io.github.willywonka125.SignolegisRPG.integration.swg.SwgBridge;

/**
 * Picks the {@link Places} to use on startup: the built-in world generator's places (worldgen package),
 * unless swg.enabled is false in config.yml; otherwise {@link NoPlaces}, with the reason in the console.
 */
public final class PlacesSetup {

	private PlacesSetup() {
	}

	public static Places setup(JavaPlugin si) {
		FileConfiguration config = si.getConfig();
		if (!config.getBoolean("swg.enabled", true)) {
			return off(si, "swg.enabled is false in config.yml", false);
		}
		Set<String> worlds = new LinkedHashSet<>();
		for (String w : config.getStringList("swg.worlds")) {
			worlds.add(w.toLowerCase(Locale.ROOT));
		}
		try {
			Places places = SwgBridge.create(si, si.getDescription().getVersion(), worlds);
			si.getLogger().info("Generated places: " + places.describe());
			return places;
		} catch (RuntimeException ex) {
			// Never let the integration stop the rest of the plugin from loading.
			return off(si, "the world generator's places could not be used (" + ex + ")", true);
		}
	}

	private static Places off(JavaPlugin si, String reason, boolean warn) {
		String line = "Generated places are off: " + reason + ". Quests that need towns, dungeons etc. can't be used.";
		if (warn) {
			si.getLogger().warning(line);
		} else {
			si.getLogger().info(line);
		}
		return new NoPlaces(reason);
	}
}
