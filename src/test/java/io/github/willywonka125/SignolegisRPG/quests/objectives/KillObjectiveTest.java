package io.github.willywonka125.SignolegisRPG.quests.objectives;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.Test;

import io.github.willywonka125.SignolegisRPG.quests.mobs.MobGuards;

class KillObjectiveTest {

	private static ConfigurationSection section(String yaml) throws Exception {
		YamlConfiguration y = new YamlConfiguration();
		y.loadFromString(yaml);
		ConfigurationSection s = y.getConfigurationSection("o");
		s.set("quest_id", "bandits");
		s.set("objective_id", "camp");
		return s;
	}

	@Test
	void withoutASpotNaturalKillsCount() throws Exception {
		KillObjective k = new KillObjective(section("o: { type: KILL, entity: ZOMBIE, amount: 3 }"));
		assertFalse(k.spawns());
		assertTrue(k.matches(EntityType.ZOMBIE));
		assertFalse(k.matches(EntityType.SKELETON));
	}

	@Test
	void withASpotOnlyItsOwnMobsCount() throws Exception {
		KillObjective k = new KillObjective(section("o: { type: KILL, entity: PILLAGER, amount: 6, world: w, x: 10, z: -20 }"));
		assertTrue(k.spawns());
		assertFalse(k.matches(EntityType.PILLAGER)); // natural pillagers don't count
		assertEquals("bandits:camp", k.getKey());
		assertEquals(24, k.getRadius());
		assertEquals(40, k.getLeash());
		assertFalse(k.hasY());
	}

	@Test
	void surfaceMeansNoFixedHeight() throws Exception {
		assertFalse(new KillObjective(section("o: { type: KILL, entity: ZOMBIE, world: w, x: 0, y: surface, z: 0 }")).hasY());
		assertTrue(new KillObjective(section("o: { type: KILL, entity: ZOMBIE, world: w, x: 0, y: -30, z: 0 }")).hasY());
	}

	@Test
	void aSpotNeedsAMobAndBothCoordinates() {
		assertThrows(IllegalArgumentException.class,
				() -> new KillObjective(section("o: { type: KILL, amount: 2, world: w, x: 0, z: 0 }")));
		assertThrows(IllegalArgumentException.class,
				() -> new KillObjective(section("o: { type: KILL, entity: ARROW, world: w, x: 0, z: 0 }")));
		assertThrows(IllegalArgumentException.class,
				() -> new KillObjective(section("o: { type: KILL, entity: ZOMBIE, world: w, x: 0 }")));
	}

	@Test
	void ownerKeysSplitIntoHolderAndObjective() {
		UUID id = UUID.randomUUID();
		String key = id + "|bandits:camp";
		assertEquals(id, MobGuards.holderOf(key));
		assertEquals("bandits:camp", MobGuards.objectiveOf(key));
		assertNull(MobGuards.holderOf("nonsense"));
	}
}
