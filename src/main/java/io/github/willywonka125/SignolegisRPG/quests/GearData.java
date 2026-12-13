package io.github.willywonka125.SignolegisRPG.quests;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.bukkit.ChatColor;
import org.bukkit.inventory.ItemStack;

import io.github.willywonka125.SignolegisRPG.progression.Gear;
import io.github.willywonka125.SignolegisRPG.progression.Rarity;

/**
 * What a saved gear item keeps. The level, stat and warning lines in its lore are not saved; the gear system writes
 * them again on the item a player gets. Items saved with those lines in their lore are read the same way.
 * <pre>gear_level: 12     # the level
 * gear_match: 2      # instead: the quest's level, plus this (gear_level is then ignored)
 * gear_spread: 3     # up to this many levels either way, rolled for each item
 * rarity: common     # the rarity, or the lowest one
 * rarity_max: rare   # the highest one; each item rolls between the two
 * gear_enchants: true  # random Signolegis enchants, more and stronger the higher the quest's level</pre>
 */
public record GearData(int level, int spread, Rarity rarity, Rarity max, int enchantLevel) {

	private static final Pattern LEVEL_LINE = Pattern.compile("Level (\\d+)(?: / \\d+)? · (\\w+)");
	private static final Random RANDOM = new Random();

	/**
	 * @param questLevel The level of the quest the item is in, or 0 if unknown.
	 * @return The data in a saved item's keys, else in an old level line of its (colored) lore, else null.
	 */
	public static GearData read(Map<?, ?> map, List<String> lore, int questLevel) {
		if (map.get("gear_level") instanceof Number || map.get("gear_match") instanceof Number) {
			int level = map.get("gear_level") instanceof Number n ? n.intValue() : 1;
			if (map.get("gear_match") instanceof Number offset && questLevel > 0) {
				level = questLevel + offset.intValue();
			}
			Rarity low = rarityOf(map.get("rarity"), Rarity.COMMON);
			Rarity high = rarityOf(map.get("rarity_max"), low);
			int spread = map.get("gear_spread") instanceof Number n ? Math.max(0, n.intValue()) : 0;
			// 0 = no random enchants; else the level they are rolled for.
			int enchantLevel = Boolean.TRUE.equals(map.get("gear_enchants")) ? questLevel > 0 ? questLevel : Math.max(1, level) : 0;
			return new GearData(Math.max(1, level), spread, low, high.compareTo(low) < 0 ? low : high, enchantLevel);
		}
		if (lore != null) {
			for (String line : lore) {
				Matcher m = LEVEL_LINE.matcher(ChatColor.stripColor(line).trim());
				if (m.matches() && Rarity.parse(m.group(2)) != null) {
					Rarity r = Rarity.parse(m.group(2));
					return new GearData(Integer.parseInt(m.group(1)), 0, r, r, 0);
				}
			}
		}
		return null;
	}

	private static Rarity rarityOf(Object name, Rarity otherwise) {
		Rarity r = name == null ? null : Rarity.parse(name.toString());
		return r == null ? otherwise : r;
	}

	/** @return The colored lore without the lines the gear system writes, or null if nothing is left. */
	public static List<String> ownLore(List<String> lore) {
		if (lore == null) {
			return null;
		}
		List<String> out = new ArrayList<>(lore);
		out.removeIf(Gear::isGeneratedLine);
		return out.isEmpty() ? null : out;
	}

	/** @return e.g. "quest level +2 ±3, Common to Rare" for a saved item's keys. */
	public static String describe(Map<?, ?> map) {
		String level;
		if (map.get("gear_match") instanceof Number n) {
			level = "quest level" + (n.intValue() == 0 ? "" : n.intValue() > 0 ? " +" + n.intValue() : " " + n.intValue());
		} else {
			level = String.valueOf(map.get("gear_level") == null ? 1 : map.get("gear_level"));
		}
		if (map.get("gear_spread") instanceof Number n && n.intValue() > 0) {
			level += " ±" + n.intValue();
		}
		Rarity low = rarityOf(map.get("rarity"), Rarity.COMMON);
		Rarity high = rarityOf(map.get("rarity_max"), low);
		return "Level: " + level + ", " + low.label + (high.compareTo(low) > 0 ? " to " + high.label : "")
				+ (Boolean.TRUE.equals(map.get("gear_enchants")) ? ", random enchants" : "");
	}

	/** Picks a rarity in the range with the usual odds (roll: 0 to 1). */
	Rarity pickRarity(double roll) {
		double total = 0;
		for (Rarity r : Rarity.values()) {
			total += r.compareTo(rarity) >= 0 && r.compareTo(max) <= 0 ? r.weight : 0;
		}
		double left = roll * total;
		for (Rarity r : Rarity.values()) {
			if (r.compareTo(rarity) >= 0 && r.compareTo(max) <= 0) {
				left -= r.weight;
				if (left < 0) {
					return r;
				}
			}
		}
		return max;
	}

	/** Makes the item gear: rolls its rarity and level in the ranges, then its stats. The material caps the level. */
	public void apply(ItemStack item) {
		Gear gear = Gear.active();
		if (gear != null) {
			gear.setRarity(item, pickRarity(RANDOM.nextDouble()));
			gear.setLevel(item, Math.max(1, level - spread + RANDOM.nextInt(2 * spread + 1)));
			if (enchantLevel > 0) {
				gear.addRandomEnchants(item, enchantLevel, RANDOM);
			}
		}
	}

	public boolean matches(ItemStack item) {
		Gear gear = Gear.active();
		if (gear == null) {
			return false;
		}
		Rarity r = gear.getRarity(item);
		int cap = gear.cap(item);
		int low = Math.max(1, Math.min(level - spread, cap));
		int high = Math.max(1, Math.min(level + spread, cap));
		return r.compareTo(rarity) >= 0 && r.compareTo(max) <= 0 && gear.getLevel(item) >= low && gear.getLevel(item) <= high;
	}
}
