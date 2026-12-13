package io.github.willywonka125.SignolegisRPG.quests.generated;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

class PayAmountTest {

	@Test
	void picksTheAmountAndNamesIt() {
		Map<String, Object> body = Map.of("stages", List.of(Map.of("objectives",
				Map.of("pay_1", Map.of("type", "PAY", "amount", "{reward.pay}", "min_amount", 10)))));
		for (int seed = 0; seed < 50; seed++) {
			Map<String, Object> values = new HashMap<>(Map.of("reward.pay", 20));
			Map<String, Object> pays = GeneratedQuests.payments(body, values, new Random(seed));
			int paid = (int) pays.get("pay_1");
			assertTrue(paid >= 10 && paid <= 20);
			assertEquals(paid, values.get("pay.pay_1"));
		}
	}
}
