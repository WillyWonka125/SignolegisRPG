package io.github.willywonka125.SignolegisRPG.quests.progress;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Everything saved about one player's quests: the ones they are doing, and the ones they have completed.
 */
public class PlayerQuestData {

	/** How many times a quest was completed, and when last (millis). */
	public record Completion(int count, long last) {
	}

	private final Map<String, ActiveQuest> active = new LinkedHashMap<>();
	private final Map<String, Completion> completed = new HashMap<>();
	/** Completions of generated quests, by template id (for each template's cooldown and limit). */
	private final Map<String, Completion> templates = new HashMap<>();
	private boolean dirty = false;
	/** The quest shown in the HUD (boss bar / sidebar), or null. */
	private String tracked = null;
	/** Whether the player wants the HUD shown. */
	private boolean hudEnabled = true;
	/** Quests the player has already been told are available (each is announced once). */
	private final Set<String> notified = new HashSet<>();
	/** Whether the player wants "new quest available" messages. */
	private boolean notifyEnabled = true;

	// -- Level (SignolegisRPG's own; vanilla XP is separate) --
	private int level = 1;
	/** XP towards the next level. */
	private long xp = 0;
	/** Story boost: XP multiplier and how many more level-ups it lasts (0 = none). */
	private double boostMultiplier = 1.0;
	private int boostLevelsLeft = 0;

	public int getLevel() {
		return level;
	}

	public long getXp() {
		return xp;
	}

	/** Sets level and XP towards the next level (use Levels to give XP, so level-ups happen). */
	public void setLevel(int level, long xp) {
		this.level = Math.max(1, level);
		this.xp = Math.max(0, xp);
		dirty = true;
	}

	public double getBoostMultiplier() {
		return boostMultiplier;
	}

	public int getBoostLevelsLeft() {
		return boostLevelsLeft;
	}

	public void setBoost(double multiplier, int levelsLeft) {
		boostMultiplier = levelsLeft > 0 ? multiplier : 1.0;
		boostLevelsLeft = Math.max(0, levelsLeft);
		dirty = true;
	}

	/** Whether the player wants quest givers and targets on their locator bar. */
	private boolean waypointsEnabled = true;

	public boolean isWaypointsEnabled() {
		return waypointsEnabled;
	}

	public void setWaypointsEnabled(boolean waypointsEnabled) {
		this.waypointsEnabled = waypointsEnabled;
		dirty = true;
	}

	public boolean isNotifyEnabled() {
		return notifyEnabled;
	}

	public void setNotifyEnabled(boolean notifyEnabled) {
		this.notifyEnabled = notifyEnabled;
		dirty = true;
	}

	/** @return true if the player was already told this quest is available. */
	public boolean isNotified(String questId) {
		return notified.contains(questId);
	}

	/** @param value true = mark as announced; false = it may be announced again. */
	public void setNotified(String questId, boolean value) {
		if (value ? notified.add(questId) : notified.remove(questId)) {
			dirty = true;
		}
	}

	/** @return The announced quest ids (read-only), for saving to file. */
	public Set<String> getNotified() {
		return Collections.unmodifiableSet(notified);
	}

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

	/** @return Completions of generated quests made from this template, or null if none. */
	public Completion getTemplateCompletion(String templateId) {
		return templates.get(templateId);
	}

	/** Adds one completion of a generated quest made from this template. */
	public void recordTemplateCompletion(String templateId, long now) {
		Completion old = templates.get(templateId);
		templates.put(templateId, new Completion(old == null ? 1 : old.count() + 1, now));
		dirty = true;
	}

	/** Sets a template completion record directly (used when loading). */
	public void setTemplateCompletion(String templateId, Completion completion) {
		templates.put(templateId, completion);
	}

	/** @return Template completions by template id (read-only), for saving. */
	public Map<String, Completion> getTemplateCompletions() {
		return Collections.unmodifiableMap(templates);
	}

	/** Forgets a quest completely (active and completed). Used by admin reset. */
	public void reset(String questId) {
		active.remove(questId);
		completed.remove(questId);
		notified.remove(questId);
		dirty = true;
	}

	/** Forgets all quests. Used by admin reset. */
	public void resetAll() {
		active.clear();
		completed.clear();
		templates.clear();
		notified.clear();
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
