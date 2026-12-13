package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import io.github.willywonka125.SignolegisRPG.util.Text;

/** Picks one of the quest's own items (quest_items) for a COLLECT or DELIVER objective's item list. */
class QuestItemPickMenu extends EditorMenu {

	private final Consumer<String> onPick;
	private final Runnable back;
	private final List<String> keys = new ArrayList<>();

	QuestItemPickMenu(QuestEditor editor, Player player, Consumer<String> onPick, Runnable back) {
		super(editor, player, 54, "Pick a quest item");
		this.onPick = onPick;
		this.back = back;
	}

	@Override
	protected void draw() {
		QuestDraft d = draft();
		if (d == null) {
			return;
		}
		inv.clear();
		keys.clear();
		ConfigurationSection items = d.raw().getConfigurationSection("quest_items");
		if (items != null) {
			for (String key : items.getKeys(false)) {
				if (keys.size() >= 45 || !items.isConfigurationSection(key)) {
					continue;
				}
				Material m = Material.matchMaterial(String.valueOf(items.getString(key + ".material")));
				button(keys.size(), m == null || !m.isItem() ? Material.BARRIER : m, Text.color(items.getString(key + ".name", key)),
						ChatColor.DARK_GRAY + "key: " + key, "", ChatColor.DARK_GRAY + "Click to add");
				keys.add(key);
			}
		}
		if (keys.isEmpty()) {
			button(22, Material.BARRIER, ChatColor.RED + "No quest items yet",
					ChatColor.GRAY + "Make one first under Quest items", ChatColor.GRAY + "in the quest's main menu.");
		}
		backButton();
	}

	@Override
	public void handleClick(HumanEntity who, int slot, ClickType click) {
		if (slot == BACK_SLOT) {
			back.run();
		} else if (slot < keys.size()) {
			onPick.accept(keys.get(slot));
			back.run();
		}
	}
}
