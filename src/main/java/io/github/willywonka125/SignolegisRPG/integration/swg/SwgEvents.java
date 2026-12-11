package io.github.willywonka125.SignolegisRPG.integration.swg;

import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import dev.worldgen.settlements.api.event.DungeonEnterEvent;
import dev.worldgen.settlements.api.event.DungeonLeaveEvent;
import dev.worldgen.settlements.api.event.SettlementEnterEvent;
import dev.worldgen.settlements.api.event.SettlementLeaveEvent;
import dev.worldgen.settlements.api.event.SiteEnterEvent;
import dev.worldgen.settlements.api.event.SiteLeaveEvent;
import dev.worldgen.settlements.api.event.VolcanoEnterEvent;
import dev.worldgen.settlements.api.event.VolcanoLeaveEvent;
import dev.worldgen.settlements.api.event.WorldTreeEnterEvent;
import dev.worldgen.settlements.api.event.WorldTreeLeaveEvent;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceEnterEvent;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceLeaveEvent;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceRef;

/**
 * Turns SettlementsWorldGen's enter/leave events into SignolegisRPG's {@link PlaceEnterEvent} and
 * {@link PlaceLeaveEvent}, for worlds where places are active, so the rest of the plugin never listens
 * to the generator's events directly.
 */
class SwgEvents implements Listener {

	private final SwgPlaces places;

	SwgEvents(SwgPlaces places) {
		this.places = places;
	}

	private void enter(Player player, UUID worldId, PlaceRef place) {
		if (places.isActive(worldId)) {
			Bukkit.getPluginManager().callEvent(new PlaceEnterEvent(player, place));
		}
	}

	private void leave(Player player, UUID worldId, PlaceRef place) {
		if (places.isActive(worldId)) {
			Bukkit.getPluginManager().callEvent(new PlaceLeaveEvent(player, place));
		}
	}

	@EventHandler
	public void onSettlementEnter(SettlementEnterEvent e) {
		enter(e.getPlayer(), e.getSettlement().worldId(), places.ref(e.getSettlement()));
	}

	@EventHandler
	public void onSettlementLeave(SettlementLeaveEvent e) {
		leave(e.getPlayer(), e.getSettlement().worldId(), places.ref(e.getSettlement()));
	}

	@EventHandler
	public void onDungeonEnter(DungeonEnterEvent e) {
		enter(e.getPlayer(), e.getDungeon().worldId(), places.ref(e.getDungeon()));
	}

	@EventHandler
	public void onDungeonLeave(DungeonLeaveEvent e) {
		leave(e.getPlayer(), e.getDungeon().worldId(), places.ref(e.getDungeon()));
	}

	@EventHandler
	public void onVolcanoEnter(VolcanoEnterEvent e) {
		enter(e.getPlayer(), e.getVolcano().worldId(), places.ref(e.getVolcano()));
	}

	@EventHandler
	public void onVolcanoLeave(VolcanoLeaveEvent e) {
		leave(e.getPlayer(), e.getVolcano().worldId(), places.ref(e.getVolcano()));
	}

	@EventHandler
	public void onSiteEnter(SiteEnterEvent e) {
		enter(e.getPlayer(), e.getSite().worldId(), places.ref(e.getSite()));
	}

	@EventHandler
	public void onSiteLeave(SiteLeaveEvent e) {
		leave(e.getPlayer(), e.getSite().worldId(), places.ref(e.getSite()));
	}

	@EventHandler
	public void onWorldTreeEnter(WorldTreeEnterEvent e) {
		enter(e.getPlayer(), e.getTree().worldId(), places.ref(e.getTree()));
	}

	@EventHandler
	public void onWorldTreeLeave(WorldTreeLeaveEvent e) {
		leave(e.getPlayer(), e.getTree().worldId(), places.ref(e.getTree()));
	}
}
