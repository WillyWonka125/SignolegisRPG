package io.github.willywonka125.SignolegisRPG.handlers;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.block.DoubleChest;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.InventoryHolder;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.chests.ChestRegister;
import io.github.willywonka125.SignolegisRPG.chests.RegisteredChest;

public class ChestProtectionListener implements Listener {

	private Signolegis si;
	private ChestRegister cr;
	
	/**
	 * EventHandler for protected chests.
	 * @param instance Signolegis plugin main class.
	 */
	public ChestProtectionListener(Signolegis instance) {
		si = instance;
		cr = si.getChestRegister();
	}
	
	@EventHandler(ignoreCancelled = true)
	public void onBlockBreakEvent(BlockBreakEvent e) {
		String key = cr.findRegisteredKey(e.getBlock());
		if (key == null) {
			return;
		}
		//Chest is registered! Is it protected?
		RegisteredChest chest = cr.getChest(key);
		if (chest.isProtected()) {
			// Protected: keep the whole chest (both halves) in place.
			e.setCancelled(true);
			e.getPlayer().sendMessage(ChatColor.RED + "This chest is protected. Unregister it first with /sg dc.");
			return;
		}

		// Unprotected. Which half was broken?
		String brokenKey = cr.serializeLoc(e.getBlock().getLocation());
		String survivingKey = null;
		BlockState chestBlockState = e.getBlock().getState();
		if (chestBlockState instanceof Chest c) {
			InventoryHolder chestInventoryHolder = c.getInventory().getHolder();
			if (chestInventoryHolder instanceof DoubleChest dc) {
				InventoryHolder dcLeftInv = dc.getLeftSide();
				Location dcLeftPos = ((Chest) dcLeftInv).getBlock().getLocation();
				InventoryHolder dcRightInv = dc.getRightSide();
				Location dcRightPos = ((Chest) dcRightInv).getBlock().getLocation();
				survivingKey = cr.serializeLoc(dcLeftPos).equals(brokenKey) ? cr.serializeLoc(dcRightPos) : cr.serializeLoc(dcLeftPos);
			}
		}
		
		// 1. Single chest: unregister it.
		if (survivingKey == null) {
			cr.deleteChestByKey(key);
			e.getPlayer().sendMessage(ChatColor.GREEN + "Destroyed a registered chest.");
			return;
		}

		// 2. Double chest with a double-chest template: the remaining single chest couldn't hold it, so block either half.
		if (cr.getTemplateSize(key) > 27) {
			e.setCancelled(true);
			e.getPlayer().sendMessage(ChatColor.RED + "This chest is registered as a Double Chest and must be unregistered before it can be broken.");
			return;
		}

		// 3. The registered half was broken: move the registration to the surviving half.
		if (brokenKey.equals(key)) {
			if (!cr.moveChest(key, survivingKey)) {
				e.setCancelled(true);
				e.getPlayer().sendMessage(ChatColor.RED + "Failed to move this chest.");
				return;
			}
			e.getPlayer().sendMessage(ChatColor.YELLOW + "Registered chest '" + chest.getName() + "' moved to the remaining half.");
		}

		// 4. The other half was broken: the registered half survives, nothing to do.
	}
	
}
