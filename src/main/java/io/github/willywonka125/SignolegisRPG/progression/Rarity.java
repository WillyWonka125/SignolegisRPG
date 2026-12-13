package io.github.willywonka125.SignolegisRPG.progression;

import java.util.Locale;

import org.bukkit.ChatColor;

/**
 * Gear rarity, worst to best. All numbers are first drafts.
 * Stats are multiplied by statMult, the material's level cap by capMult, and bonus is how many bonus stats it rolls.
 * Weight is how common it is when nothing special is going on (higher luck pushes toward the rare end).
 */
public enum Rarity {
	CRAPPY("Crappy", ChatColor.DARK_GRAY, 0.75, 0.6, 0, 8),
	COMMON("Common", ChatColor.WHITE, 1.0, 1.0, 1, 60),
	UNCOMMON("Uncommon", ChatColor.GREEN, 1.1, 1.15, 1, 20),
	RARE("Rare", ChatColor.BLUE, 1.2, 1.3, 2, 8),
	EPIC("Epic", ChatColor.DARK_PURPLE, 1.35, 1.5, 2, 3),
	LEGENDARY("Legendary", ChatColor.GOLD, 1.5, 1.75, 3, 0.8),
	MYTHIC("Mythic", ChatColor.LIGHT_PURPLE, 1.75, 2.0, 3, 0.15),
	GODLIKE("Godlike", ChatColor.RED, 2.1, 2.5, 4, 0.03);

	public final String label;
	public final ChatColor color;
	public final double statMult;
	public final double capMult;
	public final int bonus;
	public final double weight;

	Rarity(String label, ChatColor color, double statMult, double capMult, int bonus, double weight) {
		this.label = label;
		this.color = color;
		this.statMult = statMult;
		this.capMult = capMult;
		this.bonus = bonus;
		this.weight = weight;
	}

	/** @return The coloured name, e.g. a gold "Legendary". */
	public String display() {
		return color + "" + ChatColor.BOLD + label + ChatColor.RESET;
	}

	/** @return The rarity for a name like "mythic", or null. */
	public static Rarity parse(String name) {
		if (name == null) {
			return null;
		}
		try {
			return valueOf(name.trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	/**
	 * @param luck 0 = normal odds; 1 = strongly shifted toward rare (good quest rewards, bosses).
	 * @param roll A random number from 0 (inclusive) to 1 (exclusive).
	 */
	public static Rarity pick(double luck, double roll) {
		Rarity[] all = values();
		double[] w = new double[all.length];
		double total = 0;
		for (int i = 0; i < all.length; i++) {
			w[i] = all[i].weight * Math.exp(Math.min(1, Math.max(0, luck)) * 1.0 * (i - 1));
			total += w[i];
		}
		double r = roll * total;
		for (int i = 0; i < all.length; i++) {
			r -= w[i];
			if (r < 0) {
				return all[i];
			}
		}
		return COMMON;
	}
}
