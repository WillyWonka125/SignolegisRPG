package io.github.willywonka125.SignolegisRPG.quests.generated;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;

import org.junit.jupiter.api.Test;

class PlaceholderCodesTest {

	@Test
	void colorCodesInsideBracesAreMovedInFront() {
		Map<String, Object> values = Map.of("giver.name", "Percival", "giver.npc", 7);
		assertEquals("&5&l&5&lPercival&b's Tome", Placeholders.apply("&5&l{&5&lgiver.name}&b's Tome", values));
		assertEquals("§5Percival", Placeholders.apply("{giver§5.name}", values));
		assertEquals(7, Placeholders.apply("{&egiver.npc}", values));
		assertEquals("{&5shout}", Placeholders.apply("{&5shout}", values));
	}
}
