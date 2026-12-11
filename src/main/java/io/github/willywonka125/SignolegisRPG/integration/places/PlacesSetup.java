package io.github.willywonka125.SignolegisRPG.integration.places;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import io.github.willywonka125.SignolegisRPG.integration.swg.SwgBridge;

/**
 * Picks the {@link Places} to use on startup: SettlementsWorldGen if it is installed, at least
 * {@link #MIN_VERSION}, and swg.enabled is true in config.yml; otherwise {@link NoPlaces}, with the
 * reason in the console.
 * <p>
 * This class must not use SettlementsWorldGen's classes itself, so it can run on servers without that
 * plugin. It only calls into {@link SwgBridge} once the checks pass.
 */
public final class PlacesSetup {

	/** Oldest SettlementsWorldGen whose API has everything SignolegisRPG uses. */
	public static final String MIN_VERSION = "0.10.0";
	private static final String PLUGIN = "SettlementsWorldGen";

	private PlacesSetup() {
	}

	public static Places setup(JavaPlugin si) {
		FileConfiguration config = si.getConfig();
		if (!config.getBoolean("swg.enabled", true)) {
			return off(si, "swg.enabled is false in config.yml", false);
		}
		Plugin swg = si.getServer().getPluginManager().getPlugin(PLUGIN);
		if (swg == null || !swg.isEnabled()) {
			return off(si, PLUGIN + " is not installed", false);
		}
		String version = swg.getDescription().getVersion();
		if (compareVersions(version, MIN_VERSION) < 0) {
			return off(si, PLUGIN + " " + version + " is too old (need " + MIN_VERSION + " or newer)", true);
		}
		Set<String> worlds = new LinkedHashSet<>();
		for (String w : config.getStringList("swg.worlds")) {
			worlds.add(w.toLowerCase(Locale.ROOT));
		}
		try {
			Places places = SwgBridge.create(si, version, worlds);
			si.getLogger().info("Generated places: " + places.describe());
			return places;
		} catch (LinkageError | RuntimeException ex) {
			// e.g. a changed API: never let the integration stop the rest of the plugin from loading.
			return off(si, PLUGIN + " " + version + " could not be used (" + ex + ")", true);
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

	/**
	 * Compares version strings number by number ("0.10.0" &gt; "0.9.2"). Anything after a number that isn't
	 * a digit (e.g. "-SNAPSHOT") is ignored.
	 * @return Negative if a is older than b, 0 if the same, positive if newer.
	 */
	static int compareVersions(String a, String b) {
		String[] pa = a.split("\\."), pb = b.split("\\.");
		for (int i = 0; i < Math.max(pa.length, pb.length); i++) {
			int na = i < pa.length ? leadingNumber(pa[i]) : 0;
			int nb = i < pb.length ? leadingNumber(pb[i]) : 0;
			if (na != nb) {
				return Integer.compare(na, nb);
			}
		}
		return 0;
	}

	private static int leadingNumber(String part) {
		int end = 0;
		while (end < part.length() && Character.isDigit(part.charAt(end))) {
			end++;
		}
		return end == 0 ? 0 : Integer.parseInt(part.substring(0, Math.min(end, 9)));
	}
}
