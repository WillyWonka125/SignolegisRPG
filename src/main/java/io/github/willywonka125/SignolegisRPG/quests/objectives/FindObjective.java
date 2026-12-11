package io.github.willywonka125.SignolegisRPG.quests.objectives;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;

import io.github.willywonka125.SignolegisRPG.quests.Objective;

/**
 * FIND: search for a quest item hidden at a spot (counted). Near the spot the holder sees sparkles; walking
 * up to it gives them the item.
 * <pre>{ type: FIND, item: relic, world: newworld, x: 120, y: 64, z: -300 }</pre>
 * y may be "surface" (the highest block there).
 * item is a key of the quest's quest_items. Optional: description, hint (shown when close, default
 * "Something is hidden close by...").
 */
public class FindObjective implements Objective {

	private final String questId;
	private final String key; // "<quest id>:<objective id>"
	private final String item;
	private final String itemName;
	private final String world;
	private final double x, z;
	private final Double y; // null = surface
	private final String description;
	private final String hint;

	public FindObjective(ConfigurationSection section) {
		questId = section.getString("quest_id", "?");
		key = questId + ":" + section.getString("objective_id", "?");
		item = section.getString("item");
		ConfigurationSection names = section.getConfigurationSection("quest_item_names");
		if (item == null || names == null || !names.isString(item)) {
			throw new IllegalArgumentException("'item' must be a key of the quest's quest_items");
		}
		itemName = names.getString(item);
		world = section.getString("world");
		if (world == null || world.isEmpty() || !section.isSet("x") || !section.isSet("y") || !section.isSet("z")) {
			throw new IllegalArgumentException("needs 'world', 'x', 'y' and 'z'");
		}
		x = section.getDouble("x");
		y = "surface".equalsIgnoreCase(section.getString("y")) ? null : section.getDouble("y");
		z = section.getDouble("z");
		description = section.getString("description", "Find " + org.bukkit.ChatColor.stripColor(itemName));
		hint = section.getString("hint", "Something is hidden close by...");
	}

	/** @return The spot (block centre), or null if the world isn't loaded. Loads the chunk for y "surface". */
	public Location spot() {
		World w = Bukkit.getWorld(world);
		if (w == null) {
			return null;
		}
		double yy = y != null ? y : w.getHighestBlockYAt((int) Math.floor(x), (int) Math.floor(z)) + 1;
		return new Location(w, Math.floor(x) + 0.5, yy, Math.floor(z) + 0.5);
	}

	public double getX() { return x; }
	public double getZ() { return z; }
	/** @return y, or null for "surface". */
	public Double getY() { return y; }

	public String getQuestId() { return questId; }
	public String getKey() { return key; }
	public String getItem() { return item; }
	public String getWorld() { return world; }
	public String getHint() { return hint; }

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
		return 3;
	}
}
