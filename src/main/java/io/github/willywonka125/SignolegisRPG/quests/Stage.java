package io.github.willywonka125.SignolegisRPG.quests;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One step of a quest. Complete when all of its objectives are complete. Then the quest moves on to: the stage a
 * dialogue choice picked (goto), else this stage's "next", else the quest completes if "end" is set, else the next
 * stage in the file (or completes after the last one).
 */
public class Stage {

	/** Stage dialogue keys: when the stage starts, when the giver is talked to during it, when it's done. */
	public static final String[] DIALOGUE_KEYS = { "start", "in_progress", "complete" };

	private final String id;
	private final String description;
	private final Map<String, Objective> objectives;
	private final String next;
	private final boolean end;
	private final Map<String, String> dialogue;
	private final Map<String, Conversation> conversations;

	/** A plain stage (no id, branching or dialogue). */
	public Stage(String description, Map<String, Objective> objectives) {
		this(null, description, objectives, null, false, Map.of(), Map.of());
	}

	/**
	 * @param id Stage id for goto/next, or null.
	 * @param description Shown in the quest log.
	 * @param objectives Objectives by their id from quests.yml, in order.
	 * @param next Stage id to go to when done, or null.
	 * @param end true = the quest completes when this stage is done (unless a choice picked a goto).
	 * @param dialogue Lines by {@link #DIALOGUE_KEYS} key.
	 * @param conversations Conversations by objective id (TALK / DELIVER objectives).
	 */
	public Stage(String id, String description, Map<String, Objective> objectives, String next, boolean end,
			Map<String, String> dialogue, Map<String, Conversation> conversations) {

		this.id = id;
		this.description = description;
		// Map.copyOf would lose the order; LinkedHashMap keeps it.
		this.objectives = Collections.unmodifiableMap(new LinkedHashMap<>(objectives));
		this.next = next;
		this.end = end;
		this.dialogue = Map.copyOf(dialogue);
		this.conversations = Map.copyOf(conversations);

	}

	/** @return The stage's id (for goto / next), or null. */
	public String getId() {
		return id;
	}

	public String getDescription() {
		return description;
	}

	/** @return Objectives by id, in the order they are listed in quests.yml. */
	public Map<String, Objective> getObjectives() {
		return objectives;
	}

	/** @return Stage id to go to when this stage is done, or null. */
	public String getNext() {
		return next;
	}

	/** @return true if the quest completes when this stage is done. */
	public boolean isEnd() {
		return end;
	}

	/** @return The line for start, in_progress or complete, or null. */
	public String getDialogue(String key) {
		return dialogue.get(key);
	}

	/** @return The conversation on this objective, or null. */
	public Conversation getConversation(String objectiveId) {
		return conversations.get(objectiveId);
	}

	public Map<String, Conversation> getConversations() {
		return conversations;
	}

}
