package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import io.github.willywonka125.SignolegisRPG.quests.Quest;
import io.github.willywonka125.SignolegisRPG.quests.QuestRegister;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * Editor start page: every loaded quest (45 per page), plus New quest.
 * Left-click = edit, right-click = copy, shift + right-click = delete (asks for /sg confirm).
 */
class QuestListEditMenu extends EditorMenu {

	private static final int PER_PAGE = 45;

	private final QuestRegister qr;
	private final int page;
	private final List<String> ids = new ArrayList<>();

	QuestListEditMenu(QuestEditor editor, Player player, int page) {
		super(editor, player, 54, "Quest editor");
		this.qr = editor.getPlugin().getQuestRegister();
		this.page = page;
	}

	@Override
	protected void draw() {
		inv.clear();
		ids.clear();
		for (Quest quest : qr.getQuests()) {
			ids.add(quest.getId());
		}
		QuestDraft draft = editor.getDraft(player);
		for (int i = 0; i < PER_PAGE && page * PER_PAGE + i < ids.size(); i++) {
			Quest quest = qr.getQuest(ids.get(page * PER_PAGE + i));
			List<String> lore = new ArrayList<>();
			lore.add(ChatColor.DARK_GRAY + "id: " + quest.getId());
			lore.add(ChatColor.GRAY + "" + quest.getStages().size() + " stage(s)");
			if (draft != null && !draft.isTemplate() && draft.getId().equals(quest.getId())) {
				lore.add(ChatColor.GOLD + "You have unsaved changes");
			}
			lore.add("");
			lore.add(ChatColor.DARK_GRAY + "Left-click to edit");
			lore.add(ChatColor.DARK_GRAY + "Right-click to copy");
			lore.add(ChatColor.DARK_GRAY + "Shift + right-click to delete");
			button(i, Material.WRITABLE_BOOK, ChatColor.GOLD + Text.color(quest.getName()), lore);
		}
		if (page > 0) {
			button(PREV_SLOT, Material.ARROW, ChatColor.YELLOW + "Previous page");
		}
		if ((page + 1) * PER_PAGE < ids.size()) {
			button(NEXT_SLOT, Material.ARROW, ChatColor.YELLOW + "Next page");
		}
		button(ADD_SLOT, Material.LIME_DYE, ChatColor.GREEN + "New quest", ChatColor.GRAY + "You'll be asked for its id.");
		button(53, Material.COMMAND_BLOCK, ChatColor.AQUA + "Quest templates", ChatColor.GRAY + "Edit the templates generated quests are made from.");
		if (draft != null && draft.isNew() && !draft.isTemplate()) {
			button(BACK_SLOT, Material.WRITABLE_BOOK, ChatColor.GOLD + "Unsaved new quest: " + draft.getId(),
					ChatColor.GRAY + "Click to keep editing it.");
		}
	}

	@Override
	public void handleClick(HumanEntity who, int slot, ClickType click) {
		if (slot == PREV_SLOT && page > 0) {
			new QuestListEditMenu(editor, player, page - 1).show();
			return;
		}
		if (slot == NEXT_SLOT && (page + 1) * PER_PAGE < ids.size()) {
			new QuestListEditMenu(editor, player, page + 1).show();
			return;
		}
		if (slot == ADD_SLOT) {
			askId("Type the new quest's id (a-z, 0-9 and _, e.g. lost_ring).", id -> editor.create(player, id));
			return;
		}
		if (slot == 53) {
			new TemplateListMenu(editor, player, 0).show();
			return;
		}
		if (slot == BACK_SLOT && editor.getDraft(player) != null && editor.getDraft(player).isNew() && !editor.getDraft(player).isTemplate()) {
			new QuestEditMenu(editor, player).show();
			return;
		}
		if (slot >= PER_PAGE || page * PER_PAGE + slot >= ids.size()) {
			return;
		}
		String id = ids.get(page * PER_PAGE + slot);
		if (click == ClickType.LEFT) {
			editor.edit(player, id);
		} else if (click == ClickType.RIGHT) {
			askId("Type the id for the copy of '" + id + "'.", newId -> editor.copy(player, id, newId));
		} else if (click == ClickType.SHIFT_RIGHT) {
			player.closeInventory();
			editor.delete(player, id);
		}
	}

	/** Asks for a new quest id in chat; on a valid, free id runs onId (which opens the quest menu). */
	private void askId(String question, java.util.function.Consumer<String> onId) {
		String[] chosen = new String[1];
		editor.prompt(player, question, text -> {
			String id = text.toLowerCase();
			if (!editor.checkNewId(player, id)) {
				return "Pick another id.";
			}
			chosen[0] = id;
			return null;
		}, () -> {
			if (chosen[0] != null) {
				onId.accept(chosen[0]);
			} else {
				show(); // cancelled
			}
		});
	}
}
