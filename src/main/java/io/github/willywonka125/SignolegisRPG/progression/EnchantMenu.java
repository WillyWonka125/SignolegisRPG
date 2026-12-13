package io.github.willywonka125.SignolegisRPG.progression;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.quests.rewards.MoneyReward;
import io.github.willywonka125.SignolegisRPG.util.Chat;

/**
 * The enchant table: right-click an enchanting table holding gear to open a menu of enchantments (vanilla ones
 * that fit the item, plus Signolegis ones). Click one to raise it a level for lapis lazuli (= the new level) and
 * coins (Vault). Costs are drafts (config gear_enchanting). Sneak + right-click opens the normal table.
 */
public class EnchantMenu implements Listener {

	private final Signolegis si;

	public EnchantMenu(Signolegis si) {
		this.si = si;
	}

	/** One line of the menu: a vanilla or a Signolegis enchant. */
	private record Entry(Enchantment vanilla, CustomEnchant custom) {
		int max() {
			return vanilla != null ? vanilla.getMaxLevel() : custom.maxLevel;
		}

		String name() {
			return vanilla != null ? io.github.willywonka125.SignolegisRPG.util.Text.pretty(vanilla.getKey().getKey()) : custom.label;
		}
	}

	private static class Holder implements InventoryHolder {
		final List<Entry> entries = new ArrayList<>();

		@Override
		public Inventory getInventory() {
			return null; // not used
		}
	}

	@EventHandler(ignoreCancelled = true)
	public void onTable(PlayerInteractEvent e) {
		if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND || e.getClickedBlock() == null
				|| e.getClickedBlock().getType() != Material.ENCHANTING_TABLE || e.getPlayer().isSneaking()
				|| !Gear.isGear(e.getPlayer().getInventory().getItemInMainHand())) {
			return;
		}
		e.setCancelled(true);
		open(e.getPlayer());
	}

	private void open(Player p) {
		Holder holder = new Holder();
		Inventory inv = Bukkit.createInventory(holder, 54, ChatColor.DARK_PURPLE + "Enchant table");
		fill(p, inv, holder);
		p.openInventory(inv);
	}

	private int cost(Entry en, int newLevel) {
		double perLevel = si.getConfig().getDouble("gear_enchanting.coins_per_level", 50);
		double mult = en.custom != null ? si.getConfig().getDouble("gear_enchanting.custom_cost_multiplier", 2) : 1;
		return (int) Math.round(perLevel * newLevel * mult);
	}

	private int current(Entry en, ItemStack item) {
		return en.vanilla != null ? item.getEnchantmentLevel(en.vanilla) : si.getGear().getCustom(item, en.custom);
	}

	private void fill(Player p, Inventory inv, Holder holder) {
		inv.clear();
		holder.entries.clear();
		ItemStack item = p.getInventory().getItemInMainHand();
		if (!Gear.isGear(item)) {
			return;
		}
		Gear.Kind kind = Gear.kindOf(item.getType());
		for (CustomEnchant c : CustomEnchant.values()) {
			if (c.fits(kind)) {
				holder.entries.add(new Entry(null, c));
			}
		}
		for (Enchantment en : Registry.ENCHANTMENT) {
			if (!en.getKey().getKey().startsWith("curse") && en.canEnchantItem(item)) {
				holder.entries.add(new Entry(en, null));
			}
		}
		Object econ = MoneyReward.economy();
		for (int i = 0; i < holder.entries.size() && i < 54; i++) {
			Entry en = holder.entries.get(i);
			int have = current(en, item);
			ItemStack icon = new ItemStack(en.custom != null ? Material.ENCHANTED_BOOK : Material.BOOK);
			ItemMeta meta = icon.getItemMeta();
			meta.setDisplayName((en.custom != null ? ChatColor.LIGHT_PURPLE : ChatColor.AQUA) + en.name() + ChatColor.GRAY + "  " + have + "/" + en.max());
			List<String> lore = new ArrayList<>();
			if (have >= en.max()) {
				lore.add(ChatColor.GREEN + "Max level");
			} else {
				lore.add(ChatColor.GRAY + "To level " + (have + 1) + ": " + ChatColor.WHITE + (have + 1) + " lapis lazuli"
						+ (econ != null ? " + " + MoneyReward.format(econ, cost(en, have + 1)) : ""));
				lore.add(ChatColor.DARK_GRAY + "Click to enchant");
			}
			meta.setLore(lore);
			icon.setItemMeta(meta);
			inv.setItem(i, icon);
		}
	}

	@EventHandler
	public void onClick(InventoryClickEvent e) {
		if (!(e.getView().getTopInventory().getHolder() instanceof Holder holder) || !(e.getWhoClicked() instanceof Player p)) {
			return;
		}
		e.setCancelled(true);
		if (e.getClickedInventory() != e.getView().getTopInventory() || e.getSlot() >= holder.entries.size()) {
			return;
		}
		Entry en = holder.entries.get(e.getSlot());
		ItemStack item = p.getInventory().getItemInMainHand();
		Gear gear = si.getGear();
		if (!Gear.isGear(item)) {
			p.closeInventory();
			return;
		}
		int have = current(en, item);
		if (have >= en.max()) {
			return;
		}
		int next = have + 1;
		if (en.vanilla != null) {
			for (Enchantment other : item.getEnchantments().keySet()) {
				if (!other.equals(en.vanilla) && other.conflictsWith(en.vanilla)) {
					Chat.error(p, en.name() + " conflicts with " + io.github.willywonka125.SignolegisRPG.util.Text.pretty(other.getKey().getKey()) + ".");
					return;
				}
			}
		}
		Object econ = MoneyReward.economy();
		if (!p.getInventory().containsAtLeast(new ItemStack(Material.LAPIS_LAZULI), next)
				|| econ != null && !GearUpgrades.withdraw(econ, p, cost(en, next))) {
			Chat.error(p, "You need " + next + " lapis lazuli" + (econ != null ? " and " + MoneyReward.format(econ, cost(en, next)) : "") + ".");
			return;
		}
		p.getInventory().removeItem(new ItemStack(Material.LAPIS_LAZULI, next));
		if (en.vanilla != null) {
			item.addUnsafeEnchantment(en.vanilla, next);
			gear.updateLore(item);
		} else {
			gear.setCustom(item, en.custom, next);
		}
		si.getGearListener().refreshWarnings(p);
		Chat.ok(p, en.name() + " is now level " + next + ".");
		fill(p, e.getView().getTopInventory(), holder);
	}

	@EventHandler
	public void onDrag(InventoryDragEvent e) {
		if (e.getView().getTopInventory().getHolder() instanceof Holder) {
			e.setCancelled(true);
		}
	}
}
