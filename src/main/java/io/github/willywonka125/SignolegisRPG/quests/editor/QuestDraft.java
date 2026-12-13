package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import io.github.willywonka125.SignolegisRPG.quests.QuestRegister;

/**
 * An editable copy of one quest file. The editor changes this; nothing is live until {@link QuestEditor} saves it.
 * <p>
 * Keeps the loaded file too, so comments and settings the editor doesn't know about survive a save.
 */
public class QuestDraft {

	/** Starts the draft file name of a template draft (ids can't contain a hyphen, so it can't clash). */
	public static final String TEMPLATE_PREFIX = "tpl-";

	/** Dialogue keys, in the order the editor shows them. */
	public static final String[] DIALOGUE_KEYS = { "offer", "accept", "in_progress", "complete", "after" };

	/** One objective, reward or prerequisite: its settings, including "type". */
	public static class Entry {
		public final Map<String, Object> values;

		public Entry(Map<String, Object> values) {
			this.values = values;
		}

		public String getType() {
			return String.valueOf(values.getOrDefault("type", "?")).toUpperCase();
		}
	}

	/** One stage: a description and its objectives, keyed by objective id. */
	public static class StageDraft {
		public String description;
		public final Map<String, Entry> objectives = new LinkedHashMap<>();
		/** Stage lines: start, in_progress, complete. */
		public final Map<String, String> dialogue = new LinkedHashMap<>();
		/** Other settings the editor doesn't change (id, next, end), kept as they are. */
		public final Map<String, Object> extra = new LinkedHashMap<>();
	}

	private final String id;
	private final YamlConfiguration file;
	private final boolean isNew;
	private final boolean template;

	/** Which target place the template page is showing (1 = template.target). */
	int shownTarget = 1;
	public String name;
	public String description;
	public int maxCompletions;
	public long cooldown;
	/** The quest's level: XP rewards scale with it. */
	public int level;
	/** Templates only: no level is written, so generated quests get the level of the zone they are in. */
	public boolean levelAuto;
	public boolean hidden;
	public boolean announce;
	public boolean announceRepeat;
	public boolean hideStageTotal;
	public final List<Entry> prerequisites = new ArrayList<>();
	public final List<StageDraft> stages = new ArrayList<>();
	public final List<Entry> rewards = new ArrayList<>();
	public final Map<String, String> dialogue = new LinkedHashMap<>();

	private QuestDraft(String id, YamlConfiguration file, boolean isNew, boolean template) {
		this.id = id;
		this.file = file;
		this.isNew = isNew;
		this.template = template;
		name = file.getString("name", id);
		description = file.getString("description", "");
		maxCompletions = file.getInt("max_completions", 1);
		cooldown = file.getLong("cooldown", 0L);
		level = Math.max(1, file.getInt("level", 1));
		levelAuto = template && !file.contains("level");
		hidden = file.getBoolean("hidden", false);
		announce = file.getBoolean("announce", true);
		announceRepeat = file.getBoolean("announce_repeat", false);
		hideStageTotal = file.getBoolean("hide_stage_total", false);
		readEntries(file.getMapList("prerequisites"), prerequisites);
		readEntries(file.getMapList("rewards"), rewards);
		for (Map<?, ?> stageMap : file.getMapList("stages")) {
			StageDraft stage = new StageDraft();
			stage.description = stageMap.get("description") == null ? "" : String.valueOf(stageMap.get("description"));
			if (stageMap.get("dialogue") instanceof Map<?, ?> lines) {
				for (Map.Entry<?, ?> e : lines.entrySet()) {
					if (e.getValue() != null) {
						stage.dialogue.put(String.valueOf(e.getKey()), String.valueOf(e.getValue()));
					}
				}
			}
			for (Map.Entry<String, Object> e : plainMap(stageMap).entrySet()) {
				if (!List.of("description", "objectives", "dialogue").contains(e.getKey())) {
					stage.extra.put(e.getKey(), e.getValue());
				}
			}
			if (stageMap.get("objectives") instanceof Map<?, ?> objectives) {
				for (Map.Entry<?, ?> e : objectives.entrySet()) {
					if (e.getValue() instanceof Map<?, ?> m) {
						stage.objectives.put(String.valueOf(e.getKey()), new Entry(plainMap(m)));
					}
				}
			}
			stages.add(stage);
		}
		ConfigurationSection d = file.getConfigurationSection("dialogue");
		if (d != null) {
			for (String key : d.getKeys(false)) {
				if (d.isString(key)) {
					dialogue.put(key, d.getString(key));
				}
			}
		}
	}

	/** Loads the quest's file for editing. */
	public static QuestDraft load(String id, File f) {
		return new QuestDraft(id, YamlConfiguration.loadConfiguration(f), false, false);
	}

	/** Loads a quest template (quests/templates/&lt;id&gt;.yml) for editing. */
	public static QuestDraft loadTemplate(String id, File f) {
		return new QuestDraft(id, YamlConfiguration.loadConfiguration(f), false, true);
	}

	/** A brand-new template with one empty stage and default template settings. */
	public static QuestDraft blankTemplate(String id) {
		YamlConfiguration yml = new YamlConfiguration();
		yml.set("template.creator", "human");
		yml.set("template.weight", 10);
		yml.set("template.pools", List.of("default"));
		QuestDraft draft = new QuestDraft(id, yml, true, true);
		StageDraft stage = new StageDraft();
		stage.description = "Stage 1";
		draft.stages.add(stage);
		return draft;
	}

	/**
	 * Loads a draft that was kept in quests/drafts/ over a restart.
	 * @param isNew true if the quest has no file of its own yet.
	 */
	public static QuestDraft restore(String id, File f, boolean isNew, boolean template) {
		return new QuestDraft(id, YamlConfiguration.loadConfiguration(f), isNew, template);
	}

	/** A brand-new quest with one empty stage. */
	public static QuestDraft blank(String id) {
		QuestDraft draft = new QuestDraft(id, new YamlConfiguration(), true, false);
		StageDraft stage = new StageDraft();
		stage.description = "Stage 1";
		draft.stages.add(stage);
		return draft;
	}

	/** A new quest that starts as a copy of this one. */
	public QuestDraft copyAs(String newId) {
		YamlConfiguration copy = new YamlConfiguration();
		try {
			copy.loadFromString(toYaml().saveToString());
		} catch (InvalidConfigurationException ex) {
			throw new IllegalStateException(ex);
		}
		return new QuestDraft(newId, copy, true, template);
	}

	/** @return true if this is a quest template (quests/templates), not an ordinary quest. */
	public boolean isTemplate() {
		return template;
	}

	/** @return The loaded file's settings, for the template: section (kept as it is on save). */
	public YamlConfiguration raw() {
		return file;
	}

	/** @return What names this draft in the drafts folder: the id, or tpl-&lt;id&gt; for a template. */
	public String draftKey() {
		return template ? TEMPLATE_PREFIX + id : id;
	}

	public String getId() {
		return id;
	}

	/** @return true if the quest has no file yet (new or copied). */
	public boolean isNew() {
		return isNew;
	}

	/** @return A free objective id for a new objective of this type, e.g. kill_2. */
	public String newObjectiveId(String type) {
		String base = type.toLowerCase();
		for (int n = 1; ; n++) {
			String candidate = base + "_" + n;
			boolean used = false;
			for (StageDraft stage : stages) {
				used |= stage.objectives.containsKey(candidate);
			}
			if (!used) {
				return candidate;
			}
		}
	}

	/** Writes the draft into the loaded file's settings and returns it (not saved to disk). */
	public YamlConfiguration toYaml() {
		file.set("name", name);
		file.set("description", description);
		file.set("max_completions", maxCompletions);
		file.set("cooldown", cooldown);
		file.set("level", template && levelAuto ? null : level);
		file.set("hidden", hidden ? true : null);
		file.set("announce", announce ? null : false); // only written when it isn't the default
		file.set("announce_repeat", announceRepeat ? true : null);
		file.set("hide_stage_total", hideStageTotal ? true : null);
		file.set("prerequisites", prerequisites.isEmpty() ? null : entryMaps(prerequisites));
		List<Map<String, Object>> stageMaps = new ArrayList<>();
		for (StageDraft stage : stages) {
			Map<String, Object> m = new LinkedHashMap<>();
			m.putAll(stage.extra);
			m.put("description", stage.description);
			if (!stage.dialogue.isEmpty()) {
				m.put("dialogue", new LinkedHashMap<>(stage.dialogue));
			}
			Map<String, Object> objectives = new LinkedHashMap<>();
			for (Map.Entry<String, Entry> e : stage.objectives.entrySet()) {
				objectives.put(e.getKey(), e.getValue().values);
			}
			m.put("objectives", objectives);
			stageMaps.add(m);
		}
		file.set("stages", stageMaps);
		file.set("rewards", rewards.isEmpty() ? null : entryMaps(rewards));
		file.set("dialogue", null);
		for (Map.Entry<String, String> e : dialogue.entrySet()) {
			file.set("dialogue." + e.getKey(), e.getValue());
		}
		return file;
	}

	/** Writes the draft to a file. */
	public void save(File f) throws IOException {
		toYaml().save(f);
	}

	private static void readEntries(List<Map<?, ?>> maps, List<Entry> into) {
		for (Map<?, ?> m : maps) {
			into.add(new Entry(plainMap(m)));
		}
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> plainMap(Map<?, ?> m) {
		return (Map<String, Object>) QuestRegister.toPlain(m);
	}

	private static List<Map<String, Object>> entryMaps(List<Entry> entries) {
		List<Map<String, Object>> out = new ArrayList<>();
		for (Entry e : entries) {
			out.add(e.values);
		}
		return out;
	}
}
