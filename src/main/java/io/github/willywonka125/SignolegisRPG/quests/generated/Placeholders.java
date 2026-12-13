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
 */
final class Placeholders {

	private static final Pattern PLACEHOLDER = Pattern.compile("\\{([a-z]+[0-9]?\\.[a-z0-9_]+)\\}");

	private Placeholders() { }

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
		if (value instanceof String s) {
			Matcher whole = PLACEHOLDER.matcher(s);
			if (whole.matches() && values.containsKey(whole.group(1))) {
				return values.get(whole.group(1));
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
			Matcher m = PLACEHOLDER.matcher(s);
			while (m.find()) {
				found.add(m.group());
			}
		}
	}
}
