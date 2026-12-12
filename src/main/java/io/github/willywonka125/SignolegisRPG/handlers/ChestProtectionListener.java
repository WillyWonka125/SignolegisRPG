package io.github.willywonka125.SignolegisRPG.handlers;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.block.DoubleChest;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.inventory.InventoryHolder;

import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.chests.ChestRegister;
import io.github.willywonka125.SignolegisRPG.chests.RegisteredChest;

/**
 * Protects registered chests from players, explosions, withers and hoppers,
 * and keeps registrations correct when an unprotected chest is destroyed.
 * An unprotected registered chest drops nothing when destroyed.
 */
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

	// -- Players ------------------------------------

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
			Chat.send(e.getPlayer(), ChatColor.RED + "This chest is protected. Unregister it first with /sg dc.");
			return;
		}

		// Unprotected. Which half was broken?
		String brokenKey = cr.serializeLoc(e.getBlock().getLocation());
		String survivingKey = findSurvivingKey(e.getBlock());

		// 1. Single chest: unregister it.
		if (survivingKey == null) {
			cr.deleteChestByKey(key);
			clearContents(e.getBlock());
			Chat.send(e.getPlayer(), ChatColor.GREEN + "Destroyed a registered chest.");
			return;
		}

		// 2. Double chest with a double-chest template: the remaining single chest couldn't hold it, so block either half.
		if (cr.getTemplateSize(key) > 27) {
			e.setCancelled(true);
			Chat.send(e.getPlayer(), ChatColor.RED + "This double chest is registered. Unregister it with /sg dc before breaking it.");
			return;
		}

		// 3. The registered half was broken: move the registration to the surviving half.
		if (brokenKey.equals(key)) {
			if (!cr.moveChest(key, survivingKey)) {
				e.setCancelled(true);
				Chat.send(e.getPlayer(), ChatColor.RED + "Couldn't move this chest's registration. See the console.");
				return;
			}
			Chat.send(e.getPlayer(), ChatColor.YELLOW + "Registered chest '" + chest.getName() + "' moved to the half that's left.");
		}

		// 4. The other half was broken: the registered half survives, nothing else to do.
		clearContents(e.getBlock());
	}

	// -- Explosions ---------------------------------

	/** TNT, creepers, end crystals, wither skulls, fireballs... */
	@EventHandler(ignoreCancelled = true)
	public void onEntityExplode(EntityExplodeEvent e) {
		handleExplosion(e.blockList());
	}

	/** Beds in the Nether/End, respawn anchors outside the Nether. */
	@EventHandler(ignoreCancelled = true)
	public void onBlockExplode(BlockExplodeEvent e) {
		handleExplosion(e.blockList());
	}

	/**
	 * Removes chests that must survive from an explosion's block list, and updates
	 * registrations for unprotected chests that are destroyed.
	 * @param blocks The explosion's (mutable) list of blocks about to be destroyed.
	 */
	private void handleExplosion(List<Block> blocks) {
		// Keys of every block in the blast, so a double chest losing both halves is detected.
		Set<String> destroyedKeys = new HashSet<>();
		for (Block b : blocks) {
			destroyedKeys.add(cr.serializeLoc(b.getLocation()));
		}
		// removeIf avoids a ConcurrentModificationException from removing while looping.
		blocks.removeIf(b -> !handleChestDestroyed(b, destroyedKeys));
	}

	// -- Withers ------------------------------------

	/** Withers break blocks with EntityChangeBlockEvent, not an explosion event. */
	@EventHandler(ignoreCancelled = true)
	public void onEntityChangeBlock(EntityChangeBlockEvent e) {
		// Only care about blocks being destroyed (turned into air).
		if (e.getTo() != Material.AIR) {
			return;
		}
		if (!handleChestDestroyed(e.getBlock(), Set.of())) {
			e.setCancelled(true);
		}
	}

	// -- Hoppers -----------------------------------

	/** Hoppers, hopper minecarts and droppers moving items in or out of a chest. Fires very often, so keep it cheap. */
	@EventHandler(ignoreCancelled = true)
	public void onInventoryMoveItem(InventoryMoveItemEvent e) {
		if (isProtectedChest(e.getSource().getHolder()) || isProtectedChest(e.getDestination().getHolder())) {
			e.setCancelled(true);
		}
	}

	// --- Helper Methods ---------------------------

	/**
	 * @param holder Any inventory holder (may be null).
	 * @return true if the holder is a registered chest (either half) that is protected.
	 */
	private boolean isProtectedChest(InventoryHolder holder) {
		RegisteredChest chest = cr.getChest(holder);
		return chest != null && chest.isProtected();
	}

	/**
	 * @param block A chest block.
	 * @return The key of the other half if the block is part of a double chest, or null for a single chest.
	 */
	private String findSurvivingKey(Block block) {
		String brokenKey = cr.serializeLoc(block.getLocation());
		BlockState chestBlockState = block.getState();
		if (chestBlockState instanceof Chest c) {
			InventoryHolder chestInventoryHolder = c.getInventory().getHolder();
			if (chestInventoryHolder instanceof DoubleChest dc) {
				Location dcLeftPos = ((Chest) dc.getLeftSide()).getBlock().getLocation();
				Location dcRightPos = ((Chest) dc.getRightSide()).getBlock().getLocation();
				String leftKey = cr.serializeLoc(dcLeftPos);
				String rightKey = cr.serializeLoc(dcRightPos);
				return leftKey.equals(brokenKey) ? rightKey : leftKey;
			}
		}
		return null;
	}

	/**
	 * Decides whether a chest block may be destroyed, and updates the registration if it may.
	 * Used by explosions and withers (no player to message).
	 * @param block The block about to be destroyed.
	 * @param alsoDestroyed Keys of other blocks destroyed at the same time (an explosion's block list); empty for a single block.
	 * @return true if the block may be destroyed, false if it must stay.
	 */
	private boolean handleChestDestroyed(Block block, Set<String> alsoDestroyed) {
		// Not a registered chest (or either half of one): nothing to do.
		String key = cr.findRegisteredKey(block);
		if (key == null) {
			return true;
		}
		// Protected chests must stay.
		if (cr.getChest(key).isProtected()) {
			return false;
		}

		String brokenKey = cr.serializeLoc(block.getLocation());
		String survivingKey = findSurvivingKey(block);

		// 1. Single chest, or both halves destroyed at once: unregister it.
		if (survivingKey == null || alsoDestroyed.contains(survivingKey)) {
			cr.deleteChestByKey(key);
			clearContents(block);
			return true;
		}

		// 2. Double chest with a double-chest template: the remaining single chest couldn't hold it, so keep this half.
		if (cr.getTemplateSize(key) > 27) {
			return false;
		}

		// 3. The registered half was destroyed: move the registration to the surviving half.
		if (brokenKey.equals(key) && !cr.moveChest(key, survivingKey)) {
			return false;
		}

		// 3 and 4: this half goes, without its items.
		clearContents(block);
		return true;
	}

	/**
	 * Empties the destroyed half of a registered chest, so breaking an unprotected chest drops nothing
	 * (otherwise its refilled template could be farmed by breaking and replacing it).
	 */
	private void clearContents(Block block) {
		if (block.getState() instanceof Chest c) {
			c.getBlockInventory().clear();
		}
	}
}
