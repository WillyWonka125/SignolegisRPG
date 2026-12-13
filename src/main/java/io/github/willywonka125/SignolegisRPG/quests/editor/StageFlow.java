package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Where each stage of a quest being edited leads: its "When done, go to" setting (next / end), the next stage in
 * line, and dialogue choices (goto). Used to show the flow and to warn about mistakes.
 */
final class StageFlow {

	/** A dialogue choice that leads away: to a stage index, or to failing the quest (-1). */
	record Jump(String choice, int to) {
	}

	private final List<QuestDraft.StageDraft> stages;
	private final Map<String, Integer> byId = new HashMap<>();

	StageFlow(List<QuestDraft.StageDraft> stages) {
		this.stages = stages;
		for (int i = 0; i < stages.size(); i++) {
			Object id = stages.get(i).extra.get("id");
			if (id != null) {
				byId.put(String.valueOf(id), i);
			}
		}
	}

	/** @return The stage index "next" names, or -1 if it isn't set (or names no stage). */
	int explicitNext(int i) {
		Object next = stages.get(i).extra.get("next");
		return next == null ? -1 : byId.getOrDefault(String.valueOf(next), -1);
	}

	private boolean ends(int i) {
		return Boolean.TRUE.equals(stages.get(i).extra.get("end"));
	}

	/** @return Where the stage goes when no choice says otherwise; the number of stages = the quest is complete. */
	int after(int i) {
		int next = explicitNext(i);
		return next >= 0 ? next : ends(i) ? stages.size() : i + 1;
	}

	/** @return e.g. "Stage 3 (next in line)" or "End of quest". */
	String describeAfter(int i) {
		int to = after(i);
		if (to >= stages.size()) {
			return "End of quest" + (explicitNext(i) < 0 && !ends(i) ? " (last stage)" : "");
		}
		return "Stage " + (to + 1) + (explicitNext(i) < 0 ? " (next in line)" : "");
	}

	/** The choices of one stage's conversations, a list per line that has any. */
	private List<List<Map<?, ?>>> choiceLines(int i) {
		List<List<Map<?, ?>>> out = new ArrayList<>();
		for (QuestDraft.Entry e : stages.get(i).objectives.values()) {
			collect(e.values.get("conversation"), out);
		}
		return out;
	}

	private static void collect(Object value, List<List<Map<?, ?>>> out) {
		if (value instanceof List<?> list) {
			list.forEach(v -> collect(v, out));
		} else if (value instanceof Map<?, ?> m) {
			if (m.get("choices") instanceof List<?> choices) {
				List<Map<?, ?>> line = new ArrayList<>();
				choices.forEach(c -> {
					if (c instanceof Map<?, ?> choice) {
						line.add(choice);
					}
				});
				out.add(line);
			}
			m.values().forEach(v -> collect(v, out));
		}
	}

	/** @return The choices in this stage that go to another stage or fail the quest. */
	List<Jump> jumps(int i) {
		List<Jump> out = new ArrayList<>();
		for (List<Map<?, ?>> line : choiceLines(i)) {
			for (Map<?, ?> c : line) {
				Integer to = c.get("goto") == null ? null : byId.get(String.valueOf(c.get("goto")));
				if (to != null || c.get("fail") != null) {
					out.add(new Jump(String.valueOf(c.get("text")), to != null ? to : -1));
				}
			}
		}
		return out;
	}

	/** @return true if some line of choices makes every answer leave (so the stage never just carries on). */
	private boolean alwaysJumps(int i) {
		return choiceLines(i).stream().anyMatch(line -> !line.isEmpty()
				&& line.stream().allMatch(c -> c.get("goto") != null || c.get("fail") != null));
	}

	/** @return Warnings by stage index. */
	Map<Integer, List<String>> warnings() {
		int n = stages.size();
		Map<Integer, List<String>> out = new HashMap<>();
		List<Set<Integer>> edges = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			Set<Integer> to = new LinkedHashSet<>();
			to.add(after(i));
			jumps(i).forEach(j -> {
				if (j.to() >= 0) {
					to.add(j.to());
				}
			});
			edges.add(to);
		}
		boolean[] reached = new boolean[n + 1];
		List<Integer> queue = new ArrayList<>(List.of(0));
		reached[0] = true;
		for (int q = 0; q < queue.size(); q++) {
			int at = queue.get(q);
			if (at < n) {
				for (int t : edges.get(at)) {
					if (!reached[t]) {
						reached[t] = true;
						queue.add(t);
					}
				}
			}
		}
		boolean[] canEnd = new boolean[n + 1];
		canEnd[n] = true;
		for (boolean changed = true; changed; ) {
			changed = false;
			for (int i = 0; i < n; i++) {
				if (!canEnd[i] && edges.get(i).stream().anyMatch(t -> canEnd[t])) {
					canEnd[i] = changed = true;
				}
			}
		}
		for (int i = 0; i < n; i++) {
			if (!reached[i]) {
				warn(out, i, "Never reached: nothing leads here.");
			} else if (!canEnd[i]) {
				warn(out, i, "Loops with no way to the end.");
			}
		}
		// A branch that carries on, by default, into the start of another branch of the same choice.
		for (int s = 0; s < n; s++) {
			Set<Integer> starts = new LinkedHashSet<>();
			for (List<Map<?, ?>> line : choiceLines(s)) {
				for (Map<?, ?> c : line) {
					if (c.get("goto") != null && byId.containsKey(String.valueOf(c.get("goto")))) {
						starts.add(byId.get(String.valueOf(c.get("goto"))));
					} else if (c.get("fail") == null) {
						starts.add(after(s));
					}
				}
			}
			for (int start : starts) {
				for (int j = start; j + 1 < n && explicitNext(j) < 0 && !ends(j) && !alwaysJumps(j); j++) {
					if (starts.contains(j + 1)) {
						warn(out, j, "Runs on into stage " + (j + 2) + ", where another choice goes.");
						warn(out, j, "If that's not meant, set \"When done, go to\".");
						break;
					}
				}
			}
		}
		return out;
	}

	private static void warn(Map<Integer, List<String>> out, int stage, String text) {
		List<String> list = out.computeIfAbsent(stage, k -> new ArrayList<>());
		if (!list.contains(text)) {
			list.add(text);
		}
	}

	/** Removes every "next" and choice "goto" naming this stage id (it was deleted). @return How many. */
	static int forget(List<QuestDraft.StageDraft> stages, String id) {
		int removed = 0;
		for (QuestDraft.StageDraft stage : stages) {
			if (id.equals(String.valueOf(stage.extra.get("next")))) {
				stage.extra.remove("next");
				removed++;
			}
			for (QuestDraft.Entry e : stage.objectives.values()) {
				removed += forgetGoto(e.values.get("conversation"), id);
			}
		}
		return removed;
	}

	private static int forgetGoto(Object value, String id) {
		int removed = 0;
		if (value instanceof List<?> list) {
			for (Object v : list) {
				removed += forgetGoto(v, id);
			}
		} else if (value instanceof Map<?, ?> m) {
			if (id.equals(String.valueOf(m.get("goto")))) {
				m.remove("goto");
				removed++;
			}
			for (Object v : m.values()) {
				removed += forgetGoto(v, id);
			}
		}
		return removed;
	}
}
