package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import io.github.willywonka125.SignolegisRPG.quests.editor.EditorSchemas.EntryKind;

/** A quest's rewards or requirements. Left-click = edit, shift + right-click = delete. */
class EntryListMenu extends EditorMenu {

	private static final int MAX_ENTRIES = 45;

	private final EntryKind kind;

	/** @param kind REWARD or CONDITION. */
	EntryListMenu(QuestEditor editor, Player player, EntryKind kind) {
		super(editor, player, 54, kind.label + "s: " + editor.getDraft(player).getId());
		this.kind = kind;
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
		for (int i = 0; i < entries.size() && i < MAX_ENTRIES; i++) {
			QuestDraft.Entry entry = entries.get(i);
			List<String> lore = new ArrayList<>(EntryEditMenu.summary(kind, entry, editor.getPlugin().getQuestRegister()));
			lore.add("");
			lore.add(ChatColor.DARK_GRAY + "Left-click to edit");
			lore.add(deleteHint(i));
			button(i, EditorSchemas.info(kind, entry).icon(), ChatColor.GOLD + entry.getType(), lore);
		}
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
		if (slot == ADD_SLOT) {
			if (entries.size() >= MAX_ENTRIES) {
				return;
			}
			new TypePickerMenu(editor, player, kind, entry -> {
				entries.add(entry);
				open(entry, entries.size());
			}, reopen()).show();
			return;
		}
		if (slot >= entries.size() || slot >= MAX_ENTRIES) {
			return;
		}
		if (click == ClickType.LEFT) {
			open(entries.get(slot), slot + 1);
		} else if (click == ClickType.SHIFT_RIGHT) {
			if (confirmClick(slot)) {
				entries.remove(slot);
			}
			draw();
		}
	}

	private void open(QuestDraft.Entry entry, int number) {
		new EntryEditMenu(editor, player, kind, entry, kind.label + " " + number, reopen()).show();
	}
}
