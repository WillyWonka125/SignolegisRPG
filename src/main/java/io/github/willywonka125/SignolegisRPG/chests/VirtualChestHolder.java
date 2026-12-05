package io.github.willywonka125.SignolegisRPG.chests;

import org.bukkit.Bukkit;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/**
 * Inventory holder for a per-player or per-group copy of a registered chest.
 * The inventory is virtual: it isn't the chest block's own inventory, and its
 * contents are stored in chest_state.yml (see ChestStateFile).
 */
public class VirtualChestHolder implements InventoryHolder {

	private final String key;
	private final String ownerId;
	private final String ownerType;
	private final Inventory inv;

	/**
	 * Creates the holder and its (empty) inventory.
	 * @param key Registered chest key (world,x,y,z).
	 * @param ownerType ChestStateFile.PLAYERS or ChestStateFile.GROUPS.
	 * @param ownerId Player UUID (as a string) or group name.
	 * @param size Inventory size; a multiple of 9 from 9 to 54.
	 * @param title Title shown at the top of the inventory.
	 */
	public VirtualChestHolder(String key, String ownerType, String ownerId, int size, String title) {
		this.key = key;
		this.ownerId = ownerId;
		this.ownerType = ownerType;
		this.inv = Bukkit.createInventory(this, size, title);
	}

	/** @return The virtual inventory shown to the player. */
	@Override
	public Inventory getInventory() {
		return inv;
	}

	/** @return The registered chest's key (world,x,y,z). */
	public String getKey() {
		return key;
	}

	/** @return The player's UUID (as a string) or the group name. */
	public String getOwnerId() {
		return ownerId;
	}

	public String getOwnerType() {
		return ownerType;
	}

}
