package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.bukkit.ChatColor;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import io.github.willywonka125.SignolegisRPG.quests.editor.EditorSchemas.EntryKind;
import io.github.willywonka125.SignolegisRPG.quests.editor.EditorSchemas.TypeInfo;

/** Pick the type of a new objective, reward or requirement. */
class TypePickerMenu extends EditorMenu {

	private final EntryKind kind;
	private final Consumer<QuestDraft.Entry> onCreate;
	private final Runnable back;
	private final List<TypeInfo> types;

	/**
	 * @param onCreate Adds the new entry to the draft and opens its editor.
	 * @param back Opens the menu to go back to.
	 */
	TypePickerMenu(QuestEditor editor, Player player, EntryKind kind, Consumer<QuestDraft.Entry> onCreate, Runnable back) {
		super(editor, player, 54, "New " + kind.label.toLowerCase() + ": pick a type");
		this.kind = kind;
		this.onCreate = onCreate;
		this.back = back;
		QuestDraft draft = editor.getDraft(player);
		boolean template = draft != null && draft.isTemplate();
		// Generated quests don't make players wait.
		this.types = EditorSchemas.types(kind).stream().filter(t -> !template || !t.type().equals("WAIT")).toList();
	}

	@Override
	protected void draw() {
		inv.clear();
		for (int i = 0; i < types.size(); i++) {
			TypeInfo info = types.get(i);
			List<String> lore = new ArrayList<>(wrapped(info.summary()));
			lore.add("");
			lore.add(ChatColor.DARK_GRAY + "Click to add");
			button(10 + i + (i / 7) * 2, info.icon(), ChatColor.GOLD + info.type(), lore);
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
			return;
		}
		for (int i = 0; i < types.size(); i++) {
			if (slot == 10 + i + (i / 7) * 2) {
				TypeInfo info = types.get(i);
				Map<String, Object> values = new LinkedHashMap<>();
				values.put("type", info.type());
				values.putAll(info.defaults());
				QuestDraft draft = editor.getDraft(player);
				if (draft != null && draft.isTemplate()) {
					// Templates start with the automatic choices.
					if (info.type().equals("XP")) {
						values.put("size", "auto");
					} else if (info.type().equals("LEVEL")) {
						values.put("level", "{zone.level}");
					}
				}
				onCreate.accept(new QuestDraft.Entry(values));
				return;
			}
		}
	}
}
