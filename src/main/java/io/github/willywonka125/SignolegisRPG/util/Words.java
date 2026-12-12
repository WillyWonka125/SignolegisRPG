package io.github.willywonka125.SignolegisRPG.util;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import io.github.willywonka125.SignolegisRPG.worldgen.plan.Hash;

/**
 * The shared word lists in words.yml, for generating names. Everything is deterministic for a
 * given seed and safe to call from any thread (world generation included).
 * A list may be named by its key or its singular: "animals" or "animal".
 */
public final class Words {
	private Words() {}

	private static final Pattern PLACEHOLDER = Pattern.compile("\\{([a-z_]+)}");
	/** Kept lower case by {@link #fill} unless they start the result. */
	private static final Set<String> MINOR = Set.of("a", "an", "and", "at", "by", "for", "in", "of", "on", "or", "the",
			"to", "with");

	/** Loaded on first use; the JVM's class initialisation makes this lazy and thread-safe. */
	private static final class Lists {
		static final Map<String, List<String>> ALL = load();
	}

	private static Map<String, List<String>> load() {
		try (InputStream in = Words.class.getResourceAsStream("/words.yml")) {
			if (in == null) throw new IllegalStateException("words.yml is missing from the jar");
			YamlConfiguration yml = new YamlConfiguration();
			try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
				yml.load(reader);
			}
			Map<String, List<String>> lists = new HashMap<>();
			for (String key : yml.getKeys(false)) {
				lists.put(key, List.copyOf(yml.getStringList(key)));
			}
			return Map.copyOf(lists);
		} catch (IOException | InvalidConfigurationException e) {
			throw new IllegalStateException("could not read words.yml", e);
		}
	}

	/**
	 * The unmodifiable list under this key.
	 *
	 * @throws IllegalArgumentException if words.yml has no such list
	 */
	public static List<String> list(String key) {
		return Lists.ALL.get(resolve(key));
	}

	/** One word from the list, as written in words.yml. The same key and seed always give the same word. */
	public static String pick(String key, long seed) {
		String name = resolve(key);
		List<String> words = Lists.ALL.get(name);
		return words.get(index(name, seed, 0, words.size()));
	}

	/**
	 * Replaces every {key} in the pattern with a word from that list and title-cases the result
	 * ("The {adjective} {animal}" gives e.g. "The Gilded Goose"). Each list is salted differently,
	 * and a placeholder used twice gets two different words. The first {key} gets the same word as
	 * {@code pick(key, seed)}.
	 *
	 * @throws IllegalArgumentException if a placeholder names no list
	 */
	public static String fill(String pattern, long seed) {
		Map<String, Set<Integer>> used = new HashMap<>();
		Matcher m = PLACEHOLDER.matcher(pattern);
		StringBuilder out = new StringBuilder();
		while (m.find()) {
			String name = resolve(m.group(1));
			List<String> words = Lists.ALL.get(name);
			Set<Integer> taken = used.computeIfAbsent(name, k -> new HashSet<>());
			int i = index(name, seed, taken.size(), words.size());
			// Step past words already in this result, unless the list has run out of fresh ones.
			while (taken.size() < words.size() && taken.contains(i)) i = (i + 1) % words.size();
			taken.add(i);
			m.appendReplacement(out, Matcher.quoteReplacement(words.get(i)));
		}
		m.appendTail(out);
		return titleCase(out.toString());
	}

	private static String resolve(String key) {
		if (Lists.ALL.containsKey(key)) return key;
		String plural = key + "s";
		if (Lists.ALL.containsKey(plural)) return plural;
		throw new IllegalArgumentException("no word list '" + key + "' in words.yml");
	}

	private static int index(String name, long seed, int occurrence, int size) {
		return (int) Math.floorMod(Hash.of(seed, name.hashCode(), occurrence), (long) size);
	}

	private static String titleCase(String text) {
		String[] words = text.split(" ", -1);
		for (int i = 0; i < words.length; i++) {
			String w = words[i];
			if (w.isEmpty() || (i > 0 && MINOR.contains(w))) continue;
			words[i] = Character.toUpperCase(w.charAt(0)) + w.substring(1);
		}
		return String.join(" ", words);
	}
}
