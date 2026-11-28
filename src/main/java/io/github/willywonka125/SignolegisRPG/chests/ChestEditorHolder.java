package io.github.willywonka125.SignolegisRPG.chests;

import org.bukkit.Bukkit;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public class ChestEditorHolder implements InventoryHolder {

	private final RegisteredChest chest;
	private final Inventory inv;
	private final String key;
	
	public ChestEditorHolder(RegisteredChest registeredChest, Inventory inventory) {
		this.chest = registeredChest;
		this.inv = Bukkit.createInventory(this, 27, "Edit:" + chest.getName());
		this.key = chest.getKey();
	}
	
	@Override
	public Inventory getInventory() {
		// TODO Auto-generated method stub
		return inv;
	}
	
	public String getKey() {
		return key;
	}

}
