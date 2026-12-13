package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import io.github.willywonka125.SignolegisRPG.util.Text;

/** What the quest giver says at each point. Left-click = change, shift + right-click = clear. */
class DialogueMenu extends EditorMenu {

	private static final int FIRST_SLOT = 20;
	private static final String[] EXPLANATIONS = {
			"When the NPC offers the quest.",
			"When the player accepts it.",
			"When talking to the NPC during the quest.",
			"When the quest is completed.",
			"When talking to the NPC once the quest can't be done again."
	};

	DialogueMenu(QuestEditor editor, Player player) {
		super(editor, player, 54, "Dialogue: " + editor.getDraft(player).getId());
	}

	@Override
	protected void draw() {
		QuestDraft d = draft();
		if (d == null) {
			return;
		}
		inv.clear();
		for (int i = 0; i < QuestDraft.DIALOGUE_KEYS.length; i++) {
			String key = QuestDraft.DIALOGUE_KEYS[i];
			String line = d.dialogue.get(key);
			List<String> lore = new ArrayList<>();
			lore.add(ChatColor.GRAY + EXPLANATIONS[i]);
			lore.add("");
			if (line == null) {
				boolean needed = d.isTemplate() && (key.equals("offer") || key.equals("complete"));
				lore.add(needed ? ChatColor.RED + "Not set (needed to save a template)" : ChatColor.DARK_GRAY + "(not set)");
			} else {
				lore.addAll(wrapped(Text.color(line)));
			}
			lore.add("");
			lore.add(ChatColor.DARK_GRAY + "Click to change");
			if (line != null) {
				lore.add(ChatColor.DARK_GRAY + "Shift + right-click to clear");
			}
			button(FIRST_SLOT + i, line == null ? Material.BOOK : Material.WRITABLE_BOOK, ChatColor.YELLOW + Text.pretty(key), lore);
		}
		backButton();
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
		int i = slot - FIRST_SLOT;
		if (i < 0 || i >= QuestDraft.DIALOGUE_KEYS.length) {
			return;
		}
		String key = QuestDraft.DIALOGUE_KEYS[i];
		if (click == ClickType.SHIFT_RIGHT) {
			d.dialogue.remove(key);
			draw();
			return;
		}
		editor.prompt(player, "Type the '" + Text.pretty(key) + "' line. " + EXPLANATIONS[i], text -> {
			d.dialogue.put(key, text);
			return null;
		}, reopen());
	}
}
