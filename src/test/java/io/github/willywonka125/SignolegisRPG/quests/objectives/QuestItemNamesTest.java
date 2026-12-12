package io.github.willywonka125.SignolegisRPG.quests.objectives;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.LinkedHashMap;
import java.util.Map;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.junit.jupiter.api.Test;

/**
 * QuestRegister hands each objective the quest's item names as "quest_item_names". This must be a real
 * section: Bukkit's set() stores a Map as-is, and getConfigurationSection() then returns null, so every
 * FIND, BOSS drop and quest_item DELIVER failed to load.
 */
class QuestItemNamesTest {

	private static ConfigurationSection findSection() {
		ConfigurationSection os = new MemoryConfiguration().createSection("find");
		os.set("type", "FIND");
		os.set("item", "plans");
		os.set("world", "world");
		os.set("x", 1);
		os.set("y", 64);
		os.set("z", 1);
		return os;
	}

	private static Map<String, String> itemNames() {
		Map<String, String> names = new LinkedHashMap<>();
		names.put("plans", "Old Plans");
		return names;
	}

	@Test
	void setWithAMapIsNotReadableAsASection() {
		ConfigurationSection os = findSection();
		os.set("quest_item_names", itemNames());
		assertNull(os.getConfigurationSection("quest_item_names"), "Bukkit changed: set() with a Map now makes a section");
	}

	@Test
	void findObjectiveLoadsWithCreateSection() {
		ConfigurationSection os = findSection();
		os.createSection("quest_item_names", itemNames()); // as QuestRegister does
		assertDoesNotThrow(() -> new FindObjective(os));
	}

	@Test
	void talkObjectiveAcceptsTheExampleNpcId() {
		// GeneratedQuests.validate fills {giver.npc} with 0; TALK and DELIVER reject negative ids.
		ConfigurationSection os = new MemoryConfiguration().createSection("talk");
		os.set("type", "TALK");
		os.set("npc", 0);
		assertDoesNotThrow(() -> new TalkObjective(os));
	}
}
