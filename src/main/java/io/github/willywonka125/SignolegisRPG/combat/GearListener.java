package io.github.willywonka125.SignolegisRPG.combat;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.progression.Gear;
import io.github.willywonka125.SignolegisRPG.progression.LevelUpEvent;

/**
 * Sets up plain gear (level 1, rolled stats, stat lore) when it reaches a player: crafted, picked up, or taken
 * from a chest (checked when an inventory closes). Also keeps the over-level warning on a player's own gear up to
 * date with their level.
 */
public class GearListener implements Listener {

	private final Signolegis si;
	/** Players with a warning refresh already waiting. */
	private final Set<UUID> pending = new HashSet<>();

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
		if (Gear.isGear(item)) {
			refreshWarnings((Player) e.getEntity());
		}
	}

	@EventHandler
	public void onJoin(PlayerJoinEvent e) {
		refreshWarnings(e.getPlayer());
	}

	@EventHandler
	public void onLevelUp(LevelUpEvent e) {
		refreshWarnings(e.getPlayer());
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onOpen(InventoryOpenEvent e) {
		if (e.getPlayer() instanceof Player p) {
			refreshWarnings(p);
		}
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onClick(InventoryClickEvent e) {
		if (e.getWhoClicked() instanceof Player p) {
			refreshWarnings(p);
		}
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onDrag(InventoryDragEvent e) {
		if (e.getWhoClicked() instanceof Player p) {
			refreshWarnings(p);
		}
	}

	/** Next tick (once the items have moved), updates the over-level warning on everything the player carries. */
	public void refreshWarnings(Player p) {
		if (!enabled() || !pending.add(p.getUniqueId())) {
			return;
		}
		Bukkit.getScheduler().runTask(si, () -> {
			pending.remove(p.getUniqueId());
			if (!p.isOnline()) {
				return;
			}
			int level = si.getLevels().getLevel(p);
			PlayerInventory inv = p.getInventory();
			for (int slot = 0; slot < inv.getSize(); slot++) {
				ItemStack item = inv.getItem(slot);
				if (gear().updateWarning(item, level)) {
					inv.setItem(slot, item);
				}
			}
		});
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
		refreshWarnings(p);
	}
}
