package io.github.willywonka125.SignolegisRPG.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.citizensnpcs.api.persistence.Persist;
import net.citizensnpcs.api.trait.Trait;

/**
 * Citizens trait for a quest giver: just the list of quest ids this NPC offers.
 * Saved by Citizens with the NPC. Clicks are handled by QuestNPCListener.
 * <p>
 * Manage with /sg npcquest add|remove|list (on the NPC selected with /npc select).
 */
public class QuestNPC extends Trait {

	@Persist("quests")
	private List<String> quests = new ArrayList<>();

	public QuestNPC() {
		super("QuestNPC");
	}

	/** @return The quest ids this NPC offers, in order (read-only). */
	public List<String> getQuests() {
		return Collections.unmodifiableList(quests);
	}

	/** @return false if the NPC already offered it. */
	public boolean addQuest(String questId) {
		if (quests.contains(questId)) {
			return false;
		}
		return quests.add(questId);
	}

	/** @return false if the NPC didn't offer it. */
	public boolean removeQuest(String questId) {
		return quests.remove(questId);
	}
}
