package io.github.willywonka125.SignolegisRPG.quests;

import net.citizensnpcs.api.CitizensAPI;
import net.citizensnpcs.api.npc.NPC;

/**
 * Citizens NPC helpers for quests.
 */
public final class Npcs {

	private Npcs() {
	}

	/** @return The NPC with this Citizens id, or null. */
	public static NPC get(int id) {
		return id < 0 ? null : CitizensAPI.getNPCRegistry().getById(id);
	}

	/** @return The NPC's name, or "NPC #id" if it doesn't exist (yet). */
	public static String name(int id) {
		NPC npc = get(id);
		return npc != null ? npc.getName() : "NPC #" + id;
	}
}
