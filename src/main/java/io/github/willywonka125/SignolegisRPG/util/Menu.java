package io.github.willywonka125.SignolegisRPG.util;

import org.bukkit.entity.HumanEntity;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

public interface Menu extends InventoryHolder {

	/**
	 * Called when a player clicks a slot in this menu's (top) inventory.
	 * @param who The player who clicked.
	 * @param slot The raw slot clicked.
	 * @param click The kind of click (left, right, shift...).
	 */
	default void handleClick(HumanEntity who, int slot, ClickType click) {

	}

	/**
	 * Called when a player clicks an item in their own inventory (the bottom half) while this menu is open.
	 * The click is still cancelled; the item stays where it is.
	 * @param who The player who clicked.
	 * @param item The clicked item, or null for an empty slot.
	 * @param click The kind of click.
	 */
	default void handleBottomClick(HumanEntity who, ItemStack item, ClickType click) {

	}

}
