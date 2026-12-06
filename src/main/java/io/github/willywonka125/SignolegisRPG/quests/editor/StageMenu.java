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

/** One stage: its description and objectives. Left-click an objective to edit it, shift + right-click to delete. */
class StageMenu extends EditorMenu {

	private static final int DESCRIPTION_SLOT = 4;
	private static final int FIRST_OBJECTIVE_SLOT = 9;
	private static final int MAX_OBJECTIVES = 36;

	private final int index;
	private final List<String> ids = new ArrayList<>();

	StageMenu(QuestEditor editor, Player player, int index) {
		super(editor, player, 54, "Stage " + (index + 1) + ": " + editor.getDraft(player).getId());
		this.index = index;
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
		for (int i = 0; i < ids.size() && i < MAX_OBJECTIVES; i++) {
			QuestDraft.Entry entry = stage.objectives.get(ids.get(i));
			List<String> lore = new ArrayList<>();
			lore.add(ChatColor.DARK_GRAY + "id: " + ids.get(i));
			lore.addAll(EntryEditMenu.summary(EntryKind.OBJECTIVE, entry, editor.getPlugin().getQuestRegister()));
			lore.add("");
			lore.add(ChatColor.DARK_GRAY + "Left-click to edit");
			lore.add(deleteHint(FIRST_OBJECTIVE_SLOT + i));
			button(FIRST_OBJECTIVE_SLOT + i, EditorSchemas.info(EntryKind.OBJECTIVE, entry).icon(), ChatColor.GOLD + entry.getType(), lore);
		}
		button(ADD_SLOT, Material.LIME_DYE, ChatColor.GREEN + "Add objective",
				ChatColor.GRAY + "The stage is done when all", ChatColor.GRAY + "of its objectives are.");
		backButton();
	}

	@Override
	public void handleClick(HumanEntity who, int slot, ClickType click) {
		QuestDraft.StageDraft stage = stage();
		if (stage == null) {
			return;
		}
		if (slot == BACK_SLOT) {
			new StageListMenu(editor, player).show();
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
			if (stage.objectives.size() >= MAX_OBJECTIVES) {
				return;
			}
			new TypePickerMenu(editor, player, EntryKind.OBJECTIVE, entry -> {
				String id = draft().newObjectiveId(entry.getType());
				stage.objectives.put(id, entry);
				openObjective(id, entry);
			}, reopen()).show();
			return;
		}
		int i = slot - FIRST_OBJECTIVE_SLOT;
		if (i < 0 || i >= ids.size()) {
			return;
		}
		String id = ids.get(i);
		if (click == ClickType.LEFT) {
			openObjective(id, stage.objectives.get(id));
		} else if (click == ClickType.SHIFT_RIGHT) {
			if (confirmClick(slot)) {
				stage.objectives.remove(id);
			}
			draw();
		}
	}

	private void openObjective(String id, QuestDraft.Entry entry) {
		new EntryEditMenu(editor, player, EntryKind.OBJECTIVE, entry, "Stage " + (index + 1) + ": " + id, reopen()).show();
	}
}
