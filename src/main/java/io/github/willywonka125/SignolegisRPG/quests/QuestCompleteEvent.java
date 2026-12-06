package io.github.willywonka125.SignolegisRPG.quests;

import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/**
 * Fired after a player completes a quest (rewards already given).
 * Lets other parts of the plugin react without QuestManager knowing about them (e.g. quest-triggered chest refills).
 */
public class QuestCompleteEvent extends Event {

	private static final HandlerList HANDLERS = new HandlerList();

	private final Player player;
	private final Quest quest;

	public QuestCompleteEvent(Player player, Quest quest) {
		this.player = player;
		this.quest = quest;
	}

	public Player getPlayer() {
		return player;
	}

	public Quest getQuest() {
		return quest;
	}

	@Override
	public HandlerList getHandlers() {
		return HANDLERS;
	}

	/** Bukkit needs this static method on every event class. */
	public static HandlerList getHandlerList() {
		return HANDLERS;
	}
}
