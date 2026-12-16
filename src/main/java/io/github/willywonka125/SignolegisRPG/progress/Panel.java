package io.github.willywonka125.SignolegisRPG.progress;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.util.Menu;

/** A 54-slot page opened from the main menu, with the standard Back (bottom-left) and Close (bottom-center). */
final class Panel implements Menu {

	private final Signolegis si;
	private final Player player;
	private final Inventory inv;
	private final Map<Integer, Runnable> actions = new HashMap<>();

	Panel(Signolegis si, Player player, String title) {
		this.si = si;
		this.player = player;
		inv = Bukkit.createInventory(this, 54, title);
		button(45, icon(Material.ARROW, ChatColor.WHITE + "Back", List.of()), () -> player.performCommand("menu"));
		button(49, icon(Material.BARRIER, ChatColor.RED + "Close", List.of()), player::closeInventory);
	}

	void open() {
		player.openInventory(inv);
	}

	/** Makes Back go somewhere other than the Dicta's front page. */
	void back(Runnable to) {
		button(45, icon(Material.ARROW, ChatColor.WHITE + "Back", List.of()), to);
	}

	/** Opens a yes/no page. */
	static void confirm(Signolegis si, Player player, String title, List<String> lines, String yes, Runnable onYes, Runnable onNo) {
		Panel panel = new Panel(si, player, title);
		panel.show(13, Material.PAPER, ChatColor.YELLOW + title, lines);
		panel.button(29, Material.LIME_CONCRETE, ChatColor.GREEN + yes, List.of(), onYes);
		panel.button(33, Material.RED_CONCRETE, ChatColor.RED + "Cancel", List.of(), onNo);
		panel.back(onNo);
		panel.open();
	}

	void show(int slot, Material material, String name, List<String> lore) {
		inv.setItem(slot, icon(material, name, lore));
	}

	/** Shows an item as it is. */
	void showItem(int slot, ItemStack item) {
		inv.setItem(slot, item);
	}

	void button(int slot, Material material, String name, List<String> lore, Runnable action) {
		button(slot, icon(material, name, lore), action);
	}

	private void button(int slot, ItemStack item, Runnable action) {
		inv.setItem(slot, item);
		actions.put(slot, action);
	}

	private static ItemStack icon(Material material, String name, List<String> lore) {
		ItemStack item = new ItemStack(material);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(name);
		meta.setLore(lore);
		meta.addItemFlags(ItemFlag.values());
		item.setItemMeta(meta);
		return item;
	}

	@Override
	public Inventory getInventory() {
		return inv;
	}

	@Override
	public void handleClick(HumanEntity who, int slot, ClickType click) {
		Runnable action = actions.get(slot);
		if (action == null) {
			return;
		}
		player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.4f, 1f);
		// Next tick: changing the open inventory from inside its own click event isn't safe.
		Bukkit.getScheduler().runTask(si, () -> {
			if (player.isOnline() && player.getOpenInventory().getTopInventory().equals(inv)) {
				action.run();
			}
		});
	}
}
