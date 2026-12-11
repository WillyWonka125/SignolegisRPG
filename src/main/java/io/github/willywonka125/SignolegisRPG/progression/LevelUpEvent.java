package io.github.willywonka125.SignolegisRPG.progression;

import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** A player went up one or more SignolegisRPG levels (not vanilla XP levels). Fired after the change. */
public class LevelUpEvent extends Event {

	private static final HandlerList HANDLERS = new HandlerList();

	private final Player player;
	private final int oldLevel;
	private final int newLevel;

	public LevelUpEvent(Player player, int oldLevel, int newLevel) {
		this.player = player;
		this.oldLevel = oldLevel;
		this.newLevel = newLevel;
	}

	public Player getPlayer() {
		return player;
	}

	public int getOldLevel() {
		return oldLevel;
	}

	public int getNewLevel() {
		return newLevel;
	}

	@Override
	public HandlerList getHandlers() {
		return HANDLERS;
	}

	public static HandlerList getHandlerList() {
		return HANDLERS;
	}
}
