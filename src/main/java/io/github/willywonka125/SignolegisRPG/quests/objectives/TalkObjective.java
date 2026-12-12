package io.github.willywonka125.SignolegisRPG.quests.objectives;

import org.bukkit.configuration.ConfigurationSection;

import io.github.willywonka125.SignolegisRPG.quests.Npcs;
import io.github.willywonka125.SignolegisRPG.quests.Objective;

/**
 * TALK: right-click a Citizens NPC (counted).
 * <pre>{ type: TALK, npc: 12 }</pre>
 * npc is the Citizens NPC id (/npc select, then /npc id). Optional: description.
 */
public class TalkObjective implements Objective {

	private final int npc;
	private final String description; // null = "Talk to <current NPC name>"

	public TalkObjective(ConfigurationSection section) {
		if (!section.isInt("npc") || section.getInt("npc") < 0) {
			throw new IllegalArgumentException("'npc' must be a Citizens NPC id");
		}
		npc = section.getInt("npc");
		description = section.getString("description");
	}

	public int getNpcId() {
		return npc;
	}

	@Override
	public int getRequired() {
		return 1;
	}

	@Override
	public String getDescription() {
		// Looked up each time: the NPC may be renamed, or not exist yet when quests.yml loads.
		return description != null ? description : "Talk to " + Npcs.name(npc);
	}

	@Override
	public double complexity() {
		return 0.25;
	}
}
