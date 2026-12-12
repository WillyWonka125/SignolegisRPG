package io.github.willywonka125.SignolegisRPG.quests;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * An "if:" test on a quest's flags (set by dialogue choices). Parts are separated by commas and all must pass:
 * <pre>
 * if: path=fight          # flag path is "fight"
 * if: path!=fight         # flag path is anything else (or not set)
 * if: met_hilda           # flag is set (to anything)
 * if: "!met_hilda"        # flag is not set
 * if: path=pay, met_hilda # both
 * </pre>
 */
public final class FlagTest {

	private record Part(String key, String value, boolean negate) {
	}

	private final String text;
	private final List<Part> parts;

	private FlagTest(String text, List<Part> parts) {
		this.text = text;
		this.parts = parts;
	}

	/**
	 * @param text The test, or null for none.
	 * @return The test, or null if text is null/blank.
	 * @throws IllegalArgumentException if it can't be read.
	 */
	public static FlagTest parse(String text) {
		if (text == null || text.isBlank()) {
			return null;
		}
		List<Part> parts = new ArrayList<>();
		for (String raw : text.split(",")) {
			String p = raw.trim();
			if (p.isEmpty()) {
				continue;
			}
			Part part;
			int ne = p.indexOf("!=");
			int eq = p.indexOf('=');
			if (ne > 0) {
				part = new Part(p.substring(0, ne).trim(), p.substring(ne + 2).trim(), true);
			} else if (eq > 0) {
				part = new Part(p.substring(0, eq).trim(), p.substring(eq + 1).trim(), false);
			} else if (p.startsWith("!")) {
				part = new Part(p.substring(1).trim(), null, true);
			} else {
				part = new Part(p, null, false);
			}
			checkKey(part.key(), text);
			parts.add(part);
		}
		if (parts.isEmpty()) {
			return null;
		}
		return new FlagTest(text.trim(), List.copyOf(parts));
	}

	/** @throws IllegalArgumentException if the flag name isn't a-z, 0-9, _. */
	static void checkKey(String key, String where) {
		if (!QuestRegister.ID_PATTERN.matcher(key).matches()) {
			throw new IllegalArgumentException("flag name '" + key + "' in '" + where + "' must be a-z, 0-9, _");
		}
	}

	/** @return true if the flags pass the test. */
	public boolean test(Map<String, String> flags) {
		for (Part p : parts) {
			String have = flags.get(p.key());
			boolean match = p.value() == null ? have != null : p.value().equalsIgnoreCase(have);
			if (match == p.negate()) {
				return false;
			}
		}
		return true;
	}

	/** @return true if the test passes or there is no test. */
	public static boolean passes(FlagTest test, Map<String, String> flags) {
		return test == null || test.test(flags);
	}

	@Override
	public String toString() {
		return text;
	}
}
