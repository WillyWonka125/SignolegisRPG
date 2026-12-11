package io.github.willywonka125.SignolegisRPG.handlers;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.util.Menu;

public class MenuListener implements Listener {
	
	private Signolegis si;
	/**
	 * EventHandler for menu clicks and drags.
	 * @param instance Signolegis plugin main class.
	 */
	public MenuListener(Signolegis instance) {
		si = instance;
	}
	
	@EventHandler
	public void onInventoryClickEvent(InventoryClickEvent e) {
		if (e.getView().getTopInventory().getHolder() instanceof Menu menu) {
			e.setCancelled(true);
			if (e.getRawSlot() < 0) {
				return; // click outside the window (raw slot -999): not a slot of either inventory
			}
			if (e.getRawSlot() < menu.getInventory().getSize()) {
				menu.handleClick(e.getWhoClicked(), e.getRawSlot(), e.getClick());
			} else {
				menu.handleBottomClick(e.getWhoClicked(), e.getCurrentItem(), e.getClick());
			}
		}
	}
	
	@EventHandler
	public void onInventoryDragEvent(InventoryDragEvent e) {
		if (e.getView().getTopInventory().getHolder() instanceof Menu) {
			e.setCancelled(true);
		}
	}
	
}
