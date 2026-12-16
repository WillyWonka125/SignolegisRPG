package io.github.willywonka125.SignolegisRPG.progress;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
	void reputationRanks() {
		assertEquals(0, Reputation.rank(99));
		assertEquals(1, Reputation.rank(100));
		assertEquals(4, Reputation.rank(999_999));
	}
}
