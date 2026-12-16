package io.github.willywonka125.SignolegisRPG.progress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class ProgressTest {

	@Test
	void theBundledStoryLoads() throws Exception {
		YamlConfiguration yml = new YamlConfiguration();
		yml.load(new File("src/main/resources/story.yml"));
		assertEquals(3, Story.parse(yml).size());
	}

	@Test
	void collectionTiers() {
		assertEquals(0, Collections.tier(49, Collections.GATHER_TIERS));
		assertEquals(1, Collections.tier(50, Collections.GATHER_TIERS));
		assertEquals(5, Collections.tier(999_999, Collections.GATHER_TIERS));
	}

	@Test
	void dungeonPayouts() {
		assertEquals(600, Dungeons.payout(300, true, 9, 5));
		assertEquals(300, Dungeons.payout(300, false, 4, 5));
		assertEquals(75, Dungeons.payout(300, false, 5, 5));
	}

	@Test
	void dungeonRoomsLineUp() {
		assertEquals(0, Dungeons.roomStart(0));
		assertEquals(11, Dungeons.roomStart(1));
		assertEquals(68, Dungeons.roomStart(4));
	}

	@Test
	void dungeonTierComesFromTheMap() {
		assertEquals("1", Dungeons.tierFor(0).key());
		assertEquals("3", Dungeons.tierFor(3).key());
		assertEquals("5", Dungeons.tierFor(9).key());
	}

	@Test
	void accessorySlotsGrowWithLevel() {
		assertEquals(3, Accessories.slots(1));
		assertEquals(4, Accessories.slots(40));
		assertEquals(5, Accessories.slots(90));
	}

	@Test
	void perkMilestones() {
		assertEquals(0, Perks.stepOf(25));
		assertEquals(3, Perks.stepOf(100));
		assertEquals(-1, Perks.stepOf(30));
	}

	@Test
	void eventPayNeedsARealShare() {
		assertFalse(Events.helped(4, 100));
		assertTrue(Events.helped(5, 100));
		assertEquals(500, Events.payout(3, 500, 1500));
		assertEquals(150, Events.payout(10, 500, 1500));
	}

	@Test
	void bountyPayGrowsWithLevel() {
		assertEquals(280, Bounties.reward(10));
		assertEquals(1000, Bounties.reward(100));
	}

	@Test
	void compassDirections() {
		assertEquals("north", Story.compass(0, -10));
		assertEquals("east", Story.compass(10, 0));
		assertEquals("southwest", Story.compass(-10, 10));
	}

	@Test
	void dungeonXpDropsAfterTheDaysFullRuns() {
		assertEquals(300, Dungeons.xpFor(900, 0, 5));
		assertEquals(75, Dungeons.xpFor(900, 5, 5));
	}

	@Test
	void reputationRanks() {
		assertEquals(0, Reputation.rank(99));
		assertEquals(1, Reputation.rank(100));
		assertEquals(4, Reputation.rank(999_999));
	}
}
