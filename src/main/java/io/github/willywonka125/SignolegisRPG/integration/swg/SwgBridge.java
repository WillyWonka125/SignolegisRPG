package io.github.willywonka125.SignolegisRPG.integration.swg;

import java.util.Set;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import dev.worldgen.settlements.api.SettlementsAPI;
import io.github.willywonka125.SignolegisRPG.integration.places.NoPlaces;
import io.github.willywonka125.SignolegisRPG.integration.places.Places;

/**
 * Entry point into the SettlementsWorldGen integration. Only call it after checking that the plugin
 * is installed and new enough (see PlacesSetup): this class uses SettlementsWorldGen's classes, which
 * don't exist on a server without it.
 */
public final class SwgBridge {

	private SwgBridge() {
	}

	/**
	 * Connects to SettlementsWorldGen and starts forwarding its enter/leave events.
	 * @param owner SignolegisRPG (owner of the event listener).
	 * @param version SettlementsWorldGen's version, for {@link Places#describe()}.
	 * @param worlds Lower-case names of the worlds to use; empty = all of its worlds.
	 * @return The places, or {@link NoPlaces} if its API isn't registered.
	 */
	public static Places create(Plugin owner, String version, Set<String> worlds) {
		SettlementsAPI api = SettlementsAPI.get();
		if (api == null) {
			return new NoPlaces("SettlementsWorldGen is installed but its API isn't registered");
		}
		SwgPlaces places = new SwgPlaces(api, version, worlds);
		Bukkit.getPluginManager().registerEvents(new SwgEvents(places), owner);
		return places;
	}
}
