package io.github.willywonka125.SignolegisRPG.quests;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

class WrapColorsTest {

	@Test
	void everyLineKeepsTheColor() {
		assertEquals(List.of("§5A grave", "§5robber §lstole", "§5§lit"),
				QuestMenuItems.wrap("§5A grave robber §lstole it", 12));
	}
}
