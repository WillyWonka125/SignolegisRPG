package io.github.willywonka125.SignolegisRPG.quests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;

import org.bukkit.ChatColor;
import org.junit.jupiter.api.Test;

import io.github.willywonka125.SignolegisRPG.progression.Rarity;

class GearDataTest {

	private static final List<String> SAVED = List.of(
			ChatColor.DARK_AQUA + "Level 12" + ChatColor.DARK_GRAY + " / 30" + ChatColor.DARK_GRAY + " · " + Rarity.RARE.display(),
			ChatColor.RED + "⚠ Level 12 gear: you're level 3",
			ChatColor.RED + "Stats at 60% (−40%)",
			ChatColor.GRAY + "Forged in the north.");

	@Test
	void readsAnOldSavedItemAndKeepsOnlyItsOwnLore() {
		assertEquals(new GearData(12, 0, Rarity.RARE, Rarity.RARE, 0), GearData.read(Map.of(), SAVED, 40));
		assertEquals(List.of(ChatColor.GRAY + "Forged in the north."), GearData.ownLore(SAVED));
		assertNull(GearData.ownLore(SAVED.subList(0, 3)));
	}

	@Test
	void savedKeysWin() {
		assertEquals(new GearData(5, 0, Rarity.EPIC, Rarity.EPIC, 0), GearData.read(Map.of("gear_level", 5, "rarity", "epic"), SAVED, 40));
		assertNull(GearData.read(Map.of(), List.of("just lore"), 40));
	}

	@Test
	void followsTheQuestLevelAndRollsInTheRange() {
		Map<String, Object> item = Map.of("gear_level", 15, "gear_match", 2, "gear_spread", 3, "rarity", "common", "rarity_max", "rare");
		GearData data = GearData.read(item, null, 40);
		assertEquals(new GearData(42, 3, Rarity.COMMON, Rarity.RARE, 0), data);
		assertEquals(Rarity.COMMON, data.pickRarity(0));
		assertEquals(Rarity.RARE, data.pickRarity(0.999));
		assertEquals("Level: quest level +2 ±3, Common to Rare", GearData.describe(item));
	}
}
