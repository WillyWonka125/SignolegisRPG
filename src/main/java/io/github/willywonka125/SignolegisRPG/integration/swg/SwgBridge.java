package io.github.willywonka125.SignolegisRPG.integration.swg;

import java.util.Set;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import io.github.willywonka125.SignolegisRPG.worldgen.api.SettlementsAPI;
import io.github.willywonka125.SignolegisRPG.integration.places.NoPlaces;
import io.github.willywonka125.SignolegisRPG.integration.places.Places;

/**
 * Entry point into the world generator's places for quests (see PlacesSetup).
 */
public final class SwgBridge {

	private SwgBridge() {
	}

	/**
	 * Connects to the world generator and starts forwarding its enter/leave events.
	 * @param owner SignolegisRPG (owner of the event listener).
	 * @param version Not used any more (kept for the call in PlacesSetup).
	 * @param worlds Lower-case names of the worlds to use; empty = all of its worlds.
	 * @return The places, or {@link NoPlaces} if its API isn't registered.
	 */
	public static Places create(Plugin owner, String version, Set<String> worlds) {
		SettlementsAPI api = SettlementsAPI.get();
		if (api == null) {
			return new NoPlaces("the world generator's API isn't registered");
		}
		SwgPlaces places = new SwgPlaces(api, version, worlds);
		Bukkit.getPluginManager().registerEvents(new SwgEvents(places), owner);
		return places;
	}
}
