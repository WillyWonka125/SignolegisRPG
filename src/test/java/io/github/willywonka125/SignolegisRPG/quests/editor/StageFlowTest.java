package io.github.willywonka125.SignolegisRPG.quests.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class StageFlowTest {

	private static QuestDraft.StageDraft stage(String id) {
		QuestDraft.StageDraft s = new QuestDraft.StageDraft();
		s.extra.put("id", id);
		return s;
	}

	/** Stage 1 offers a choice between stages 2 and 3; 4 is the shared finish. */
	private static List<QuestDraft.StageDraft> forked() {
		List<QuestDraft.StageDraft> stages = List.of(stage("a"), stage("b"), stage("c"), stage("d"));
		List<Object> choices = new ArrayList<>(List.of(new LinkedHashMap<>(Map.of("text", "x", "goto", "b")),
				new LinkedHashMap<>(Map.of("text", "y", "goto", "c"))));
		stages.get(0).objectives.put("talk_1", new QuestDraft.Entry(new LinkedHashMap<>(Map.of("type", "TALK",
				"conversation", new ArrayList<>(List.of(new LinkedHashMap<>(Map.of("text", "?", "choices", choices))))))));
		return stages;
	}

	@Test
	void warnsWhenABranchRunsIntoTheOtherUntilItIsSentElsewhere() {
		List<QuestDraft.StageDraft> stages = forked();
		assertTrue(new StageFlow(stages).warnings().containsKey(1));
		stages.get(1).extra.put("next", "d");
		assertTrue(new StageFlow(stages).warnings().isEmpty());
		assertEquals("Stage 4", new StageFlow(stages).describeAfter(1));
	}

	@Test
	void findsUnreachableStagesAndForgetsDeletedOnes() {
		List<QuestDraft.StageDraft> stages = forked();
		stages.get(1).extra.put("end", true);
		stages.get(2).extra.put("end", true);
		assertTrue(new StageFlow(stages).warnings().containsKey(3));
		stages.get(1).extra.put("next", "d");
		assertEquals(2, StageFlow.forget(stages, "b") + StageFlow.forget(stages, "d"));
	}
}
