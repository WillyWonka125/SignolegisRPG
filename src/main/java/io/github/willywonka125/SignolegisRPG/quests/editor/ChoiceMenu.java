package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import io.github.willywonka125.SignolegisRPG.util.Text;

/** One thing the player can answer at the end of a conversation, and what it does. */
class ChoiceMenu extends EditorMenu {

	private static final int TEXT = 11, REPLY = 13, CONDITION = 15, FLAGS = 29, GOTO = 31, FAIL = 33;

	private final QuestDraft.Entry entry;
	private final int line;
	private final int index;
	private final Runnable back;

	ChoiceMenu(QuestEditor editor, Player player, QuestDraft.Entry entry, int line, int index, Runnable back) {
		super(editor, player, 54, "Choice " + (index + 1));
		this.entry = entry;
		this.line = line;
		this.index = index;
		this.back = back;
	}

	/** @return Tooltip lines saying what picking a choice does. */
	static List<String> effects(Map<String, Object> choice) {
		List<String> out = new ArrayList<>();
		if (choice.get("reply") != null) {
			out.add(ChatColor.GRAY + "Then has a reply");
		}
		if (choice.get("set") != null) {
			out.add(ChatColor.GRAY + "Remembers: " + flags(choice.get("set")));
		}
		if (choice.get("goto") != null) {
			out.add(ChatColor.GRAY + "Goes to stage " + choice.get("goto"));
		}
		if (choice.get("fail") != null) {
			out.add(ChatColor.RED + "Ends the quest (failed)");
		}
		if (choice.get("if") != null) {
			out.add(ChatColor.GRAY + "Only if: " + choice.get("if"));
		}
		return out;
	}

	private static String flags(Object set) {
		return set instanceof List<?> list ? String.join(", ", list.stream().map(String::valueOf).toList()) : String.valueOf(set);
	}

	private Map<String, Object> choice() {
		List<Object> lines = ConversationMenu.lines(entry);
		if (line >= lines.size()) {
			return null;
		}
		List<Object> choices = ConversationMenu.choices(lines.get(line));
		return index < choices.size() ? ConversationMenu.map(choices.get(index)) : null;
	}

	private void set(String key, Object value) {
		Map<String, Object> choice = choice();
		if (choice == null) {
			return;
		}
		if (value == null) {
			choice.remove(key);
		} else {
			choice.put(key, value);
		}
		List<Object> lines = ConversationMenu.lines(entry);
		Map<String, Object> l = ConversationMenu.map(lines.get(line));
		List<Object> choices = ConversationMenu.choices(lines.get(line));
		choices.set(index, choice);
		l.put("choices", choices);
		ConversationMenu.setLine(entry, line, l);
	}

	private void show(int slot, Material icon, String name, Object value, String unset, String help) {
		List<String> lore = new ArrayList<>(value == null ? List.of(ChatColor.DARK_GRAY + unset)
				: wrapped(Text.color(String.valueOf(value))));
		lore.add("");
		lore.addAll(wrapped(ChatColor.GRAY + help));
		lore.add(ChatColor.DARK_GRAY + "Click to change");
		button(slot, icon, ChatColor.YELLOW + name, lore);
	}

	@Override
	protected void draw() {
		Map<String, Object> c = choice();
		if (draft() == null || c == null) {
			return;
		}
		inv.clear();
		show(TEXT, Material.OAK_SIGN, "What the player says", c.get("text"), "", "The option they click.");
		show(REPLY, Material.WRITABLE_BOOK, "NPC's reply", c.get("reply"), "(none)", "Type - to remove.");
		show(CONDITION, Material.COMPARATOR, "Only offered if", c.get("if"), "Always", "Flags, e.g. paid or !paid. Type - for always.");
		show(FLAGS, Material.NAME_TAG, "Remember (set flags)", c.get("set") == null ? null : flags(c.get("set")), "Nothing",
				"e.g. path=fight, paid. Type - to remove.");
		show(GOTO, Material.ENDER_PEARL, "Go to stage", c.get("goto"), "The next stage as usual", "Where the quest goes after this stage.");
		show(FAIL, Material.TNT, "Fail the quest", c.get("fail"), "No", "The message shown. Type - to remove.");
		backButton();
	}

	@Override
	public void handleClick(HumanEntity who, int slot, ClickType click) {
		if (draft() == null || choice() == null) {
			return;
		}
		if (slot == BACK_SLOT) {
			back.run();
		} else if (slot == TEXT) {
			editor.prompt(player, "Type what the player says.", text -> {
				set("text", text);
				return null;
			}, reopen());
		} else if (slot == REPLY) {
			editor.prompt(player, "Type the NPC's reply, or - for none.", text -> {
				set("reply", text.equals("-") ? null : text);
				return null;
			}, reopen());
		} else if (slot == CONDITION) {
			editor.prompt(player, "Type the flags needed (e.g. paid or !paid), or - for always.",
					text -> LineMenu.condition(text, v -> set("if", v)), reopen());
		} else if (slot == FLAGS) {
			editor.prompt(player, "Type the flags to set, e.g. path=fight, paid - or - for none.", this::setFlags, reopen());
		} else if (slot == FAIL) {
			editor.prompt(player, "Type the message for failing the quest, or - to not fail it.", text -> {
				set("fail", text.equals("-") ? null : text);
				if (!text.equals("-")) {
					set("goto", null); // a choice can't do both
				}
				return null;
			}, reopen());
		} else if (slot == GOTO) {
			pickStage();
		}
	}

	private String setFlags(String text) {
		if (text.equals("-")) {
			set("set", null);
			return null;
		}
		List<String> flags = new ArrayList<>();
		for (String part : text.split(",")) {
			String flag = part.trim();
			String key = flag.contains("=") ? flag.substring(0, flag.indexOf('=')).trim() : flag;
			if (!key.matches("[a-z0-9_]+")) {
				return "Flag names use a-z, 0-9 and _ ('" + key + "').";
			}
			flags.add(flag);
		}
		set("set", flags.size() == 1 ? flags.get(0) : flags);
		return null;
	}

	private void pickStage() {
		QuestDraft d = draft();
		List<String> options = new ArrayList<>(List.of("The next stage as usual"));
		for (int i = 0; i < d.stages.size(); i++) {
			options.add("Stage " + (i + 1) + ": " + d.stages.get(i).description);
		}
		new OptionPickerMenu(editor, player, "Go to which stage?", options, o -> null, false, List::of, picked -> {
			int i = options.indexOf(picked.get(0)) - 1;
			if (i < 0) {
				set("goto", null);
				return;
			}
			set("goto", stageId(d, i));
			set("fail", null);
		}, this::show, 0).show();
	}

	/** @return The stage's id, giving it one if it has none. */
	private static String stageId(QuestDraft d, int index) {
		Object id = d.stages.get(index).extra.get("id");
		if (id != null) {
			return String.valueOf(id);
		}
		Set<String> used = new HashSet<>();
		d.stages.forEach(s -> used.add(String.valueOf(s.extra.get("id"))));
		int n = index + 1;
		while (used.contains("stage_" + n)) {
			n++;
		}
		d.stages.get(index).extra.put("id", "stage_" + n);
		return "stage_" + n;
	}
}
