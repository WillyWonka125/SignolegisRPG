package io.github.willywonka125.SignolegisRPG.quests;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.quests.conditions.LevelCondition;
import io.github.willywonka125.SignolegisRPG.quests.conditions.PermissionCondition;
import io.github.willywonka125.SignolegisRPG.quests.conditions.QuestCompletedCondition;
import io.github.willywonka125.SignolegisRPG.quests.objectives.CollectObjective;
import io.github.willywonka125.SignolegisRPG.quests.objectives.DeliverObjective;
import io.github.willywonka125.SignolegisRPG.quests.objectives.KillObjective;
import io.github.willywonka125.SignolegisRPG.quests.objectives.LevelObjective;
import io.github.willywonka125.SignolegisRPG.quests.objectives.LocationObjective;
import io.github.willywonka125.SignolegisRPG.quests.objectives.TalkObjective;
import io.github.willywonka125.SignolegisRPG.quests.objectives.WaitObjective;
import io.github.willywonka125.SignolegisRPG.quests.rewards.CommandReward;
import io.github.willywonka125.SignolegisRPG.quests.rewards.ItemsReward;
import io.github.willywonka125.SignolegisRPG.quests.rewards.MoneyReward;
import io.github.willywonka125.SignolegisRPG.quests.rewards.XpReward;

/**
 * Loads every quest from quests.yml into memory (once on enable, and on /sg quest reload).
 * <p>
 * Fail-safe: a quest with a broken prerequisite, objective or stage is skipped entirely (loading it
 * without that part would make it a different, easier quest); a broken reward is skipped on its own.
 * Every problem is logged with where it is.
 */
public class QuestRegister {

	private static final String FILE_NAME = "quests.yml";

	private final Signolegis si;
	private final Logger logger;
	private final File file;
	private FileConfiguration questFileConfiguration;
	private final Map<String, Quest> quests = new LinkedHashMap<>();

	private final TypeRegistry<Objective> objectives;
	private final TypeRegistry<Reward> rewards;
	private final TypeRegistry<Condition> conditions;

	public QuestRegister(Signolegis si) {
		this.si = si;
		this.logger = si.getLogger();
		this.file = new File(si.getDataFolder(), FILE_NAME);

		objectives = new TypeRegistry<>("objective", logger);
		objectives.register("KILL", KillObjective::new);
		objectives.register("COLLECT", CollectObjective::new);
		objectives.register("DELIVER", DeliverObjective::new);
		objectives.register("TALK", TalkObjective::new);
		objectives.register("LOCATION", LocationObjective::new);
		objectives.register("WAIT", WaitObjective::new);
		objectives.register("LEVEL", LevelObjective::new);

		rewards = new TypeRegistry<>("reward", logger);
		rewards.register("XP", XpReward::new);
		rewards.register("ITEMS", ItemsReward::new);
		rewards.register("COMMAND", CommandReward::new);
		rewards.register("MONEY", s -> new MoneyReward(s, logger));

		conditions = new TypeRegistry<>("condition", logger);
		conditions.register("QUEST_COMPLETED", s -> new QuestCompletedCondition(s, si));
		conditions.register("PERMISSION", PermissionCondition::new);
		conditions.register("LEVEL", LevelCondition::new);
	}

	/**
	 * (Re)loads quests.yml. Creates it from the default in the jar if it doesn't exist.
	 * @return How many quests loaded.
	 */
	public int loadAll() {
		quests.clear();
		if (!file.exists()) {
			si.saveResource(FILE_NAME, false);
		}
		questFileConfiguration = YamlConfiguration.loadConfiguration(file);

		ConfigurationSection section = questFileConfiguration.getConfigurationSection("quests");
		if (section == null) {
			logger.warning(FILE_NAME + " has no 'quests' section; no quests loaded.");
			return 0;
		}
		for (String id : section.getKeys(false)) {
			try {
				Quest quest = loadQuest(id, section.getConfigurationSection(id));
				if (quest != null) {
					quests.put(id, quest);
				} else {
					logger.warning(FILE_NAME + ": quest '" + id + "' was skipped (see above).");
				}
			} catch (RuntimeException ex) {
				// One broken quest must never stop the others loading.
				logger.warning(FILE_NAME + ": quest '" + id + "' failed to load: " + ex);
			}
		}
		checkReferences();
		logger.info("Loaded " + quests.size() + " quest(s).");
		return quests.size();
	}

	/** @return The quest, or null (after logging why) if it must be skipped. */
	private Quest loadQuest(String id, ConfigurationSection s) {
		if (s == null) {
			logger.warning(FILE_NAME + " (" + id + "): not a section.");
			return null;
		}
		String name = s.getString("name", id);
		String description = s.getString("description", "");
		int maxCompletions = s.getInt("max_completions", 1);
		long cooldown = s.getLong("cooldown", 0L);
		if (maxCompletions < 0 || cooldown < 0) {
			logger.warning(FILE_NAME + " (" + id + "): max_completions and cooldown can't be negative.");
			return null;
		}

		// Prerequisites: any broken one skips the quest.
		List<Condition> prerequisites = new ArrayList<>();
		List<Map<?, ?>> prereqMaps = s.getMapList("prerequisites");
		for (int i = 0; i < prereqMaps.size(); i++) {
			Condition c = conditions.create(toSection(prereqMaps.get(i)), id + ", prerequisite " + (i + 1));
			if (c == null) {
				return null;
			}
			prerequisites.add(c);
		}

		// Stages: at least one, each with at least one objective; any broken objective skips the quest.
		List<Stage> stages = new ArrayList<>();
		List<Map<?, ?>> stageMaps = s.getMapList("stages");
		if (stageMaps.isEmpty()) {
			logger.warning(FILE_NAME + " (" + id + "): has no stages.");
			return null;
		}
		for (int i = 0; i < stageMaps.size(); i++) {
			String where = id + ", stage " + (i + 1);
			ConfigurationSection stageSection = toSection(stageMaps.get(i));
			ConfigurationSection objSection = stageSection.getConfigurationSection("objectives");
			if (objSection == null || objSection.getKeys(false).isEmpty()) {
				logger.warning(FILE_NAME + " (" + where + "): has no objectives.");
				return null;
			}
			Map<String, Objective> stageObjectives = new LinkedHashMap<>();
			for (String objId : objSection.getKeys(false)) {
				Objective o = objectives.create(objSection.getConfigurationSection(objId), where + ", " + objId);
				if (o == null) {
					return null;
				}
				stageObjectives.put(objId, o);
			}
			stages.add(new Stage(stageSection.getString("description", "Stage " + (i + 1)), stageObjectives));
		}

		// Rewards: a broken one is skipped on its own.
		List<Reward> questRewards = new ArrayList<>();
		List<Map<?, ?>> rewardMaps = s.getMapList("rewards");
		for (int i = 0; i < rewardMaps.size(); i++) {
			Reward r = rewards.create(toSection(rewardMaps.get(i)), id + ", reward " + (i + 1));
			if (r != null) {
				questRewards.add(r);
			}
		}

		Map<String, String> dialogue = new HashMap<>();
		ConfigurationSection dialogueSection = s.getConfigurationSection("dialogue");
		if (dialogueSection != null) {
			for (String key : dialogueSection.getKeys(false)) {
				if (dialogueSection.isString(key)) {
					dialogue.put(key, dialogueSection.getString(key));
				}
			}
		}

		return new Quest(id, name, description, maxCompletions, cooldown, prerequisites, stages, questRewards, dialogue);
	}

	/** Warns about QUEST_COMPLETED prerequisites naming quests that don't exist (only checkable once all are loaded). */
	private void checkReferences() {
		for (Quest quest : quests.values()) {
			for (Condition c : quest.getPrerequisites()) {
				if (c instanceof QuestCompletedCondition qc && !quests.containsKey(qc.getQuestId())) {
					logger.warning(FILE_NAME + " (" + quest.getId() + "): prerequisite quest '" + qc.getQuestId()
							+ "' doesn't exist (or failed to load), so this quest can't be started.");
				}
			}
		}
	}

	/**
	 * Warns about TALK/DELIVER objectives naming NPCs that don't exist. Only meaningful once Citizens has
	 * loaded its NPCs (it does that after all plugins are enabled), so this runs on CitizensEnableEvent
	 * and after /sg quest reload, not during loadAll on startup.
	 */
	public void checkNpcs() {
		for (Quest quest : quests.values()) {
			for (int i = 0; i < quest.getStages().size(); i++) {
				for (Map.Entry<String, Objective> e : quest.getStages().get(i).getObjectives().entrySet()) {
					int npcId = e.getValue() instanceof TalkObjective t ? t.getNpcId()
							: e.getValue() instanceof DeliverObjective d ? d.getNpcId() : -1;
					if (npcId >= 0 && Npcs.get(npcId) == null) {
						logger.warning(FILE_NAME + " (" + quest.getId() + ", stage " + (i + 1) + ", " + e.getKey()
								+ "): there is no NPC with id " + npcId + " (use /npc select, then /npc id).");
					}
				}
			}
		}
	}

	/**
	 * Short { ... } entries inside a list come back from the YAML loader as Maps, not sections.
	 * This turns one into a section (nested maps become nested sections too).
	 */
	private ConfigurationSection toSection(Map<?, ?> map) {
		return new MemoryConfiguration().createSection("entry", map);
	}

	/** @return The quest, or null if there is none with this id. */
	public Quest getQuest(String id) {
		return id == null ? null : quests.get(id);
	}

	public boolean isQuest(String id) {
		return id != null && quests.containsKey(id);
	}

	/** @return All loaded quests, in quests.yml order (read-only). */
	public Collection<Quest> getQuests() {
		return Collections.unmodifiableCollection(quests.values());
	}
}
