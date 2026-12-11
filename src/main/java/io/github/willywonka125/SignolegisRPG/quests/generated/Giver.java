package io.github.willywonka125.SignolegisRPG.quests.generated;

import java.util.List;

import org.bukkit.Location;

/**
 * Who offers generated quests: an NPC with a pool now; later anchor NPCs and notice boards.
 *
 * @param key Unique and stable, e.g. "npc:12" (offers are remembered by it).
 * @param name Shown to players ({giver.name}).
 * @param location Where the giver is: targets are picked around it, and distances measured from it.
 * @param npcId Citizens id, or -1 if the giver isn't an NPC.
 * @param pools Which templates it offers (templates in any of these pools); empty = none.
 */
public record Giver(String key, String name, Location location, int npcId, List<String> pools) {

	/** @return The key of the Citizens NPC with this id. */
	public static String npcKey(int npcId) {
		return "npc:" + npcId;
	}
}
