package io.github.willywonka125.SignolegisRPG.quests.objectives;

import java.util.ArrayList;
import java.util.List;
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
 * BOSS: beat a boss that appears when the quest holder comes near its spot (counted). Others may help;
 * the boss's XP is split by damage dealt, and only the holder gets the drop.
 * <pre>{ type: BOSS, entity: WITHER_SKELETON, name: "Cinder Warden", world: newworld, x: 120, y: 40, z: -300,
 *   minions: ZOMBIE, abilities: [slam, summon, fire, teleport], drop: relic }</pre>
 * y is optional (or "surface": the highest block there). Optional: health (x the mob's normal health, default 6),
 * damage (x its normal damage, default 1.5), both also scaled by the quest's level; radius (blocks from
 * the spot that wake the boss, default 16); arena (blocks from the spot the holder must stay within, default 40);
 * drop (a key of the quest's quest_items, given to the holder); description.
 */
public class BossObjective implements Objective {

	/** The abilities a boss can have. */
	public static final List<String> ABILITIES = List.of("slam", "summon", "fire", "teleport");

	private final String key; // "<quest id>:<objective id>"
	private final int questLevel;
	private final EntityType entity;
	private final String name;
	private final String world;
	private final double x, z;
	private final Double y;
	private final double health, damage;
	private final int radius, arena;
	private final EntityType minions; // null = same as the boss's kind, but plain
	private final List<String> abilities;
	private final String drop;
	private final String description;

	public BossObjective(ConfigurationSection section) {
		key = section.getString("quest_id", "?") + ":" + section.getString("objective_id", "?");
		questLevel = Math.max(1, section.getInt("quest_level", 1));
		entity = mob(section.getString("entity"), "entity");
		name = Text.color(section.getString("name", Text.pretty(entity.name())));
		world = section.getString("world");
		if (world == null || world.isEmpty()) {
			throw new IllegalArgumentException("needs 'world'");
		}
		if (!section.isSet("x") || !section.isSet("z")) {
			throw new IllegalArgumentException("needs 'x' and 'z'");
		}
		x = section.getDouble("x");
		z = section.getDouble("z");
		y = section.isSet("y") && !"surface".equalsIgnoreCase(section.getString("y")) ? section.getDouble("y") : null;
		health = section.getDouble("health", 6);
		damage = section.getDouble("damage", 1.5);
		if (health <= 0 || damage < 0) {
			throw new IllegalArgumentException("'health' must be above 0 and 'damage' at least 0");
		}
		radius = Math.max(4, section.getInt("radius", 16));
		arena = Math.max(radius + 8, section.getInt("arena", 40));
		minions = section.isSet("minions") ? mob(section.getString("minions"), "minions") : null;
		abilities = new ArrayList<>();
		List<String> listed = section.isString("abilities")
				? List.of(section.getString("abilities").split("[,\\s]+")) : section.getStringList("abilities");
		for (String a : listed) {
			if (a.isBlank()) {
				continue;
			}
			String l = a.toLowerCase(Locale.ROOT);
			if (!ABILITIES.contains(l)) {
				throw new IllegalArgumentException("unknown ability '" + a + "' (use " + ABILITIES + ")");
			}
			abilities.add(l);
		}
		drop = section.getString("drop");
		if (drop != null) {
			ConfigurationSection names = section.getConfigurationSection("quest_item_names");
			if (names == null || !names.isString(drop)) {
				throw new IllegalArgumentException("drop '" + drop + "' isn't in the quest's quest_items");
			}
		}
		description = section.getString("description", "Defeat " + Text.strip(name));
	}

	private static EntityType mob(String value, String what) {
		if (value == null) {
			throw new IllegalArgumentException("needs '" + what + "' (a mob type)");
		}
		try {
			EntityType t = EntityType.valueOf(value.toUpperCase(Locale.ROOT));
			if (!t.isAlive() || !t.isSpawnable() || t == EntityType.PLAYER) {
				throw new IllegalArgumentException(what + " '" + value + "' isn't a mob");
			}
			return t;
		} catch (IllegalArgumentException ex) {
			throw new IllegalArgumentException("unknown " + what + " '" + value + "'");
		}
	}

	/** @return The spot, with y if it was given; null if the world isn't loaded. */
	public Location spot() {
		World w = Bukkit.getWorld(world);
		if (w == null) {
			return null;
		}
		double yy = y != null ? y : w.getHighestBlockYAt((int) Math.floor(x), (int) Math.floor(z)) + 1;
		return new Location(w, x + 0.5, yy, z + 0.5);
	}

	public String getWorld() { return world; }
	public double getX() { return x; }
	public double getZ() { return z; }
	public String getKey() { return key; }
	public int getQuestLevel() { return questLevel; }
	public EntityType getEntity() { return entity; }
	public String getName() { return name; }
	public double getHealth() { return health; }
	public double getDamage() { return damage; }
	public int getRadius() { return radius; }
	public int getArena() { return arena; }
	public EntityType getMinions() { return minions != null ? minions : entity; }
	public List<String> getAbilities() { return abilities; }
	public String getDrop() { return drop; }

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
		// A husk boss ~8, a warden boss ~26 (see QuestWorth), plus its abilities.
		return Math.min(30, 6 + 2 * QuestWorth.mobWeight(entity) + abilities.size() * 0.5);
	}
}
