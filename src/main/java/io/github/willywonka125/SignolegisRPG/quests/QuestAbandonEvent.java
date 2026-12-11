package io.github.willywonka125.SignolegisRPG.quests;

import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/**
 * Fired after a quest is taken away from a player without being completed: they abandoned it, or it was
 * ended for them (e.g. someone else finished a shared quest first, or its world was reset).
 * The quest may be null if it is no longer loaded; getQuestId always works.
 */
public class QuestAbandonEvent extends Event {

	private static final HandlerList HANDLERS = new HandlerList();

	private final Player player;
	private final String questId;
	private final Quest quest;

	public QuestAbandonEvent(Player player, String questId, Quest quest) {
		this.player = player;
		this.questId = questId;
		this.quest = quest;
	}

	public String getQuestId() {
		return questId;
	}

	public Player getPlayer() {
		return player;
	}

	/** @return The quest, or null if it isn't loaded any more. */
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
