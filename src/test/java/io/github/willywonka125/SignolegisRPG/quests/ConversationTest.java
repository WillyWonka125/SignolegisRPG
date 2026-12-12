package io.github.willywonka125.SignolegisRPG.quests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.List;
import java.util.Map;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class ConversationTest {

	@Test
	void flagTests() {
		Map<String, String> flags = Map.of("path", "fight", "met", "true");
		assertTrue(FlagTest.parse("path=fight").test(flags));
		assertFalse(FlagTest.parse("path=pay").test(flags));
		assertTrue(FlagTest.parse("path!=pay").test(flags));
		assertTrue(FlagTest.parse("met").test(flags));
		assertFalse(FlagTest.parse("!met").test(flags));
		assertTrue(FlagTest.parse("!other").test(flags));
		assertTrue(FlagTest.parse("path=FIGHT, met").test(flags));
		assertFalse(FlagTest.parse("path=fight, other").test(flags));
		assertTrue(FlagTest.parse("path!=x").test(Map.of())); // not set counts as different
		assertNull(FlagTest.parse(" "));
		assertThrows(IllegalArgumentException.class, () -> FlagTest.parse("Bad Name=1"));
	}

	@Test
	void parsesLinesAndChoices() {
		Conversation c = Conversation.parse(List.of(
				"Hello.",
				Map.of("speaker", "Player", "text", "Hi."),
				Map.of("speaker", 14, "text", "Me too.", "if", "met"),
				Map.of("text", "Choose.", "choices", List.of(
						Map.of("text", "Fight", "set", "path=fight", "goto", "duel"),
						Map.of("text", "Pay", "set", List.of("path=pay", "polite")),
						Map.of("text", "Leave", "fail", "You left.")))));
		assertEquals(4, c.getLines().size());
		assertNull(c.getLines().get(0).speaker());
		assertEquals(Conversation.PLAYER, c.getLines().get(1).speaker());
		assertEquals(List.of(14), c.getSpeakerNpcs());
		List<Conversation.Choice> choices = c.getChoices();
		assertEquals("duel", choices.get(0).gotoStage());
		assertEquals(Map.of("path", "pay", "polite", "true"), choices.get(1).set());
		assertEquals("You left.", choices.get(2).fail());
	}

	@Test
	void rejectsBadConversations() {
		assertThrows(IllegalArgumentException.class, () -> Conversation.parse(List.of()));
		assertThrows(IllegalArgumentException.class, () -> Conversation.parse("just text"));
		assertThrows(IllegalArgumentException.class, () -> Conversation.parse(List.of(Map.of("speaker", "player"))));
		// choices only on the last line
		assertThrows(IllegalArgumentException.class, () -> Conversation.parse(List.of(
				Map.of("text", "Choose.", "choices", List.of(Map.of("text", "A"))), "After.")));
		// goto and fail together
		assertThrows(IllegalArgumentException.class, () -> Conversation.parse(List.of(
				Map.of("text", "Choose.", "choices", List.of(Map.of("text", "A", "goto", "x", "fail", "no"))))));
		assertThrows(IllegalArgumentException.class, () -> Conversation.parse(List.of(
				Map.of("text", "Choose.", "choices", List.of(Map.of("text", "A", "goto", "Bad Stage"))))));
	}

	/** The example quests' conversations parse, and every goto / next names a stage of the same quest. */
	@Test
	void exampleQuestsAreValid() {
		YamlConfiguration yml = YamlConfiguration.loadConfiguration(new File("src/main/resources/quests.yml"));
		ConfigurationSection quests = yml.getConfigurationSection("quests");
		int conversations = 0;
		for (String id : quests.getKeys(false)) {
			List<Map<?, ?>> stages = quests.getMapList(id + ".stages");
			List<Object> stageIds = stages.stream().map(s -> (Object) s.get("id")).toList();
			for (Map<?, ?> stage : stages) {
				if (stage.get("next") != null) {
					assertTrue(stageIds.contains(stage.get("next")), id + ": next " + stage.get("next"));
				}
				for (Object obj : ((Map<?, ?>) stage.get("objectives")).values()) {
					Object conv = ((Map<?, ?>) obj).get("conversation");
					if (conv == null) {
						continue;
					}
					conversations++;
					for (Conversation.Choice choice : Conversation.parse(conv).getChoices()) {
						if (choice.gotoStage() != null) {
							assertTrue(stageIds.contains(choice.gotoStage()), id + ": goto " + choice.gotoStage());
						}
					}
				}
			}
		}
		assertTrue(conversations > 0);
	}
}
