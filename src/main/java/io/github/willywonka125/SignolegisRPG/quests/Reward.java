package io.github.willywonka125.SignolegisRPG.quests;

import org.bukkit.entity.Player;

/**
 * Something given to a player when they complete a quest. Each type (XP, ITEMS, ...) is its own class,
 * registered in QuestRegister.
 */
public interface Reward {

	/** Gives the reward. */
	void give(Player player);

	/** @return Short text for menus, e.g. "50 XP". May contain colors. */
	String getDescription();

}
