package io.github.willywonka125.SignolegisRPG.quests.generated;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fills {group.name} placeholders into a template's settings (plain maps, lists and strings).
 * A string that is exactly one placeholder becomes the value itself, so "{place.id}" stays a number.
 * Color codes typed or pasted inside the braces ({&5&lgiver.name}) are moved in front of it.
 */
final class Placeholders {

	private static final Pattern PLACEHOLDER = Pattern.compile("\\{([a-z]+[0-9]?\\.[a-z0-9_]+)\\}");

	/** A color or format code: &5, &l, the same with the section sign, or &#RRGGBB. */
	private static final String CODE = "[&\u00a7](?:#[0-9a-fA-F]{6}|[0-9a-fk-orxA-FK-ORX])";
	private static final Pattern CODES = Pattern.compile(CODE);
	private static final Pattern BRACED = Pattern.compile("\\{((?:" + CODE + "|[a-z0-9_.])+)\\}");

	private Placeholders() { }

	/** @return The text with codes inside a placeholder's braces moved in front of it: {&5giver.name} to &5{giver.name}. */
	private static String codesOut(String s) {
		Matcher m = BRACED.matcher(s);
		StringBuilder b = new StringBuilder();
		while (m.find()) {
			StringBuilder codes = new StringBuilder();
			Matcher c = CODES.matcher(m.group(1));
			while (c.find()) {
				codes.append(c.group());
			}
			String name = "{" + CODES.matcher(m.group(1)).replaceAll("") + "}";
			boolean fix = !codes.isEmpty() && PLACEHOLDER.matcher(name).matches();
			m.appendReplacement(b, Matcher.quoteReplacement(fix ? codes + name : m.group()));
		}
		m.appendTail(b);
		return b.toString();
	}

	/** @return A copy of value with the placeholders filled in (unknown ones are left as they are). */
	static Object apply(Object value, Map<String, Object> values) {
		if (value instanceof Map<?, ?> map) {
			Map<String, Object> out = new LinkedHashMap<>();
			for (Map.Entry<?, ?> e : map.entrySet()) {
				out.put(String.valueOf(e.getKey()), apply(e.getValue(), values));
			}
			return out;
		}
		if (value instanceof List<?> list) {
			List<Object> out = new ArrayList<>();
			for (Object o : list) {
				out.add(apply(o, values));
			}
			return out;
		}
		if (value instanceof String raw) {
			String s = codesOut(raw);
			Matcher whole = PLACEHOLDER.matcher(s);
			if (whole.matches() && values.containsKey(whole.group(1))) {
				return values.get(whole.group(1));
			}
			// A number (an NPC id, a coordinate) has no use for colors.
			Matcher bare = PLACEHOLDER.matcher(CODES.matcher(s).replaceAll(""));
			if (bare.matches() && values.get(bare.group(1)) instanceof Number n) {
				return n;
			}
			Matcher m = PLACEHOLDER.matcher(s);
			StringBuilder b = new StringBuilder();
			while (m.find()) {
				Object v = values.get(m.group(1));
				m.appendReplacement(b, Matcher.quoteReplacement(v != null ? String.valueOf(v) : m.group()));
			}
			m.appendTail(b);
			return b.toString();
		}
		return value;
	}

	/**
	 * In YAML, an unquoted {place.id} is read as a little map ({"place.id": null}), not text.
	 * @return The first placeholder written without quotes, like "place.id", or null if there are none.
	 */
	static String unquoted(Object value) {
		if (value instanceof Map<?, ?> map) {
			if (map.size() == 1) {
				Map.Entry<?, ?> e = map.entrySet().iterator().next();
				if (e.getValue() == null && PLACEHOLDER.matcher("{" + e.getKey() + "}").matches()) {
					return String.valueOf(e.getKey());
				}
			}
			for (Object v : map.values()) {
				String found = unquoted(v);
				if (found != null) {
					return found;
				}
			}
		} else if (value instanceof List<?> list) {
			for (Object v : list) {
				String found = unquoted(v);
				if (found != null) {
					return found;
				}
			}
		}
		return null;
	}

	/** @return The placeholders left in value (e.g. after apply: the unknown ones), like "{place.nmae}". */
	static Set<String> leftovers(Object value) {
		Set<String> found = new TreeSet<>();
		collect(value, found);
		return found;
	}

	private static void collect(Object value, Set<String> found) {
		if (value instanceof Map<?, ?> map) {
			map.values().forEach(v -> collect(v, found));
		} else if (value instanceof List<?> list) {
			list.forEach(v -> collect(v, found));
		} else if (value instanceof String s) {
			Matcher m = PLACEHOLDER.matcher(codesOut(s));
			while (m.find()) {
				found.add(m.group());
			}
		}
	}
}
