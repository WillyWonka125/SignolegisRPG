package io.github.willywonka125.SignolegisRPG.quests.rewards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import io.github.willywonka125.SignolegisRPG.progression.Gear;

class GearThemesTest {

	private static final List<String> JOBS = List.of("innkeeper", "priest", "blacksmith", "merchant", "librarian", "steward",
			"guard", "watchman", "wizard", "farmer", "miller", "herder", "woodcutter", "miner", "gravedigger", "elder");
	private static final Set<String> UNTIERED = Set.of("BOW", "CROSSBOW", "MACE", "TRIDENT");

	@Test
	void everyJobHasItsOwnTheme() {
		for (String job : JOBS) {
			assertFalse(GearThemes.of(job) == GearThemes.GENERIC, job + " has no theme");
		}
		assertSame(GearThemes.GENERIC, GearThemes.of(null));
		assertSame(GearThemes.GENERIC, GearThemes.of("bard"));
	}

	/** Every piece of every job and slot becomes real gear at every material tier GearReward uses. */
	@Test
	void everyPieceIsRealGearAtEveryTier() {
		for (String job : JOBS) {
			GearThemes t = GearThemes.of(job);
			for (String slot : GearReward.SLOTS) {
				for (String piece : t.pieces(slot)) {
					if (UNTIERED.contains(piece)) {
						assertNotNull(Gear.kindOf(Material.valueOf(piece)), piece);
						continue;
					}
					boolean armor = piece.matches("HELMET|CHESTPLATE|LEGGINGS|BOOTS");
					for (String tier : armor ? List.of("CHAINMAIL", "IRON", "DIAMOND", "NETHERITE")
							: List.of("STONE", "GOLDEN", "IRON", "DIAMOND", "NETHERITE")) {
						Material m = Material.valueOf(tier + "_" + piece);
						assertNotNull(Gear.kindOf(m), job + " " + slot + ": " + m + " isn't gear");
					}
				}
			}
			assertFalse(t.plain().isEmpty() || t.good().isEmpty() || t.suffixes().isEmpty(), job + " needs names");
		}
	}

	@Test
	void farmersHandOutFarmThings() {
		assertTrue(GearThemes.of("farmer").pieces("any").contains("HOE"));
		assertFalse(GearThemes.of("farmer").pieces("any").contains("CHESTPLATE"));
		assertEquals(List.of("AXE"), GearThemes.of("Woodcutter").pieces("tool"));
	}
}
