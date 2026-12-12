package io.github.willywonka125.SignolegisRPG.util;

import java.lang.reflect.Field;

import org.bukkit.Location;
import org.bukkit.World;

/** Locations that may point at a world that isn't loaded (or was deleted) any more. */
public final class Locations {

	private Locations() {
	}

	/** @return The location's world, or null if there's none or it isn't loaded. Never throws. */
	public static World world(Location loc) {
		if (loc == null) {
			return null;
		}
		try {
			return loc.getWorld();
		} catch (IllegalArgumentException ex) {
			return null; // "World unloaded"
		}
	}

	/** @return The world's name, also for Citizens' stored locations in worlds that aren't loaded; null if unknown. */
	public static String worldName(Location loc) {
		if (loc == null) {
			return null;
		}
		World w = world(loc);
		if (w != null) {
			return w.getName();
		}
		try {
			// Citizens' LazilyLoadedLocation keeps the name until the world loads.
			Field field = loc.getClass().getDeclaredField("worldName");
			field.setAccessible(true);
			return (String) field.get(loc);
		} catch (ReflectiveOperationException | RuntimeException ex) {
			return null;
		}
	}
}
