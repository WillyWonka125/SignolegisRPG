package io.github.willywonka125.SignolegisRPG;

import java.util.Set;
import java.util.logging.Level;

import org.bukkit.ChatColor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import io.github.willywonka125.SignolegisRPG.util.DataFile;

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
			sender.sendMessage(ChatColor.RED + "Lore names can't contain a period (.).");
		} else if (isLoreRegistered(name)) {
			sender.sendMessage(ChatColor.RED + "That lore name has already been registered!");
		} else {
			df.getData().set("lores." + name, book);
			df.saveDataFile();
			sender.sendMessage(ChatColor.GREEN + "Lore book registered. Do /sg getlore " + name + " to retrieve it.");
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
	
	public String listLores() {
		ConfigurationSection loresConfigSection;
		try {
			loresConfigSection = df.getData().getConfigurationSection("lores");
		} catch (Exception e) {
			si.getLogger().log(Level.SEVERE, "Failed to read lores from config.", e);
			return ChatColor.DARK_RED + "An error occurred while reading lores. Please see console log.";
		}
		
		if (loresConfigSection == null) {
			return ChatColor.RED + "No registered lores.";
		}
		
		Set<String> keys = loresConfigSection.getKeys(false);
		if (keys.isEmpty()) {
			return ChatColor.RED + "No registered lores.";
		} 
		
		return String.join(", ", keys);
	}
	
	public String deleteLore(String name) {
		if (!isLoreRegistered(name)) {
			return ChatColor.RED + "No lore with this name found.";
		}
		df.getData().set("lores." + name, null);
		df.saveDataFile();
		return ChatColor.GREEN + "Lore " + name + " deleted.";
	}
	
	//Down here deals will all the chests
	



}
