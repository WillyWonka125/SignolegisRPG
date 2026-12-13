package io.github.willywonka125.SignolegisRPG.quests.generated;

import org.bukkit.configuration.ConfigurationSection;

/**
 * Where a generated quest came from: the generated: section at the top of its file.
 *
 * @param template The template's id.
 * @param giver The giver's key (e.g. "npc:12").
 * @param giverNpc The giver's Citizens id, or -1.
 * @param created When it was made (millis).
 * @param world The giver's world when it was made.
 * @param worldUid That world's UID then (a different one now = the world was reset).
 * @param seed That world's seed then.
 * @param shared First to finish claims it.
 * @param target The target place's key (PlaceRef.key()), or null.
 * @param actors NPCs made for this quest.
 */
public record GeneratedInfo(String template, String giver, int giverNpc, long created, String world, String worldUid, long seed,
		boolean shared, String target, java.util.List<QuestActors.Actor> actors) {

	static GeneratedInfo load(ConfigurationSection s) {
		if (s == null || s.getString("template") == null || s.getString("world") == null) {
			throw new IllegalArgumentException("missing or incomplete 'generated:' section");
		}
		return new GeneratedInfo(s.getString("template"), s.getString("giver", ""), s.getInt("giver_npc", -1), s.getLong("created"),
				s.getString("world"), s.getString("world_uid", ""), s.getLong("seed"), s.getBoolean("shared", false), s.getString("target"),
				QuestActors.Actor.load(s.getConfigurationSection("actors")));
	}

	void write(ConfigurationSection s) {
		s.set("template", template);
		s.set("giver", giver);
		s.set("giver_npc", giverNpc);
		s.set("created", created);
		s.set("world", world);
		s.set("world_uid", worldUid);
		s.set("seed", seed);
		s.set("shared", shared);
		s.set("target", target);
		for (int n = 0; n < actors.size(); n++) {
			actors.get(n).write(s.createSection("actors." + n));
		}
	}
}
