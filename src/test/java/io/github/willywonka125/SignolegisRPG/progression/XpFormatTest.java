package io.github.willywonka125.SignolegisRPG.progression;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class XpFormatTest {

	@Test
	void xpIsShort() {
		assertEquals("950", Levels.format(950));
		assertEquals("1.2k", Levels.format(1_234));
		assertEquals("2k", Levels.format(2_000));
		assertEquals("20k", Levels.format(20_400));
		assertEquals("28k", Levels.format(27_689));
		assertEquals("1M", Levels.format(999_700));
		assertEquals("1.5M", Levels.format(1_500_000));
		assertEquals("12345", Levels.formatFull(12_345).replaceAll("[^0-9]", ""));
	}
}
