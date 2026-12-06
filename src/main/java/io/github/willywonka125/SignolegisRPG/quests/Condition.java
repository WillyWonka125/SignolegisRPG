package io.github.willywonka125.SignolegisRPG.quests;

import org.bukkit.entity.Player;

/**
 * A requirement a player must meet, e.g. to start a quest (prerequisites). Each type
 * (QUEST_COMPLETED, PERMISSION, ...) is its own class, registered in QuestRegister.
 */
public interface Condition {

	/** @return true if the player meets this condition. */
	boolean test(Player player);

	/** @return Short text saying what is required, e.g. "Complete 'Meet the Baker'". Shown when a quest is locked. */
	String getDescription();

}
