package io.github.willywonka125.SignolegisRPG.quests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.Test;

class QuestWorthTest {

	@Test
	void tougherMobsAreWorthFarMore() {
		double skeleton = QuestWorth.killPoints(EntityType.SKELETON, 1);
		double dragon = QuestWorth.killPoints(EntityType.ENDER_DRAGON, 1);
		assertTrue(dragon > skeleton * 15, skeleton + " vs " + dragon);
		assertEquals(3.5, QuestWorth.killPoints(EntityType.ZOMBIE, 10), 0.01);
		assertTrue(QuestWorth.killPoints(EntityType.SHEEP, 10) < QuestWorth.killPoints(EntityType.ZOMBIE, 10));
		assertTrue(QuestWorth.killPoints(EntityType.WARDEN, 1) > QuestWorth.killPoints(EntityType.ZOMBIE, 10));
	}

	@Test
	void valuableItemsAreWorthMore() {
		double diamonds = QuestWorth.itemPoints(Map.of(Material.DIAMOND, 10));
		double stone = QuestWorth.itemPoints(Map.of(Material.STONE, 10));
		assertTrue(diamonds > stone * 10, stone + " vs " + diamonds);
		assertEquals(4 * 9, QuestWorth.itemValue(Material.DIAMOND_BLOCK), 0.001);
		assertEquals(0.3, QuestWorth.itemValue(Material.REDSTONE), 0.001); // not "STONE"
		assertTrue(QuestWorth.itemValue(Material.STONE_BRICKS) < 0.1); // not x9
	}
}
