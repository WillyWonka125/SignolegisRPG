package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * The conversation of a TALK or DELIVER objective (its "conversation" setting): the list of lines. The format
 * is described on {@link io.github.willywonka125.SignolegisRPG.quests.Conversation}. A line is plain text or a
 * map; lines that aren't touched stay exactly as the file had them.
 */
class ConversationMenu extends EditorMenu {

	private static final int LINES = 45;
	static final String KEY = "conversation";

	private final QuestDraft.Entry entry;
	private final Runnable back;

	ConversationMenu(QuestEditor editor, Player player, QuestDraft.Entry entry, Runnable back) {
		super(editor, player, 54, "Conversation");
		this.entry = entry;
		this.back = back;
	}

	/** @return A copy of the lines; save them with {@link #save}. */
	static List<Object> lines(QuestDraft.Entry entry) {
		return entry.values.get(KEY) instanceof List<?> list ? new ArrayList<>(list) : new ArrayList<>();
	}

	static void save(QuestDraft.Entry entry, List<Object> lines) {
		if (lines.isEmpty()) {
			entry.values.remove(KEY);
		} else {
			entry.values.put(KEY, lines);
		}
	}

	/** @return A copy of a line or choice as a map. */
	static Map<String, Object> map(Object item) {
		Map<String, Object> out = new LinkedHashMap<>();
		if (item instanceof Map<?, ?> m) {
			m.forEach((k, v) -> out.put(String.valueOf(k), v));
		} else if (item != null) {
			out.put("text", item);
		}
		return out;
	}

	@SuppressWarnings("unchecked")
	static List<Object> choices(Object line) {
		return line instanceof Map<?, ?> m && m.get("choices") instanceof List<?> list ? new ArrayList<>((List<Object>) list)
				: new ArrayList<>();
	}

	/** Stores a changed line; one with only text goes back to plain text. */
	static void setLine(QuestDraft.Entry entry, int index, Map<String, Object> line) {
		List<Object> lines = lines(entry);
		if (index < lines.size()) {
			lines.set(index, line.size() == 1 && line.containsKey("text") ? line.get("text") : line);
			save(entry, lines);
		}
	}

	/** @return e.g. "Player", "The NPC", "smuggler" or "NPC #14". */
	static String speaker(Object value) {
		if (value == null) {
			return "The NPC";
		}
		String s = String.valueOf(value);
		if (s.equalsIgnoreCase("player")) {
			return "Player";
		}
		if (s.equals("{giver.npc}")) {
			return "Quest giver";
		}
		if (s.matches("\\{[a-z]+[0-9]?\\.npc}")) {
			return s.substring(1, s.indexOf('.'));
		}
		return s.matches("\\d+") ? "NPC #" + s : s;
	}

	/** @return The whole conversation, shortened, for a tooltip. */
	static List<String> preview(QuestDraft.Entry entry) {
		List<String> out = new ArrayList<>();
		for (Object item : lines(entry)) {
			Map<String, Object> line = map(item);
			out.add(ChatColor.GOLD + speaker(line.get("speaker")) + ": " + ChatColor.WHITE + shorten(line.get("text")));
			for (Object choice : choices(item)) {
				out.add(ChatColor.AQUA + "  ▸ " + shorten(map(choice).get("text")));
			}
		}
		if (out.size() > 14) {
			int more = out.size() - 13;
			out = new ArrayList<>(out.subList(0, 13));
			out.add(ChatColor.GRAY + "... and " + more + " more");
		}
		return out;
	}

	private static String shorten(Object text) {
		String s = String.valueOf(text);
		return Text.color(s.length() > 40 ? s.substring(0, 38) + "..." : s);
	}

	@Override
	protected void draw() {
		if (draft() == null) {
			return;
		}
		inv.clear();
		List<Object> lines = lines(entry);
		for (int i = 0; i < LINES && i < lines.size(); i++) {
			Map<String, Object> line = map(lines.get(i));
			List<String> lore = new ArrayList<>(wrapped(Text.color(String.valueOf(line.get("text")))));
			if (line.get("if") != null) {
				lore.add(ChatColor.GRAY + "Only if: " + line.get("if"));
			}
			for (Object choice : choices(lines.get(i))) {
				lore.add(ChatColor.AQUA + "▸ " + shorten(map(choice).get("text")));
			}
			lore.add("");
			lore.add(ChatColor.DARK_GRAY + "Left-click to edit");
			if (i > 0 && choices(lines.get(i)).isEmpty()) {
				lore.add(ChatColor.DARK_GRAY + "Shift + left-click to move earlier");
			}
			lore.add(deleteHint(i));
			button(i, "player".equalsIgnoreCase(String.valueOf(line.get("speaker"))) ? Material.PAPER : Material.WRITABLE_BOOK,
					ChatColor.YELLOW + String.valueOf(i + 1) + ". " + speaker(line.get("speaker")), lore);
		}
		if (lines.size() < LINES) {
			button(ADD_SLOT, Material.LIME_DYE, ChatColor.GREEN + "Add a line", ChatColor.GRAY + "You'll type what's said.",
					ChatColor.GRAY + "Choices are added on the last line.");
		}
		backButton();
	}

	@Override
	public void handleClick(HumanEntity who, int slot, ClickType click) {
		if (draft() == null) {
			return;
		}
		List<Object> lines = lines(entry);
		if (slot == BACK_SLOT) {
			back.run();
		} else if (slot == ADD_SLOT && lines.size() < LINES) {
			editor.prompt(player, "Type the line. Placeholders like {player} work.", text -> {
				List<Object> now = lines(entry);
				// A line with choices stays last: the new one goes before it.
				boolean choicesLast = !now.isEmpty() && !choices(now.get(now.size() - 1)).isEmpty();
				now.add(choicesLast ? now.size() - 1 : now.size(), text);
				save(entry, now);
				return null;
			}, reopen());
		} else if (slot < lines.size() && slot < LINES) {
			if (click == ClickType.SHIFT_RIGHT) {
				if (confirmClick(slot)) {
					lines.remove(slot);
					save(entry, lines);
				}
				draw();
			} else if (click == ClickType.SHIFT_LEFT) {
				if (slot > 0 && choices(lines.get(slot)).isEmpty()) {
					java.util.Collections.swap(lines, slot, slot - 1);
					save(entry, lines);
					draw();
				}
			} else {
				new LineMenu(editor, player, entry, slot, this::show).show();
			}
		}
	}
}
