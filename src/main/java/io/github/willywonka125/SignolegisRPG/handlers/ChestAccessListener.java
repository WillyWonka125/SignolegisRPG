package io.github.willywonka125.SignolegisRPG.handlers;

import org.bukkit.ChatColor;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.inventory.InventoryHolder;

import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.chests.AccessMode;
import io.github.willywonka125.SignolegisRPG.chests.ChestRegister;
import io.github.willywonka125.SignolegisRPG.chests.RegisteredChest;


public class ChestAccessListener implements Listener {

	private Signolegis si;
	private ChestRegister cr;

	/**
	 * EventHandler for access with registered chests.
	 * @param instance Signolegis plugin main class.
	 */
	public ChestAccessListener(Signolegis instance) {
		si = instance;
		cr = si.getChestRegister();
	}
	
	@EventHandler(ignoreCancelled = true)
	public void onInventoryOpenEvent(InventoryOpenEvent e) {
		//Get InventoryHolder and check if this is a registered chest.
		InventoryHolder holder = e.getInventory().getHolder();
		RegisteredChest chest = cr.getChest(holder); //Returns null if no chest is registered, so this handles non-chest inventories implicitly.
		if (chest == null) {
			return;
		}
		
		//ANYONE
		if (chest.getAccessMode() == AccessMode.ANYONE) {
			return;
		}
		
		//PERMISSION
		if (chest.getAccessMode() == AccessMode.PERMISSION) {
			// Allowed only with the chest's permission.
			if (!e.getPlayer().hasPermission(chest.getPermissionAccessName())) {
				e.setCancelled(true);
				Chat.send(e.getPlayer(), ChatColor.RED + "You don't have permission to open this chest.");
			}
		}
		
		//GROUP
		if (chest.getAccessMode() == AccessMode.GROUP) {
			// Groups are permissions for now: signolegis.group.<name>
			if (!e.getPlayer().hasPermission("signolegis.group." + chest.getGroupAccessName())) {
				e.setCancelled(true);
				Chat.send(e.getPlayer(), ChatColor.RED + "Only members of " + chest.getGroupAccessName() + " may open this chest.");
			}
		}
	}
	
}
