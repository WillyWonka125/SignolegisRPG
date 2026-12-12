package io.github.willywonka125.SignolegisRPG.progression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LevelRewardsTest {

	@Test
	void amountGrowsWithLevel() {
		assertEquals(40, LevelRewards.amount(20, 10, 2));
		assertEquals(120, LevelRewards.amount(20, 10, 10));
		assertEquals(0, LevelRewards.amount(-100, 10, 2));
	}

	@Test
	void everyNthLevelIsAMilestone() {
		assertTrue(LevelRewards.isMilestone(5, 5));
		assertTrue(LevelRewards.isMilestone(10, 5));
		assertFalse(LevelRewards.isMilestone(6, 5));
		assertFalse(LevelRewards.isMilestone(5, 0));
	}
}
