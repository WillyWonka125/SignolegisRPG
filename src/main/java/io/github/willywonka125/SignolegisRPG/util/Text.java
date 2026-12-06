package io.github.willywonka125.SignolegisRPG.util;

import org.bukkit.ChatColor;

/**
 * Small text helpers shared by quests and menus.
 */
public final class Text {

	private Text() {
	}

	/** Turns &-color codes (e.g. "&6Gold") into real colors. Null-safe. */
	public static String color(String s) {
		return s == null ? null : ChatColor.translateAlternateColorCodes('&', s);
	}

	/** Removes all colors (both &-codes and real ones). Null-safe. */
	public static String strip(String s) {
		return s == null ? null : ChatColor.stripColor(color(s));
	}

	/** "IRON_INGOT" -> "Iron Ingot". */
	public static String pretty(String enumName) {
		StringBuilder sb = new StringBuilder();
		for (String word : enumName.toLowerCase().split("_")) {
			if (word.isEmpty()) {
				continue;
			}
			if (sb.length() > 0) {
				sb.append(' ');
			}
			sb.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
		}
		return sb.toString();
	}

	/** 93784 -> "1d 2h 3m 4s"; leaves out zero parts; 0 -> "0s". */
	public static String formatDuration(long seconds) {
		if (seconds <= 0) {
			return "0s";
		}
		long d = seconds / 86400;
		long h = (seconds % 86400) / 3600;
		long m = (seconds % 3600) / 60;
		long s = seconds % 60;
		StringBuilder sb = new StringBuilder();
		if (d > 0) sb.append(d).append("d ");
		if (h > 0) sb.append(h).append("h ");
		if (m > 0) sb.append(m).append("m ");
		if (s > 0) sb.append(s).append("s");
		return sb.toString().trim();
	}
}
