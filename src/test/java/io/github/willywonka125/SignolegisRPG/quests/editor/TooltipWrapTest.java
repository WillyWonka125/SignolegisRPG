package io.github.willywonka125.SignolegisRPG.quests.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.bukkit.ChatColor;
import org.junit.jupiter.api.Test;

class TooltipWrapTest {

	@Test
	void wrapsLongLinesAndKeepsTheColor() {
		String text = ChatColor.WHITE + "16x Coal, 16x Raw Iron, 4x Gold Ingot, 8x Copper Ingot, 16x Raw Copper\n... and 3 more";
		List<String> lines = EditorMenu.fit(List.of(text, "", "short"));
		assertEquals(5, lines.size());
		for (String line : lines.subList(0, 3)) {
			assertTrue(line.startsWith(ChatColor.WHITE.toString()), line);
			assertTrue(ChatColor.stripColor(line).length() <= 44, line);
		}
		assertEquals("... and 3 more", ChatColor.stripColor(lines.get(2)));
		assertEquals("", lines.get(3));
	}
}
