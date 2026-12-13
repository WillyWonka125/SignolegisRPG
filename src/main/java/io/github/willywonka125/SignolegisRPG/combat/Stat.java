package io.github.willywonka125.SignolegisRPG.combat;

import java.util.Locale;

import org.bukkit.ChatColor;

/** The combat stats. Percent stats are stored as fractions (0.05 = 5%). */
public enum Stat {
	HEALTH("Health", ChatColor.RED, false),
	ATTACK("Attack", ChatColor.GOLD, false),
	DEFENSE("Defense", ChatColor.GREEN, false),
	CRIT_CHANCE("Crit Chance", ChatColor.YELLOW, true),
	CRIT_DAMAGE("Crit Damage", ChatColor.YELLOW, true),
	SPEED("Speed", ChatColor.AQUA, true),
	LIFESTEAL("Lifesteal", ChatColor.DARK_RED, true),
	DODGE("Dodge", ChatColor.DARK_AQUA, true);

	private final String label;
	private final ChatColor color;
	private final boolean percent;

	Stat(String label, ChatColor color, boolean percent) {
		this.label = label;
		this.color = color;
		this.percent = percent;
	}

	public String label() { return label; }
	public ChatColor color() { return color; }
	public boolean percent() { return percent; }

	/** @return e.g. "34" or "12.5%". */
	public String format(double value) {
		if (percent) {
			return trim(value * 100) + "%";
		}
		return trim(value);
	}

	static String trim(double v) {
		double r = Math.round(v * 10) / 10.0;
		return r == Math.floor(r) ? String.valueOf((long) r) : String.format(Locale.ROOT, "%.1f", r);
	}

	/** @return The stat for a name like "crit_chance", or null. */
	public static Stat parse(String name) {
		try {
			return valueOf(name.trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException e) {
			return null;
		}
	}
}
