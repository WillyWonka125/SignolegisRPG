package io.github.willywonka125.SignolegisRPG.worlds;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import io.github.willywonka125.SignolegisRPG.quests.objectives.KillObjective;
import io.github.willywonka125.SignolegisRPG.quests.objectives.LocationObjective;
import io.github.willywonka125.SignolegisRPG.quests.objectives.TalkObjective;

class WorldRemovalTest {

	@Test
	void findsDeleteAndRemove() {
		assertEquals(new WorldCommand(true, "towns"), WorldCommand.parse("/mv delete towns"));
		assertEquals(new WorldCommand(false, "Towns"), WorldCommand.parse("mv REMOVE Towns --no-save"));
		assertEquals(new WorldCommand(true, "towns"), WorldCommand.parse("/multiverse-core:mv delete towns --remove-players"));
		assertEquals(new WorldCommand(true, "towns"), WorldCommand.parse("/mvdelete towns"));
		assertEquals(new WorldCommand(false, "towns"), WorldCommand.parse("/mvremove  towns"));
	}

	@Test
	void ignoresOtherCommands() {
		for (String line : new String[] { "", "/", "/mv", "/mv delete", "/mv unload towns", "/mv confirm 123", "/mv create delete",
				"/mvdelete", "/mv delete --remove-players", "/sg delete towns", "/say mv delete towns" }) {
			assertNull(WorldCommand.parse(line), line);
		}
	}

	private static ConfigurationSection section(String yaml) throws Exception {
		YamlConfiguration y = new YamlConfiguration();
		y.loadFromString(yaml);
		ConfigurationSection s = y.getConfigurationSection("o");
		s.set("quest_id", "q");
		s.set("objective_id", "o");
		return s;
	}

	@Test
	void objectivesNeedTheirWorldOrNpc() throws Exception {
		var there = new LocationObjective(section("o: { type: LOCATION, world: towns, x: 1, z: 2 }"));
		assertTrue(WorldTies.needs(there, "Towns", Set.of()));
		assertFalse(WorldTies.needs(there, "other", Set.of()));
		var anywhere = new KillObjective(section("o: { type: KILL, entity: ZOMBIE, amount: 3 }"));
		assertFalse(WorldTies.needs(anywhere, "towns", Set.of(4)));
		var talk = new TalkObjective(section("o: { type: TALK, npc: 4 }"));
		assertTrue(WorldTies.needs(talk, "towns", Set.of(4)));
		assertFalse(WorldTies.needs(talk, "towns", Set.of(5)));
	}
}
