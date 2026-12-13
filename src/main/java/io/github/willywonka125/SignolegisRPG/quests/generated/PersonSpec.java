package io.github.willywonka125.SignolegisRPG.quests.generated;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.bukkit.configuration.ConfigurationSection;

/**
 * A person a template's quest talks about (template.people.&lt;id&gt;), giving {&lt;id&gt;.name}, {&lt;id&gt;.npc} and
 * {&lt;id&gt;.place}.
 * <pre>
 * people:
 *   smuggler: { at: tavern }                        # at a named building
 *   captain: { at: target2, source: existing }      # in a target town; only an NPC already there
 *   gossip: { at: giver, source: spawn, pools: [farmer] }
 * </pre>
 *
 * @param at     "giver" (the giver's town), "target", "target2", ... or a building's name
 * @param source EXISTING = an NPC already there, SPAWN = one made for the quest, EITHER = existing, else made
 * @param pools  jobs it may have (empty = any); a made NPC gets the first one
 */
public record PersonSpec(String id, String at, String source, List<String> pools) {

	public static final String EXISTING = "existing", SPAWN = "spawn", EITHER = "either";
	public static final List<String> SOURCES = List.of(EITHER, SPAWN, EXISTING);

	/**
	 * @param targets how many targets the template has
	 * @param buildings its building names
	 */
	static PersonSpec load(String id, ConfigurationSection s, int targets, List<String> buildings) {
		if (!QuestTemplate.isBuildingName(id)) {
			throw new IllegalArgumentException("person names may only use a-z, and not words like giver or place ('" + id + "')");
		}
		if (s == null) {
			throw new IllegalArgumentException("person '" + id + "' needs { at: ... }");
		}
		String at = s.getString("at", "giver").toLowerCase(Locale.ROOT);
		boolean known = at.equals("giver") || buildings.contains(at);
		for (int n = 1; n <= targets; n++) {
			known |= at.equals(QuestTemplate.targetKey(n));
		}
		if (!known) {
			throw new IllegalArgumentException("person '" + id + "': there is no town or building '" + at + "'");
		}
		String source = s.getString("source", EITHER).toLowerCase(Locale.ROOT);
		if (!SOURCES.contains(source)) {
			throw new IllegalArgumentException("person '" + id + "': source must be existing, spawn or either");
		}
		List<String> pools = new ArrayList<>();
		s.getStringList("pools").forEach(p -> pools.add(p.toLowerCase(Locale.ROOT)));
		return new PersonSpec(id, at, source, List.copyOf(pools));
	}

	/** Stand-in values, to check a template. */
	void putExample(Map<String, Object> values) {
		values.put(id + ".npc", 0);
		values.put(id + ".name", "Example");
		values.put(id + ".place", "Example");
	}
}
