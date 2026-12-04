package io.github.willywonka125.SignolegisRPG.chests;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import io.github.willywonka125.SignolegisRPG.util.Menu;

public class ChestEditorHolder implements Menu {

	private final ChestRegister cr;
	private final RegisteredChest chest;
	private final Inventory inv;
	
	public ChestEditorHolder(RegisteredChest registeredChest, ChestRegister cr) {
		this.chest = registeredChest;
		this.inv = Bukkit.createInventory(this, 27, "Edit: " + chest.getName());
		this.cr = cr;
		drawMenu();
	}
	
	@Override
	public void handleClick(int slot, ClickType click) {
		switch (slot) {
		case ACCESS_MODE_SLOT -> {
			chest.setAccessMode(cycle(chest.getAccessMode(), click.isRightClick()));
		}
		
		case INTERACTION_MODE_SLOT -> {
			chest.setInteractionMode(cycle(chest.getInteractionMode(), click.isRightClick()));
		}

		case PROTECTED_SLOT -> {
			chest.setProtection(!chest.isProtected());
		}

		case CONTENTS_SLOT -> {
			chest.setContents(cycle(chest.getContents(), click.isRightClick()));
		}

		case REFILL_TRIGGER_SLOT -> {
			chest.setRefillTrigger(cycle(chest.getRefillTrigger(), click.isRightClick()));
		}

		case TIMER_RESET_MODE_SLOT -> {
			chest.setTimerResetMode(cycle(chest.getTimerResetMode(), click.isRightClick()));
		}
		}
		
		cr.saveChest(chest);
		drawMenu();
	}
	
	private void drawMenu() {
		inv.setItem(ACCESS_MODE_SLOT, makeItem(ACCESS_MODE_ICON, "Access Mode", chest.getAccessMode().toString()));
		inv.setItem(INTERACTION_MODE_SLOT, makeItem(INTERACTION_MODE_ICON, "Interaction Mode", chest.getInteractionMode().toString()));
		inv.setItem(PROTECTED_SLOT, makeItem(PROTECTED_ICON, "Protected?", String.valueOf(chest.isProtected())));
		inv.setItem(CONTENTS_SLOT, makeItem(CONTENTS_ICON, "Contents", chest.getContents().toString()));
		inv.setItem(REFILL_TRIGGER_SLOT, makeItem(REFILL_TRIGGER_ICON, "Refill Trigger", chest.getRefillTrigger().toString()));
		inv.setItem(TIMER_RESET_MODE_SLOT, makeItem(TIMER_RESET_MODE_ICON, "Timer Reset Mode", chest.getTimerResetMode().toString()));
	}
	
	private <E extends Enum<E>> E cycle(E current, boolean backwards) {
		E[] vals = current.getDeclaringClass().getEnumConstants();
		int currValIndex = 0;
		if (!backwards) {
			for (int i = 0; i < vals.length; i++) {
				if (vals[i] == current) {
					currValIndex = i + 1;
				}
			} 
			if (currValIndex > vals.length - 1) { currValIndex = 0; }
		} else {
			for (int i = 0; i < vals.length; i++) {
				if (vals[i] == current) {
					currValIndex = i - 1;
				}
			} 
			if (currValIndex < 0) { currValIndex = vals.length - 1; }
		}

		return vals[currValIndex];
	}
	
	@Override
	public Inventory getInventory() {
		return inv;
	}
	
	public String getKey() {
		return chest.getKey();
	}

	// Menu icons
	private static final Material ACCESS_MODE_ICON = Material.IRON_DOOR;
	private static final Material INTERACTION_MODE_ICON = Material.HOPPER;
	private static final Material PROTECTED_ICON = Material.SHIELD;
	private static final Material CONTENTS_ICON = Material.ENDER_CHEST;
	private static final Material REFILL_TRIGGER_ICON = Material.REPEATER;
	private static final Material TIMER_RESET_MODE_ICON = Material.CLOCK;

	// Menu slots (0-26 for 3 rows; row 2 is 9-17)
	private static final int ACCESS_MODE_SLOT = 10;
	private static final int INTERACTION_MODE_SLOT = 11;
	private static final int PROTECTED_SLOT = 12;
	private static final int CONTENTS_SLOT = 14;
	private static final int REFILL_TRIGGER_SLOT = 15;
	private static final int TIMER_RESET_MODE_SLOT = 16;

	// Build the actual menu using ItemStacks
	private ItemStack makeItem(Material mat, String name, String value) {
		ItemStack item = new ItemStack(mat, 1);
		ItemMeta itemMeta = item.getItemMeta();
		itemMeta.setDisplayName(name);
		
		List<String> lore = new ArrayList<>();
		lore.add("Current value: " + value);
		lore.add("Click to change.");
		itemMeta.setLore(lore);
		item.setItemMeta(itemMeta);
		
		return item;
	}

}
