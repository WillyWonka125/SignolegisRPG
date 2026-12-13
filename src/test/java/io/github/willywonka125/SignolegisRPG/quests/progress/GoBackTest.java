package io.github.willywonka125.SignolegisRPG.quests.progress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Map;

import org.junit.jupiter.api.Test;

class GoBackTest {

	@Test
	void goingBackUndoesTheChoice() {
		ActiveQuest aq = new ActiveQuest("q", 0, -1);
		aq.setFlag("met", "yes");
		aq.setProgress("kill", 3);
		aq.markChoice("talk");
		aq.setFlag("path", "bribe");
		aq.advanceStage(1);
		aq.setStep(2);
		aq.goBack(2);
		assertEquals(0, aq.getStage());
		assertEquals(1, aq.getStep());
		assertEquals(Map.of("met", "yes"), aq.getFlags());
		assertEquals(Map.of("kill", 3), aq.getAllProgress());
		assertNull(aq.getChoicePoint());
	}
}
