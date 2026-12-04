package io.github.willywonka125.SignolegisRPG.util;

import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryHolder;

public interface Menu extends InventoryHolder {

	default void handleClick(int slot, ClickType click) {

	}
	
}
