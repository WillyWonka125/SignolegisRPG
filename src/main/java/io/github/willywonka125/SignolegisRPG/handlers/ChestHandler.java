package io.github.willywonka125.SignolegisRPG.handlers;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.chests.ChestRegister;
import io.github.willywonka125.SignolegisRPG.chests.Contents;
import io.github.willywonka125.SignolegisRPG.chests.RefillMode;
import io.github.willywonka125.SignolegisRPG.chests.RegisteredChest;
import io.github.willywonka125.SignolegisRPG.chests.VirtualChestHolder;
import io.github.willywonka125.SignolegisRPG.quests.QuestCompleteEvent;
import io.github.willywonka125.SignolegisRPG.util.ChestStateFile;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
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
 * <p>
 * Refills (replacing the contents with the template) follow the chest's refill trigger:
 * <ul>
 * <li>ON_OPEN: every time it's opened.</li>
 * <li>TIMER: once refill.timer seconds have passed. timer_reset_mode FIXED = on a fixed schedule shared by
 * everyone (starts the first time anyone opens it); ROLLING = counted from each owner's last refill;
 * ONCE = only one refill, once the timer first runs out.</li>
 * <li>QUEST: on the next open after the owner completes refill.quest (PER_GROUP: a member of the group).</li>
 * <li>NEVER: never.</li>
 * </ul>
 * refill.count limits how many refills each owner gets (-1 = unlimited). The first fill of a per-player /
 * per-group copy (from the template) doesn't count as a refill. Per-player / per-group QUEST chests start
 * empty instead, until the quest is done. Refills are checked when the chest is opened,
 * not on a timer, so nothing runs in the background.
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
		// Giver chests: check before the copy opens, or opening it could use up today's refill.
		if (chest.getAccessMode() == io.github.willywonka125.SignolegisRPG.chests.AccessMode.GIVER) {
			String denied = ChestAccessListener.giverDenial(si, player, chest);
			if (denied != null) {
				io.github.willywonka125.SignolegisRPG.util.Chat.send(player, denied);
				player.playSound(player.getLocation(), org.bukkit.Sound.BLOCK_CHEST_LOCKED, 1f, 1f);
				return;
			}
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
			// Never refill while someone else has it open: they could take the new items too (duplication).
			boolean othersViewing = e.getInventory().getViewers().stream().anyMatch(v -> v != e.getPlayer());
			if (!othersViewing && takeRefill(chest, ChestStateFile.SHARED, ChestStateFile.SHARED_ID)) {
				fillInventory(e.getInventory(), cr.loadChestInventory(chest.getKey()));
			}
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

	/** QUEST refills: marks the matching chests to refill on their next open for this player (or their group). */
	@EventHandler
	public void onQuestComplete(QuestCompleteEvent e) {
		Player player = e.getPlayer();
		String questId = e.getQuest().getId();
		boolean changed = false;
		for (RegisteredChest chest : cr.getChests()) {
			if (chest.getRefillMode() != RefillMode.QUEST || !questId.equals(chest.getQuestId())) {
				continue;
			}
			String key = chest.getKey();
			if (chest.getContents() == Contents.PER_PLAYER) {
				csf.setRefillPending(key, ChestStateFile.PLAYERS, player.getUniqueId().toString(), true);
				changed = true;
			} else if (chest.getContents() == Contents.SHARED) {
				csf.setRefillPending(key, ChestStateFile.SHARED, ChestStateFile.SHARED_ID, true);
				changed = true;
			} else if (player.hasPermission("signolegis.group." + chest.getGroupAccessName())) {
				// PER_GROUP: only a member of the chest's group refills the group's copy.
				csf.setRefillPending(key, ChestStateFile.GROUPS, chest.getGroupAccessName(), true);
				changed = true;
			}
		}
		if (changed) {
			csf.save();
		}
	}

	/**
	 * Closes every open per-player/per-group copy of this chest (each close saves it). Call before the chest
	 * is unregistered, moved or switched to SHARED, so nobody keeps editing a copy that's about to go stale.
	 */
	public void closeVirtual(String key) {
		List<HumanEntity> viewers = new ArrayList<>();
		for (VirtualChestHolder vch : openVirtual.values()) {
			if (vch.getKey().equals(key)) {
				viewers.addAll(vch.getInventory().getViewers());
			}
		}
		for (HumanEntity viewer : viewers) {
			viewer.closeInventory(); // fires the close event, which saves and forgets the copy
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
			Map<Integer, ItemStack> contents;
			if (!csf.hasContents(key, ownerType, ownerId)) {
				if (chest.getRefillMode() == RefillMode.QUEST) {
					// Quest chests start empty: the items come when the quest is done (that counts as a refill).
					contents = takeRefill(chest, ownerType, ownerId) ? cr.loadChestInventory(key) : new HashMap<>();
				} else {
					// First time: start from the template. This also starts the refill timer.
					contents = cr.loadChestInventory(key);
					csf.setLastRefill(key, ownerType, ownerId, System.currentTimeMillis());
					csf.setRefillPending(key, ownerType, ownerId, false);
				}
			} else if (takeRefill(chest, ownerType, ownerId)) {
				contents = cr.loadChestInventory(key);
			} else {
				contents = csf.loadContents(key, ownerType, ownerId);
			}
			fillInventory(vch.getInventory(), contents);
			openVirtual.put(cacheKey, vch);
		}

		player.openInventory(vch.getInventory());
	}

	/**
	 * Decides whether this owner's copy of the chest gets refilled now (see the class comment),
	 * and if so records it (refill count, time) in chest_state.yml.
	 * @return true if the caller should replace the contents with the template.
	 */
	private boolean takeRefill(RegisteredChest chest, String ownerType, String ownerId) {
		String key = chest.getKey();
		long now = System.currentTimeMillis();
		boolean due = switch (chest.getRefillMode()) {
			case ON_OPEN -> true;
			case TIMER -> timerDue(chest, ownerType, ownerId, now);
			case QUEST -> csf.isRefillPending(key, ownerType, ownerId);
			case NEVER -> false;
			case OFFERS -> offersDue(chest, ownerType, ownerId);
		};
		if (!due) {
			return false;
		}
		int refills = csf.getRefills(key, ownerType, ownerId);
		int limit = chest.getRefillCount();
		if (limit >= 0 && refills >= limit) {
			return false; // out of refills
		}
		if (chest.getRefillMode() == RefillMode.ON_OPEN && limit < 0) {
			return true; // unlimited refills on every open: nothing worth writing to the file
		}
		csf.setRefills(key, ownerType, ownerId, refills + 1);
		csf.setLastRefill(key, ownerType, ownerId, now);
		csf.setRefillPending(key, ownerType, ownerId, false);
		csf.save();
		return true;
	}

	/** @return true if the giver got new offers since this owner's last refill (OFFERS refills). */
	private boolean offersDue(RegisteredChest chest, String ownerType, String ownerId) {
		if (chest.getGiverKey() == null || si.getGeneratedQuests() == null) {
			return false;
		}
		long made = si.getGeneratedQuests().offersMade(chest.getGiverKey());
		return made > 0 && made > csf.getLastRefill(chest.getKey(), ownerType, ownerId);
	}

	/** @return true if the TIMER refill is due for this owner. */
	private boolean timerDue(RegisteredChest chest, String ownerType, String ownerId, long now) {
		String key = chest.getKey();
		long period = chest.getRefillTimer() * 1000L;
		if (period <= 0) {
			return false;
		}
		long last = csf.getLastRefill(key, ownerType, ownerId);
		if (last == 0) {
			// The clock hasn't started (a SHARED chest opened for the first time since it got a timer): start it now.
			csf.setLastRefill(key, ownerType, ownerId, now);
			csf.save();
			return false;
		}
		switch (chest.getTimerResetMode()) {
		case FIXED -> {
			// Refill whenever a new period of the shared schedule has started since this owner's last refill.
			long anchor = csf.getAnchor(key);
			if (anchor == 0) {
				anchor = last;
				csf.setAnchor(key, anchor);
				csf.save();
			}
			return Math.floorDiv(now - anchor, period) > Math.floorDiv(last - anchor, period);
		}
		case ONCE -> {
			return csf.getRefills(key, ownerType, ownerId) == 0 && now - last >= period;
		}
		default -> {
			return now - last >= period; // ROLLING: counted from this owner's last refill
		}
		}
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
