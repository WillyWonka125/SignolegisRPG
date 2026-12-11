package io.github.willywonka125.SignolegisRPG.integration.places;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/**
 * A player walked into a generated place (settlement, dungeon, volcano cone, countryside site or world
 * tree canopy) in a world where places are active. Fired on the main thread, about twice a second at
 * most per player.
 */
public class PlaceEnterEvent extends PlayerEvent {

	private static final HandlerList HANDLERS = new HandlerList();

	private final PlaceRef place;

	public PlaceEnterEvent(Player player, PlaceRef place) {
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
