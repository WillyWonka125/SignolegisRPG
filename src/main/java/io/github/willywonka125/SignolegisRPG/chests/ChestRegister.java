package io.github.willywonka125.SignolegisRPG.chests;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.util.DataFile;
import io.github.willywonka125.SignolegisRPG.util.ListMenu;
import io.github.willywonka125.SignolegisRPG.util.Text;

public class ChestRegister {

	private final Signolegis si;
	private final DataFile df;

	private Map<String, RegisteredChest> registeredChests = new HashMap<>();

	/** Highest data.yml format this version understands. Files without dataversion count as 1. */
	public static final int DATA_VERSION = 1;

	// data.yml paths (chests.<key>)
	private static final String PATH_CHESTS = "chests";
	private static final String PATH_NAME = "name";
	private static final String PATH_ATTRIBUTES = "attributes";

	// data.yml paths for attributes (chests.<key>.attributes)
	private static final String PATH_ACCESS_MODE = "access.mode";
	private static final String PATH_ACCESS_GROUP = "access.group";
	private static final String PATH_ACCESS_PERMISSION = "access.permission";
	private static final String PATH_ACCESS_GIVER = "access.giver";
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

	/** (Re)loads every chest from data.yml. Entries that aren't a section or whose key isn't world,x,y,z are skipped with a warning. */
	public void loadAll() {
		registeredChests.clear();

		int version = df.getData().getInt("dataversion", 1); // missing = 1 (older data.yml files don't have it)
		if (version > DATA_VERSION) {
			si.getLogger().warning("data.yml has dataversion " + version + ", but this version of the plugin only knows "
					+ DATA_VERSION + ". Chests may not load correctly.");
		}

		ConfigurationSection section = df.getData().getConfigurationSection(PATH_CHESTS);
		if (section == null) { return;}

		for (String key : section.getKeys(false)) {
			if (!section.isConfigurationSection(key)) {
				si.getLogger().warning("Chest with key " + key + " could not be loaded: it is not a section. Skipping it.");
				continue;
			}
			if (key.split(",", -1).length != 4) {
				si.getLogger().warning("Chest with key " + key + " could not be loaded: the key must be world,x,y,z. Skipping it.");
				continue;
			}
			registeredChests.put(key, loadChest(key, section.getConfigurationSection(key)));
		}
		si.getLogger().log(Level.INFO, "Loaded " + registeredChests.size() + " chests from file.");
	}

	public RegisteredChest loadChest(String key, ConfigurationSection section) {
		if (!section.isSet(PATH_NAME)) {
			si.getLogger().log(Level.WARNING, "Chest with key " + key + " is registered without a name, using 'unnamed'.");
		}
		RegisteredChest loadedChest = new RegisteredChest(key, section.getString(PATH_NAME, "unnamed"));
		ConfigurationSection a = section.getConfigurationSection(PATH_ATTRIBUTES);
		if (a == null) {
			return loadedChest;
		}
		loadedChest.setAccessMode(parseEnum(a.getString(PATH_ACCESS_MODE), AccessMode.class, loadedChest.getAccessMode(), key, PATH_ACCESS_MODE));
		loadedChest.setInteractionMode(parseEnum(a.getString(PATH_INTERACTION), InteractionMode.class, loadedChest.getInteractionMode(), key, PATH_INTERACTION));
		loadedChest.setContents(parseEnum(a.getString(PATH_CONTENTS), Contents.class, loadedChest.getContents(), key, PATH_CONTENTS));
		loadedChest.setRefillMode(parseEnum(a.getString(PATH_REFILL_TRIGGER), RefillMode.class, loadedChest.getRefillMode(), key, PATH_REFILL_TRIGGER));
		loadedChest.setTimerResetMode(parseTimerResetMode(a.getString(PATH_REFILL_TIMER_RESET_MODE), loadedChest.getTimerResetMode(), key));

		loadedChest.setProtection(parseBoolean(a, PATH_PROTECTED, loadedChest.isProtected(), key));
		loadedChest.setRefillCount(parseInt(a, PATH_REFILL_COUNT, loadedChest.getRefillCount(), key));
		loadedChest.setRefillTimer(parseInt(a, PATH_REFILL_TIMER, loadedChest.getRefillTimer(), key));
		loadedChest.setGroupAccessName(a.isSet(PATH_ACCESS_GROUP) ? a.getString(PATH_ACCESS_GROUP) : null);
		loadedChest.setPermissionAccessName(a.isSet(PATH_ACCESS_PERMISSION) ? a.getString(PATH_ACCESS_PERMISSION) : null);
		// isSet, not isString: a quest id like 123 is read by YAML as a number.
		loadedChest.setQuestId(a.isSet(PATH_REFILL_QUEST) ? a.getString(PATH_REFILL_QUEST) : null);
		loadedChest.setGiverKey(a.isSet(PATH_ACCESS_GIVER) ? a.getString(PATH_ACCESS_GIVER) : null);

		//Warn if we have to rely on a fail-safe
		if (loadedChest.getGroupAccessSetting() == null && loadedChest.getAccessMode() == AccessMode.GROUP) {
			si.getLogger().warning("Chest with key " + key + " is set to group access mode, but no group is specified, using "
					+ RegisteredChest.DEFAULT_GROUP + ".");
		}
		if (loadedChest.getPermissionAccessSetting() == null && loadedChest.getAccessMode() == AccessMode.PERMISSION) {
			si.getLogger().warning("Chest with key " + key + " is set to permission access mode, but no permission is specified, using "
					+ RegisteredChest.DEFAULT_PERMISSION + ".");
		}
		if (loadedChest.getGiverKey() == null && loadedChest.getAccessMode() == AccessMode.GIVER) {
			si.getLogger().warning("Chest with key " + key + " is set to giver access mode, but no giver is specified, so nobody can open it.");
		}
		if (loadedChest.getQuestId() == null && loadedChest.getRefillMode() == RefillMode.QUEST) {
			si.getLogger().warning("Chest with key " + key + " is set to quest refill mode, but no quest is specified, so it never refills.");
		}
		return loadedChest;
	}

	public void saveChest(RegisteredChest chest) {
		if (!isRegistered(chest.getKey())) {
			si.getLogger().log(Level.WARNING, "A method attempted to save an unregistered chest: " + chest.getKey());
			return;
		}

		ConfigurationSection section = df.getData().getConfigurationSection(chestPath(chest.getKey()));
		if (section == null) {
			si.getLogger().log(Level.SEVERE, "A RegisteredChest is in memory but was not found in file: " + chest.getKey());
			return;
		}

		//Set top-level values.
		section.set(PATH_NAME, chest.getName());

		//Set attributes
		ConfigurationSection attributesSection = section.getConfigurationSection(PATH_ATTRIBUTES);
		if (attributesSection == null) {
			attributesSection = section.createSection(PATH_ATTRIBUTES);
		}

		attributesSection.set(PATH_ACCESS_MODE, chest.getAccessMode().name().toLowerCase());
		attributesSection.set(PATH_INTERACTION, chest.getInteractionMode().name().toLowerCase());
		attributesSection.set(PATH_CONTENTS, chest.getContents().name().toLowerCase());
		attributesSection.set(PATH_REFILL_TRIGGER, chest.getRefillMode().name().toLowerCase());
		attributesSection.set(PATH_REFILL_TIMER_RESET_MODE, chest.getTimerResetMode().name().toLowerCase());

		attributesSection.set(PATH_PROTECTED, chest.isProtected());
		// Only what was really set: the fail-safe defaults stay out of the file, so the load warnings keep working.
		attributesSection.set(PATH_ACCESS_GROUP, chest.getGroupAccessSetting());
		attributesSection.set(PATH_ACCESS_PERMISSION, chest.getPermissionAccessSetting());
		attributesSection.set(PATH_REFILL_COUNT, chest.getRefillCount());
		attributesSection.set(PATH_REFILL_TIMER, chest.getRefillTimer());
		attributesSection.set(PATH_REFILL_QUEST, chest.getQuestId());
		attributesSection.set(PATH_ACCESS_GIVER, chest.getGiverKey());

		df.saveDataFile();
	}


	public RegisteredChest getChest(String key) {
		return key == null ? null : registeredChests.get(key);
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
	 * Unregisters the chest with this key: closes its open per-player/per-group copies (saving them),
	 * then removes it from data.yml, chest_state.yml and memory.
	 * Does not touch the world, so it works even if the chest block no longer exists.
	 * @param key The chest's key (world,x,y,z).
	 */
	public void deleteChestByKey(String key) {
		si.getChestHandler().closeVirtual(key);
		df.getData().set(chestPath(key), null);
		df.saveDataFile();
		si.getChestStateFile().deleteChest(key);
		registeredChests.remove(key);
	}

	/**
	 * @param key The chest's key (world,x,y,z).
	 * @return The number of slots in the chest's saved template (27 = single chest, 54 = double chest), or 0 if none is saved.
	 */
	public int getTemplateSize(String key) {
		return df.getData().getInt(chestPath(key) + ".template.size", 0);
	}

	public String registerChest(Block chest, String name) {
		if (!(chest.getState() instanceof Chest || chest.getState() instanceof DoubleChest)) {
			return ChatColor.RED + "You aren't looking at a chest (that's " + Text.pretty(chest.getType().name()) + ").";
		}
		if (isChestRegistered(chest)) {
			return ChatColor.RED + "This chest is already registered as '" + getChestName(chest) + "'.";
		}

		//First register the chest
		String key = serializeLoc(chest.getLocation());
		df.getData().set(chestPath(key) + "." + PATH_NAME, name);
		registeredChests.put(key, new RegisteredChest(key, name));

		// Now save its inventory (this also writes data.yml)
		Inventory inv = ((Chest) chest.getState()).getInventory();
		saveChestInventory(key, inv);
		return ChatColor.GREEN + "Registered chest '" + name + "' and saved its contents.";
	}

	/**
	 * Registers a chest as a quest giver's: each player gets their own copy of what's in it now (its generated
	 * loot, rolled now if it hasn't been yet), it only opens once they've done the giver's current quests, it
	 * refills with each day's new offers, and only takes items out.
	 * @param block The chest block.
	 * @param name Name for the chest (e.g. "Mara the Farmer's chest").
	 * @param giverKey The giver's key, e.g. "npc:12".
	 * @return true if it was registered (false: not a chest, or already registered).
	 */
	public boolean registerGiverChest(Block block, String name, String giverKey) {
		if (!(block.getState() instanceof Chest state) || isChestRegistered(block)) {
			return false;
		}
		// Generated chests often only have a loot table; roll it now so the template has the loot.
		org.bukkit.loot.LootTable table = state.getLootTable();
		if (table != null) {
			state.setLootTable(null);
			state.update();
			Inventory live = ((Chest) block.getState()).getInventory();
			if (live.isEmpty()) {
				try {
					table.fillInventory(live, new java.util.Random(), new org.bukkit.loot.LootContext.Builder(block.getLocation()).build());
				} catch (RuntimeException ex) {
					si.getLogger().warning("Couldn't roll the loot of the chest at " + serializeLoc(block.getLocation()) + ": " + ex);
				}
			}
		}
		String key = serializeLoc(block.getLocation());
		df.getData().set(chestPath(key) + "." + PATH_NAME, name);
		RegisteredChest chest = new RegisteredChest(key, name);
		chest.setAccessMode(AccessMode.GIVER);
		chest.setGiverKey(giverKey);
		chest.setContents(Contents.PER_PLAYER);
		chest.setInteractionMode(InteractionMode.TAKE);
		chest.setRefillMode(RefillMode.OFFERS);
		registeredChests.put(key, chest);
		saveChestInventory(key, ((Chest) block.getState()).getInventory());
		saveChest(chest);
		return true;
	}

	/**
	 * Unregisters every chest of a quest giver (when the giver is removed).
	 * @return How many were removed.
	 */
	public int deleteGiverChests(String giverKey) {
		List<String> keys = new ArrayList<>();
		for (RegisteredChest c : registeredChests.values()) {
			if (giverKey.equals(c.getGiverKey())) {
				keys.add(c.getKey());
			}
		}
		keys.forEach(this::deleteChestByKey);
		return keys.size();
	}

	/** @return true if this giver has at least one registered chest. */
	public boolean hasGiverChest(String giverKey) {
		return registeredChests.values().stream().anyMatch(c -> giverKey.equals(c.getGiverKey()));
	}

	public String deleteChest(Block chest) {
		if (!(chest.getState() instanceof Chest || chest.getState() instanceof DoubleChest)) {
			return ChatColor.RED + "You aren't looking at a chest (that's " + Text.pretty(chest.getType().name()) + ").";
		}
		String key = findRegisteredKey(chest);
		if (key == null) {
			return ChatColor.RED + "This chest isn't registered.";
		}
		deleteChestByKey(key);
		return ChatColor.GREEN + "Unregistered the chest.";
	}

	public String deleteChest(String name) {
		List<String> keys = findKeysByName(name);
		if (keys.isEmpty()) {
			return ChatColor.RED + "No chest is registered as '" + name + "'.";
		}
		if (keys.size() > 1) {
			return ChatColor.RED + "" + keys.size() + " chests are registered as '" + name + "'. Look at the one to delete and run /sg dc.\n"
					+ ChatColor.GRAY + String.join("; ", keys);
		}
		//There is exactly 1 chest with this name! Delete it.
		deleteChestByKey(keys.get(0));
		return ChatColor.GREEN + "Unregistered chest '" + name + "'.";
	}

	/**
	 * Update a chest's registered location (i.e., its registration key)
	 * @param oldKey The chest's current/old key (world,x,y,z)
	 * @param newKey The chest's new key (world,x,y,z)
	 * @return True if the move succeeded. False if the chest could not be moved (the reason is logged).
	 */
	public boolean moveChest(String oldKey, String newKey) {
		if (!isRegistered(oldKey)) {
			si.getLogger().warning("Can't move chest " + oldKey + " to " + newKey + ": it isn't registered.");
			return false;
		}
		if (isRegistered(newKey)) {
			si.getLogger().warning("Can't move chest " + oldKey + " to " + newKey + ": another chest is registered there.");
			return false;
		}
		ConfigurationSection oldSection = df.getData().getConfigurationSection(chestPath(oldKey));
		if (oldSection == null) {
			si.getLogger().warning("Can't move chest " + oldKey + " to " + newKey + ": it's missing from data.yml.");
			return false;
		}
		// Open copies are saved under the old key, then moved with the rest of its stored contents.
		si.getChestHandler().closeVirtual(oldKey);
		ConfigurationSection newSection = df.getData().createSection(chestPath(newKey));
		for (String key : oldSection.getKeys(true)) {
			if (oldSection.isConfigurationSection(key)) { continue; }
			newSection.set(key, oldSection.get(key));
		}
		df.getData().set(chestPath(oldKey), null);
		df.saveDataFile();
		// Stored per-player/per-group contents follow the chest to its new key.
		si.getChestStateFile().moveChest(oldKey, newKey);
		registeredChests.remove(oldKey);
		registeredChests.put(newKey, loadChest(newKey, newSection));
		return true;
	}

	/**
	 * Gets the chest's registered name.
	 * @param chest
	 * @return The name of the chest, or null if the Block is not a chest or is not registered.
	 */
	public String getChestName (Block chest) {
		RegisteredChest rc = getChest(findRegisteredKey(chest));
		return rc == null ? null : rc.getName();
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

	/** Opens a paged menu of every registered chest. Left-click teleports to it, right-click opens its editor. */
	public void openChestMenu(Player player) {
		if (registeredChests.isEmpty()) {
			Chat.warn(player, "No chests are registered. Look at one and use /sg registerchest <name>.");
			return;
		}
		List<ListMenu.Entry> entries = new ArrayList<>();
		for (RegisteredChest chest : registeredChests.values()) {
			String[] coords = chest.getKey().split(","); // loadAll only keeps keys with 4 parts
			List<String> lore = new ArrayList<>();
			lore.add(ChatColor.GRAY + "World: " + ChatColor.WHITE + coords[0]);
			lore.add(ChatColor.GRAY + "At: " + ChatColor.WHITE + coords[1] + ", " + coords[2] + ", " + coords[3]);
			lore.add(ChatColor.GRAY + "Access: " + ChatColor.WHITE + Text.pretty(chest.getAccessMode().name()));
			if (chest.getQuestId() != null) {
				lore.add(ChatColor.GRAY + "Quest: " + ChatColor.WHITE + chest.getQuestId());
			}
			lore.add("");
			lore.add(ChatColor.DARK_GRAY + "Left-click to teleport");
			lore.add(ChatColor.DARK_GRAY + "Right-click to edit");
			String key = chest.getKey();
			entries.add(new ListMenu.Entry(ListMenu.icon(Material.CHEST, ChatColor.GOLD + chest.getName(), lore), (p, click) -> {
				RegisteredChest current = getChest(key);
				if (current == null) {
					p.closeInventory();
					Chat.error(p, "That chest isn't registered anymore.");
					return;
				}
				if (click.isRightClick()) {
					p.openInventory(new ChestEditorHolder(si, current).getInventory());
					return;
				}
				Location at = deserializeLoc(key);
				if (at == null || at.getWorld() == null) {
					p.closeInventory();
					Chat.error(p, "World '" + coords[0] + "' isn't loaded.");
					return;
				}
				p.closeInventory();
				p.teleport(at.add(0.5, 1, 0.5));
			}));
		}
		new ListMenu("Registered chests", entries, List.of(ChatColor.GRAY + "Left-click: teleport", ChatColor.GRAY + "Right-click: edit")).open(player);
	}

	// Utility methods

	/**
	 *  Determines the location a given chest is registered under (if any).
	 * @param holder
	 * @return Returns the registered key for this chest or double chest, or null if neither half of the chest is registered
	 */
	public String findRegisteredKey(InventoryHolder holder) {
	    if (holder instanceof Chest c) {
	        String key = serializeLoc(c.getLocation());
	        return isRegistered(key) ? key : null;
	    }
	    if (holder instanceof DoubleChest dc) {
	        InventoryHolder[] halves = { dc.getLeftSide(), dc.getRightSide() };
	        for (InventoryHolder half : halves) {
	            if (half instanceof Chest c) {
	                String key = serializeLoc(c.getLocation());
	                if (isRegistered(key)) {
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
		if (block == null) { return null; }

		//Is block even a chest?
		Material type = block.getType();
		if (type != Material.CHEST && type != Material.TRAPPED_CHEST) {
			return null;
		}

		//Finally, check BlockState.
		BlockState state = block.getState();
		if (!(state instanceof Chest c)) {
			return null;
		}
		return findRegisteredKey(c.getInventory().getHolder());
	}

	/**
	 * Attempts to find a chest's registered key given its registered name (case insensitive).
	 * @param name The name associated with the chest.
	 * @return The keys associated with the name, or an empty List if no matches.
	 */
	public List<String> findKeysByName(String name) {
		List<String> matchedKeys = new ArrayList<>();
		for (RegisteredChest chest : registeredChests.values()) {
			if (chest.getName().equalsIgnoreCase(name)) {
				matchedKeys.add(chest.getKey());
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
		String base = chestPath(key) + ".template";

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
	    ConfigurationSection slotSection = df.getData().getConfigurationSection(chestPath(key) + ".template.slots");
	    if (slotSection == null) {
	        return slots;
	    }

	    for (String slot : slotSection.getKeys(false)) {
	        Object obj = slotSection.get(slot);
	        if (obj instanceof ItemStack item) {
	            slots.put(Integer.parseInt(slot), item.clone());
	        }
	    }
	    return slots;
	}

	private static String chestPath(String key) {
		return PATH_CHESTS + "." + key;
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
		}
		try  {
			return Enum.valueOf(type, raw.toUpperCase());
		} catch (IllegalArgumentException e) {
			si.getLogger().warning("[" + key + "] Unknown " + setting + " '" + raw + "', using " + fallback);
			return fallback;
		}
	}

	/** Like parseEnum, but also accepts the old names (player, group, never). */
	private TimerResetMode parseTimerResetMode(String raw, TimerResetMode fallback, String key) {
		if (raw == null) {
			return fallback;
		}
		TimerResetMode mode = TimerResetMode.parse(raw);
		if (mode == null) {
			si.getLogger().warning("[" + key + "] Unknown " + PATH_REFILL_TIMER_RESET_MODE + " '" + raw + "', using " + fallback);
			return fallback;
		}
		return mode;
	}

	/** Reads a true/false setting; warns (and uses fallback) if it's there but isn't true/false. */
	private boolean parseBoolean(ConfigurationSection section, String path, boolean fallback, String key) {
		if (!section.contains(path)) {
			return fallback;
		}
		if (!section.isBoolean(path)) {
			si.getLogger().warning("[" + key + "] " + path + " '" + section.get(path) + "' isn't true or false, using " + fallback);
			return fallback;
		}
		return section.getBoolean(path);
	}

	/** Reads a whole-number setting; warns (and uses fallback) if it's there but isn't a whole number. */
	private int parseInt(ConfigurationSection section, String path, int fallback, String key) {
		if (!section.contains(path)) {
			return fallback;
		}
		if (!section.isInt(path)) {
			si.getLogger().warning("[" + key + "] " + path + " '" + section.get(path) + "' isn't a whole number, using " + fallback);
			return fallback;
		}
		return section.getInt(path);
	}
}
