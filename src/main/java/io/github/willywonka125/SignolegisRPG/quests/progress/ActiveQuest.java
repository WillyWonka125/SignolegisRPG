package io.github.willywonka125.SignolegisRPG.quests.progress;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * One player's progress in one quest they are currently doing.
 */
public class ActiveQuest {

	private final String questId;
	private final long startedAt;
	private final int giverNpc;
	private int stage;
	private long stageStartedAt;
	/** How many stages the player has been on, this one included (differs from stage + 1 after jumps). */
	private int step = 1;
	/** Counted progress by objective id (only for the current stage). */
	private final Map<String, Integer> progress = new HashMap<>();
	/** Flags set by dialogue choices (kept for the whole quest). */
	private final Map<String, String> flags = new HashMap<>();
	/** Stage id a dialogue choice picked, used when the current stage is done; null = the normal next stage. */
	private String pendingGoto;

	/**
	 * @param questId The quest's id.
	 * @param startedAt When the quest was started (millis).
	 * @param giverNpc Citizens id of the NPC who gave it, or -1.
	 */
	public ActiveQuest(String questId, long startedAt, int giverNpc) {
		this.questId = questId;
		this.startedAt = startedAt;
		this.giverNpc = giverNpc;
		this.stage = 0;
		this.stageStartedAt = startedAt;
	}

	public String getQuestId() {
		return questId;
	}

	/** @return When the quest was started (millis). */
	public long getStartedAt() {
		return startedAt;
	}

	/** @return Citizens id of the NPC who gave the quest, or -1. */
	public int getGiverNpc() {
		return giverNpc;
	}

	/** @return The current stage's index (0 = first). */
	public int getStage() {
		return stage;
	}

	/** @return When the current stage started (millis). */
	public long getStageStartedAt() {
		return stageStartedAt;
	}

	/** Sets the stage directly (loading, or fixing a stage index that no longer exists). Clears progress. */
	public void setStage(int stage, long stageStartedAt) {
		this.stage = stage;
		this.stageStartedAt = stageStartedAt;
		progress.clear();
		pendingGoto = null;
	}

	public int getStep() {
		return step;
	}

	public void setStep(int step) {
		this.step = Math.max(1, step);
	}

	/** Moves to the next stage and clears the old stage's progress. */
	public void advanceStage(long now) {
		setStage(stage + 1, now);
	}

	/** @return Flags set by dialogue choices (read-only). */
	public Map<String, String> getFlags() {
		return Collections.unmodifiableMap(flags);
	}

	public void setFlag(String key, String value) {
		flags.put(key, value);
	}

	/** @return Stage id a choice picked for when this stage is done, or null. */
	public String getPendingGoto() {
		return pendingGoto;
	}

	/** Set after {@link #setStage} when loading (setStage clears it). */
	public void setPendingGoto(String stageId) {
		pendingGoto = stageId;
	}

	/** @return Saved progress for an objective of the current stage (0 if none). */
	public int getProgress(String objectiveId) {
		return progress.getOrDefault(objectiveId, 0);
	}

	public void setProgress(String objectiveId, int value) {
		progress.put(objectiveId, value);
	}

	/**
	 * Drops progress for objectives that aren't in the current stage any more (an admin removed them).
	 * @return true if anything was dropped.
	 */
	public boolean retainProgress(java.util.Collection<String> objectiveIds) {
		return progress.keySet().retainAll(objectiveIds);
	}

	/** @return All saved progress (read-only), for saving to file. */
	public Map<String, Integer> getAllProgress() {
		return Collections.unmodifiableMap(progress);
	}
}
