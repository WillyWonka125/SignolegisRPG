package io.github.willywonka125.SignolegisRPG.progression;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.bukkit.ChatColor;
import org.junit.jupiter.api.Test;

class GearWarningTest {

	@Test
	void warnsOnlyAboveThePlayersLevel() {
		assertEquals(List.of(), Gear.warningLines(10, 10, 1.0));
		assertEquals(List.of(ChatColor.RED + "⚠ Level 14 gear: you're level 10", ChatColor.RED + "Stats at 88% (−12%)"),
				Gear.warningLines(14, 10, 0.88));
		assertEquals(ChatColor.RED + "Stats at 99% (−1%)", Gear.warningLines(101, 100, 0.997).get(1));
	}

	@Test
	void replacesOldWarningAndKeepsOtherLore() {
		List<String> lore = List.of("Level 14", "A family heirloom");
		List<String> warned = Gear.withWarning(lore, Gear.warningLines(14, 10, 0.88));
		List<String> again = Gear.withWarning(warned, Gear.warningLines(14, 12, 0.95));
		assertEquals(4, again.size());
		assertEquals(ChatColor.RED + "⚠ Level 14 gear: you're level 12", again.get(2));
		assertEquals(lore, Gear.withWarning(again, List.of()));
	}
}
