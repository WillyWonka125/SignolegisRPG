package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import io.github.willywonka125.SignolegisRPG.quests.Quest;
import io.github.willywonka125.SignolegisRPG.util.Text;

/** Pick a quest by clicking it (e.g. for a "must have completed quest X" requirement). 45 per page. */
class QuestPickerMenu extends EditorMenu {

	private static final int PER_PAGE = 45;
	private static final int PREV_SLOT = 48;
	private static final int NEXT_SLOT = 50;

	private final Consumer<String> onPick;
	private final Runnable back;
	private final String selected;
	private final int page;
	private final List<Quest> quests = new ArrayList<>();

	/**
	 * @param onPick Gets the picked quest's id.
	 * @param back Opens the menu to go back to (also after picking).
	 * @param selected The currently chosen quest id (highlighted), or null.
	 */
	QuestPickerMenu(QuestEditor editor, Player player, Consumer<String> onPick, Runnable back, String selected, int page) {
		super(editor, player, 54, "Pick a quest");
		this.onPick = onPick;
		this.back = back;
		this.selected = selected;
		this.page = page;
	}

	@Override
	protected void draw() {
		QuestDraft d = draft();
		if (d == null) {
			return;
		}
		inv.clear();
		quests.clear();
		for (Quest quest : editor.getPlugin().getQuestRegister().getQuests()) {
			if (!quest.getId().equals(d.getId())) { // a quest can't require itself
				quests.add(quest);
			}
		}
		for (int i = 0; i < PER_PAGE && page * PER_PAGE + i < quests.size(); i++) {
			Quest quest = quests.get(page * PER_PAGE + i);
			boolean isSelected = quest.getId().equals(selected);
			List<String> lore = new ArrayList<>();
			lore.add(ChatColor.DARK_GRAY + "id: " + quest.getId());
			lore.addAll(wrapped(Text.color(quest.getDescription())));
			lore.add("");
			lore.add(isSelected ? ChatColor.AQUA + "▶ Chosen" : ChatColor.DARK_GRAY + "Click to choose");
			button(i, isSelected ? Material.ENCHANTED_BOOK : Material.BOOK, ChatColor.GOLD + Text.color(quest.getName()), lore);
		}
		if (quests.isEmpty()) {
			button(22, Material.GRAY_DYE, ChatColor.GRAY + "There are no other quests yet");
		}
		if (page > 0) {
			button(PREV_SLOT, Material.ARROW, ChatColor.YELLOW + "Previous page");
		}
		if ((page + 1) * PER_PAGE < quests.size()) {
			button(NEXT_SLOT, Material.ARROW, ChatColor.YELLOW + "Next page");
		}
		backButton();
	}

	@Override
	public void handleClick(HumanEntity who, int slot, ClickType click) {
		if (draft() == null) {
			return;
		}
		if (slot == BACK_SLOT) {
			back.run();
		} else if (slot == PREV_SLOT && page > 0) {
			new QuestPickerMenu(editor, player, onPick, back, selected, page - 1).show();
		} else if (slot == NEXT_SLOT && (page + 1) * PER_PAGE < quests.size()) {
			new QuestPickerMenu(editor, player, onPick, back, selected, page + 1).show();
		} else if (slot < PER_PAGE && page * PER_PAGE + slot < quests.size()) {
			onPick.accept(quests.get(page * PER_PAGE + slot).getId());
			back.run();
		}
	}
}
