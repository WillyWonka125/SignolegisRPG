package io.github.willywonka125.SignolegisRPG.util;

import org.bukkit.entity.HumanEntity;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryHolder;

public interface Menu extends InventoryHolder {

	/**
	 * Called when a player clicks a slot in this menu's (top) inventory.
	 * @param who The player who clicked.
	 * @param slot The raw slot clicked.
	 * @param click The kind of click (left, right, shift...).
	 */
	default void handleClick(HumanEntity who, int slot, ClickType click) {

	}

}
