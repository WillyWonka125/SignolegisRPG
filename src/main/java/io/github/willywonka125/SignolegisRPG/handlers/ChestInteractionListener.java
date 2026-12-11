package io.github.willywonka125.SignolegisRPG.handlers;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.chests.ChestRegister;
import io.github.willywonka125.SignolegisRPG.chests.InteractionMode;
import io.github.willywonka125.SignolegisRPG.chests.RegisteredChest;

public class ChestInteractionListener implements Listener {

	private Signolegis si;
	private ChestRegister cr;

	/**
	 * EventHandler for interactions with registered chests.
	 * @param instance Signolegis plugin main class.
	 */
	public ChestInteractionListener(Signolegis instance) {
		si = instance;
		cr = si.getChestRegister();
	}
	
	@EventHandler (ignoreCancelled = true)
	public void onInventoryClickEvent(InventoryClickEvent e) {
		RegisteredChest chest = cr.getChest(e.getView().getTopInventory().getHolder());
		if (chest == null) {
			return;
		}
		
		// Is chest open only?
		if (chest.getInteractionMode() == InteractionMode.OPEN) {
			//Is player interacting with the chest? If so, cancel.
			e.setCancelled(isTake(e) || isPut(e));
		}

		// Is chest TAKE?
		if (chest.getInteractionMode() == InteractionMode.TAKE) {
			e.setCancelled(isPut(e));
		}

		// Is chest PUT?
		if (chest.getInteractionMode() == InteractionMode.PUT) {
			e.setCancelled(isTake(e));
		}
		
		// If it's TAKE_AND_PUT there are no restrictions to enforce.
	}
	
	@EventHandler (ignoreCancelled = true)
	public void onInventoryDragEvent(InventoryDragEvent e) {
		RegisteredChest chest = cr.getChest(e.getView().getTopInventory().getHolder());
		if (chest == null) {
			return;
		}
		
		// Is chest open only?
		if (chest.getInteractionMode() == InteractionMode.OPEN) {
			e.setCancelled(true);
		}
		
		//Is chest TAKE? Note, drag events only ever place items.
		if (chest.getInteractionMode() == InteractionMode.TAKE) {
			for (int i : e.getRawSlots()) {
				if (i < e.getView().getTopInventory().getSize()) {
					e.setCancelled(true);
				}
			}
		}
		// If chest is PUT or TAKE_AND_PUT, we don't care since PUT is allowed.
	}
	
	private boolean isTake(InventoryClickEvent ice) {
		//Is action in the chest? (Clicks outside the window have raw slot -999.)
		boolean inChest = ice.getRawSlot() >= 0 && ice.getRawSlot() < ice.getView().getTopInventory().getSize();
		InventoryAction iceAction = ice.getAction();
		switch (iceAction) {
		case PICKUP_ALL, PICKUP_HALF, PICKUP_ONE, PICKUP_SOME -> {
			return inChest;
		}
		case MOVE_TO_OTHER_INVENTORY -> {
			return inChest;
		}
		case DROP_ALL_SLOT, DROP_ONE_SLOT -> {
			return inChest;
		}
		case HOTBAR_SWAP, HOTBAR_MOVE_AND_READD -> {
			return inChest;
		}
		case COLLECT_TO_CURSOR -> {
			return true;
		}
		case SWAP_WITH_CURSOR -> {
			return inChest;
		}
		// Spigot has no bundle actions: bundle clicks arrive as PICKUP_*/PLACE_*/SWAP_WITH_CURSOR,
		// or as UNKNOWN when Spigot can't classify them. Treat UNKNOWN in the chest as a take (fail-safe).
		case UNKNOWN -> {
			return inChest;
		}
		default -> {
			return false;
		}
		}
		
	}
	
	private boolean isPut(InventoryClickEvent ice) {
		boolean inChest = ice.getRawSlot() >= 0 && ice.getRawSlot() < ice.getView().getTopInventory().getSize();
		InventoryAction iceAction = ice.getAction();
		switch (iceAction) {
		case PLACE_ALL, PLACE_ONE, PLACE_SOME -> {
			return inChest;
		}
		case SWAP_WITH_CURSOR -> {
			return inChest;
		}
		case HOTBAR_SWAP, HOTBAR_MOVE_AND_READD -> {
			return inChest;
		}
		case MOVE_TO_OTHER_INVENTORY -> {
			return !inChest;
		}
		// Unclassified clicks (e.g. some bundle clicks) in the chest count as a put too (fail-safe).
		case UNKNOWN -> {
			return inChest;
		}
		default -> {
			return false;
		}
		}

	}
	
}
