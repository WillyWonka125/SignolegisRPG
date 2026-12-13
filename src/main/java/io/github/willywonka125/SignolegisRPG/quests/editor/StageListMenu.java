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

import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.util.Text;

/** A quest's stages, in order, 45 per page. Left-click = edit, shift + left-click = move earlier, shift + right-click = delete. */
class StageListMenu extends EditorMenu {

	private static final int PER_PAGE = 45;

	private final int page;

	StageListMenu(QuestEditor editor, Player player) {
		this(editor, player, 0);
	}

	StageListMenu(QuestEditor editor, Player player, int page) {
		super(editor, player, 54, "Stages: " + editor.getDraft(player).getId());
		this.page = page;
	}

	@Override
	protected void draw() {
		QuestDraft d = draft();
		if (d == null) {
			return;
		}
		inv.clear();
		StageFlow flow = new StageFlow(d.stages);
		Map<Integer, List<String>> warnings = flow.warnings();
		for (int slot = 0; slot < PER_PAGE && page * PER_PAGE + slot < d.stages.size(); slot++) {
			int i = page * PER_PAGE + slot;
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
			lore.add(ChatColor.AQUA + "\u2192 " + flow.describeAfter(i));
			for (StageFlow.Jump j : flow.jumps(i)) {
				String text = j.choice().length() > 24 ? j.choice().substring(0, 22) + "..." : j.choice();
				lore.add(ChatColor.AQUA + "\u2192 " + (j.to() < 0 ? "Quest fails" : "Stage " + (j.to() + 1))
						+ ChatColor.DARK_GRAY + " if \"" + text + "\"");
			}
			for (String warning : warnings.getOrDefault(i, List.of())) {
				lore.addAll(wrapped(ChatColor.GOLD + warning));
			}
			lore.add("");
			lore.add(ChatColor.DARK_GRAY + "Left-click to edit");
			if (i > 0) {
				lore.add(ChatColor.DARK_GRAY + "Shift + left-click to move earlier");
			}
			lore.add(deleteHint(slot));
			button(slot, warnings.containsKey(i) ? Material.WRITABLE_BOOK : Material.BOOK, ChatColor.GOLD + "Stage " + (i + 1), lore);
			inv.getItem(slot).setAmount(Math.min(i + 1, 64));
		}
		button(ADD_SLOT, Material.LIME_DYE, ChatColor.GREEN + "Add stage");
		pageButtons(page, PER_PAGE, d.stages.size());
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
		if (slot == PREV_SLOT && page > 0) {
			new StageListMenu(editor, player, page - 1).show();
			return;
		}
		if (slot == NEXT_SLOT && (page + 1) * PER_PAGE < d.stages.size()) {
			new StageListMenu(editor, player, page + 1).show();
			return;
		}
		if (slot == ADD_SLOT) {
			QuestDraft.StageDraft stage = new QuestDraft.StageDraft();
			stage.description = "Stage " + (d.stages.size() + 1);
			d.stages.add(stage);
			new StageMenu(editor, player, d.stages.size() - 1).show();
			return;
		}
		int i = page * PER_PAGE + slot;
		if (slot >= PER_PAGE || i >= d.stages.size()) {
			return;
		}
		switch (click) {
		case LEFT -> new StageMenu(editor, player, i).show();
		case SHIFT_LEFT -> {
			if (i > 0) {
				Collections.swap(d.stages, i, i - 1);
				if (pageOf(i - 1, PER_PAGE) != page) {
					new StageListMenu(editor, player, page - 1).show(); // moved onto the previous page
				} else {
					draw();
				}
			}
		}
		case SHIFT_RIGHT -> {
			if (confirmClick(slot)) {
				Object id = d.stages.remove(i).extra.get("id");
				int cleared = id == null ? 0 : StageFlow.forget(d.stages, String.valueOf(id));
				if (cleared > 0) {
					Chat.send(player, ChatColor.GOLD + "" + cleared + " jump(s) to that stage were removed; check the flow.");
				}
			}
			draw();
		}
		default -> { }
		}
	}
}
