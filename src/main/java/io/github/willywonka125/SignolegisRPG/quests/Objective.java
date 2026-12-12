package io.github.willywonka125.SignolegisRPG.quests;

import org.bukkit.entity.Player;

import io.github.willywonka125.SignolegisRPG.quests.progress.ActiveQuest;

/**
 * One thing a player must do in a quest stage. Each type (KILL, COLLECT, ...) is its own class,
 * registered in QuestRegister. Progress is a number from 0 to {@link #getRequired()}.
 * <p>
 * There are two kinds:
 * <ul>
 * <li><b>Counted</b>: progress is counted from events (kills, talking to an NPC...) and saved.</li>
 * <li><b>Live</b>: progress is read from the player's current state (items carried, level, time waited)
 * by {@link #liveProgress}; nothing is saved.</li>
 * </ul>
 */
public interface Objective {

	/** @return Progress needed to complete this objective (e.g. 10 kills; 1 for done/not done). */
	int getRequired();

	/** @return Short text for the quest log, e.g. "Kill Zombie x10". May contain colors. */
	String getDescription();

	/**
	 * For live objectives: the player's progress right now. Counted objectives keep the default (-1).
	 * @param player The player.
	 * @param quest The player's progress in this quest (e.g. when the stage started).
	 * @return Current progress (capped to getRequired() by the caller), or -1 for counted objectives.
	 */
	default int liveProgress(Player player, ActiveQuest quest) {
		return -1;
	}

	/**
	 * How progress is shown next to the description (quest log, sidebar, boss bar, action bar).
	 * Default: "4/10", or nothing for done/not-done objectives (required = 1).
	 * Types override this when a plain count would be unclear (e.g. WAIT shows time left).
	 * @param progress Current progress (0 to getRequired()).
	 * @return Text without brackets, or "" to show nothing.
	 */
	default String formatProgress(int progress) {
		return getRequired() > 1 ? progress + "/" + getRequired() : "";
	}

	/**
	 * How much work this objective is, in points (a husk boss ~8, ten zombies ~3.5, talking 0.25; see QuestWorth). The quest's points
	 * set XP for size "auto" and the strength of GEAR rewards. Default 1.
	 */
	default double complexity() {
		return 1;
	}
}
