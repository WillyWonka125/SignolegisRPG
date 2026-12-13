package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import io.github.willywonka125.SignolegisRPG.progression.Gear;
import io.github.willywonka125.SignolegisRPG.quests.GearData;
import io.github.willywonka125.SignolegisRPG.quests.QuestMenuItems;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * The quest's own special items (quest_items): click an item in your inventory to add it with its name and lore.
 * Bosses can drop them and FIND objectives hide them. Shift + right-click removes one.
 */
class QuestItemsMenu extends EditorMenu {

	private static final int MAX_ITEMS = 45;
	private final List<String> keys = new ArrayList<>();

	QuestItemsMenu(QuestEditor editor, Player player) {
		super(editor, player, 54, "Quest items");
	}

	private ConfigurationSection items(QuestDraft d) {
		ConfigurationSection s = d.raw().getConfigurationSection("quest_items");
		return s != null ? s : d.raw().createSection("quest_items");
	}

	private static boolean isGearItem(ConfigurationSection item) {
		return item.contains("gear_level") || item.contains("gear_match");
	}

	@Override
	protected void draw() {
		QuestDraft d = draft();
		if (d == null) {
			return;
		}
		inv.clear();
		keys.clear();
		ConfigurationSection items = items(d);
		for (String key : items.getKeys(false)) {
			if (keys.size() >= MAX_ITEMS || !items.isConfigurationSection(key)) {
				continue;
			}
			ConfigurationSection item = items.getConfigurationSection(key);
			Material m = Material.matchMaterial(String.valueOf(item.getString("material")));
			List<String> lore = new ArrayList<>();
			lore.add(ChatColor.DARK_GRAY + "key: " + key);
			for (String line : item.getStringList("lore")) {
				lore.add(ChatColor.GRAY + Text.color(line));
			}
			if (isGearItem(item)) {
				lore.add(ChatColor.GRAY + GearData.describe(item.getValues(false)));
			}
			lore.add("");
			if (d.isTemplate() && isGearItem(item)) {
				lore.add(ChatColor.DARK_GRAY + "Left-click: level and rarity");
			}
			lore.add(deleteHint(keys.size()));
			button(keys.size(), m == null || !m.isItem() ? Material.BARRIER : m, Text.color(item.getString("name", key)), lore);
			keys.add(key);
		}
		button(ADD_SLOT, Material.HOPPER, ChatColor.GREEN + "Add from inventory",
				ChatColor.GRAY + "Click an item in your own inventory",
				ChatColor.GRAY + "to add it (name and lore are kept).",
				ChatColor.GRAY + "Nothing is taken from you.");
		backButton();
	}

	@Override
	public void handleClick(HumanEntity who, int slot, ClickType click) {
		QuestDraft d = draft();
		if (d == null) {
			return;
		}
		if (slot == BACK_SLOT) {
			new QuestEditMenu(editor, player).show();
		} else if (slot < keys.size() && click == ClickType.LEFT && d.isTemplate()) {
			ConfigurationSection item = items(d).getConfigurationSection(keys.get(slot));
			if (item != null && isGearItem(item)) {
				new GearMenu(editor, player, item::get, item::set, this::show).show();
			}
		} else if (slot < keys.size() && click == ClickType.SHIFT_RIGHT) {
			if (confirmClick(slot)) {
				items(d).set(keys.get(slot), null);
			}
			draw();
		}
	}

	@Override
	public void handleBottomClick(HumanEntity who, ItemStack clicked, ClickType click) {
		QuestDraft d = draft();
		if (d == null || clicked == null || clicked.getType().isAir()) {
			return;
		}
		if (keys.size() >= MAX_ITEMS) {
			return;
		}
		ItemMeta meta = clicked.getItemMeta();
		String name = meta != null && meta.hasDisplayName() ? meta.getDisplayName().replace(ChatColor.COLOR_CHAR, '&')
				: Text.pretty(clicked.getType().name());
		String base = ChatColor.stripColor(Text.color(name)).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
		if (base.isEmpty()) {
			base = clicked.getType().name().toLowerCase(Locale.ROOT);
		}
		ConfigurationSection items = items(d);
		String key = base;
		for (int n = 2; items.contains(key); n++) {
			key = base + "_" + n;
		}
		items.set(key + ".material", clicked.getType().name());
		items.set(key + ".name", name);
		List<String> saved = meta != null && meta.hasLore() ? meta.getLore() : null;
		Gear gear = Gear.active();
		if (gear != null && Gear.isGear(clicked)) {
			saved = GearData.ownLore(saved); // level, stats and warnings are written again on the item
			if (gear.isSetUp(clicked)) {
				items.set(key + ".gear_level", gear.getLevel(clicked));
				items.set(key + ".rarity", gear.getRarity(clicked).name().toLowerCase(Locale.ROOT));
			}
			if (d.isTemplate()) {
				items.set(key + ".gear_match", 0); // follows the quest's level unless changed
				items.set(key + ".gear_enchants", true);
			}
		}
		if (saved != null) {
			List<String> lore = new ArrayList<>();
			for (String line : saved) {
				lore.add(line.replace(ChatColor.COLOR_CHAR, '&'));
			}
			items.set(key + ".lore", lore);
		}
		draw();
	}
}
