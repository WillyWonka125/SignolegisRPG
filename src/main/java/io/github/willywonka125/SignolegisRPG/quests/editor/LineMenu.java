package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import io.github.willywonka125.SignolegisRPG.quests.FlagTest;
import io.github.willywonka125.SignolegisRPG.quests.generated.OtherNpcSpec;
import io.github.willywonka125.SignolegisRPG.util.Text;

/** One line of a conversation: what's said, who says it, when, and (on the last line) the player's choices. */
class LineMenu extends EditorMenu {

	private static final int TEXT = 11, SPEAKER = 13, CONDITION = 15, FIRST_CHOICE = 27, ADD_CHOICE = 40;
	private static final int MAX_CHOICES = 9;

	private final QuestDraft.Entry entry;
	private final int index;
	private final Runnable back;

	LineMenu(QuestEditor editor, Player player, QuestDraft.Entry entry, int index, Runnable back) {
		super(editor, player, 54, "Line " + (index + 1));
		this.entry = entry;
		this.index = index;
		this.back = back;
	}

	private Map<String, Object> line() {
		List<Object> lines = ConversationMenu.lines(entry);
		return index < lines.size() ? ConversationMenu.map(lines.get(index)) : null;
	}

	private boolean last() {
		return index == ConversationMenu.lines(entry).size() - 1;
	}

	@Override
	protected void draw() {
		Map<String, Object> line = line();
		if (draft() == null || line == null) {
			return;
		}
		inv.clear();
		List<String> textLore = new ArrayList<>(wrapped(Text.color(String.valueOf(line.get("text")))));
		textLore.add("");
		textLore.add(ChatColor.DARK_GRAY + "Click to retype");
		button(TEXT, Material.WRITABLE_BOOK, ChatColor.YELLOW + "What's said", textLore);
		button(SPEAKER, Material.PLAYER_HEAD, ChatColor.YELLOW + "Who says it",
				ChatColor.WHITE + ConversationMenu.speaker(line.get("speaker")), ChatColor.DARK_GRAY + "Click to pick");
		button(CONDITION, Material.COMPARATOR, ChatColor.YELLOW + "Only if " + ChatColor.DARK_GRAY + "(optional)",
				ChatColor.WHITE + (line.get("if") == null ? "Always" : String.valueOf(line.get("if"))),
				ChatColor.GRAY + "Flags set by earlier choices:", ChatColor.GRAY + "paid, !paid, path=fight",
				ChatColor.DARK_GRAY + "Click to type; type - for always");
		List<Object> choices = ConversationMenu.choices(ConversationMenu.lines(entry).get(index));
		for (int i = 0; i < choices.size() && i < MAX_CHOICES; i++) {
			Map<String, Object> c = ConversationMenu.map(choices.get(i));
			List<String> lore = new ArrayList<>(wrapped(Text.color(String.valueOf(c.get("text")))));
			lore.addAll(ChoiceMenu.effects(c));
			lore.add("");
			lore.add(ChatColor.DARK_GRAY + "Left-click to edit");
			lore.add(deleteHint(FIRST_CHOICE + i));
			button(FIRST_CHOICE + i, Material.OAK_SIGN, ChatColor.AQUA + "Choice " + (i + 1), lore);
		}
		if (last() && choices.size() < MAX_CHOICES) {
			button(ADD_CHOICE, Material.LIME_DYE, ChatColor.GREEN + "Add a choice",
					ChatColor.GRAY + "Something the player can answer.", ChatColor.GRAY + "Choices end the conversation.");
		} else if (!last()) {
			button(ADD_CHOICE, Material.BARRIER, ChatColor.GRAY + "Choices go on the last line");
		}
		backButton();
	}

	private void set(String key, Object value) {
		Map<String, Object> line = line();
		if (line == null) {
			return;
		}
		if (value == null) {
			line.remove(key);
		} else {
			line.put(key, value);
		}
		ConversationMenu.setLine(entry, index, line);
	}

	@Override
	public void handleClick(HumanEntity who, int slot, ClickType click) {
		if (draft() == null || line() == null) {
			return;
		}
		if (slot == BACK_SLOT) {
			back.run();
		} else if (slot == TEXT) {
			editor.prompt(player, "Type the line. Placeholders like {player} work.", text -> {
				set("text", text);
				return null;
			}, reopen());
		} else if (slot == CONDITION) {
			editor.prompt(player, "Type the flags needed (e.g. paid or !paid or path=fight), or - for always.",
					text -> condition(text, v -> set("if", v)), reopen());
		} else if (slot == SPEAKER) {
			pickSpeaker();
		} else if (slot == ADD_CHOICE && last()) {
			editor.prompt(player, "Type what the player can say.", text -> {
				Map<String, Object> line = line();
				List<Object> lines = ConversationMenu.lines(entry);
				List<Object> choices = ConversationMenu.choices(lines.get(index));
				choices.add(new java.util.LinkedHashMap<>(Map.of("text", text)));
				line.put("choices", choices);
				ConversationMenu.setLine(entry, index, line);
				return null;
			}, reopen());
		} else if (slot >= FIRST_CHOICE && slot < FIRST_CHOICE + MAX_CHOICES) {
			List<Object> choices = ConversationMenu.choices(ConversationMenu.lines(entry).get(index));
			int n = slot - FIRST_CHOICE;
			if (n >= choices.size()) {
				return;
			}
			if (click == ClickType.SHIFT_RIGHT) {
				if (confirmClick(slot)) {
					choices.remove(n);
					set("choices", choices.isEmpty() ? null : choices);
				}
				draw();
			} else {
				new ChoiceMenu(editor, player, entry, index, n, this::show).show();
			}
		}
	}

	/** Checks a typed condition and stores it ("-" removes it). @return What's wrong with it, or null. */
	static String condition(String text, java.util.function.Consumer<String> store) {
		if (text.equals("-")) {
			store.accept(null);
			return null;
		}
		try {
			FlagTest.parse(text);
		} catch (IllegalArgumentException ex) {
			return ex.getMessage();
		}
		store.accept(text);
		return null;
	}

	private void pickSpeaker() {
		QuestDraft d = draft();
		List<String> options = new ArrayList<>(List.of("The objective's NPC", "Player"));
		List<String> values = new ArrayList<>();
		values.add(null);
		values.add("player");
		if (d.isTemplate()) {
			options.add("Quest giver");
			values.add("{giver.npc}");
			for (String name : PlacesMenu.names(d, "people")) {
				options.add(name);
				values.add("{" + name + ".npc}");
			}
			for (int n : PlacesMenu.otherNpcs(d)) {
				options.add(OtherNpcSpec.prefix(n));
				values.add("{" + OtherNpcSpec.prefix(n) + ".npc}");
			}
		} else {
			options.add("An NPC (you'll point at it)");
		}
		options.add("A name you type");
		new OptionPickerMenu(editor, player, "Who says it?", options, o -> null, false, List::of, picked -> {
			int i = options.indexOf(picked.get(0));
			if (i < values.size()) {
				set("speaker", values.get(i));
			}
		}, () -> {
			// The two options that need more input are handled after the picker closes.
			show();
		}, 0) {
			@Override
			public void handleClick(HumanEntity who, int slot, ClickType click) {
				String name = slot >= 0 && slot < options.size() ? options.get(slot) : "";
				if (name.equals("A name you type")) {
					editor.prompt(player, "Type the speaker's name.", text -> {
						set("speaker", text);
						return null;
					}, LineMenu.this.reopen());
				} else if (name.startsWith("An NPC (")) {
					editor.pickNpc(player, "Who says it?", npc -> set("speaker", npc.getId()), LineMenu.this.reopen());
				} else {
					super.handleClick(who, slot, click);
				}
			}
		}.show();
	}
}
