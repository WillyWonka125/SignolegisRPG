package io.github.willywonka125.SignolegisRPG.quests;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import java.util.Locale;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import io.github.willywonka125.SignolegisRPG.progression.Gear;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * A hand-written item from quests.yml: { material: WHEAT, amount: 16, name: "&6...", lore: [...] }.
 * name and lore are optional; if given, only items with exactly that name/lore match.
 * material can also be an item group (a Minecraft item tag): "#logs" or tag:logs matches any log. (Write "#logs"
 * in quotes in YAML, or use tag:logs, because an unquoted # starts a comment.)
 * Or a quest item of the same quest: { quest_item: relic } (see QuestItems; matched by its hidden tag).
 */
public final class ItemSpec {

	private final Material material;
	private final int amount;
	private final String name;        // colored, or null
	private final List<String> lore;  // colored, or null
	private final String questTag;    // "<quest id>:<key>" for quest items, else null
	private Tag<Material> tag;        // item group like logs, or null
	private String tagName;           // its name without #, or null
	private GearData gear;            // level and rarity of saved gear, or null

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
				items.add(parse(map, section.getInt("quest_level", 0)));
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

	private static ItemSpec parse(Map<?, ?> map, int questLevel) {
		Object matObj = map.get("material");
		if (matObj == null) {
			throw new IllegalArgumentException("item has no 'material'");
		}
		String matText = matObj.toString().trim();
		Tag<Material> tag = null;
		String tagName = null;
		Material material;
		if (isTagText(matText)) {
			tagName = tagNameOf(matText);
			tag = findTag(tagName);
			if (tag == null) {
				throw new IllegalArgumentException("unknown item group '" + matText + "' (try #logs, #planks, #wool)");
			}
			material = previewMaterial(matText);
		} else {
			material = Material.matchMaterial(matText);
		}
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
		GearData data = null;
		if (tag == null && Gear.kindOf(material) != null) {
			data = GearData.read(map, lore, questLevel);
			lore = GearData.ownLore(lore);
		}
		ItemSpec spec = new ItemSpec(material, amount, name, lore);
		spec.gear = data;
		spec.tag = tag;
		spec.tagName = tagName;
		return spec;
	}

	/** @return true for "#logs" or "tag:logs". */
	public static boolean isTagText(String material) {
		String m = material == null ? "" : material.trim().toLowerCase(Locale.ROOT);
		return m.startsWith("#") || m.startsWith("tag:");
	}

	private static String tagNameOf(String material) {
		String m = material.trim().toLowerCase(Locale.ROOT);
		m = m.startsWith("#") ? m.substring(1) : m.substring("tag:".length());
		return m.startsWith("minecraft:") ? m.substring("minecraft:".length()) : m;
	}

	/** @return The item group (e.g. "logs"), or null if there is none by that name (or no server is running). */
	public static Tag<Material> findTag(String name) {
		try {
			return Bukkit.getTag(Tag.REGISTRY_ITEMS, NamespacedKey.minecraft(name), Material.class);
		} catch (RuntimeException ex) {
			return null;
		}
	}

	/** @return A material to show for this material text: itself, or the first item of a group. Null if unknown. */
	public static Material previewMaterial(String material) {
		if (!isTagText(material)) {
			return Material.matchMaterial(String.valueOf(material));
		}
		Tag<Material> t = findTag(tagNameOf(material));
		if (t == null) {
			return null;
		}
		return t.getValues().stream().filter(m -> m.isItem() && !m.isAir()).sorted().findFirst().orElse(null);
	}

	/** @return e.g. "any log" for "#logs", else the pretty material name. */
	public static String labelFor(String material) {
		return isTagText(material) ? "any " + singular(tagNameOf(material)) : Text.pretty(String.valueOf(material));
	}

	private static String singular(String tagName) {
		String w = tagName.replace('_', ' ');
		if (w.endsWith("ves")) {
			return w.substring(0, w.length() - 3) + "f";
		}
		if (w.endsWith("shes")) {
			return w.substring(0, w.length() - 2);
		}
		return w.endsWith("s") && !w.endsWith("ss") ? w.substring(0, w.length() - 1) : w;
	}

	/** @return How picky this is, for matching pickier specs first: quest item, name/lore, material, group. */
	int strictness() {
		return questTag != null ? 3 : name != null || lore != null || gear != null ? 2 : tag == null ? 1 : 0;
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
		if (item == null || (tag != null ? !tag.isTagged(item.getType()) : item.getType() != material)) {
			return false;
		}
		if (gear != null && !gear.matches(item)) {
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
		if (lore != null && (!meta.hasLore() || !lore.equals(Gear.kindOf(material) == null || tag != null
				? meta.getLore() : GearData.ownLore(meta.getLore())))) {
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
			if (gear != null) {
				gear.apply(item);
			}
			stacks.add(item);
			left -= size;
		}
		return stacks;
	}

	/** @return The item's name without the amount, e.g. "Wheat" or "Baker's Special". */
	public String label() {
		if (name == null && tag != null) {
			return "any " + singular(tagName);
		}
		return name != null ? Text.strip(name) : Text.pretty(material.name());
	}

	/** @return e.g. "16 Wheat" or "1 Baker's Special". */
	public String describe() {
		return tag != null && name == null ? amount + " of " + label() : amount + " " + label();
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
