package io.github.willywonka125.SignolegisRPG.handlers;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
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
			e.setCancelled(true);
		}
		
		//TODO: Group and permissions checks & allow interaction
		
		return;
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
		
		//TODO: Take and Put checks next
		
		return;
	}
	
}
