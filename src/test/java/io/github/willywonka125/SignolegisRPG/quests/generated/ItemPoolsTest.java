package io.github.willywonka125.SignolegisRPG.quests.generated;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

class ItemPoolsTest {

	private static Map<String, Object> item(String material, Object amount) {
		return Map.of("material", material, "amount", amount);
	}

	private static Map<String, Object> body() {
		List<Object> items = List.of(item("WHEAT", "{reward.n}"), item("BREAD", 2), item("CARROT", 3));
		return Map.of("stages", List.of(Map.of("objectives", Map.of("deliver_1", Map.of("type", "DELIVER", "pick", 1, "items", items)))),
				"rewards", List.of(Map.of("type", "ITEMS", "ref", "reward_1", "items", List.of(item("IRON_INGOT", 4), item("GOLD_INGOT", 1)))));
	}

	private static List<?> objectiveItems(Map<String, Object> out) {
		Map<?, ?> objective = (Map<?, ?>) ((Map<?, ?>) ((Map<?, ?>) ((List<?>) out.get("stages")).get(0)).get("objectives")).get("deliver_1");
		assertFalse(objective.containsKey("pick"));
		return (List<?>) objective.get("items");
	}

	@Test
	void keepsOneAndNamesIt() {
		Map<String, Object> values = new HashMap<>(Map.of("reward.n", 7));
		Map<String, Object> out = ItemPools.choose(body(), new Random(1), values);
		assertEquals(1, objectiveItems(out).size());
		String chosen = String.valueOf(((Map<?, ?>) objectiveItems(out).get(0)).get("material"));
		assertEquals(chosen.toLowerCase(), values.get("item.deliver_1"));
		assertEquals("4 iron ingot and 1 gold ingot", values.get("items.reward_1"));
	}

	@Test
	void randomAmountRollsFromOneToTheListedAmount() {
		for (int seed = 0; seed < 50; seed++) {
			Map<String, Object> objective = Map.of("type", "DELIVER", "random_amount", true, "items", List.of(item("WHEAT", "{reward.n}")));
			Map<String, Object> values = new HashMap<>(Map.of("reward.n", 5));
			Map<String, Object> out = ItemPools.choose(
					Map.of("stages", List.of(Map.of("objectives", Map.of("deliver_1", objective)))), new Random(seed), values);
			int amount = (Integer) ((Map<?, ?>) objectiveItems(out).get(0)).get("amount");
			assertTrue(amount >= 1 && amount <= 5);
			assertEquals(amount + " wheat", values.get("items.deliver_1"));
		}
	}

	@Test
	void checkingKeepsEveryItem() {
		Map<String, Object> values = new HashMap<>(Map.of("reward.n", 7));
		assertEquals(3, objectiveItems(ItemPools.choose(body(), null, values)).size());
		assertEquals("7 wheat, 2 bread and 3 carrot", values.get("items.deliver_1"));
	}
}
