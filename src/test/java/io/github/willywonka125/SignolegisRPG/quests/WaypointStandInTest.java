package io.github.willywonka125.SignolegisRPG.quests;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import org.junit.jupiter.api.Test;

class WaypointStandInTest {

	@Test
	void farTargetsAreShownNearInTheSameDirection() {
		assertArrayEquals(new int[] { 24, 64, 0 }, QuestWaypoints.standIn(0.5, 64.5, 0.5, 1000, 64, 0, 24));
		assertArrayEquals(new int[] { 0, 64, -24 }, QuestWaypoints.standIn(0.5, 64.5, 0.5, 0, 64, -500, 24.5));
		assertArrayEquals(new int[] { 10, 64, 0 }, QuestWaypoints.standIn(0.5, 64.5, 0.5, 10, 64, 0, 24));
		assertArrayEquals(new int[] { 1000, 64, 0 }, QuestWaypoints.standIn(0.5, 64.5, 0.5, 1000, 64, 0, 0));
	}
}
