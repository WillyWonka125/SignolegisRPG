package io.github.willywonka125.SignolegisRPG.quests.generated;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class ItemPricesTest {

	@Test
	void addsUpDeliveredItemsOnly() {
		Map<String, Object> body = Map.of("stages", List.of(Map.of("objectives", Map.of(
				"deliver_1", Map.of("type", "DELIVER", "items", List.of(Map.of("material", "WHEAT", "amount", 10), Map.of("material", "BREAD", "amount", 2))),
				"collect_1", Map.of("type", "COLLECT", "items", List.of(Map.of("material", "WHEAT", "amount", 99)))))));
		assertTrue(ItemPrices.hasDelivery(body));
		assertEquals(28.0, ItemPrices.delivered(body, m -> m.equals("WHEAT") ? 2.0 : 4.0));
	}

	@Test
	void minimumAppliesWhenNothingIsPriced() {
		RewardFormula f = new RewardFormula(25, 0, 0, 1.5);
		assertEquals(25.0, f.forItems(0).raw(0, 0));
		assertEquals(150.0, f.forItems(100).raw(3, 500));
	}
}
