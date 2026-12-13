package io.github.willywonka125.SignolegisRPG.quests.generated;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import io.github.willywonka125.SignolegisRPG.integration.places.BuildingRef;

class BuildingSpecTest {

	private static final BuildingRef INN = new BuildingRef("inn", "The Gilded Goose", "", 1, 2);
	private static final BuildingRef RED = new BuildingRef("house", "Ashby house", "red door", 3, 4);
	private static final BuildingRef IVY = new BuildingRef("house", "Hale house", "ivy-covered walls", 5, 6);
	private static final BuildingRef IVY2 = new BuildingRef("house", "Moss house", "ivy-covered walls", 7, 8);
	private static final List<BuildingRef> TOWN = List.of(INN, RED, IVY, IVY2);

	private static BuildingSpec spec(String id, String... kinds) {
		return new BuildingSpec(id, List.of(kinds), "target");
	}

	@Test
	void firstKindTheTownHasWins() {
		assertEquals(INN, spec("spot", "manor", "inn").pick(TOWN, Set.of(), new Random(1)).orElseThrow());
		assertTrue(spec("spot", "manor", "palace").pick(TOWN, Set.of(), new Random(1)).isEmpty());
	}

	@Test
	void homesThatLookLikeNoOtherArePreferred() {
		for (int seed = 0; seed < 20; seed++) {
			assertEquals(RED, spec("home", "home").pick(TOWN, Set.of(), new Random(seed)).orElseThrow());
		}
	}

	@Test
	void noBuildingIsUsedTwice() {
		List<BuildingSpec> two = List.of(spec("first", "inn"), spec("second", "inn"));
		assertTrue(BuildingSpec.pickAll(two, Map.of("target", TOWN), new Random(1)).isEmpty());
		Map<String, BuildingRef> picked = BuildingSpec.pickAll(List.of(spec("a", "home"), spec("b", "home")), Map.of("target", TOWN),
				new Random(1)).orElseThrow();
		assertEquals(RED, picked.get("a"));
		assertTrue(picked.get("b").feature().startsWith("ivy"));
	}

	@Test
	void homesAreDescribedByTheirFeature() {
		assertEquals("The Gilded Goose", BuildingSpec.describe(INN, TOWN));
		assertEquals("the house with the red door", BuildingSpec.describe(RED, TOWN));
		assertEquals("the Hale house, with ivy-covered walls", BuildingSpec.describe(IVY, TOWN));
		BuildingRef lanterns = new BuildingRef("house", "Fry house", "lanterns by the door", 0, 0);
		assertEquals("the house with lanterns by the door", BuildingSpec.describe(lanterns, List.of(lanterns)));
	}

	@Test
	void placeholdersAreFilled() {
		Map<String, Object> values = new HashMap<>();
		spec("home", "home").put(values, RED, TOWN, "w");
		assertEquals("Go to the house with the red door", Placeholders.apply("Go to {home.desc}", values));
		assertEquals(3, Placeholders.apply("{home.x}", values));
		assertEquals("w", values.get("home.world"));
	}

	@Test
	void templatesSayWhichTownToLookIn() throws Exception {
		YamlConfiguration y = new YamlConfiguration();
		y.loadFromString("here: { kind: inn }\nthere: { kind: [manor, inn], in: giver }\nbad: { kind: castel }\n");
		assertTrue(BuildingSpec.load("here", y.getConfigurationSection("here"), List.of()).atGiver());
		assertTrue(!BuildingSpec.load("here", y.getConfigurationSection("here"), List.of("target")).atGiver());
		assertTrue(BuildingSpec.load("there", y.getConfigurationSection("there"), List.of("target")).atGiver());
		assertThrows(IllegalArgumentException.class, () -> BuildingSpec.load("bad", y.getConfigurationSection("bad"), List.of("target")));
		assertThrows(IllegalArgumentException.class, () -> BuildingSpec.load("place", y.getConfigurationSection("here"), List.of("target")));
	}
}
