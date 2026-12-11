package io.github.willywonka125.SignolegisRPG.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.citizensnpcs.api.persistence.Persist;
import net.citizensnpcs.api.trait.Trait;

/**
 * Citizens trait for a quest giver: the hand-written quests this NPC offers, and optionally a pool of
 * generated quests (templates whose pools include it). Saved by Citizens with the NPC. Clicks are handled
 * by QuestNPCListener.
 * <p>
 * Manage with /sg npcquest add|remove|pool|list (on the NPC selected with /npc select).
 */
public class QuestNPC extends Trait {

	@Persist("quests")
	private List<String> quests = new ArrayList<>();

	/** Generated quest pools (templates in any of them are offered); empty = no generated quests. */
	@Persist("pools")
	private List<String> pools = new ArrayList<>();

	/** Before several pools were possible (moved into pools on first use). */
	@Persist("pool")
	private String pool = null;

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

	/** @return The generated quest pools (read-only); empty = none. */
	public List<String> getPools() {
		if (pool != null) {
			if (!pools.contains(pool)) {
				pools.add(pool);
			}
			pool = null;
		}
		return Collections.unmodifiableList(pools);
	}

	/** @param newPools The generated quest pools (empty = none). */
	public void setPools(List<String> newPools) {
		pool = null;
		pools = new ArrayList<>(newPools);
	}

	/** @return true if the NPC offers nothing (no quests, no pools), so the trait can go. */
	public boolean isEmpty() {
		return quests.isEmpty() && getPools().isEmpty();
	}

	/** @return false if the NPC didn't offer it. */
	public boolean removeQuest(String questId) {
		return quests.remove(questId);
	}
}
