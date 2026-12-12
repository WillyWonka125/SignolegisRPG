package io.github.willywonka125.SignolegisRPG.quests;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A conversation on a TALK or DELIVER objective: lines shown one at a time in chat (the player clicks [Next] or
 * right-clicks the NPC again), optionally ending in choices. The objective counts once the conversation ends.
 * <pre>
 * conversation:
 *   - "A letter? From old Bram?"                         # said by the objective's NPC
 *   - { speaker: player, text: "He says you owe him." }  # speaker: player, an NPC id, or any name
 *   - text: "Owe him! Hah. So what'll it be?"
 *     if: "!paid_before"                                 # optional: only shown if the flags pass
 *     choices:
 *       - { text: "Then I'll take it by force.", reply: "Step outside, then.", set: path=fight, goto: duel }
 *       - { text: "I'll pay what he owes.", set: path=pay, goto: payment }
 *       - { text: "Never mind.", fail: "You left without the sword." }
 * </pre>
 * Choices: text (what the player says), and optionally reply (the NPC's answer), set (flag=value, or a list),
 * goto (stage id to go to when this stage is done), fail (ends the quest, not completed, with this message),
 * if (only offered if the flags pass). Choices end the conversation, so they belong on its last line.
 */
public final class Conversation {

	/** Speaker value for lines the player says. */
	public static final String PLAYER = "player";

	/**
	 * @param speaker null = the objective's NPC; {@link #PLAYER}; an NPC id as text ("14"); or a name.
	 */
	public record Line(String speaker, String text, FlagTest condition, List<Choice> choices) {
	}

	public record Choice(String text, String reply, Map<String, String> set, String gotoStage, String fail, FlagTest condition) {
	}

	private final List<Line> lines;

	private Conversation(List<Line> lines) {
		this.lines = List.copyOf(lines);
	}

	public List<Line> getLines() {
		return lines;
	}

	/** @return Every choice in the conversation. */
	public List<Choice> getChoices() {
		List<Choice> all = new ArrayList<>();
		for (Line l : lines) {
			all.addAll(l.choices());
		}
		return all;
	}

	/** @return NPC ids named as speakers. */
	public List<Integer> getSpeakerNpcs() {
		List<Integer> ids = new ArrayList<>();
		for (Line l : lines) {
			if (l.speaker() != null && l.speaker().matches("\\d+")) {
				ids.add(Integer.parseInt(l.speaker()));
			}
		}
		return ids;
	}

	/**
	 * @param value The "conversation" setting: a list of lines.
	 * @throws IllegalArgumentException with a message for the server log.
	 */
	public static Conversation parse(Object value) {
		if (!(QuestRegister.toPlain(value) instanceof List<?> list) || list.isEmpty()) {
			throw new IllegalArgumentException("'conversation' must be a list of lines");
		}
		List<Line> lines = new ArrayList<>();
		for (int i = 0; i < list.size(); i++) {
			Object item = list.get(i);
			String where = "conversation line " + (i + 1);
			if (item instanceof String s) {
				lines.add(new Line(null, s, null, List.of()));
				continue;
			}
			if (!(item instanceof Map<?, ?> m)) {
				throw new IllegalArgumentException(where + " must be text or { text, speaker, choices }");
			}
			Object text = m.get("text");
			if (text == null) {
				throw new IllegalArgumentException(where + " has no text");
			}
			String speaker = m.get("speaker") == null ? null : String.valueOf(m.get("speaker")).trim();
			if (speaker != null && speaker.equalsIgnoreCase(PLAYER)) {
				speaker = PLAYER;
			}
			List<Choice> choices = new ArrayList<>();
			if (m.get("choices") != null) {
				if (!(m.get("choices") instanceof List<?> cl) || cl.isEmpty()) {
					throw new IllegalArgumentException(where + ": 'choices' must be a list");
				}
				if (i != list.size() - 1) {
					throw new IllegalArgumentException(where + ": choices end the conversation, so only the last line can have them");
				}
				for (int c = 0; c < cl.size(); c++) {
					choices.add(parseChoice(cl.get(c), where + ", choice " + (c + 1)));
				}
			}
			lines.add(new Line(speaker, String.valueOf(text), FlagTest.parse(str(m.get("if"))), List.copyOf(choices)));
		}
		return new Conversation(lines);
	}

	private static Choice parseChoice(Object item, String where) {
		if (!(item instanceof Map<?, ?> m) || m.get("text") == null) {
			throw new IllegalArgumentException(where + " must be { text: ..., ... }");
		}
		Map<String, String> set = new LinkedHashMap<>();
		Object s = m.get("set");
		List<?> sets = s == null ? List.of() : s instanceof List<?> l ? l : List.of(s);
		for (Object o : sets) {
			String entry = String.valueOf(o).trim();
			int eq = entry.indexOf('=');
			String key = eq > 0 ? entry.substring(0, eq).trim() : entry;
			String val = eq > 0 ? entry.substring(eq + 1).trim() : "true";
			FlagTest.checkKey(key, where);
			set.put(key, val);
		}
		String gotoStage = str(m.get("goto"));
		if (gotoStage != null && !QuestRegister.ID_PATTERN.matcher(gotoStage).matches()) {
			throw new IllegalArgumentException(where + ": goto '" + gotoStage + "' must be a stage id (a-z, 0-9, _)");
		}
		String fail = str(m.get("fail"));
		if (fail != null && gotoStage != null) {
			throw new IllegalArgumentException(where + ": a choice can't have both goto and fail");
		}
		return new Choice(String.valueOf(m.get("text")), str(m.get("reply")), Map.copyOf(set), gotoStage, fail,
				FlagTest.parse(str(m.get("if"))));
	}

	private static String str(Object o) {
		return o == null ? null : String.valueOf(o);
	}
}
