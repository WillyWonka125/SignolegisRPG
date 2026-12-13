package io.github.willywonka125.SignolegisRPG.progression;

import java.util.Locale;

import org.bukkit.ChatColor;

import io.github.willywonka125.SignolegisRPG.combat.Stat;

/** Signolegis enchantments: stored in item data (not vanilla enchants) and turned into stats. Drafts. */
public enum CustomEnchant {
	VAMPIRIC("Vampiric", 3, true, false, Stat.LIFESTEAL, 0.02),
	PRECISION("Precision", 3, true, false, Stat.CRIT_CHANCE, 0.02),
	FEROCITY("Ferocity", 3, true, false, Stat.CRIT_DAMAGE, 0.10),
	EVASIVE("Evasive", 3, false, true, Stat.DODGE, 0.02),
	FORTIFIED("Fortified", 3, false, true, Stat.HEALTH, 4),
	SWIFT("Swift", 3, false, true, Stat.SPEED, 0.02),
	/** Exclusive enchants: only an Enchantress NPC can add these. */
	BLOODBOUND("Bloodbound", 3, true, false, Stat.LIFESTEAL, 0.04, true),
	PHANTOM("Phantom", 3, false, true, Stat.DODGE, 0.04, true);

	public final String label;
	public final int maxLevel;
	public final boolean forHand;
	public final boolean forArmor;
	public final Stat stat;
	public final double perLevel;
	public final boolean exclusive;

	CustomEnchant(String label, int maxLevel, boolean forHand, boolean forArmor, Stat stat, double perLevel) {
		this(label, maxLevel, forHand, forArmor, stat, perLevel, false);
	}

	CustomEnchant(String label, int maxLevel, boolean forHand, boolean forArmor, Stat stat, double perLevel, boolean exclusive) {
		this.exclusive = exclusive;
		this.label = label;
		this.maxLevel = maxLevel;
		this.forHand = forHand;
		this.forArmor = forArmor;
		this.stat = stat;
		this.perLevel = perLevel;
	}

	public boolean fits(Gear.Kind k) {
		return k != null && (k.hand ? forHand : forArmor);
	}

	public String key() {
		return name().toLowerCase(Locale.ROOT);
	}

	public static CustomEnchant parse(String name) {
		try {
			return valueOf(name.trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	/** @return e.g. a purple "Vampiric II". */
	public String display(int level) {
		String[] roman = { "", "I", "II", "III", "IV", "V" };
		return ChatColor.LIGHT_PURPLE + label + " " + roman[Math.max(0, Math.min(5, level))];
	}
}
