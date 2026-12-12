package io.github.willywonka125.SignolegisRPG.util;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import io.github.willywonka125.SignolegisRPG.quests.QuestMenuItems;

/**
 * A read-only, paged menu of icons, used by admin list commands (/sg quest list, /sg lc, ...).
 * 45 icons per page; the bottom row holds the page arrows and an info icon.
 */
public class ListMenu implements Menu {

	/**
	 * One icon. onClick may be null (the icon only shows information).
	 * The click handler gets the player and the click type; the menu stays open unless the handler closes it.
	 */
	public record Entry(ItemStack icon, BiConsumer<Player, ClickType> onClick) {
		public Entry(ItemStack icon) {
			this(icon, null);
		}
	}

	private static final int PER_PAGE = 45;
	private static final int PREV_SLOT = 45;
	private static final int INFO_SLOT = 49;
	private static final int NEXT_SLOT = 53;

	private final Inventory inv;
	private final List<Entry> entries;
	private final ItemStack info;
	private int page = 0;

	/**
	 * @param title Window title.
	 * @param entries The icons, in order.
	 * @param infoLines Hover lines for the info icon in the bottom row (e.g. what clicking does), or empty for none.
	 */
	public ListMenu(String title, List<Entry> entries, List<String> infoLines) {
		this.inv = Bukkit.createInventory(this, 54, title);
		this.entries = entries;
		this.info = infoLines.isEmpty() ? null
				: icon(Material.BOOK, ChatColor.GOLD + title + ChatColor.GRAY + " (" + entries.size() + ")", infoLines);
		draw();
	}

	/** Makes an icon with a name and hover lines. */
	public static ItemStack icon(Material material, String name, List<String> lore) {
		return QuestMenuItems.item(material, name, new ArrayList<>(lore));
	}

	public void open(Player player) {
		player.openInventory(inv);
	}

	private int pages() {
		return Math.max(1, (entries.size() + PER_PAGE - 1) / PER_PAGE);
	}

	private void draw() {
		inv.clear();
		for (int n = 0; n < PER_PAGE && page * PER_PAGE + n < entries.size(); n++) {
			inv.setItem(n, entries.get(page * PER_PAGE + n).icon());
		}
		if (page > 0) {
			inv.setItem(PREV_SLOT, icon(Material.ARROW, ChatColor.YELLOW + "Previous page",
					List.of(ChatColor.GRAY + "Page " + page + " of " + pages())));
		}
		if (page < pages() - 1) {
			inv.setItem(NEXT_SLOT, icon(Material.ARROW, ChatColor.YELLOW + "Next page",
					List.of(ChatColor.GRAY + "Page " + (page + 2) + " of " + pages())));
		}
		if (info != null) {
			inv.setItem(INFO_SLOT, info);
		}
	}

	@Override
	public Inventory getInventory() {
		return inv;
	}

	@Override
	public void handleClick(HumanEntity who, int slot, ClickType click) {
		if (slot == PREV_SLOT && page > 0) {
			page--;
			draw();
		} else if (slot == NEXT_SLOT && page < pages() - 1) {
			page++;
			draw();
		} else if (slot < PER_PAGE && who instanceof Player player) {
			int i = page * PER_PAGE + slot;
			if (i < entries.size() && entries.get(i).onClick() != null) {
				// Next tick: handlers may open or close inventories, which shouldn't happen inside the click event.
				BiConsumer<Player, ClickType> action = entries.get(i).onClick();
				Bukkit.getScheduler().runTask(JavaPlugin.getProvidingPlugin(ListMenu.class), () -> action.accept(player, click));
			}
		}
	}
}
