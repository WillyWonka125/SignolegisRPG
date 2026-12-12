package io.github.willywonka125.SignolegisRPG.combat;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.ItemStack;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.progression.Gear;

/**
 * Sets up plain gear (level 1, rolled stats, stat lore) when it reaches a player: crafted, picked up, or taken
 * from a chest (checked when an inventory closes).
 */
public class GearListener implements Listener {

	private final Signolegis si;

	public GearListener(Signolegis instance) {
		si = instance;
	}

	private Gear gear() {
		return si.getGear();
	}

	private boolean enabled() {
		return si.getConfig().getBoolean("combat.enabled", true);
	}

	/** The crafting result shows its stats before it's taken. */
	@EventHandler(priority = EventPriority.MONITOR)
	public void onPrepare(PrepareItemCraftEvent e) {
		ItemStack result = e.getInventory().getResult();
		if (enabled() && result != null && Gear.isGear(result) && !gear().isSetUp(result)) {
			gear().setUp(result);
			e.getInventory().setResult(result);
		}
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onCraft(CraftItemEvent e) {
		ItemStack current = e.getCurrentItem();
		if (enabled() && current != null && gear().setUp(current)) {
			e.setCurrentItem(current);
		}
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onPickup(EntityPickupItemEvent e) {
		if (!enabled() || !(e.getEntity() instanceof Player)) {
			return;
		}
		ItemStack item = e.getItem().getItemStack();
		if (gear().setUp(item)) {
			e.getItem().setItemStack(item);
		}
	}

	@EventHandler
	public void onClose(InventoryCloseEvent e) {
		if (!enabled() || !(e.getPlayer() instanceof Player p)) {
			return;
		}
		ItemStack[] contents = p.getInventory().getContents();
		boolean changed = false;
		for (ItemStack item : contents) {
			changed |= gear().setUp(item);
		}
		if (changed) {
			p.getInventory().setContents(contents);
		}
	}
}
