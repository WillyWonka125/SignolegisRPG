package io.github.willywonka125.SignolegisRPG.handlers;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.ChatColor;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.chests.ChestRegister;
import io.github.willywonka125.SignolegisRPG.chests.InteractionMode;
import io.github.willywonka125.SignolegisRPG.chests.RegisteredChest;

/**
 * What players may do with the items in a registered chest (its interaction mode).
 * <ul>
 * <li>OPEN: look only; every click and drag in the chest is blocked.</li>
 * <li>TAKE / PUT: players move items freely while the chest is open (so a mistake can be undone).
 * When they close it, whatever wasn't allowed is undone: items put into a TAKE chest go back to the
 * player, items taken from a PUT chest go back into the chest. This works by comparing the player's own
 * inventory when the chest opens and when it closes, so dropping and picking up items, and bundles,
 * are blocked while the chest is open (they would change the player's inventory too).</li>
 * <li>TAKE_AND_PUT: no limits.</li>
 * </ul>
 */
public class ChestInteractionListener implements Listener {

	private final Signolegis si;
	private final ChestRegister cr;

	/** Players with a TAKE or PUT chest open: their inventory when it opened, and the chest's mode. */
	private final Map<UUID, Session> sessions = new HashMap<>();

	private record Session(InteractionMode mode, List<ItemStack> kinds, List<Integer> counts) {}

	/**
	 * EventHandler for interactions with registered chests.
	 * @param instance Signolegis plugin main class.
	 */
	public ChestInteractionListener(Signolegis instance) {
		si = instance;
		cr = si.getChestRegister();
	}

	// -- OPEN chests, and what TAKE/PUT chests block ----------------------

	@EventHandler (ignoreCancelled = true)
	public void onInventoryClickEvent(InventoryClickEvent e) {
		RegisteredChest chest = cr.getChest(e.getView().getTopInventory().getHolder());
		if (chest == null) {
			return;
		}
		switch (chest.getInteractionMode()) {
		case OPEN -> e.setCancelled(changesChest(e));
		case TAKE, PUT -> {
			if (isDrop(e) || isBundle(e.getCurrentItem()) || isBundle(e.getCursor())) {
				e.setCancelled(true);
			}
		}
		default -> { } // TAKE_AND_PUT: no limits
		}
	}

	@EventHandler (ignoreCancelled = true)
	public void onInventoryDragEvent(InventoryDragEvent e) {
		RegisteredChest chest = cr.getChest(e.getView().getTopInventory().getHolder());
		if (chest == null) {
			return;
		}
		if (chest.getInteractionMode() == InteractionMode.OPEN) {
			e.setCancelled(true);
		} else if (sessions.containsKey(e.getWhoClicked().getUniqueId()) && isBundle(e.getOldCursor())) {
			e.setCancelled(true);
		}
	}

	/** While a TAKE/PUT chest is open, picking up items would look like taking them from the chest. */
	@EventHandler (ignoreCancelled = true)
	public void onPickup(EntityPickupItemEvent e) {
		if (sessions.containsKey(e.getEntity().getUniqueId())) {
			e.setCancelled(true);
		}
	}

	@EventHandler (ignoreCancelled = true)
	public void onDrop(PlayerDropItemEvent e) {
		if (sessions.containsKey(e.getPlayer().getUniqueId())) {
			e.setCancelled(true);
		}
	}

	// -- TAKE / PUT: remember on open, undo on close ----------------------

	/** MONITOR: only once the chest really opens (access granted, contents filled). */
	@EventHandler (ignoreCancelled = true, priority = EventPriority.MONITOR)
	public void onOpen(InventoryOpenEvent e) {
		RegisteredChest chest = cr.getChest(e.getInventory().getHolder());
		if (chest == null) {
			return;
		}
		InteractionMode mode = chest.getInteractionMode();
		if (mode != InteractionMode.TAKE && mode != InteractionMode.PUT) {
			return;
		}
		HumanEntity player = e.getPlayer();
		List<ItemStack> kinds = new ArrayList<>();
		List<Integer> counts = new ArrayList<>();
		count(player, kinds, counts);
		sessions.put(player.getUniqueId(), new Session(mode, kinds, counts));
		Chat.send(player, ChatColor.GRAY + (mode == InteractionMode.TAKE
				? "Take-only chest: anything you put in is returned to you when you close it."
				: "Put-only chest: anything you take out is returned to the chest when you close it."));
	}

	/** LOWEST: before ChestHandler saves a per-player/per-group copy, so the save includes the undo. */
	@EventHandler (priority = EventPriority.LOWEST)
	public void onClose(InventoryCloseEvent e) {
		Session session = sessions.remove(e.getPlayer().getUniqueId());
		if (session != null) {
			undo(e.getPlayer(), e.getInventory(), session);
		}
	}

	/** Undoes open TAKE/PUT sessions. Call from onDisable: on shutdown the close event never reaches us. */
	public void undoAll() {
		for (Player player : si.getServer().getOnlinePlayers()) {
			Session session = sessions.remove(player.getUniqueId());
			if (session != null) {
				undo(player, player.getOpenInventory().getTopInventory(), session);
			}
		}
	}

	/** Compares the player's inventory with the one they opened the chest with, and moves back what wasn't allowed. */
	private void undo(HumanEntity player, Inventory chest, Session session) {
		List<ItemStack> kinds = new ArrayList<>(session.kinds());
		List<Integer> before = new ArrayList<>(session.counts());
		List<Integer> now = new ArrayList<>();
		for (int i = 0; i < kinds.size(); i++) {
			now.add(0);
		}
		count(player, kinds, now);
		while (before.size() < kinds.size()) {
			before.add(0); // kinds the player didn't have when the chest opened
		}

		boolean changed = false;
		for (int i = 0; i < kinds.size(); i++) {
			int diff = now.get(i) - before.get(i);
			ItemStack kind = kinds.get(i);
			if (session.mode() == InteractionMode.TAKE && diff < 0) {
				// Put into a take-only chest: give it back.
				int moved = remove(chest.getContents(), chest::setItem, kind, -diff);
				give(player, kind, moved);
				changed |= moved > 0;
			} else if (session.mode() == InteractionMode.PUT && diff > 0) {
				// Taken from a put-only chest: put it back.
				int moved = removeFromPlayer(player, kind, diff);
				for (ItemStack left : chest.addItem(stacks(kind, moved)).values()) {
					give(player, left, left.getAmount()); // no room (shouldn't happen: it came from there)
				}
				changed |= moved > 0;
			}
		}
		if (changed) {
			Chat.send(player, ChatColor.YELLOW + (session.mode() == InteractionMode.TAKE
					? "You can only take from this chest: what you put in was given back."
					: "You can only put into this chest: what you took out was put back."));
		}
	}

	// -- Helpers -----------------------------------

	/** Adds up the player's items (inventory, armor, off hand and cursor) by kind. New kinds are added to the lists. */
	private static void count(HumanEntity player, List<ItemStack> kinds, List<Integer> counts) {
		List<ItemStack> all = new ArrayList<>();
		for (ItemStack item : player.getInventory().getContents()) {
			all.add(item);
		}
		all.add(player.getItemOnCursor());
		for (ItemStack item : all) {
			if (item == null || item.getType().isAir()) {
				continue;
			}
			int index = indexOf(kinds, item);
			if (index < 0) {
				ItemStack kind = item.clone();
				kind.setAmount(1);
				kinds.add(kind);
				counts.add(item.getAmount());
			} else {
				counts.set(index, counts.get(index) + item.getAmount());
			}
		}
	}

	private static int indexOf(List<ItemStack> kinds, ItemStack item) {
		for (int i = 0; i < kinds.size(); i++) {
			if (kinds.get(i).isSimilar(item)) {
				return i;
			}
		}
		return -1;
	}

	private interface SlotSetter { void set(int slot, ItemStack item); }

	/** Takes up to amount items of this kind out of the slots. @return How many were taken. */
	private static int remove(ItemStack[] contents, SlotSetter setter, ItemStack kind, int amount) {
		int left = amount;
		for (int slot = 0; slot < contents.length && left > 0; slot++) {
			ItemStack item = contents[slot];
			if (item == null || !item.isSimilar(kind)) {
				continue;
			}
			int take = Math.min(left, item.getAmount());
			left -= take;
			if (take == item.getAmount()) {
				setter.set(slot, null);
			} else {
				item.setAmount(item.getAmount() - take);
				setter.set(slot, item);
			}
		}
		return amount - left;
	}

	/** Takes items from the cursor first, then the inventory (armor and off hand included). */
	private static int removeFromPlayer(HumanEntity player, ItemStack kind, int amount) {
		int taken = 0;
		ItemStack cursor = player.getItemOnCursor();
		if (cursor != null && cursor.isSimilar(kind)) {
			int take = Math.min(amount, cursor.getAmount());
			cursor.setAmount(cursor.getAmount() - take);
			player.setItemOnCursor(cursor.getAmount() > 0 ? cursor : null);
			taken += take;
		}
		PlayerInventory inv = player.getInventory();
		return taken + remove(inv.getContents(), inv::setItem, kind, amount - taken);
	}

	/** Gives items to the player; whatever doesn't fit is dropped at their feet. */
	private static void give(HumanEntity player, ItemStack kind, int amount) {
		if (amount <= 0) {
			return;
		}
		for (ItemStack left : player.getInventory().addItem(stacks(kind, amount)).values()) {
			player.getWorld().dropItemNaturally(player.getLocation(), left);
		}
	}

	/** @return amount items of this kind, split into full stacks. */
	private static ItemStack[] stacks(ItemStack kind, int amount) {
		List<ItemStack> list = new ArrayList<>();
		int max = Math.max(1, kind.getMaxStackSize());
		while (amount > 0) {
			ItemStack stack = kind.clone();
			stack.setAmount(Math.min(max, amount));
			amount -= stack.getAmount();
			list.add(stack);
		}
		return list.toArray(new ItemStack[0]);
	}

	private static boolean isBundle(ItemStack item) {
		return item != null && item.getType().name().endsWith("BUNDLE");
	}

	private static boolean isDrop(InventoryClickEvent e) {
		return switch (e.getAction()) {
			case DROP_ALL_CURSOR, DROP_ONE_CURSOR, DROP_ALL_SLOT, DROP_ONE_SLOT -> true;
			default -> false;
		};
	}

	/** OPEN chests: does this click move anything into or out of the chest? */
	private static boolean changesChest(InventoryClickEvent ice) {
		// Is action in the chest? (Clicks outside the window have raw slot -999.)
		boolean inChest = ice.getRawSlot() >= 0 && ice.getRawSlot() < ice.getView().getTopInventory().getSize();
		InventoryAction action = ice.getAction();
		return switch (action) {
			// Moves from your inventory into the chest, or gathers matching items from it onto the cursor.
			case MOVE_TO_OTHER_INVENTORY, COLLECT_TO_CURSOR -> true;
			case NOTHING -> false;
			// Every other click (pick up, place, swap, hotbar keys, drops, and UNKNOWN, e.g. some bundle
			// clicks) changes the chest only if it's on a chest slot.
			default -> inChest;
		};
	}
}
