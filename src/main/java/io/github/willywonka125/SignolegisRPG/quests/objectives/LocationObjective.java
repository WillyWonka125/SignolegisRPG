package io.github.willywonka125.SignolegisRPG.quests.objectives;

import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;

import io.github.willywonka125.SignolegisRPG.quests.Objective;

/**
 * LOCATION: reach a place (counted: once reached, it stays done).
 * <pre>{ type: LOCATION, world: world, x: 100, y: 64, z: -20, radius: 5 }</pre>
 * radius is optional (default 3 blocks). Optional: description (e.g. "Reach the old mill").
 */
public class LocationObjective implements Objective {

	private final String world;
	private final double x, y, z;
	private final double radiusSquared;
	private final String description;

	public LocationObjective(ConfigurationSection section) {
		world = section.getString("world");
		if (world == null) {
			throw new IllegalArgumentException("'world' is required");
		}
		if (!section.isSet("x") || !section.isSet("y") || !section.isSet("z")) {
			throw new IllegalArgumentException("'x', 'y' and 'z' are required");
		}
		x = section.getDouble("x");
		y = section.getDouble("y");
		z = section.getDouble("z");
		double radius = section.getDouble("radius", 3);
		if (radius <= 0) {
			throw new IllegalArgumentException("radius must be more than 0");
		}
		radiusSquared = radius * radius;
		description = section.getString("description",
				"Go to " + (int) x + ", " + (int) y + ", " + (int) z + " (" + world + ")");
	}

	/** @return true if the location is within the radius. */
	public boolean isAt(Location loc) {
		if (loc.getWorld() == null || !loc.getWorld().getName().equals(world)) {
			return false;
		}
		double dx = loc.getX() - x, dy = loc.getY() - y, dz = loc.getZ() - z;
		return dx * dx + dy * dy + dz * dz <= radiusSquared;
	}

	@Override
	public int getRequired() {
		return 1;
	}

	@Override
	public String getDescription() {
		return description;
	}
}
