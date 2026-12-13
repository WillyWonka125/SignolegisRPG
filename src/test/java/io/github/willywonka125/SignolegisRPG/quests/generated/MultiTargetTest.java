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
	void readsOnlyTheOtherNpcsTheQuestTalksAbout() throws Exception {
		YamlConfiguration yml = new YamlConfiguration();
		yml.loadFromString("template:\n  other_npc2: { max_distance: 300 }\n  other_npc3: {}\n"
				+ "description: '{other.name} then {other2.name}'\nstages:\n  one: {}\n");
		QuestTemplate t = QuestTemplate.load("x", yml);
		assertEquals(java.util.List.of(1, 2), java.util.List.copyOf(t.otherNpcs().keySet()));
		assertEquals(300, t.otherNpcs().get(2).maxDistance());
	}

	@Test
	void readsPeopleBuildingsAndTownNames() throws Exception {
		QuestTemplate t = load("  target: { place: settlement, name: docks }\n  buildings: { tavern: { kind: inn } }\n"
				+ "  people: { smuggler: { at: tavern }, captain: { at: target, source: existing } }\n");
		assertEquals("docks", t.target().name());
		assertEquals(2, t.people().size());
		assertEquals(PersonSpec.EITHER, t.people().get(0).source());
		assertThrows(IllegalArgumentException.class, () -> load("  people: { smuggler: { at: tavern } }\n"));
		assertThrows(IllegalArgumentException.class,
				() -> load("  target: { place: site, name: camp }\n  people: { camp: { at: target } }\n"));
	}

	@Test
	void refusesAGap() {
		assertThrows(IllegalArgumentException.class, () -> load("  target: { place: site }\n  target3: { place: dungeon }\n"));
		assertThrows(IllegalArgumentException.class, () -> load("  target2: { place: dungeon }\n"));
	}
}
