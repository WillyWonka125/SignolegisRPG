package io.github.willywonka125.SignolegisRPG.quests;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.logging.Logger;

import org.bukkit.configuration.ConfigurationSection;

/**
 * Maps a YAML "type" name (e.g. "KILL") to the code that builds that type from its settings.
 * One instance each for objectives, rewards and conditions.
 * <p>
 * Type constructors take the entry's ConfigurationSection, read their own settings, and throw
 * IllegalArgumentException (with a readable message) if a setting is missing or invalid.
 *
 * @param <T> What this registry builds: Objective, Reward or Condition.
 */
public class TypeRegistry<T> {

	private final String kind;
	private final Logger logger;
	private final Map<String, Function<ConfigurationSection, T>> factories = new LinkedHashMap<>();

	/**
	 * @param kind What this registry builds, for warnings (e.g. "objective").
	 * @param logger Where warnings go (the plugin's logger).
	 */
	public TypeRegistry(String kind, Logger logger) {
		this.kind = kind;
		this.logger = logger;
	}

	/**
	 * Adds a type. Names are case-insensitive ("kill" in YAML finds "KILL").
	 * @param type The name used in YAML, e.g. "KILL".
	 * @param factory Builds the type from its section, e.g. {@code KillObjective::new}.
	 */
	public void register(String type, Function<ConfigurationSection, T> factory) {
		String name = type.toUpperCase();
		if (factories.containsKey(name)) {
			logger.warning("Duplicate " + kind + " type '" + name + "' registered; the later one replaces the earlier.");
		}
		factories.put(name, factory);
	}

	/**
	 * Builds one entry from its section, based on its "type" setting.
	 * @param section The entry's settings (must include "type").
	 * @param where Where the entry is, for warnings (e.g. "bakery_delivery, stage 1, gather_wheat").
	 * @return The built entry, or null (after logging a warning) if the type is missing, unknown, or its settings are invalid.
	 */
	public T create(ConfigurationSection section, String where) {
		if (section == null) {
			logger.warning("quests.yml (" + where + "): " + kind + " has no settings.");
			return null;
		}
		String type = section.getString("type");
		if (type == null || type.isBlank()) {
			logger.warning("quests.yml (" + where + "): " + kind + " has no 'type'.");
			return null;
		}
		Function<ConfigurationSection, T> factory = factories.get(type.toUpperCase());
		if (factory == null) {
			logger.warning("quests.yml (" + where + "): unknown " + kind + " type '" + type + "'. Known types: " + String.join(", ", factories.keySet()));
			return null;
		}
		try {
			return factory.apply(section);
		} catch (IllegalArgumentException ex) {
			// Bad settings, reported by the type's constructor.
			logger.warning("quests.yml (" + where + "): " + kind + " '" + type + "': " + ex.getMessage());
		} catch (RuntimeException ex) {
			// Anything unexpected (e.g. a bug in a type's constructor): still don't stop the other quests loading.
			logger.warning("quests.yml (" + where + "): " + kind + " '" + type + "' failed to load: " + ex);
		}
		return null;
	}

	/** @return true if a type with this name is registered (case-insensitive). */
	public boolean isRegistered(String type) {
		return type != null && factories.containsKey(type.toUpperCase());
	}

	/** @return The registered type names, in registration order. */
	public Set<String> getTypes() {
		return Collections.unmodifiableSet(factories.keySet());
	}
}
