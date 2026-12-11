package io.github.willywonka125.SignolegisRPG.progression;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.ChatColor;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import io.github.willywonka125.SignolegisRPG.Signolegis;

/**
 * Gear levels. An item's level is stored in its hidden item data (signolegis:gear_level), so renaming it or
 * editing its lore doesn't change it. A "Level N" lore line shows it to players. Items without a level count as
 * level 0 (always 100% effective).
 */
public class Gear {

	/** Lore lines starting with this are the gear level line (replaced when the level changes). */
	private static final String LORE_PREFIX = ChatColor.DARK_AQUA + "Level ";

	private final Progression progression;
	private final NamespacedKey key;

	public Gear(Signolegis instance, Progression progression) {
		this.progression = progression;
		key = new NamespacedKey(instance, "gear_level");
	}

	/** @return The item's gear level, 0 if it has none. */
	public int getLevel(ItemStack item) {
		if (item == null || !item.hasItemMeta()) {
			return 0;
		}
		Integer level = item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.INTEGER);
		return level == null ? 0 : level;
	}

	/**
	 * Sets the item's gear level and its lore line. 0 or less removes both.
	 * @return False if the item can't hold data (air).
	 */
	public boolean setLevel(ItemStack item, int level) {
		if (item == null || item.getType().isAir()) {
			return false;
		}
		ItemMeta meta = item.getItemMeta();
		if (meta == null) {
			return false;
		}
		List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
		lore.removeIf(line -> line.startsWith(LORE_PREFIX));
		if (level > 0) {
			meta.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, level);
			lore.add(0, LORE_PREFIX + level);
		} else {
			meta.getPersistentDataContainer().remove(key);
		}
		meta.setLore(lore.isEmpty() ? null : lore);
		item.setItemMeta(meta);
		return true;
	}

	/** @return How well this item works for a player of that level, 0-1 (1 for items without a level). */
	public double effectiveness(ItemStack item, int playerLevel) {
		int level = getLevel(item);
		return level <= 0 ? 1.0 : progression.gearEffectiveness(level, playerLevel);
	}
}
