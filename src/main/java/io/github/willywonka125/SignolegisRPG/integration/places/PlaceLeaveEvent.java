package io.github.willywonka125.SignolegisRPG.integration.places;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/**
 * A player left a generated place: walked out, teleported away, changed world or quit. Fired on the
 * main thread.
 */
public class PlaceLeaveEvent extends PlayerEvent {

	private static final HandlerList HANDLERS = new HandlerList();

	private final PlaceRef place;

	public PlaceLeaveEvent(Player player, PlaceRef place) {
		super(player);
		this.place = place;
	}

	public PlaceRef getPlace() {
		return place;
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
