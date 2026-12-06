package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import io.github.willywonka125.SignolegisRPG.util.Text;

/** A quest's stages, in order. Left-click = edit, shift + left-click = move earlier, shift + right-click = delete. */
class StageListMenu extends EditorMenu {

	private static final int MAX_STAGES = 45;

	StageListMenu(QuestEditor editor, Player player) {
		super(editor, player, 54, "Stages: " + editor.getDraft(player).getId());
	}

	@Override
	protected void draw() {
		QuestDraft d = draft();
		if (d == null) {
			return;
		}
		inv.clear();
		for (int i = 0; i < d.stages.size() && i < MAX_STAGES; i++) {
			QuestDraft.StageDraft stage = d.stages.get(i);
			List<String> lore = new ArrayList<>(wrapped(Text.color(stage.description)));
			lore.add("");
			if (stage.objectives.isEmpty()) {
				lore.add(ChatColor.RED + "No objectives yet");
			}
			for (Map.Entry<String, QuestDraft.Entry> e : stage.objectives.entrySet()) {
				lore.add(ChatColor.GRAY + "• " + ChatColor.WHITE + e.getValue().getType() + ChatColor.DARK_GRAY + " (" + e.getKey() + ")");
			}
			lore.add("");
			lore.add(ChatColor.DARK_GRAY + "Left-click to edit");
			if (i > 0) {
				lore.add(ChatColor.DARK_GRAY + "Shift + left-click to move earlier");
			}
			lore.add(deleteHint(i));
			button(i, Material.BOOK, ChatColor.GOLD + "Stage " + (i + 1), lore);
			inv.getItem(i).setAmount(Math.min(i + 1, 64));
		}
		button(ADD_SLOT, Material.LIME_DYE, ChatColor.GREEN + "Add stage");
		button(BACK_SLOT, Material.ARROW, ChatColor.YELLOW + "Back");
	}

	@Override
	public void handleClick(HumanEntity who, int slot, ClickType click) {
		QuestDraft d = draft();
		if (d == null) {
			return;
		}
		if (slot == BACK_SLOT) {
			new QuestEditMenu(editor, player).show();
			return;
		}
		if (slot == ADD_SLOT) {
			if (d.stages.size() >= MAX_STAGES) {
				return;
			}
			QuestDraft.StageDraft stage = new QuestDraft.StageDraft();
			stage.description = "Stage " + (d.stages.size() + 1);
			d.stages.add(stage);
			new StageMenu(editor, player, d.stages.size() - 1).show();
			return;
		}
		if (slot >= d.stages.size()) {
			return;
		}
		switch (click) {
		case LEFT -> new StageMenu(editor, player, slot).show();
		case SHIFT_LEFT -> {
			if (slot > 0) {
				Collections.swap(d.stages, slot, slot - 1);
				draw();
			}
		}
		case SHIFT_RIGHT -> {
			if (confirmClick(slot)) {
				d.stages.remove(slot);
			}
			draw();
		}
		default -> { }
		}
	}
}
