package io.github.willywonka125.SignolegisRPG.quests.generated;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class GiverJobTest {

	private static QuestTemplate template(String pools) throws Exception {
		YamlConfiguration y = new YamlConfiguration();
		y.loadFromString("template: { pools: " + pools + " }\nname: x\nstages: [ { objectives: { a: { type: KILL, entity: ZOMBIE, amount: 1 } } } ]\n");
		return QuestTemplate.load("t", y);
	}

	@Test
	void jobComesFromTheMatchingPoolElseTheGiversOwn() throws Exception {
		Giver farmer = new Giver("npc:1", "Mara", null, 1, List.of("farmer", "default"));
		assertEquals("farmer", GeneratedQuests.giverJob(farmer, template("[farmer, miller]")));
		assertEquals("farmer", GeneratedQuests.giverJob(farmer, template("[default]")));
		Giver plain = new Giver("npc:2", "Bob", null, 2, List.of("default"));
		assertNull(GeneratedQuests.giverJob(plain, template("[default]")));
	}
}
