package io.github.willywonka125.SignolegisRPG.handlers;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerLevelChangeEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.quests.QuestManager;
import io.github.willywonka125.SignolegisRPG.quests.objectives.KillObjective;
import io.github.willywonka125.SignolegisRPG.quests.objectives.LocationObjective;
import net.citizensnpcs.api.event.CitizensEnableEvent;

/**
 * Reports game events to the QuestManager: joining/quitting, kills, movement (LOCATION),
 * and things that change live objectives (items, levels). NPC clicks are in QuestNPCListener.
 */
public class QuestListener implements Listener {

	private final Signolegis si;
	private final QuestManager qm;

	public QuestListener(Signolegis instance) {
		si = instance;
		qm = si.getQuestManager();
	}

	/** Citizens has loaded its NPCs: now TALK/DELIVER NPC ids can be checked. */
	@EventHandler
	public void onCitizensEnable(CitizensEnableEvent e) {
		si.getQuestRegister().checkNpcs();
	}

	@EventHandler
	public void onJoin(PlayerJoinEvent e) {
		qm.onJoin(e.getPlayer());
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent e) {
		qm.onQuit(e.getPlayer());
	}

	/** KILL objectives. */
	@EventHandler(priority = EventPriority.MONITOR)
	public void onEntityDeath(EntityDeathEvent e) {
		Player killer = e.getEntity().getKiller();
		if (killer == null) {
			return;
		}
		qm.addProgress(killer, KillObjective.class, o -> o.matches(e.getEntityType()) ? 1 : 0);
	}

	/** LOCATION objectives. Only checked when the player moves to a different block (this event fires very often). */
	@EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
	public void onMove(PlayerMoveEvent e) {
		if (e.getTo() == null || (e.getFrom().getBlockX() == e.getTo().getBlockX()
				&& e.getFrom().getBlockY() == e.getTo().getBlockY()
				&& e.getFrom().getBlockZ() == e.getTo().getBlockZ())) {
			return;
		}
		qm.addProgress(e.getPlayer(), LocationObjective.class, o -> o.isAt(e.getTo()) ? 1 : 0);
	}

	// Live objectives (COLLECT, LEVEL) are also checked every second; these just make it feel instant.

	@EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
	public void onPickup(EntityPickupItemEvent e) {
		if (e.getEntity() instanceof Player player) {
			// Next tick: the item is only in the inventory after the event.
			Bukkit.getScheduler().runTask(si, () -> qm.checkLive(player));
		}
	}

	@EventHandler
	public void onInventoryClose(InventoryCloseEvent e) {
		if (e.getPlayer() instanceof Player player) {
			qm.checkLive(player);
		}
	}

	@EventHandler
	public void onLevelChange(PlayerLevelChangeEvent e) {
		qm.checkLive(e.getPlayer());
	}
}
