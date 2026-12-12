package io.github.willywonka125.SignolegisRPG.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

class WordsTest {

	private static final Map<String, Integer> MINIMUM = Map.of(
			"adjectives", 150,
			"animals", 120,
			"objects", 120,
			"colours", 30,
			"trades", 40,
			"given_names", 150,
			"family_names", 150,
			"tavern_patterns", 10);

	@Test
	void everyListLoadsAndIsBigEnough() {
		MINIMUM.forEach((key, min) -> {
			List<String> words = Words.list(key);
			assertTrue(words.size() >= min, key + " has " + words.size() + ", wants " + min);
		});
	}

	@Test
	void noDuplicatesOrBlanks() {
		for (String key : MINIMUM.keySet()) {
			Set<String> seen = new HashSet<>();
			List<String> problems = new ArrayList<>();
			for (String w : Words.list(key)) {
				if (w.isBlank() || !w.equals(w.strip()) || !seen.add(w.toLowerCase(Locale.ROOT))) problems.add(w);
			}
			assertTrue(problems.isEmpty(), key + " has duplicates or blanks: " + problems);
		}
	}

	@Test
	void tavernPatternsOnlyNameExistingLists() {
		Pattern placeholder = Pattern.compile("\\{([^}]*)}");
		for (String pattern : Words.list("tavern_patterns")) {
			Matcher m = placeholder.matcher(pattern);
			while (m.find()) {
				String key = m.group(1);
				assertFalse(Words.list(key).isEmpty(), pattern);
			}
			String filled = Words.fill(pattern, 1);
			assertFalse(filled.contains("{") || filled.contains("}"), filled);
		}
	}

	@Test
	void pickAndFillAreDeterministic() {
		for (String pattern : Words.list("tavern_patterns")) {
			for (long seed = -50; seed < 50; seed++) {
				assertEquals(Words.fill(pattern, seed), Words.fill(pattern, seed));
			}
		}
		assertEquals(Words.pick("animals", 42), Words.pick("animal", 42));
		assertEquals("the " + Words.pick("colour", 7), "the " + Words.pick("colour", 7));
		Set<String> names = new HashSet<>();
		for (long seed = 0; seed < 100; seed++) names.add(Words.fill("The {adjective} {animal}", seed));
		assertTrue(names.size() > 90, "too little variety: " + names.size());
	}

	@Test
	void fillTitleCasesAndSeparatesRepeats() {
		for (long seed = 0; seed < 2000; seed++) {
			String[] two = Words.fill("{animal}|{animal}", seed).split("\\|");
			assertNotEquals(two[0].toLowerCase(Locale.ROOT), two[1].toLowerCase(Locale.ROOT));
		}
		assertEquals("The Sign of the House", Words.fill("the sign of the house", 0));
		String name = Words.fill("The {adjective} {animal}", 5);
		for (String word : name.split(" ")) assertTrue(Character.isUpperCase(word.charAt(0)), name);
		assertThrows(IllegalArgumentException.class, () -> Words.fill("The {nonsense}", 0));
	}
}
