package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import io.github.willywonka125.SignolegisRPG.quests.editor.EditorSchemas.EntryKind;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * One stage: its description and objectives (36 per page). Left-click an objective to edit it,
 * shift + left-click to move it earlier, shift + right-click to delete.
 */
class StageMenu extends EditorMenu {

	private static final int DESCRIPTION_SLOT = 4;
	private static final int FIRST_OBJECTIVE_SLOT = 9;
	private static final int PER_PAGE = 36;

	private final int index;
	private final int page;
	private final List<String> ids = new ArrayList<>();

	StageMenu(QuestEditor editor, Player player, int index) {
		this(editor, player, index, 0);
	}

	StageMenu(QuestEditor editor, Player player, int index, int page) {
		super(editor, player, 54, "Stage " + (index + 1) + ": " + editor.getDraft(player).getId());
		this.index = index;
		this.page = page;
	}

	/** @return The stage, or null if it no longer exists. */
	private QuestDraft.StageDraft stage() {
		QuestDraft d = draft();
		return d == null || index >= d.stages.size() ? null : d.stages.get(index);
	}

	@Override
	protected void draw() {
		QuestDraft.StageDraft stage = stage();
		if (stage == null) {
			return;
		}
		inv.clear();
		ids.clear();
		List<String> descLore = new ArrayList<>(wrapped(Text.color(stage.description)));
		descLore.add("");
		descLore.add(ChatColor.DARK_GRAY + "Shown to players while they're on this stage.");
		descLore.add(ChatColor.DARK_GRAY + "Click to change");
		button(DESCRIPTION_SLOT, Material.PAPER, ChatColor.YELLOW + "Stage description", descLore);

		ids.addAll(stage.objectives.keySet());
		for (int n = 0; n < PER_PAGE && page * PER_PAGE + n < ids.size(); n++) {
			int i = page * PER_PAGE + n;
			QuestDraft.Entry entry = stage.objectives.get(ids.get(i));
			List<String> lore = new ArrayList<>();
			lore.add(ChatColor.DARK_GRAY + "id: " + ids.get(i));
			lore.addAll(EntryEditMenu.summary(EntryKind.OBJECTIVE, entry, editor.getPlugin().getQuestRegister()));
			lore.add("");
			lore.add(ChatColor.DARK_GRAY + "Left-click to edit");
			if (i > 0) {
				lore.add(ChatColor.DARK_GRAY + "Shift + left-click to move earlier");
			}
			lore.add(deleteHint(FIRST_OBJECTIVE_SLOT + n));
			button(FIRST_OBJECTIVE_SLOT + n, EditorSchemas.info(EntryKind.OBJECTIVE, entry).icon(), ChatColor.GOLD + entry.getType(), lore);
		}
		button(ADD_SLOT, Material.LIME_DYE, ChatColor.GREEN + "Add objective",
				ChatColor.GRAY + "The stage is done when all", ChatColor.GRAY + "of its objectives are.");
		pageButtons(page, PER_PAGE, ids.size());
		backButton();
	}

	@Override
	public void handleClick(HumanEntity who, int slot, ClickType click) {
		QuestDraft.StageDraft stage = stage();
		if (stage == null) {
			return;
		}
		if (slot == BACK_SLOT) {
			new StageListMenu(editor, player, pageOf(index, 45)).show();
			return;
		}
		if (slot == PREV_SLOT && page > 0) {
			new StageMenu(editor, player, index, page - 1).show();
			return;
		}
		if (slot == NEXT_SLOT && (page + 1) * PER_PAGE < ids.size()) {
			new StageMenu(editor, player, index, page + 1).show();
			return;
		}
		if (slot == DESCRIPTION_SLOT) {
			editor.prompt(player, "Type the description for stage " + (index + 1) + ".", text -> {
				stage.description = text;
				return null;
			}, reopen());
			return;
		}
		if (slot == ADD_SLOT) {
			new TypePickerMenu(editor, player, EntryKind.OBJECTIVE, entry -> {
				String id = draft().newObjectiveId(entry.getType());
				stage.objectives.put(id, entry);
				openObjective(id, entry);
			}, reopen()).show();
			return;
		}
		int n = slot - FIRST_OBJECTIVE_SLOT;
		int i = page * PER_PAGE + n;
		if (n < 0 || n >= PER_PAGE || i >= ids.size()) {
			return;
		}
		String id = ids.get(i);
		if (click == ClickType.LEFT) {
			openObjective(id, stage.objectives.get(id));
		} else if (click == ClickType.SHIFT_LEFT && i > 0) {
			moveEarlier(stage, i);
			if (pageOf(i - 1, PER_PAGE) != page) {
				new StageMenu(editor, player, index, page - 1).show();
			} else {
				draw();
			}
		} else if (click == ClickType.SHIFT_RIGHT) {
			if (confirmClick(slot)) {
				stage.objectives.remove(id);
			}
			draw();
		}
	}

	/** Swaps objective number i with the one before it (the objectives map keeps its order). */
	private void moveEarlier(QuestDraft.StageDraft stage, int i) {
		List<String> order = new ArrayList<>(stage.objectives.keySet());
		java.util.Collections.swap(order, i, i - 1);
		java.util.Map<String, QuestDraft.Entry> copy = new java.util.LinkedHashMap<>(stage.objectives);
		stage.objectives.clear();
		for (String key : order) {
			stage.objectives.put(key, copy.get(key));
		}
	}

	private void openObjective(String id, QuestDraft.Entry entry) {
		new EntryEditMenu(editor, player, EntryKind.OBJECTIVE, entry, "Stage " + (index + 1) + ": " + id, reopen()).show();
	}
}
