package io.github.willywonka125.SignolegisRPG.progression;

import java.util.Locale;

import org.bukkit.ChatColor;

import io.github.willywonka125.SignolegisRPG.combat.Stat;
import io.github.willywonka125.SignolegisRPG.combat.StatBlock;

/** Themed armour sets. Wear 2 or 4 matching pieces for the bonuses. All numbers are drafts. */
public enum GearSet {
	DUELIST("Duelist's", ChatColor.GOLD,
			new StatBlock().set(Stat.CRIT_CHANCE, 0.05),
			new StatBlock().set(Stat.CRIT_DAMAGE, 0.25).set(Stat.ATTACK, 3)),
	WARDEN("Warden's", ChatColor.GREEN,
			new StatBlock().set(Stat.DEFENSE, 4),
			new StatBlock().set(Stat.HEALTH, 20).set(Stat.DEFENSE, 6)),
	WANDERER("Wanderer's", ChatColor.AQUA,
			new StatBlock().set(Stat.SPEED, 0.05),
			new StatBlock().set(Stat.DODGE, 0.08).set(Stat.SPEED, 0.05)),
	BLOODTHIRSTER("Bloodthirster's", ChatColor.DARK_RED,
			new StatBlock().set(Stat.LIFESTEAL, 0.03),
			new StatBlock().set(Stat.LIFESTEAL, 0.05).set(Stat.ATTACK, 3)),
	NIGHTSTALKER("Nightstalker's", ChatColor.DARK_PURPLE,
			new StatBlock().set(Stat.DODGE, 0.05),
			new StatBlock().set(Stat.DODGE, 0.07).set(Stat.CRIT_CHANCE, 0.05)),
	IRONBOUND("Ironbound", ChatColor.GRAY,
			new StatBlock().set(Stat.HEALTH, 10),
			new StatBlock().set(Stat.HEALTH, 20).set(Stat.DEFENSE, 4));

	public final String label;
	public final ChatColor color;
	public final StatBlock two;
	public final StatBlock four;

	GearSet(String label, ChatColor color, StatBlock two, StatBlock four) {
		this.label = label;
		this.color = color;
		this.two = two;
		this.four = four;
	}

	/** @return The set bonus for this many worn pieces (the 4-piece bonus includes the 2-piece one). */
	public StatBlock bonus(int pieces) {
		StatBlock out = new StatBlock();
		if (pieces >= 2) {
			out.add(two, 1);
		}
		if (pieces >= 4) {
			out.add(four, 1);
		}
		return out;
	}

	/** @return e.g. "+5% Crit Chance, +3 Attack". */
	public static String describe(StatBlock b) {
		StringBuilder sb = new StringBuilder();
		b.asMap().forEach((s, v) -> {
			if (v != 0) {
				sb.append(sb.length() > 0 ? ", " : "").append("+").append(s.format(v)).append(" ").append(s.label());
			}
		});
		return sb.toString();
	}

	public static GearSet parse(String name) {
		try {
			return valueOf(name.trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException e) {
			return null;
		}
	}
}
