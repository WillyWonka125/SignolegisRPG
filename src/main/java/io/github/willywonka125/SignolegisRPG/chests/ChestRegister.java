package io.github.willywonka125.SignolegisRPG.chests;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.block.DoubleChest;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.util.DataFile;

public class ChestRegister {
	
	private final Signolegis si;
	private final DataFile df;
	
	private Map<String, RegisteredChest> registeredChests = new HashMap<>();

	// data.yml paths (chests.<key>)
	private static final String PATH_NAME = "name";
	private static final String PATH_ATTRIBUTES = "attributes";

	// data.yml paths for attributes (chests.<key>.attributes)
	private static final String PATH_ACCESS_MODE = "access.mode";
	private static final String PATH_ACCESS_GROUP = "access.group";
	private static final String PATH_ACCESS_PERMISSION = "access.permission";
	private static final String PATH_INTERACTION = "interaction";
	private static final String PATH_CONTENTS = "contents";
	private static final String PATH_PROTECTED = "protected";
	private static final String PATH_REFILL_TRIGGER = "refill.trigger";
	private static final String PATH_REFILL_TIMER_RESET_MODE = "refill.timer_reset_mode";
	private static final String PATH_REFILL_COUNT = "refill.count";
	private static final String PATH_REFILL_TIMER = "refill.timer";
	private static final String PATH_REFILL_QUEST = "refill.quest";

	public ChestRegister(Signolegis signolegis, DataFile datafile) {
		this.si = signolegis;
		this.df = datafile;
	}
	
	public void loadAll() {
		registeredChests.clear();
		
		ConfigurationSection section;
		try {
			section = df.getData().getConfigurationSection("chests");

		} catch (Exception e) {
			si.getLogger().log(Level.SEVERE, "Failed to read chests from config.", e);
			return;
		}
		if (section == null || section.getKeys(false).size() < 1) { return;}
		
		Set<String> keys = section.getKeys(false);
		for (String key : keys) {
			if (section.getConfigurationSection(key) == null) {
				si.getLogger().log(Level.WARNING, "Chest with key " + key + " could not be loaded.");
				continue;
			}
			RegisteredChest loadedChest = loadChest(key, section.getConfigurationSection(key));
			if (loadedChest != null) {
				registeredChests.put(key, loadedChest);
			} //loadChest will log errors with individual chests
		}
		si.getLogger().log(Level.INFO, "Loaded " + registeredChests.size() + " chests from file.");
	}
	
	public RegisteredChest loadChest(String key, ConfigurationSection section) {
		if (!section.isSet(PATH_NAME)) {
			si.getLogger().log(Level.WARNING, "Chest with key " + key + " is registered without a name.");
		}
		RegisteredChest loadedChest = new RegisteredChest(key, section.getString(PATH_NAME, "unnamed"));
		ConfigurationSection attributesSection = section.getConfigurationSection(PATH_ATTRIBUTES);
		if (attributesSection != null) {
			loadedChest.setAccessMode(parseEnum(attributesSection.getString(PATH_ACCESS_MODE), AccessMode.class, loadedChest.getAccessMode(), key, PATH_ACCESS_MODE));
			loadedChest.setInteractionMode(parseEnum(attributesSection.getString(PATH_INTERACTION), InteractionMode.class, loadedChest.getInteractionMode(), key, PATH_INTERACTION));
			loadedChest.setContents(parseEnum(attributesSection.getString(PATH_CONTENTS), Contents.class, loadedChest.getContents(), key, PATH_CONTENTS));
			loadedChest.setRefillTrigger(parseEnum(attributesSection.getString(PATH_REFILL_TRIGGER), RefillTrigger.class, loadedChest.getRefillTrigger(), key, PATH_REFILL_TRIGGER));
			loadedChest.setTimerResetMode(parseEnum(attributesSection.getString(PATH_REFILL_TIMER_RESET_MODE), TimerResetMode.class, loadedChest.getTimerResetMode(), key, PATH_REFILL_TIMER_RESET_MODE));

			loadedChest.setProtection(attributesSection.getBoolean(PATH_PROTECTED, loadedChest.isProtected()));
			loadedChest.setGroupAccessName(attributesSection.getString(PATH_ACCESS_GROUP, loadedChest.getGroupAccessName()));
			loadedChest.setPermissionAccessName(attributesSection.getString(PATH_ACCESS_PERMISSION, loadedChest.getPermissionAccessName()));
			loadedChest.setRefillCount(attributesSection.getInt(PATH_REFILL_COUNT, loadedChest.getRefillCount()));
			loadedChest.setRefillTimer(attributesSection.getInt(PATH_REFILL_TIMER, loadedChest.getRefillTimer()));
			loadedChest.setQuestId(attributesSection.getString(PATH_REFILL_QUEST));	

			//Warn if we have to rely on a fail-safe
			if (!attributesSection.isString(PATH_ACCESS_GROUP) && (loadedChest.getAccessMode() == AccessMode.GROUP)) {
				si.getLogger().log(Level.WARNING, "Chest with key " + key + " is set to group access mode, but no group is specified.");
			}
			if (!attributesSection.isString(PATH_ACCESS_PERMISSION) && loadedChest.getAccessMode() == AccessMode.PERMISSION) {
				si.getLogger().log(Level.WARNING, "Chest with key " + key + " is set to permission access mode, but no permission is specified.");
			}
			if (!attributesSection.isString(PATH_REFILL_QUEST) && loadedChest.getRefillTrigger() == RefillTrigger.QUEST) {
				si.getLogger().log(Level.WARNING, "Chest with key " + key + " is set to quest refill mode, but no quest is specified.");
			}
		}
		return loadedChest;
	}
	
	public void saveChest(RegisteredChest chest) {
		if (!isRegistered(chest.getKey())) {
			si.getLogger().log(Level.WARNING, "A method attempted to save an unregistered chest: " + chest.getKey());
			return;
		}
		
		ConfigurationSection section = df.getData().getConfigurationSection("chests." + chest.getKey());
		if (section == null) {
			si.getLogger().log(Level.SEVERE, "A RegisteredChest is in memory but was not found in file: " + chest.getKey());
			return;
		}
		
		//Set top-level values.
		section.set(PATH_NAME, chest.getName());
		
		//Set attributes
		ConfigurationSection attributesSection = section.getConfigurationSection(PATH_ATTRIBUTES);
		if (attributesSection == null) {
			si.getLogger().log(Level.INFO, "Creating attributes section for chest " + chest.getKey());
			attributesSection = section.createSection(PATH_ATTRIBUTES);
		}

		attributesSection.set(PATH_ACCESS_MODE, chest.getAccessMode().name().toLowerCase());
		attributesSection.set(PATH_INTERACTION, chest.getInteractionMode().name().toLowerCase());
		attributesSection.set(PATH_CONTENTS, chest.getContents().name().toLowerCase());
		attributesSection.set(PATH_REFILL_TRIGGER, chest.getRefillTrigger().name().toLowerCase());
		attributesSection.set(PATH_REFILL_TIMER_RESET_MODE, chest.getTimerResetMode().name().toLowerCase());

		attributesSection.set(PATH_PROTECTED, chest.isProtected());
		attributesSection.set(PATH_ACCESS_GROUP, chest.getGroupAccessName());
		attributesSection.set(PATH_ACCESS_PERMISSION, chest.getPermissionAccessName());
		attributesSection.set(PATH_REFILL_COUNT, chest.getRefillCount());
		attributesSection.set(PATH_REFILL_TIMER, chest.getRefillTimer());
		attributesSection.set(PATH_REFILL_QUEST, chest.getQuestId());

		
		df.saveDataFile();
	}

	
	public RegisteredChest getChest(String key) {
		return registeredChests.get(key);
	}
	
	public RegisteredChest getChest(InventoryHolder holder) {
		if (holder instanceof VirtualChestHolder vch) {
			return getChest(vch.getKey());
		}
		return getChest(findRegisteredKey(holder));
	}
	
	/** @return All registered chests (read-only). */
	public Collection<RegisteredChest> getChests() {
		return Collections.unmodifiableCollection(registeredChests.values());
	}

	public boolean isRegistered(String key) {
		return registeredChests.containsKey(key);
	}

	/**
	 * Unregisters the chest with this key: removes it from data.yml (and its stored contents from
	 * chest_state.yml) and reloads the in-memory map.
	 * Does not touch the world, so it works even if the chest block no longer exists.
	 * @param key The chest's key (world,x,y,z).
	 */
	public void deleteChestByKey(String key) {
		df.getData().set("chests." + key, null);
		df.saveDataFile();
		si.getChestStateFile().deleteChest(key);
		loadAll();
	}

	/**
	 * @param key The chest's key (world,x,y,z).
	 * @return The number of slots in the chest's saved template (27 = single chest, 54 = double chest), or 0 if none is saved.
	 */
	public int getTemplateSize(String key) {
		return df.getData().getInt("chests." + key + ".template.size", 0);
	}
	
	public String registerChest(Block chest, Player player, String name) {
		if (!(chest.getState() instanceof Chest || chest.getState() instanceof DoubleChest)) {
			return "You are not looking at a chest. Material: " + chest.getBlockData().getMaterial();
		}
		if (isChestRegistered(chest)) {
			return "This chest is already registered as " + getChestName(chest);
		}
		
		//First register the chest
		String key = serializeLoc(chest.getLocation());
		df.getData().set("chests." + key + ".name", name); //Set the Name
		df.saveDataFile();
		loadAll();
		
		// Now save its inventory
		Inventory inv = ((Chest) chest.getState()).getInventory();
		saveChestInventory(key, inv);
		return ChatColor.GREEN + "Registered chest and saved its inventory.";
		
	};
	
	public String deleteChest(Block chest, Player player) {
		if (!(chest.getState() instanceof Chest || chest.getState() instanceof DoubleChest)) {
			return "You are not looking at a chest. Material: " + chest.getBlockData().getMaterial();
		}
		if (!isChestRegistered(chest)) {
			return "This chest is not registered.";
		}
		
		String key = findRegisteredKey(chest);
		df.getData().set("chests." + key, null);
		df.saveDataFile();
		si.getChestStateFile().deleteChest(key);
		loadAll();
		
		return ChatColor.GREEN + "Deleted chest.";

	}
	
	public String deleteChest(String name, Player player) {
		List<String> keys = findKeysByName(name);
		if (keys.isEmpty()) {
			return ChatColor.RED + "There are no chests registered with this name.";
		}
		if (keys.size() > 1) {
			String string = ChatColor.RED + "There are multiple chests registered under this name (see below). Look at the chest to delete it.\n";
			string += String.join("; ", keys);
			return string;
		}
		//There is exactly 1 chest with this name! Delete it.
		df.getData().set("chests." + keys.get(0), null);
		df.saveDataFile();
		si.getChestStateFile().deleteChest(keys.get(0));
		loadAll();
		return ChatColor.GREEN + "Deleted chest " + name;
	}
	
	/**
	 * Update a chest's registered location (i.e., its registration key)
	 * @param oldKey The chest's current/old key (world,x,y,z)
	 * @param newKey The chest's new key (world,x,y,z)
	 * @return True if the move succeeded. False if the chest could not be moved.
	 */
	public boolean moveChest(String oldKey, String newKey) {
		//Is oldKey registered?
		if (!isRegistered(oldKey)) {
			return false;
		}
		// Is newKey registered?
		if (isRegistered(newKey)) {
			return false;
		}
		// Confirm oldKey's config section exists
		if (!df.getData().isConfigurationSection("chests." + oldKey)) {
			return false;
		}
		// First build the new configuration section
		ConfigurationSection newSection = df.getData().createSection("chests." + newKey);
		ConfigurationSection oldSection = df.getData().getConfigurationSection("chests." + oldKey);
		for (String key : oldSection.getKeys(true)) {
			if (oldSection.isConfigurationSection(key)) { continue; }
			newSection.set(key, oldSection.get(key));
		}
		//Now delete oldSection :(
		df.getData().set("chests." + oldKey, null);
		df.saveDataFile();
		// Stored per-player/per-group contents follow the chest to its new key.
		si.getChestStateFile().moveChest(oldKey, newKey);
		loadAll();
		return true;
	}
	
	/**
	 * Gets the chest's registered name.
	 * @param chest
	 * @return The name of the chest, or null if the Block is not a chest or is not registered.
	 */
	public String getChestName (Block chest) {
		if (!(isChestRegistered(chest))) {
			return null;
		}
		return df.getData().getString("chests." + findRegisteredKey(chest) + ".name");
	}
	
	/**
	 * Determines if a chest is registered given an InventoryHolder. This handles both single and double chests.
	 * @param holder 
	 * @return true if the chest is registered, false if no registered chest at location.
	 */
	public boolean isChestRegistered(InventoryHolder holder) {
		return findRegisteredKey(holder) != null;
	}
	
	/**
	 * Determines if a chest is registered given a Block. This handles both single and double chests.
	 * @param block 
	 * @return true if the chest is registered, false if no registered chest at location.
	 */
	public boolean isChestRegistered (Block block) {
		return findRegisteredKey(block) != null;
	}
	
	/**
	 * Determines if a chest is registered under the given name.
	 * @param name Name of chest to check (case-insensitive)
	 * @return true if the chest name is registered at least once, false if no chest is registered under that name.
	 */
	public boolean isChestRegistered (String name) {
		return !findKeysByName(name).isEmpty();
	}
	
	public String listChests() {
		ConfigurationSection section;
		try {
			section = df.getData().getConfigurationSection("chests");

		} catch (Exception e) {
			si.getLogger().log(Level.SEVERE, "Failed to read chests from config.", e);
			return ChatColor.DARK_RED + "An error occurred while reading chests. Check console log.";
		}
		if (section == null) { 
			return ChatColor.RED + "No registered chests."; 
		}
		Set<String> keys = section.getKeys(false);
		if (keys.isEmpty()) {
			return ChatColor.RED + "No registered chests.";
		} else {
			StringBuilder sb = new StringBuilder();
			sb.append("There are ").append(keys.size()).append(" registered chests:");
			sb.append("\nName | World | Coordinates");

			for (String key : keys) {
			    ConfigurationSection chest = section.getConfigurationSection(key);
			    String name = chest.getString(PATH_NAME, "unnamed");
			    String[] coords = key.split(",");
			    sb.append("\n").append(name).append(" | ").append(coords[0]).append(" | ")
			    .append(coords[1]).append(", ")
			    .append(coords[2]).append(", ")
			    .append(coords[3]);
			}
			return sb.toString();
		}
	}
	
	// Utility methods
	
	/**
	 * Checks if a chest with key is registered. 
	 * @param key Serialized string location of the chest (world,x,y,z)
	 * @return true if key is a registered chest location, false if no registered chest with this key.
	 */
	private boolean isKeyRegistered(String key) {
		return isRegistered(key);
	}
	
	/**
	 *  Determines the location a given chest is registered under (if any).
	 * @param holder
	 * @return Returns the registered key for this chest or double chest, or null if neither half of the chest is registered
	 */
	public String findRegisteredKey(InventoryHolder holder) {
	    if (holder instanceof Chest) {
	        String key = serializeLoc(((Chest) holder).getLocation());
	        return isKeyRegistered(key) ? key : null;
	    }
	    if (holder instanceof DoubleChest) {
	        DoubleChest dc = (DoubleChest) holder;
	        InventoryHolder[] halves = { dc.getLeftSide(), dc.getRightSide() };
	        for (InventoryHolder half : halves) {
	            if (half instanceof Chest) {
	                String key = serializeLoc(((Chest) half).getLocation());
	                if (isKeyRegistered(key)) {
	                    return key;
	                }
	            }
	        }
	    }
	    return null;
	}
	
	/**
	 *  Determines the location a given chest is registered under (if any).
	 * @param block
	 * @return Returns the registered key for this block, or null if there is no chest or double chest registered at this block's location.
	 */
	public String findRegisteredKey(Block block) {
		
		// Is block null?
		if (block == null) { return null; }
		
		//Is block even a chest?
		Material type = block.getType();
		if (type != Material.CHEST && type != Material.TRAPPED_CHEST) {
			return null;
		}
		
		//Finally, check BlockState.
		BlockState state = block.getState();
		if (!(state instanceof Chest)) {
			return null;
		}
		
		return findRegisteredKey (((Chest) state).getInventory().getHolder());
		
	}
	
	/**
	 * Attempts to find a chest's registered key given its registered name (case insensitive).
	 * @param name The name associated with the chest.
	 * @return The keys associated with the name, or an empty List if no matches.
	 */
	public List<String> findKeysByName(String name) {
		
		List<String> matchedKeys = new ArrayList<>();
		
		// Loop through all the chests and check each of their name values.
		//Get the chests section.
		ConfigurationSection section;
		try {
			section = df.getData().getConfigurationSection("chests");

		} catch (Exception e) {
			si.getLogger().log(Level.SEVERE, "Failed to read chests from config.", e);
			return matchedKeys;
		}
		if (section == null) { 
			return matchedKeys; 
		}
		//We have the chests configuration section. Get the keys and iterate through them.
		Set<String> keys = section.getKeys(false);

		for (String key : keys) {
			String n = section.getString(key + ".name");
			if (name.equalsIgnoreCase(n)) {
				matchedKeys.add(key);
			}
		}
		return matchedKeys;
	}
	
	public String serializeLoc(Location loc){
	    return loc.getWorld().getName()+","+ loc.getBlockX() +","+ loc.getBlockY()+","+ loc.getBlockZ();
	}
	 
	public Location deserializeLoc(String str){
	    String[] loc = str.split(",");
	    return new Location(Bukkit.getWorld(loc[0]), Double.parseDouble(loc[1]), Double.parseDouble(loc[2]), Double.parseDouble(loc[3]));
	}
	
	//^Thanks to shukari for posting this googled code in a Bukkit thread :P
	
	/**
	 * Writes an Inventory to the datafile. Should be used to store chest inventories only.
	 * Note that this will override any previously-saved inventory. Use with caution.
	 * @param key Serialized Location under which the chest is registered.
	 * @param inv The Inventory object to serialize and write to data.yml
	 */
	public void saveChestInventory(String key, Inventory inv) {
		FileConfiguration data = df.getData();
		String base = "chests." + key + ".template";
		
		data.set(base + ".size", inv.getSize());
		data.set(base + ".slots", null); // clear any previous template
		
		for (int i = 0; i < inv.getSize(); i++) {
	        ItemStack item = inv.getItem(i);
	        if (item != null && item.getType() != Material.AIR) {
	            data.set(base + ".slots." + i, item.clone());
	        }
	    }
		
		df.saveDataFile();
	}
	
	// Returns a slot -> item map, so each item stays at its original index
	public Map<Integer, ItemStack> loadChestInventory(String key) {
	    Map<Integer, ItemStack> slots = new HashMap<>();
	    ConfigurationSection slotSection = df.getData()
	            .getConfigurationSection("chests." + key + ".template.slots");
	    if (slotSection == null) {
	        return slots;
	    }

	    for (String slot : slotSection.getKeys(false)) {
	        Object obj = slotSection.get(slot);
	        if (obj instanceof ItemStack) {
	            slots.put(Integer.parseInt(slot), ((ItemStack) obj).clone());
	        }
	    }
	    return slots;
	}
	
	/**
	 * Converts a text value from data.yml into an enum constant (case-insensitive).
	 * Logs a warning naming the chest and setting if the value is not recognized.
	 * @param <E> The enum type to convert to.
	 * @param raw The text read from data.yml; null if the setting is missing.
	 * @param type The enum class, e.g. InteractionMode.class.
	 * @param fallback The value to return if raw is missing or not recognized.
	 * @param key The chest's key, used in the warning message.
	 * @param setting The setting's name, used in the warning message.
	 * @return The matching enum constant, or fallback if raw is null or not recognized.
	 */
	private <E extends Enum<E>> E parseEnum(String raw, Class<E> type, E fallback, String key, String setting) {
		if (raw == null) {
			return fallback;
		} else {
			try  {
				return Enum.valueOf(type, raw.toUpperCase());
			} catch (IllegalArgumentException e) {
				si.getLogger().warning("[" + key + "] Unknown " + setting + " '" + raw + "', using " + fallback);
				return fallback;
			}
		}
	}
}
