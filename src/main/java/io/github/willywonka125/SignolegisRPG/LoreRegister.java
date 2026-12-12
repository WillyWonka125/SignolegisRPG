package io.github.willywonka125.SignolegisRPG;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;

import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.util.DataFile;
import io.github.willywonka125.SignolegisRPG.util.ListMenu;

/**
 * This class handles the setting and getting of Lore and Chests.
 */
public class LoreRegister {
	
	private DataFile df; 
	
	private Signolegis si = null;
	
	public LoreRegister (Signolegis instance, DataFile datafile) { //This allows Signolegis to access Register methods, *NOT* visa versa
		si = instance;
		df = datafile;
	}


	public void registerLore(String name, ItemStack book, Player sender) {
		if (name.contains(".")) {
			// data.yml uses "." to separate sections: "Vol. 1" would be stored as "Vol" with a " 1" inside it.
			Chat.error(sender, "Lore names can't contain a period (.).");
		} else if (isLoreRegistered(name)) {
			Chat.error(sender, "A lore book called '" + name + "' already exists.");
		} else {
			df.getData().set("lores." + name, book);
			df.saveDataFile();
			Chat.ok(sender, "Registered lore book '" + name + "'. Get a copy with /sg getlore " + name + ".");
		}
	}
	
	public ItemStack getLore(String name) {
		ItemStack tmp = null;
		if (!isLoreRegistered(name)) {
			return tmp;
		} else {
			tmp = df.getData().getItemStack("lores." + name);
			return tmp;
		}
	}
	
	public boolean isLoreRegistered(String name) {
		try {
			if (df.getData().isItemStack("lores." + name)) {
				return true;
			} else return false; 
		} catch (NullPointerException e) {
			return false;
		}
	}
	
	/** Opens a paged menu of every lore book; click one to get a copy. */
	public void openLoreMenu(Player player) {
		ConfigurationSection section = df.getData().getConfigurationSection("lores");
		Set<String> keys = section == null ? Set.of() : section.getKeys(false);
		if (keys.isEmpty()) {
			Chat.warn(player, "No lore books are registered. Hold one and use /sg registerlore <name>.");
			return;
		}
		List<ListMenu.Entry> entries = new ArrayList<>();
		for (String name : keys) {
			ItemStack book = getLore(name);
			if (book == null) {
				continue;
			}
			List<String> lore = new ArrayList<>();
			if (book.getItemMeta() instanceof BookMeta meta) {
				if (meta.hasTitle()) {
					lore.add(ChatColor.GRAY + "Title: " + ChatColor.WHITE + meta.getTitle());
				}
				if (meta.hasAuthor()) {
					lore.add(ChatColor.GRAY + "Author: " + ChatColor.WHITE + meta.getAuthor());
				}
				lore.add(ChatColor.GRAY + "Pages: " + ChatColor.WHITE + meta.getPageCount());
			}
			lore.add("");
			lore.add(ChatColor.DARK_GRAY + "Click to get a copy");
			entries.add(new ListMenu.Entry(ListMenu.icon(Material.WRITTEN_BOOK, ChatColor.GOLD + name, lore), (p, click) -> {
				ItemStack copy = getLore(name);
				if (copy == null) {
					Chat.error(p, "Lore book '" + name + "' was deleted.");
					return;
				}
				p.getInventory().addItem(copy);
				Chat.ok(p, "Gave you a copy of " + name + ".");
			}));
		}
		new ListMenu("Lore books", entries, List.of(ChatColor.GRAY + "Click a book to get a copy.")).open(player);
	}
	
	public String deleteLore(String name) {
		if (!isLoreRegistered(name)) {
			return ChatColor.RED + "No lore book is called '" + name + "'.";
		}
		df.getData().set("lores." + name, null);
		df.saveDataFile();
		return ChatColor.GREEN + "Deleted lore book '" + name + "'.";
	}
	
	//Down here deals will all the chests
	



}
