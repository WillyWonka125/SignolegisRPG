package io.github.willywonka125.SignolegisRPG.quests;

import java.util.List;
import java.util.Map;

/**
 * A quest as defined in quests.yml. Read-only once loaded.
 */
public class Quest {

	private final String id;
	private final String name;
	private final String description;
	private final int maxCompletions;
	private final long cooldown;
	private final List<Condition> prerequisites;
	private final List<Stage> stages;
	private final List<Reward> rewards;
	private final Map<String, String> dialogue;

	/**
	 * @param id Key in quests.yml.
	 * @param name Display name (may contain &-colors).
	 * @param description Short description (may contain &-colors).
	 * @param maxCompletions How many times a player can complete it; 0 = unlimited.
	 * @param cooldown Seconds before it can be started again after completing; 0 = none.
	 * @param prerequisites Conditions to start it.
	 * @param stages Stages, in order (at least one).
	 * @param rewards Given on completion.
	 * @param dialogue NPC lines by key (offer, accept, in_progress, complete, after).
	 */
	public Quest(String id, String name, String description, int maxCompletions, long cooldown, List<Condition> prerequisites,
			List<Stage> stages, List<Reward> rewards, Map<String, String> dialogue) {

		this.id = id;
		this.name = name;
		this.description = description;
		this.maxCompletions = maxCompletions;
		this.cooldown = cooldown;
		this.prerequisites = List.copyOf(prerequisites);
		this.stages = List.copyOf(stages);
		this.rewards = List.copyOf(rewards);
		this.dialogue = Map.copyOf(dialogue);

	}

	public String getId() {
		return id;
	}

	public String getName() {
		return name;
	}

	public String getDescription() {
		return description;
	}

	/** @return Seconds before the quest can be started again after completing; 0 = none. */
	public long getCooldown() {
		return cooldown;
	}

	public List<Condition> getPrerequisites() {
		return prerequisites;
	}

	public List<Stage> getStages() {
		return stages;
	}

	public List<Reward> getRewards() {
		return rewards;
	}

	/** @return How many times a player can complete the quest; 0 = unlimited. */
	public int getMaxCompletions() {
		return maxCompletions;
	}

	/**
	 * @param key offer, accept, in_progress, complete or after.
	 * @return The line, or null if none is set.
	 */
	public String getDialogue(String key) {
		return dialogue.get(key);
	}

}
