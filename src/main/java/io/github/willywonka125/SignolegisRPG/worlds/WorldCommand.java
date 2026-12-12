package io.github.willywonka125.SignolegisRPG.worlds;

import java.util.Locale;

/**
 * A Multiverse command that takes a world away: /mv delete|remove &lt;world&gt; [flags], or the old
 * /mvdelete and /mvremove.
 *
 * @param delete true = the world's files go too; false = Multiverse only forgets it.
 * @param world The world as typed (name or Multiverse alias).
 */
record WorldCommand(boolean delete, String world) {

	/** @return The command, or null if the line (with or without "/") is something else. */
	static WorldCommand parse(String line) {
		String[] words = line.trim().split("\\s+");
		String root = words[0].toLowerCase(Locale.ROOT);
		if (root.startsWith("/")) {
			root = root.substring(1);
		}
		root = root.substring(root.indexOf(':') + 1); // "multiverse-core:mv"
		String action;
		int at;
		if (root.equals("mv") && words.length > 2) {
			action = words[1].toLowerCase(Locale.ROOT);
			at = 2;
		} else if (root.startsWith("mv") && words.length > 1) {
			action = root.substring(2);
			at = 1;
		} else {
			return null;
		}
		if (!action.equals("delete") && !action.equals("remove")) {
			return null;
		}
		String world = words[at].replace("\"", "");
		return world.isEmpty() || world.startsWith("-") ? null : new WorldCommand(action.equals("delete"), world);
	}
}
