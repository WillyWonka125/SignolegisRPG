package io.github.willywonka125.SignolegisRPG.quests.objectives;

import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;

import io.github.willywonka125.SignolegisRPG.quests.Objective;

/**
 * LOCATION: reach a place (counted: once reached, it stays done).
 * <pre>{ type: LOCATION, world: world, x: 100, y: 64, z: -20, radius: 5 }</pre>
 * radius is optional (default 3 blocks). y is optional: without it, only the horizontal distance counts
 * (handy outdoors on uneven ground). Optional: description (e.g. "Reach the old mill").
 */
public class LocationObjective implements Objective {

	private final String world;
	private final double x, y, z;
	/** false = no y given: height doesn't matter. */
	private final boolean useY;
	private final double radiusSquared;
	private final String description;

	public LocationObjective(ConfigurationSection section) {
		world = section.getString("world");
		if (world == null) {
			throw new IllegalArgumentException("'world' is required");
		}
		if (!section.isSet("x") || !section.isSet("z")) {
			throw new IllegalArgumentException("'x' and 'z' are required ('y' is optional)");
		}
		x = section.getDouble("x");
		z = section.getDouble("z");
		useY = section.isSet("y");
		y = section.getDouble("y");
		double radius = section.getDouble("radius", 3);
		if (radius <= 0) {
			throw new IllegalArgumentException("radius must be more than 0");
		}
		radiusSquared = radius * radius;
		description = section.getString("description",
				"Go to " + (int) x + ", " + (useY ? (int) y + ", " : "") + (int) z + " (" + world + ")");
	}

	public String getWorld() {
		return world;
	}

	public double getX() {
		return x;
	}

	public double getZ() {
		return z;
	}

	/** @return The target height, or null if height doesn't matter. */
	public Double getY() {
		return useY ? y : null;
	}

	/** @return true if the location is within the radius. */
	public boolean isAt(Location loc) {
		if (loc.getWorld() == null || !loc.getWorld().getName().equals(world)) {
			return false;
		}
		double dx = loc.getX() - x, dy = useY ? loc.getY() - y : 0, dz = loc.getZ() - z;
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

	@Override
	public double complexity() {
		return 0.75;
	}
}
