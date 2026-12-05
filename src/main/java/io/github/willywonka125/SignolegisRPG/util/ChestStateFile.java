package io.github.willywonka125.SignolegisRPG.util;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import io.github.willywonka125.SignolegisRPG.Signolegis;

/**
 * Stores the changing state of registered chests (per-player and per-group contents,
 * refill times) in chest_state.yml, separate from the chest settings in data.yml.
 * <p>
 * Structure:
 * <pre>
 * chests:
 *   "world,x,y,z":
 *     players:
 *       &lt;uuid&gt;:
 *         slots: { 0: &lt;item&gt;, ... }
 *         last_refill: &lt;millis&gt;
 *     groups:
 *       &lt;group&gt;:
 *         slots: ...
 *         last_refill: ...
 * </pre>
 */
public class ChestStateFile {

	private static final String FILE_NAME = "chest_state.yml";

	/** Owner type for per-player contents (owner id = player UUID). */
	public static final String PLAYERS = "players";
	/** Owner type for per-group contents (owner id = group name). */
	public static final String GROUPS = "groups";

	private static final String PATH_SLOTS = "slots";
	private static final String PATH_LAST_REFILL = "last_refill";

	private final Signolegis si;
	private final File file;
	private FileConfiguration state;

	/**
	 * @param instance Signolegis plugin main class.
	 */
	public ChestStateFile(Signolegis instance) {
		si = instance;
		file = new File(si.getDataFolder(), FILE_NAME);
		reload();
	}

	// -- File handling ------------------------------

	/** (Re)loads chest_state.yml from disk. A missing file is treated as empty and created on the first save. */
	public void reload() {
		state = YamlConfiguration.loadConfiguration(file);
	}

	/** Writes chest_state.yml to disk. */
	public void save() {
		try {
			state.save(file);
		} catch (IOException ex) {
			si.getLogger().log(Level.SEVERE, "Could not save " + FILE_NAME, ex);
		}
	}

	/** @return The raw YAML, for anything the helpers below don't cover. */
	public FileConfiguration getState() {
		return state;
	}

	// -- Contents -----------------------------------

	/**
	 * @param key Registered chest key.
	 * @return true if anything (any player's or group's contents) is stored for this chest.
	 */
	public boolean hasState(String key) {
		return state.contains(chestPath(key));
	}

	/**
	 * @param key Registered chest key.
	 * @param ownerType {@link #PLAYERS} or {@link #GROUPS}.
	 * @param ownerId Player UUID (as a string) or group name.
	 * @return true if this owner has saved contents for this chest (an empty chest still counts).
	 */
	public boolean hasContents(String key, String ownerType, String ownerId) {
		return state.contains(ownerPath(key, ownerType, ownerId) + "." + PATH_SLOTS);
	}

	/**
	 * @return The owner's saved items by slot number; empty if nothing is saved.
	 */
	public Map<Integer, ItemStack> loadContents(String key, String ownerType, String ownerId) {
		Map<Integer, ItemStack> slots = new HashMap<>();
		ConfigurationSection section = state.getConfigurationSection(ownerPath(key, ownerType, ownerId) + "." + PATH_SLOTS);
		if (section == null) {
			return slots;
		}
		for (String slot : section.getKeys(false)) {
			if (section.get(slot) instanceof ItemStack item) {
				try {
					slots.put(Integer.parseInt(slot), item.clone());
				} catch (NumberFormatException ex) {
					si.getLogger().warning(FILE_NAME + ": ignoring invalid slot '" + slot + "' for chest " + key);
				}
			}
		}
		return slots;
	}

	/**
	 * Saves an inventory as the owner's contents for this chest, replacing what was saved before, and writes the file.
	 */
	public void saveContents(String key, String ownerType, String ownerId, Inventory inv) {
		String path = ownerPath(key, ownerType, ownerId) + "." + PATH_SLOTS;
		state.set(path, null); // clear old items
		state.createSection(path); // keep an empty section so an emptied chest isn't refilled as "new"
		for (int i = 0; i < inv.getSize(); i++) {
			ItemStack item = inv.getItem(i);
			if (item != null && item.getType() != Material.AIR) {
				state.set(path + "." + i, item.clone());
			}
		}
		save();
	}

	// -- Refill times -------------------------------

	/**
	 * @return When this owner's contents were last refilled (milliseconds since 1970), or 0 if never.
	 */
	public long getLastRefill(String key, String ownerType, String ownerId) {
		return state.getLong(ownerPath(key, ownerType, ownerId) + "." + PATH_LAST_REFILL, 0L);
	}

	/**
	 * Sets when this owner's contents were last refilled. Does not save; call {@link #save()} (or saveContents) after.
	 */
	public void setLastRefill(String key, String ownerType, String ownerId, long millis) {
		state.set(ownerPath(key, ownerType, ownerId) + "." + PATH_LAST_REFILL, millis);
	}

	// -- Whole chests -------------------------------

	/** Removes all saved state for a chest (use when the chest is unregistered) and writes the file. */
	public void deleteChest(String key) {
		state.set(chestPath(key), null);
		save();
	}

	/**
	 * Moves all saved state from one chest key to another (use when a registration moves to the other half
	 * of a double chest) and writes the file. Does nothing if the old key has no state.
	 */
	public void moveChest(String oldKey, String newKey) {
		ConfigurationSection old = state.getConfigurationSection(chestPath(oldKey));
		if (old == null) {
			return;
		}
		state.set(chestPath(newKey), null);
		for (String path : old.getKeys(true)) {
			if (!old.isConfigurationSection(path)) {
				state.set(chestPath(newKey) + "." + path, old.get(path));
			} else if (old.getConfigurationSection(path).getKeys(false).isEmpty()) {
				state.createSection(chestPath(newKey) + "." + path); // keep empty "slots" sections
			}
		}
		state.set(chestPath(oldKey), null);
		save();
	}

	// -- Paths --------------------------------------

	private String chestPath(String key) {
		return "chests." + key;
	}

	private String ownerPath(String key, String ownerType, String ownerId) {
		return chestPath(key) + "." + ownerType + "." + ownerId;
	}
}
