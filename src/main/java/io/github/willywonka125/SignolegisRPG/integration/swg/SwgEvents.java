package io.github.willywonka125.SignolegisRPG.integration.swg;

import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import io.github.willywonka125.SignolegisRPG.worldgen.api.event.DungeonEnterEvent;
import io.github.willywonka125.SignolegisRPG.worldgen.api.event.DungeonLeaveEvent;
import io.github.willywonka125.SignolegisRPG.worldgen.api.event.SettlementEnterEvent;
import io.github.willywonka125.SignolegisRPG.worldgen.api.event.SettlementLeaveEvent;
import io.github.willywonka125.SignolegisRPG.worldgen.api.event.SiteEnterEvent;
import io.github.willywonka125.SignolegisRPG.worldgen.api.event.SiteLeaveEvent;
import io.github.willywonka125.SignolegisRPG.worldgen.api.event.VolcanoEnterEvent;
import io.github.willywonka125.SignolegisRPG.worldgen.api.event.VolcanoLeaveEvent;
import io.github.willywonka125.SignolegisRPG.worldgen.api.event.WorldTreeEnterEvent;
import io.github.willywonka125.SignolegisRPG.worldgen.api.event.WorldTreeLeaveEvent;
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
