package io.github.willywonka125.SignolegisRPG.progression;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.bukkit.Location;

import io.github.willywonka125.SignolegisRPG.Signolegis;

/**
 * The progression numbers and formulas (config.yml: progression). Read from the config each time,
 * so /sg reload applies changes at once.
 * <ul>
 * <li>XP needed to go from a level to the next: xp.base x level ^ xp.exponent.</li>
 * <li>Power: 1 per level up to the soft cap, then power_per_level_after_cap per level.</li>
 * <li>Zones: rings around 0,0 by straight-line distance; each has a suggested quest level.</li>
 * <li>Gear effectiveness: 100% at or below the player's level, else
 * max(floor, 1 - ratio_penalty x (gear level / player level - 1)).</li>
 * <li>Pace: an XP multiplier by player level, times a story boost while one lasts.</li>
 * </ul>
 */
public class Progression {

	/** A distance ring. number counts from 1. */
	public record Zone(int number, String name, double from, int questLevel) {
		/** @return e.g. "Zone 2" or "Zone 1: Vanilla". */
		public String label() {
			return "Zone " + number + (name == null || name.isEmpty() ? "" : ": " + name);
		}
	}

	/** A story boost: finishing the quest multiplies XP for the next levels. */
	public record StoryBoost(String quest, int levels, double multiplier) { }

	/** Quest sizes for XP rewards, as a share of one level's XP at the quest's level. */
	public static final List<String> SIZES = List.of("quick", "standard", "long", "story");

	private final Signolegis si;

	public Progression(Signolegis instance) {
		si = instance;
	}

	/** Full paths (progression.x), so missing settings fall back to the defaults in the jar's config.yml. */
	private org.bukkit.configuration.file.FileConfiguration config() {
		return si.getConfig();
	}

	// -- Levels and power ---------------------------

	/** @return XP needed to go from this level to the next. */
	public long xpToNext(int level) {
		double base = config().getDouble("progression.xp.base", 100);
		double exponent = config().getDouble("progression.xp.exponent", 1.5);
		return Math.max(1, Math.round(base * Math.pow(Math.max(1, level), exponent)));
	}

	public int softCap() {
		return config().getInt("progression.soft_cap_level", 100);
	}

	/** @return The power a player of this level has (1 per level, slower past the soft cap). */
	public double power(int level) {
		int cap = softCap();
		if (level <= cap) {
			return level;
		}
		return cap + (level - cap) * config().getDouble("progression.power_per_level_after_cap", 0.5);
	}

	// -- Zones --------------------------------------

	/** @return The zones, nearest first. */
	public List<Zone> zones() {
		List<Zone> zones = new ArrayList<>();
		List<Map<?, ?>> list = config().getMapList("progression.zones");
		for (Map<?, ?> m : list) {
			double from = m.get("from") instanceof Number n ? n.doubleValue() : 0;
			int questLevel = m.get("quest_level") instanceof Number n ? n.intValue() : 1;
			String name = m.get("name") == null ? null : String.valueOf(m.get("name"));
			zones.add(new Zone(zones.size() + 1, name, from, questLevel));
		}
		if (zones.isEmpty()) {
			zones.add(new Zone(1, null, 0, 1));
		}
		return zones;
	}

	/** @return The zone at this position: straight-line distance from 0,0 (circles, not squares). */
	public Zone zoneAt(double x, double z) {
		double distance = Math.sqrt(x * x + z * z);
		List<Zone> zones = zones();
		Zone found = zones.get(0);
		for (Zone zone : zones) {
			if (distance >= zone.from()) {
				found = zone;
			}
		}
		return found;
	}

	public Zone zoneAt(Location loc) {
		return zoneAt(loc.getX(), loc.getZ());
	}

	// -- Gear ---------------------------------------

	/** @return How well gear of this level works for a player of that level, 0-1. */
	public double gearEffectiveness(int gearLevel, int playerLevel) {
		if (gearLevel <= playerLevel) {
			return 1.0;
		}
		double floor = config().getDouble("progression.gear.floor", 0.20);
		double penalty = config().getDouble("progression.gear.ratio_penalty", 0.30);
		double ratio = (double) gearLevel / Math.max(1, playerLevel);
		return Math.max(floor, 1 - penalty * (ratio - 1));
	}

	/** @return The gear's power for this player: gear level x effectiveness. */
	public double gearPower(int gearLevel, int playerLevel) {
		return gearLevel * gearEffectiveness(gearLevel, playerLevel);
	}

	// -- XP formulas (not tied to the player's level) --

	/** @return The story boost this quest starts, or null. */
	public StoryBoost storyBoost(String questId) {
		for (Map<?, ?> m : config().getMapList("progression.story_boosts")) {
			if (questId.equals(String.valueOf(m.get("quest")))) {
				int levels = m.get("levels") instanceof Number n ? n.intValue() : 0;
				double mult = m.get("multiplier") instanceof Number n ? n.doubleValue() : 1.0;
				return levels > 0 ? new StoryBoost(questId, levels, mult) : null;
			}
		}
		return null;
	}

	/** @return The complexity points a quest size stands for, or -1 if the size is unknown. */
	public double sizePoints(String size) {
		String key = size.toLowerCase(Locale.ROOT);
		if (!SIZES.contains(key)) {
			return -1;
		}
		double[] defaults = { 2, 5, 12, 25 };
		return config().getDouble("progression.quest_xp." + key, defaults[SIZES.indexOf(key)]);
	}

	/** @return quest_xp.base x quest level ^ quest_xp.exponent x points. */
	public long questXpForPoints(int questLevel, double points) {
		double base = config().getDouble("progression.quest_xp.base", 15);
		double exponent = config().getDouble("progression.quest_xp.exponent", 1.3);
		return Math.max(1, Math.round(base * Math.pow(Math.max(1, questLevel), exponent) * Math.max(0.5, points)));
	}

	/** @return XP of a quest reward of this size (quick, standard, long, story) at the quest's level. */
	public long questXp(int questLevel, String size) {
		return questXpForPoints(questLevel, Math.max(0, sizePoints(size)));
	}

	/** @return XP for size "auto": from the quest's complexity points. */
	public long complexityXp(int questLevel, double complexity) {
		return questXpForPoints(questLevel, Math.max(sizePoints("quick"), complexity));
	}

	/** @return XP of a mob of this level and strength (1 = an ordinary zombie): xp_base x level ^ xp_exponent x strength. */
	public long mobXp(int mobLevel, double strength) {
		double base = config().getDouble("combat.mobs.xp_base", 2);
		double exponent = config().getDouble("combat.mobs.xp_exponent", 1.3);
		return Math.max(1, Math.round(base * Math.pow(Math.max(1, mobLevel), exponent) * Math.max(0, strength)));
	}

	/** @return The XP a boss is worth in total, split between the players who hurt it. */
	public long bossXp(int bossLevel) {
		return mobXp(bossLevel, config().getDouble("progression.boss_xp", 25));
	}
}
