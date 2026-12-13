package io.github.willywonka125.SignolegisRPG.progression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RarityTest {

	@Test
	void parsesNames() {
		assertEquals(Rarity.GODLIKE, Rarity.parse("Godlike"));
		assertEquals(null, Rarity.parse("nope"));
	}

	@Test
	void ladderGetsStrongerAndRarer() {
		Rarity[] all = Rarity.values();
		for (int i = 1; i < all.length; i++) {
			assertTrue(all[i].statMult > all[i - 1].statMult);
			assertTrue(all[i].capMult > all[i - 1].capMult);
		}
		assertTrue(Rarity.CRAPPY.statMult < 1 && Rarity.CRAPPY.capMult < 1);
	}

	@Test
	void luckShiftsTowardRare() {
		assertEquals(Rarity.COMMON, Rarity.pick(0, 0.2));
		assertTrue(Rarity.pick(1, 0.2).ordinal() > Rarity.COMMON.ordinal());
		assertEquals(Rarity.GODLIKE, Rarity.pick(0, 0.9999999));
	}
}
