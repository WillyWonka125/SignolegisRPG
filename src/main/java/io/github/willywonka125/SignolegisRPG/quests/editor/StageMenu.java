package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import io.github.willywonka125.SignolegisRPG.quests.Stage;
import io.github.willywonka125.SignolegisRPG.quests.editor.EditorSchemas.EntryKind;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * One stage: its description and objectives (36 per page). Left-click an objective to edit it,
 * shift + left-click to move it earlier, shift + right-click to delete.
 */
class StageMenu extends EditorMenu {

	private static final int DESCRIPTION_SLOT = 4;
	private static final int NEXT_STAGE_SLOT = 0;
	/** Stage lines (start, in_progress, complete) in slots 6-8. */
	private static final int FIRST_LINE_SLOT = 6;
	private static final String[] LINE_EXPLANATIONS = {
			"Said by the quest giver when this stage starts.",
			"Said when the giver is talked to during this stage.",
			"Said when this stage is done."
	};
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

		StageFlow flow = new StageFlow(draft().stages);
		List<String> nextLore = new ArrayList<>();
		nextLore.add(ChatColor.WHITE + flow.describeAfter(index));
		if (!flow.jumps(index).isEmpty()) {
			nextLore.add(ChatColor.GRAY + "Dialogue choices can go elsewhere.");
		}
		for (String warning : flow.warnings().getOrDefault(index, List.of())) {
			nextLore.addAll(wrapped(ChatColor.GOLD + warning));
		}
		nextLore.add("");
		nextLore.add(ChatColor.DARK_GRAY + "Click to change");
		button(NEXT_STAGE_SLOT, Material.ENDER_PEARL, ChatColor.YELLOW + "When done, go to", nextLore);

		for (int i = 0; i < Stage.DIALOGUE_KEYS.length; i++) {
			String line = stage.dialogue.get(Stage.DIALOGUE_KEYS[i]);
			List<String> lore = new ArrayList<>();
			lore.add(ChatColor.GRAY + LINE_EXPLANATIONS[i]);
			lore.add("");
			if (line == null) {
				lore.add(ChatColor.DARK_GRAY + "(not set)");
			} else {
				lore.addAll(wrapped(Text.color(line)));
			}
			lore.add("");
			lore.add(ChatColor.DARK_GRAY + "Click to change");
			if (line != null) {
				lore.add(ChatColor.DARK_GRAY + "Shift + right-click to clear");
			}
			if (i == 0) {
				lore.add(ChatColor.DARK_GRAY + "Conversations: open a Talk or Deliver objective");
			}
			button(FIRST_LINE_SLOT + i, line == null ? Material.BOOK : Material.WRITABLE_BOOK,
					ChatColor.YELLOW + "Line: " + Text.pretty(Stage.DIALOGUE_KEYS[i]), lore);
		}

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
		if (slot == NEXT_STAGE_SLOT) {
			pickNext();
			return;
		}
		if (slot == DESCRIPTION_SLOT) {
			editor.prompt(player, "Type the description for stage " + (index + 1) + ".", text -> {
				stage.description = text;
				return null;
			}, reopen());
			return;
		}
		int lineIndex = slot - FIRST_LINE_SLOT;
		if (lineIndex >= 0 && lineIndex < Stage.DIALOGUE_KEYS.length) {
			String key = Stage.DIALOGUE_KEYS[lineIndex];
			if (click == ClickType.SHIFT_RIGHT) {
				stage.dialogue.remove(key);
				draw();
				return;
			}
			editor.prompt(player, "Type the '" + Text.pretty(key) + "' line for stage " + (index + 1) + ". "
					+ LINE_EXPLANATIONS[lineIndex], text -> {
						stage.dialogue.put(key, text);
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

	private void pickNext() {
		QuestDraft d = draft();
		List<String> options = new ArrayList<>(List.of("Next in line (default)", "End the quest"));
		List<Integer> others = new ArrayList<>();
		for (int i = 0; i < d.stages.size(); i++) {
			if (i != index) {
				options.add("Stage " + (i + 1) + ": " + d.stages.get(i).description);
				others.add(i);
			}
		}
		new OptionPickerMenu(editor, player, "When done, go to?", options, o -> null, false, List::of, picked -> {
			QuestDraft.StageDraft stage = stage();
			int choice = options.indexOf(picked.get(0));
			if (stage == null || choice < 0) {
				return;
			}
			stage.extra.remove("next");
			stage.extra.remove("end");
			if (choice == 1) {
				stage.extra.put("end", true);
			} else if (choice > 1) {
				stage.extra.put("next", ChoiceMenu.stageId(d, others.get(choice - 2)));
			}
		}, this::show, 0).show();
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
