package io.github.willywonka125.SignolegisRPG.progression;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

class EnchantOddsTest {

	private static final Gear.EnchantOdds ODDS = new Gear.EnchantOdds(10, 85, 2, 0.6, 40, 70);

	@Test
	void lowZonesGetNothingAndMidZonesNoThrees() {
		Random random = new Random(1);
		int seen = 0;
		for (int i = 0; i < 2000; i++) {
			assertTrue(ODDS.roll(Gear.Kind.SWORD, 5, random).isEmpty());
			for (var e : ODDS.roll(Gear.Kind.HELMET, 45, random).entrySet()) {
				assertTrue(e.getKey().forArmor);
				assertFalse(e.getKey().exclusive);
				assertTrue(e.getValue() >= 1 && e.getValue() <= 2);
				seen++;
			}
		}
		assertTrue(seen > 0);
	}
}
