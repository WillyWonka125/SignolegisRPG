package io.github.willywonka125.SignolegisRPG.quests.progress;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Everything saved about one player's quests: the ones they are doing, and the ones they have completed.
 */
public class PlayerQuestData {

	/** How many times a quest was completed, and when last (millis). */
	public record Completion(int count, long last) {
	}

	private final Map<String, ActiveQuest> active = new LinkedHashMap<>();
	private final Map<String, Completion> completed = new HashMap<>();
	private boolean dirty = false;
	/** The quest shown in the HUD (boss bar / sidebar), or null. */
	private String tracked = null;
	/** Whether the player wants the HUD shown. */
	private boolean hudEnabled = true;

	/** @return The tracked quest id, or null. It may no longer be active; the HUD checks. */
	public String getTracked() {
		return tracked;
	}

	public void setTracked(String questId) {
		this.tracked = questId;
		dirty = true;
	}

	public boolean isHudEnabled() {
		return hudEnabled;
	}

	public void setHudEnabled(boolean hudEnabled) {
		this.hudEnabled = hudEnabled;
		dirty = true;
	}

	/** @return Active quests by quest id, in the order they were started (read-only). */
	public Map<String, ActiveQuest> getActive() {
		return Collections.unmodifiableMap(active);
	}

	public ActiveQuest getActive(String questId) {
		return active.get(questId);
	}

	public boolean isActive(String questId) {
		return active.containsKey(questId);
	}

	public void addActive(ActiveQuest quest) {
		active.put(quest.getQuestId(), quest);
		dirty = true;
	}

	/** @return The removed quest, or null if it wasn't active. */
	public ActiveQuest removeActive(String questId) {
		ActiveQuest removed = active.remove(questId);
		if (removed != null) {
			dirty = true;
		}
		return removed;
	}

	/** @return Completions by quest id (read-only). */
	public Map<String, Completion> getCompleted() {
		return Collections.unmodifiableMap(completed);
	}

	/** @return The quest's completion record, or null if never completed. */
	public Completion getCompletion(String questId) {
		return completed.get(questId);
	}

	/** Adds one completion of the quest, at the given time. */
	public void recordCompletion(String questId, long now) {
		Completion old = completed.get(questId);
		completed.put(questId, new Completion(old == null ? 1 : old.count() + 1, now));
		dirty = true;
	}

	/** Sets a completion record directly (used when loading). */
	public void setCompletion(String questId, Completion completion) {
		completed.put(questId, completion);
	}

	/** Forgets a quest completely (active and completed). Used by admin reset. */
	public void reset(String questId) {
		active.remove(questId);
		completed.remove(questId);
		dirty = true;
	}

	/** Forgets all quests. Used by admin reset. */
	public void resetAll() {
		active.clear();
		completed.clear();
		dirty = true;
	}

	/** @return Total completions across all quests. */
	public int getTotalCompleted() {
		int total = 0;
		for (Completion c : completed.values()) {
			total += c.count();
		}
		return total;
	}

	/** @return true if something changed since the last save. */
	public boolean isDirty() {
		return dirty;
	}

	public void setDirty(boolean dirty) {
		this.dirty = dirty;
	}
}
