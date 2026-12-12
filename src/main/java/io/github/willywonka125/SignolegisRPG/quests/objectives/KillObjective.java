package io.github.willywonka125.SignolegisRPG.quests.objectives;

import java.util.Locale;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.EntityType;

import io.github.willywonka125.SignolegisRPG.quests.Objective;
import io.github.willywonka125.SignolegisRPG.quests.QuestWorth;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * KILL: kill an amount of a mob type (counted).
 * <pre>{ type: KILL, entity: ZOMBIE, amount: 10 }</pre>
 * entity is optional (any mob if left out). Optional: description.
 * <p>
 * With a spot, the quest spawns its own mobs there (see KillEncounters), and only those count:
 * <pre>{ type: KILL, entity: PILLAGER, amount: 6, world: w, x: 410, z: -980, radius: 24 }</pre>
 * entity is then required. y is optional (or "surface"). radius (default 24): how close the quest holder
 * must come before the mobs appear.
 */
public class KillObjective implements Objective {

	private final String key; // "<quest id>:<objective id>"
	private final EntityType entity; // null = any
	private final int amount;
	private final String description;
	// Spawn spot; world == null = no spawning (natural kills anywhere count).
	private final String world;
	private final double x, z;
	private final Double y; // null = surface
	private final int radius;

	public KillObjective(ConfigurationSection section) {
		key = section.getString("quest_id", "?") + ":" + section.getString("objective_id", "?");
		String entityName = section.getString("entity");
		if (entityName == null) {
			entity = null;
		} else {
			try {
				entity = EntityType.valueOf(entityName.toUpperCase(Locale.ROOT));
			} catch (IllegalArgumentException ex) {
				throw new IllegalArgumentException("unknown entity '" + entityName + "'");
			}
		}
		amount = section.getInt("amount", 1);
		if (amount < 1) {
			throw new IllegalArgumentException("amount must be at least 1");
		}
		String w = section.getString("world");
		if (w == null || w.isEmpty()) {
			world = null;
			x = z = 0;
			y = null;
			radius = 0;
		} else {
			world = w;
			if (!section.isSet("x") || !section.isSet("z")) {
				throw new IllegalArgumentException("a spawn spot needs 'x' and 'z' as well as 'world'");
			}
			if (entity == null || !entity.isAlive() || !entity.isSpawnable() || entity == EntityType.PLAYER) {
				throw new IllegalArgumentException("a spawn spot needs 'entity' set to a mob");
			}
			x = section.getDouble("x");
			z = section.getDouble("z");
			y = section.isSet("y") && !"surface".equalsIgnoreCase(section.getString("y")) ? section.getDouble("y") : null;
			radius = Math.max(4, section.getInt("radius", 24));
		}
		String what = entity == null ? "any mob" : Text.pretty(entity.name());
		description = section.getString("description", "Kill " + what + (amount > 1 ? " x" + amount : ""));
	}

	/** @return true if killing this entity type counts (natural kills; never for objectives that spawn their mobs). */
	public boolean matches(EntityType type) {
		return world == null && (entity == null || entity == type);
	}

	/** @return true if the quest spawns this objective's mobs at a spot (only those count). */
	public boolean spawns() {
		return world != null;
	}

	/** @return The spawn spot, with y if it was given; null if there's none or the world isn't loaded. */
	public Location spot() {
		World w = world == null ? null : Bukkit.getWorld(world);
		if (w == null) {
			return null;
		}
		double yy = y != null ? y : w.getHighestBlockYAt((int) Math.floor(x), (int) Math.floor(z)) + 1;
		return new Location(w, x + 0.5, yy, z + 0.5);
	}

	public String getKey() { return key; }
	public EntityType getEntity() { return entity; }
	public String getWorld() { return world; }
	public double getX() { return x; }
	public double getZ() { return z; }
	/** @return true if the spot has a fixed height (else it's the surface). */
	public boolean hasY() { return y != null; }
	public int getRadius() { return radius; }
	/** @return How far mobs may stray from the spot, and the holder may go, before they're pulled back or leave. */
	public int getLeash() { return radius + 16; }

	@Override
	public int getRequired() {
		return amount;
	}

	@Override
	public String getDescription() {
		return description;
	}

	/** By how tough the mob is: 10 zombies ~3.5, one ender dragon ~25 (see QuestWorth). */
	@Override
	public double complexity() {
		return QuestWorth.killPoints(entity, amount);
	}
}
