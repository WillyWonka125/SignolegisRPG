package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import io.github.willywonka125.SignolegisRPG.quests.editor.EditorSchemas.EntryKind;

/** A quest's rewards or requirements, 45 per page. Left-click = edit, shift + left-click = move earlier, shift + right-click = delete. */
class EntryListMenu extends EditorMenu {

	private static final int PER_PAGE = 45;

	private final EntryKind kind;
	private final int page;

	/** @param kind REWARD or CONDITION. */
	EntryListMenu(QuestEditor editor, Player player, EntryKind kind) {
		this(editor, player, kind, 0);
	}

	EntryListMenu(QuestEditor editor, Player player, EntryKind kind, int page) {
		super(editor, player, 54, kind.label + "s: " + editor.getDraft(player).getId());
		this.kind = kind;
		this.page = page;
	}

	private List<QuestDraft.Entry> entries(QuestDraft d) {
		return kind == EntryKind.REWARD ? d.rewards : d.prerequisites;
	}

	@Override
	protected void draw() {
		QuestDraft d = draft();
		if (d == null) {
			return;
		}
		inv.clear();
		List<QuestDraft.Entry> entries = entries(d);
		for (int slot = 0; slot < PER_PAGE && page * PER_PAGE + slot < entries.size(); slot++) {
			int i = page * PER_PAGE + slot;
			QuestDraft.Entry entry = entries.get(i);
			List<String> lore = new ArrayList<>(EntryEditMenu.summary(kind, entry, editor.getPlugin().getQuestRegister()));
			lore.add("");
			lore.add(ChatColor.DARK_GRAY + "Left-click to edit");
			if (i > 0) {
				lore.add(ChatColor.DARK_GRAY + "Shift + left-click to move earlier");
			}
			lore.add(deleteHint(slot));
			button(slot, EditorSchemas.info(kind, entry).icon(), ChatColor.GOLD + entry.getType(), lore);
		}
		pageButtons(page, PER_PAGE, entries.size());
		if (entries.isEmpty()) {
			button(22, Material.GRAY_DYE, ChatColor.GRAY + (kind == EntryKind.REWARD ? "No rewards yet" : "No requirements: anyone can start it"));
		}
		button(ADD_SLOT, Material.LIME_DYE, ChatColor.GREEN + "Add " + kind.label.toLowerCase());
		backButton();
	}

	@Override
	public void handleClick(HumanEntity who, int slot, ClickType click) {
		QuestDraft d = draft();
		if (d == null) {
			return;
		}
		List<QuestDraft.Entry> entries = entries(d);
		if (slot == BACK_SLOT) {
			new QuestEditMenu(editor, player).show();
			return;
		}
		if (slot == PREV_SLOT && page > 0) {
			new EntryListMenu(editor, player, kind, page - 1).show();
			return;
		}
		if (slot == NEXT_SLOT && (page + 1) * PER_PAGE < entries.size()) {
			new EntryListMenu(editor, player, kind, page + 1).show();
			return;
		}
		if (slot == ADD_SLOT) {
			new TypePickerMenu(editor, player, kind, entry -> {
				entries.add(entry);
				open(entry, entries.size());
			}, reopen()).show();
			return;
		}
		int i = page * PER_PAGE + slot;
		if (slot >= PER_PAGE || i >= entries.size()) {
			return;
		}
		if (click == ClickType.LEFT) {
			open(entries.get(i), i + 1);
		} else if (click == ClickType.SHIFT_LEFT && i > 0) {
			java.util.Collections.swap(entries, i, i - 1);
			if (pageOf(i - 1, PER_PAGE) != page) {
				new EntryListMenu(editor, player, kind, page - 1).show();
			} else {
				draw();
			}
		} else if (click == ClickType.SHIFT_RIGHT) {
			if (confirmClick(slot)) {
				entries.remove(i);
			}
			draw();
		}
	}

	private void open(QuestDraft.Entry entry, int number) {
		new EntryEditMenu(editor, player, kind, entry, kind.label + " " + number, reopen()).show();
	}
}
