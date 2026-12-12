package io.github.willywonka125.SignolegisRPG.quests;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * A hand-written item from quests.yml: { material: WHEAT, amount: 16, name: "&6...", lore: [...] }.
 * name and lore are optional; if given, only items with exactly that name/lore match.
 * Or a quest item of the same quest: { quest_item: relic } (see QuestItems; matched by its hidden tag).
 */
public final class ItemSpec {

	private final Material material;
	private final int amount;
	private final String name;        // colored, or null
	private final List<String> lore;  // colored, or null
	private final String questTag;    // "<quest id>:<key>" for quest items, else null

	private ItemSpec(Material material, int amount, String name, List<String> lore) {
		this(material, amount, name, lore, null);
	}

	private ItemSpec(Material material, int amount, String name, List<String> lore, String questTag) {
		this.material = material;
		this.amount = amount;
		this.name = name;
		this.lore = lore;
		this.questTag = questTag;
	}

	/**
	 * Reads the list of items at a path (e.g. "items").
	 * @throws IllegalArgumentException if the list is missing, empty or has an invalid item.
	 */
	public static List<ItemSpec> parseList(ConfigurationSection section, String path) {
		List<Map<?, ?>> maps = section.getMapList(path);
		if (maps.isEmpty()) {
			throw new IllegalArgumentException("'" + path + "' must list at least one item");
		}
		List<ItemSpec> items = new ArrayList<>();
		for (Map<?, ?> map : maps) {
			if (map.get("quest_item") != null) {
				items.add(parseQuestItem(section, map));
			} else {
				items.add(parse(map));
			}
		}
		return items;
	}

	/** { quest_item: relic, amount: 1 }: the quest's id and item names come from QuestRegister. */
	private static ItemSpec parseQuestItem(ConfigurationSection section, Map<?, ?> map) {
		String key = map.get("quest_item").toString();
		String questId = section.getString("quest_id");
		ConfigurationSection names = section.getConfigurationSection("quest_item_names");
		if (questId == null || names == null || !names.isString(key)) {
			throw new IllegalArgumentException("quest_item '" + key + "' isn't in the quest's quest_items");
		}
		int amount = map.get("amount") instanceof Number n ? Math.max(1, n.intValue()) : 1;
		return new ItemSpec(Material.PAPER, amount, names.getString(key), null, QuestItems.tag(questId, key));
	}

	private static ItemSpec parse(Map<?, ?> map) {
		Object matObj = map.get("material");
		if (matObj == null) {
			throw new IllegalArgumentException("item has no 'material'");
		}
		Material material = Material.matchMaterial(matObj.toString());
		if (material == null || !material.isItem() || material.isAir()) {
			throw new IllegalArgumentException("unknown item material '" + matObj + "'");
		}
		int amount = 1;
		Object amountObj = map.get("amount");
		if (amountObj != null) {
			if (!(amountObj instanceof Number n) || n.intValue() < 1) {
				throw new IllegalArgumentException("item amount must be a number of at least 1 (got '" + amountObj + "')");
			}
			amount = n.intValue();
		}
		String name = map.get("name") == null ? null : Text.color(map.get("name").toString());
		List<String> lore = null;
		if (map.get("lore") instanceof List<?> list) {
			lore = new ArrayList<>();
			for (Object line : list) {
				lore.add(Text.color(String.valueOf(line)));
			}
		}
		return new ItemSpec(material, amount, name, lore);
	}

	/** @return The item's material (for quest items, what it looks like). */
	public Material getMaterial() {
		return material;
	}

	/** @return true if this is a quest item (quest_item: key), not an ordinary item. */
	public boolean isQuestItem() {
		return questTag != null;
	}

	public int getAmount() {
		return amount;
	}

	/** @return true if the item is this material (and has this name/lore, if set). */
	public boolean matches(ItemStack item) {
		if (questTag != null) {
			return questTag.equals(QuestItems.tagOf(item));
		}
		if (item == null || item.getType() != material) {
			return false;
		}
		if (name == null && lore == null) {
			return true;
		}
		ItemMeta meta = item.getItemMeta();
		if (meta == null) {
			return false;
		}
		if (name != null && (!meta.hasDisplayName() || !name.equals(meta.getDisplayName()))) {
			return false;
		}
		if (lore != null && (!meta.hasLore() || !lore.equals(meta.getLore()))) {
			return false;
		}
		return true;
	}

	/** @return How many matching items the inventory holds (main inventory and hotbar). */
	public int count(Inventory inv) {
		int total = 0;
		for (ItemStack item : inv.getStorageContents()) {
			if (matches(item)) {
				total += item.getAmount();
			}
		}
		return total;
	}

	/** Removes {@link #getAmount()} matching items from the inventory (as many as there are, if fewer). */
	public void remove(Inventory inv) {
		int left = amount;
		ItemStack[] contents = inv.getStorageContents();
		for (int i = 0; i < contents.length && left > 0; i++) {
			ItemStack item = contents[i];
			if (!matches(item)) {
				continue;
			}
			int take = Math.min(left, item.getAmount());
			item.setAmount(item.getAmount() - take);
			left -= take;
			contents[i] = item.getAmount() > 0 ? item : null;
		}
		inv.setStorageContents(contents);
	}

	/** @return New item stacks for this spec, split into full stacks (e.g. 100 wheat = 64 + 36). */
	public List<ItemStack> createStacks() {
		List<ItemStack> stacks = new ArrayList<>();
		if (questTag != null) {
			return stacks; // quest items are only made by QuestItems
		}
		int left = amount;
		int max = Math.max(1, material.getMaxStackSize());
		while (left > 0) {
			int size = Math.min(left, max);
			ItemStack item = new ItemStack(material, size);
			if (name != null || lore != null) {
				ItemMeta meta = item.getItemMeta();
				if (meta != null) {
					if (name != null) meta.setDisplayName(name);
					if (lore != null) meta.setLore(lore);
					item.setItemMeta(meta);
				}
			}
			stacks.add(item);
			left -= size;
		}
		return stacks;
	}

	/** @return The item's name without the amount, e.g. "Wheat" or "Baker's Special". */
	public String label() {
		return name != null ? Text.strip(name) : Text.pretty(material.name());
	}

	/** @return e.g. "16 Wheat" or "1 Baker's Special". */
	public String describe() {
		return amount + " " + label();
	}

	/** @return The items described and joined, e.g. "16 Wheat, 3 Egg". */
	public static String describe(List<ItemSpec> items) {
		List<String> parts = new ArrayList<>();
		for (ItemSpec item : items) {
			parts.add(item.describe());
		}
		return String.join(", ", parts);
	}
}
