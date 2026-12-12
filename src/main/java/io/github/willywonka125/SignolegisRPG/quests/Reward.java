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

	/**
	 * @return Text for menus shown to this player; rewards that depend on the player (XP and gear follow their level)
	 *         override this. Default: {@link #getDescription()}.
	 */
	default String getDescription(Player player) {
		return getDescription();
	}

	/**
	 * @return The line listed after the reward was given at quest completion, or null for none (rewards that
	 *         announce themselves). Default: {@link #getDescription(Player)}.
	 */
	default String getReceivedDescription(Player player) {
		return getDescription(player);
	}

}
