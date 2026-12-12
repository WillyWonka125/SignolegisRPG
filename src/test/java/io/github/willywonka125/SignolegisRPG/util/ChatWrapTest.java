package io.github.willywonka125.SignolegisRPG.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.bukkit.ChatColor;
import org.junit.jupiter.api.Test;

class ChatWrapTest {

	@Test
	void shortLineStaysWhole() {
		assertEquals(List.of("hello there"), Chat.wrap("hello there", 300));
	}

	@Test
	void longLineBreaksBetweenWordsAndFits() {
		String line = ChatColor.GRAY + "The quick brown fox jumps over the lazy dog again and again until the line is far too wide for chat";
		List<String> parts = Chat.wrap(line, 150);
		assertTrue(parts.size() > 1);
		for (String part : parts) {
			assertTrue(Chat.width(part) <= 150, part);
			assertTrue(part.startsWith(ChatColor.GRAY.toString()), "color carried: " + part);
		}
		String joined = String.join(" ", parts.stream().map(ChatColor::stripColor).toList());
		assertEquals(ChatColor.stripColor(line), joined);
	}

	@Test
	void overlongWordIsCut() {
		String word = "x".repeat(100);
		List<String> parts = Chat.wrap(word, 120);
		assertTrue(parts.size() > 1);
		parts.forEach(p -> assertTrue(Chat.width(p) <= 120, p));
		assertEquals(word, String.join("", parts));
	}

	@Test
	void colorCodesHaveNoWidth() {
		assertEquals(Chat.width("abc"), Chat.width(ChatColor.RED + "abc"));
	}
}
