package io.github.willywonka125.SignolegisRPG.quests.generated;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class MultiTargetTest {

	private static QuestTemplate load(String targets) throws Exception {
		YamlConfiguration yml = new YamlConfiguration();
		yml.loadFromString("template:\n" + targets + "stages:\n  one: {}\n");
		return QuestTemplate.load("x", yml);
	}

	@Test
	void readsFurtherTargetsInOrder() throws Exception {
		QuestTemplate t = load("  target: { place: site }\n  target2: { place: dungeon }\n  target3: { place: volcano }\n");
		assertEquals(3, t.targets().size());
		assertEquals(2, t.moreTargets().size());
		assertEquals("Go to Deepdark", Placeholders.apply("Go to {place2.name}", Map.of("place2.name", "Deepdark")));
	}

	@Test
	void refusesAGap() {
		assertThrows(IllegalArgumentException.class, () -> load("  target: { place: site }\n  target3: { place: dungeon }\n"));
		assertThrows(IllegalArgumentException.class, () -> load("  target2: { place: dungeon }\n"));
	}
}
