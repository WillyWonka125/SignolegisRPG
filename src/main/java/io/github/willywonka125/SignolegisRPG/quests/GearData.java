package io.github.willywonka125.SignolegisRPG.quests;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.bukkit.ChatColor;
import org.bukkit.inventory.ItemStack;

import io.github.willywonka125.SignolegisRPG.progression.Gear;
import io.github.willywonka125.SignolegisRPG.progression.Rarity;

/**
 * What a saved gear item keeps: its level and rarity ({@code gear_level: 12, rarity: rare}). The level, stat and
 * warning lines in its lore are not saved; the gear system writes them again on the item a player gets.
 * Items saved with those lines in their lore are read the same way.
 */
public record GearData(int level, Rarity rarity) {

	private static final Pattern LEVEL_LINE = Pattern.compile("Level (\\d+)(?: / \\d+)? · (\\w+)");

	/** @return The data in a saved item's keys, else in an old level line of its (colored) lore, else null. */
	public static GearData read(Map<?, ?> map, List<String> lore) {
		if (map.get("gear_level") instanceof Number n) {
			Rarity r = map.get("rarity") == null ? null : Rarity.parse(map.get("rarity").toString());
			return new GearData(Math.max(1, n.intValue()), r == null ? Rarity.COMMON : r);
		}
		if (lore != null) {
			for (String line : lore) {
				Matcher m = LEVEL_LINE.matcher(ChatColor.stripColor(line).trim());
				if (m.matches() && Rarity.parse(m.group(2)) != null) {
					return new GearData(Integer.parseInt(m.group(1)), Rarity.parse(m.group(2)));
				}
			}
		}
		return null;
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

	/** Makes the item gear of this level and rarity (stats are rolled, lore written). */
	public void apply(ItemStack item) {
		Gear gear = Gear.active();
		if (gear != null) {
			gear.setRarity(item, rarity);
			gear.setLevel(item, level);
		}
	}

	public boolean matches(ItemStack item) {
		Gear gear = Gear.active();
		return gear != null && gear.getLevel(item) == level && gear.getRarity(item) == rarity;
	}
}
