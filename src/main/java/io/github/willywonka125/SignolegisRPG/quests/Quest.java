package io.github.willywonka125.SignolegisRPG.quests;

import java.util.List;
import java.util.Map;

/**
 * A quest as defined in its file (quests/<id>.yml). Read-only once loaded.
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
	private final boolean hidden;
	private final boolean announce;
	private final boolean announceRepeat;
	private int level = 1;
	private double complexity = 0;
	private Map<String, QuestItemDef> questItems = Map.of();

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
	 * @param hidden true = NPCs don't show it to players who don't meet its prerequisites yet.
	 * @param announce true = tell players (once) when they can start it.
	 * @param announceRepeat true = tell them again each time it can be done again (after a cooldown).
	 */
	public Quest(String id, String name, String description, int maxCompletions, long cooldown, List<Condition> prerequisites,
			List<Stage> stages, List<Reward> rewards, Map<String, String> dialogue, boolean hidden, boolean announce,
			boolean announceRepeat) {

		this.id = id;
		this.name = name;
		this.description = description;
		this.maxCompletions = maxCompletions;
		this.cooldown = cooldown;
		this.prerequisites = List.copyOf(prerequisites);
		this.stages = List.copyOf(stages);
		this.rewards = List.copyOf(rewards);
		this.dialogue = Map.copyOf(dialogue);
		this.hidden = hidden;
		this.announce = announce;
		this.announceRepeat = announceRepeat;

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

	private boolean hideStageTotal;

	/** Setting hide_stage_total: players see "Stage 2", not "Stage 2/5". */
	void setHideStageTotal(boolean hide) {
		hideStageTotal = hide;
	}

	/**
	 * @param index The stage's place in the file
	 * @param step How many stages the player has been on, counting this one
	 * @return What to call it to a player. In a quest that jumps around, file positions and totals mean nothing,
	 *         so it's just "Stage <step>".
	 */
	public String stageLabel(int index, int step) {
		if (branches()) {
			return "Stage " + step;
		}
		return "Stage " + (index + 1) + (hideStageTotal ? "" : "/" + stages.size());
	}

	/** @return true if stages aren't simply done one after another. */
	private boolean branches() {
		for (int i = 0; i < stages.size(); i++) {
			Stage s = stages.get(i);
			if (s.getNext() != null ? getStageIndex(s.getNext()) != i + 1 : s.isEnd() && i < stages.size() - 1) {
				return true;
			}
			if (s.getConversations().values().stream()
					.anyMatch(c -> c.getChoices().stream().anyMatch(choice -> choice.gotoStage() != null))) {
				return true;
			}
		}
		return false;
	}

	/** @return The index of the stage with this id, or -1. */
	public int getStageIndex(String stageId) {
		for (int i = 0; i < stages.size(); i++) {
			if (stageId.equals(stages.get(i).getId())) {
				return i;
			}
		}
		return -1;
	}

	public List<Reward> getRewards() {
		return rewards;
	}

	/** @return How many times a player can complete the quest; 0 = unlimited. */
	public int getMaxCompletions() {
		return maxCompletions;
	}

	/** @return true if NPCs keep the quest secret until the player meets its prerequisites. */
	public boolean isHidden() {
		return hidden;
	}

	/** @return true if players are told (once) when they can start this quest. */
	public boolean isAnnounce() {
		return announce;
	}

	/** @return true if players are told again each time this quest can be done again. */
	public boolean isAnnounceRepeat() {
		return announceRepeat;
	}

	/** Set once by QuestRegister after loading. */
	void setExtras(int level, double complexity, Map<String, QuestItemDef> questItems) {
		this.level = Math.max(1, level);
		this.complexity = complexity;
		this.questItems = Map.copyOf(questItems);
	}

	/** @return The quest's level (setting "level", default 1): XP rewards, gear rewards and bosses scale with it. */
	public int getLevel() {
		return level;
	}

	/**
	 * @return How much work the quest is: the sum of its objectives' complexity plus travel (see
	 * Objective#complexity). Drives XP size "auto" and GEAR reward strength.
	 */
	public double getComplexity() {
		return complexity;
	}

	/** @return The quest's own items (setting quest_items), by key. */
	public Map<String, QuestItemDef> getQuestItems() {
		return questItems;
	}

	/** @return The quest item with this key, or null. */
	public QuestItemDef getQuestItem(String key) {
		return questItems.get(key);
	}

	/**
	 * @param key offer, accept, in_progress, complete or after.
	 * @return The line, or null if none is set.
	 */
	public String getDialogue(String key) {
		return dialogue.get(key);
	}

}
