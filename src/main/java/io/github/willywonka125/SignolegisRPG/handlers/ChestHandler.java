package io.github.willywonka125.SignolegisRPG.handlers;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.chests.ChestRegister;
import io.github.willywonka125.SignolegisRPG.chests.Contents;
import io.github.willywonka125.SignolegisRPG.chests.RegisteredChest;
import io.github.willywonka125.SignolegisRPG.chests.VirtualChestHolder;
import io.github.willywonka125.SignolegisRPG.util.ChestStateFile;

import java.util.HashMap;
import java.util.Map;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/**
 * Fills registered chests when they are opened, and shows per-player / per-group
 * chests as virtual inventories whose contents are saved in chest_state.yml.
 */
public class ChestHandler implements Listener {

	private Signolegis si;
	private ChestRegister cr;
	private ChestStateFile csf;

	/**
	 * Virtual inventories that are currently open, by {@link #cacheKey}. Two players in the same
	 * group must share one inventory, or each would get their own copy of the items (duplication).
	 */
	private final Map<String, VirtualChestHolder> openVirtual = new HashMap<>();

	/**
	 * EventHandler for chest opening and closing.
	 * @param instance Signolegis plugin main class.
	 */
	public ChestHandler(Signolegis instance) {
		si = instance;
		cr = si.getChestRegister();
		csf = si.getChestStateFile();
	}

	/**
	 * PER_PLAYER / PER_GROUP chests: intercept the right-click so the real chest never opens
	 * (cancelling InventoryOpenEvent instead leaves the lid stuck open), and open the virtual copy.
	 * The access check still runs: opening the virtual inventory fires InventoryOpenEvent.
	 */
	@EventHandler (ignoreCancelled = true, priority = EventPriority.HIGH)
	public void onPlayerInteractEvent(PlayerInteractEvent e) {
		if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getClickedBlock() == null) {
			return;
		}
		String key = cr.findRegisteredKey(e.getClickedBlock());
		if (key == null) {
			return;
		}
		RegisteredChest chest = cr.getChest(key);
		if (chest == null || chest.getContents() == Contents.SHARED) {
			return;
		}
		Player player = e.getPlayer();
		// Vanilla: sneaking while holding an item uses/places the item instead of opening the chest.
		if (player.isSneaking() && (!player.getInventory().getItemInMainHand().getType().isAir()
				|| !player.getInventory().getItemInOffHand().getType().isAir())) {
			return;
		}

		// Cancel for both hands (so the off-hand item isn't used on the chest), but open only once.
		e.setCancelled(true);
		if (e.getHand() != EquipmentSlot.HAND) {
			return;
		}
		if (chest.getContents() == Contents.PER_PLAYER) {
			openVirtual(player, chest, ChestStateFile.PLAYERS, player.getUniqueId().toString());
		} else {
			openVirtual(player, chest, ChestStateFile.GROUPS, chest.getGroupAccessName());
		}
	}

	/** Runs after ChestAccessListener (NORMAL); ignoreCancelled skips players who were denied access. */
	@EventHandler (ignoreCancelled = true, priority = EventPriority.HIGH)
	public void onInventoryOpenEvent(InventoryOpenEvent e) {
		InventoryHolder holder = e.getInventory().getHolder();
		// Virtual inventories are filled in openVirtual.
		if (holder instanceof VirtualChestHolder) {
			return;
		}
		RegisteredChest chest = cr.getChest(holder); // null for anything that isn't a registered chest
		if (chest == null) {
			return;
		}
		Bukkit.broadcastMessage(ChatColor.BLUE + "Registered chest '" + ChatColor.GOLD + chest.getName() + ChatColor.BLUE + "' was opened!");

		if (chest.getContents() == Contents.SHARED) {
			fillInventory(e.getInventory(), cr.loadChestInventory(chest.getKey()));
		} else {
			// Safety net: a PER_PLAYER/PER_GROUP chest's real inventory should never be shown.
			// (Normally onPlayerInteractEvent stops it opening; this catches anything else.)
			e.setCancelled(true);
		}
	}

	/** Saves a virtual inventory's contents when a player closes it. */
	@EventHandler
	public void onInventoryCloseEvent(InventoryCloseEvent e) {
		if (!(e.getInventory().getHolder() instanceof VirtualChestHolder vch)) {
			return;
		}
		csf.saveContents(vch.getKey(), vch.getOwnerType(), vch.getOwnerId(), vch.getInventory());

		// Forget the inventory once nobody else is looking at it (the closing player may still be listed).
		boolean othersViewing = vch.getInventory().getViewers().stream().anyMatch(v -> v != e.getPlayer());
		if (!othersViewing) {
			openVirtual.remove(cacheKey(vch.getKey(), vch.getOwnerType(), vch.getOwnerId()));
		}
	}

	/**
	 * Saves every open virtual inventory. Call from onDisable: on shutdown, plugins are disabled
	 * before players are kicked, so the close event never reaches us.
	 */
	public void saveOpenInventories() {
		for (VirtualChestHolder vch : openVirtual.values()) {
			csf.saveContents(vch.getKey(), vch.getOwnerType(), vch.getOwnerId(), vch.getInventory());
		}
	}

	/**
	 * Opens the owner's virtual copy of a chest: the one already open (group members share it),
	 * else the saved contents, else a fresh copy of the template.
	 */
	private void openVirtual(HumanEntity player, RegisteredChest chest, String ownerType, String ownerId) {
		String key = chest.getKey();
		String cacheKey = cacheKey(key, ownerType, ownerId);

		VirtualChestHolder vch = openVirtual.get(cacheKey);
		if (vch == null) {
			int size = cr.getTemplateSize(key);
			if (size < 9 || size > 54 || size % 9 != 0) {
				size = 27; // no (valid) template size: use a single chest
			}
			vch = new VirtualChestHolder(key, ownerType, ownerId, size, chest.getName());
			Map<Integer, ItemStack> contents = csf.hasContents(key, ownerType, ownerId)
					? csf.loadContents(key, ownerType, ownerId)
					: cr.loadChestInventory(key); // first time: start from the template
			fillInventory(vch.getInventory(), contents);
			openVirtual.put(cacheKey, vch);
		}

		player.openInventory(vch.getInventory());
	}

	/** Replaces an inventory's contents with the given items (by slot). */
	private void fillInventory(Inventory target, Map<Integer, ItemStack> items) {
	    target.clear(); // replace behavior: remove whatever players left behind

	    for (Map.Entry<Integer, ItemStack> entry : items.entrySet()) {
	        int slot = entry.getKey();
	        if (slot >= 0 && slot < target.getSize()) {
	            target.setItem(slot, entry.getValue().clone());
	        }
	    }
	}

	private static String cacheKey(String key, String ownerType, String ownerId) {
		return key + "|" + ownerType + "|" + ownerId;
	}

}
