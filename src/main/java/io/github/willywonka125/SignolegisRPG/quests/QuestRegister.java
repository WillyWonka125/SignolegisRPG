package io.github.willywonka125.SignolegisRPG.quests;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.regex.Pattern;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.integration.places.Places;
import io.github.willywonka125.SignolegisRPG.quests.conditions.LevelCondition;
import io.github.willywonka125.SignolegisRPG.quests.conditions.PermissionCondition;
import io.github.willywonka125.SignolegisRPG.quests.conditions.QuestCompletedCondition;
import io.github.willywonka125.SignolegisRPG.quests.objectives.BossObjective;
import io.github.willywonka125.SignolegisRPG.quests.objectives.CollectObjective;
import io.github.willywonka125.SignolegisRPG.quests.objectives.FindObjective;
import io.github.willywonka125.SignolegisRPG.quests.rewards.GearReward;
import io.github.willywonka125.SignolegisRPG.quests.objectives.DeliverObjective;
import io.github.willywonka125.SignolegisRPG.quests.objectives.PayObjective;
import io.github.willywonka125.SignolegisRPG.quests.objectives.EnterObjective;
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
 * Loads every quest into memory (once on enable, and on /sg quest reload).
 * Each quest is its own file, plugins/SignolegisRPG/quests/&lt;id&gt;.yml; the file name is the quest id.
 * An old single quests.yml is split into those files the first time (and kept as quests.yml.old).
 * <p>
 * Fail-safe: a quest with a broken prerequisite, objective or stage is skipped entirely (loading it
 * without that part would make it a different, easier quest); a broken reward is skipped on its own.
 * Every problem is logged with where it is.
 */
public class QuestRegister {

	private static final String FOLDER = "quests";
	private static final String OLD_FILE = "quests.yml";
	private static final String README = "README.txt";
	/** Allowed quest ids (they are also file names). */
	public static final Pattern ID_PATTERN = Pattern.compile("[a-z0-9_]+");
	/** Ids starting with this are generated quests; hand-written quests can't use it. */
	public static final String GENERATED_PREFIX = "g_";

	private final Signolegis si;
	private final Logger logger;
	private final File folder;
	/** Hand-written quests (the quests folder). */
	private final Map<String, Quest> quests = new LinkedHashMap<>();
	/** Generated quests (quests/generated, managed by GeneratedQuests); not touched by loadAll. */
	private final Map<String, Quest> generated = new LinkedHashMap<>();

	private final TypeRegistry<Objective> objectives;
	private final TypeRegistry<Reward> rewards;
	private final TypeRegistry<Condition> conditions;

	public QuestRegister(Signolegis si) {
		this.si = si;
		this.logger = si.getLogger();
		this.folder = new File(si.getDataFolder(), FOLDER);

		objectives = new TypeRegistry<>("objective", logger);
		objectives.register("KILL", KillObjective::new);
		objectives.register("COLLECT", CollectObjective::new);
		objectives.register("DELIVER", DeliverObjective::new);
		objectives.register("PAY", PayObjective::new);
		objectives.register("TALK", TalkObjective::new);
		objectives.register("LOCATION", LocationObjective::new);
		objectives.register("WAIT", WaitObjective::new);
		objectives.register("LEVEL", LevelObjective::new);
		objectives.register("ENTER", EnterObjective::new);
		objectives.register("BOSS", BossObjective::new);
		objectives.register("FIND", FindObjective::new);

		rewards = new TypeRegistry<>("reward", logger);
		rewards.register("XP", XpReward::new);
		rewards.register("ITEMS", ItemsReward::new);
		rewards.register("COMMAND", CommandReward::new);
		rewards.register("MONEY", s -> new MoneyReward(s, logger));
		rewards.register("GEAR", GearReward::new);
		rewards.register("SKILL_XP", io.github.willywonka125.SignolegisRPG.skills.SkillXpReward::new);

		conditions = new TypeRegistry<>("condition", logger);
		conditions.register("QUEST_COMPLETED", s -> new QuestCompletedCondition(s, si));
		conditions.register("PERMISSION", PermissionCondition::new);
		conditions.register("LEVEL", LevelCondition::new);
	}

	/**
	 * (Re)loads every quest file in the quests folder (alphabetical order).
	 * @return How many quests loaded.
	 */
	public int loadAll() {
		quests.clear();
		if (!folder.isDirectory()) {
			splitOldFile();
		}
		File[] files = folder.listFiles((dir, name) -> name.toLowerCase().endsWith(".yml"));
		if (files == null) {
			files = new File[0];
		}
		Arrays.sort(files, Comparator.comparing(File::getName));
		for (File f : files) {
			String id = f.getName().substring(0, f.getName().length() - 4);
			if (!ID_PATTERN.matcher(id).matches()) {
				logger.warning("quests/" + f.getName() + ": skipped; quest file names may only use a-z, 0-9 and _.");
				continue;
			}
			if (id.startsWith(GENERATED_PREFIX)) {
				logger.warning("quests/" + f.getName() + ": skipped; ids starting with " + GENERATED_PREFIX + " are kept for generated quests. Rename the file.");
				continue;
			}
			try {
				Quest quest = loadQuest(id, YamlConfiguration.loadConfiguration(f));
				if (quest != null) {
					quests.put(id, quest);
				} else {
					logger.warning("Quest '" + id + "' was skipped (see above).");
				}
			} catch (RuntimeException ex) {
				// One broken quest must never stop the others loading.
				logger.warning("Quest '" + id + "' failed to load: " + ex);
			}
		}
		checkReferences();
		logger.info("Loaded " + quests.size() + " quest(s).");
		return quests.size();
	}

	/**
	 * First start with the quests folder: splits quests.yml (the old single file, or the default one from the
	 * jar) into one file per quest, and writes its documentation header to quests/README.txt.
	 */
	private void splitOldFile() {
		folder.mkdirs();
		File old = new File(si.getDataFolder(), OLD_FILE);
		boolean fromJar = !old.exists();
		if (fromJar) {
			si.saveResource(OLD_FILE, false);
		}
		try {
			// The comment block at the top documents every type: keep it as the folder's README.
			List<String> header = new ArrayList<>();
			header.add("# Each quest is its own file here: <quest id>.yml (a-z, 0-9 and _ only).");
			header.add("# The file holds the quest's settings directly, e.g. name: \"...\", stages: [...]");
			header.add("# Edit quests in-game with /sg quest edit, or by hand and then /sg quest reload.");
			header.add("#");
			for (String line : Files.readAllLines(old.toPath(), StandardCharsets.UTF_8)) {
				if (!line.startsWith("#")) {
					break;
				}
				header.add(line);
			}
			Files.write(new File(folder, README).toPath(), header, StandardCharsets.UTF_8);

			ConfigurationSection section = YamlConfiguration.loadConfiguration(old).getConfigurationSection("quests");
			if (section != null) {
				for (String id : section.getKeys(false)) {
					ConfigurationSection questSection = section.getConfigurationSection(id);
					if (questSection == null) {
						continue;
					}
					YamlConfiguration out = new YamlConfiguration();
					for (String key : questSection.getKeys(false)) {
						out.set(key, toPlain(questSection.get(key)));
					}
					out.save(new File(folder, id.toLowerCase() + ".yml"));
				}
			}
			if (fromJar) {
				old.delete();
			} else {
				old.renameTo(new File(si.getDataFolder(), OLD_FILE + ".old"));
				logger.info("Split quests.yml into the quests folder (one file per quest); the old file is now quests.yml.old.");
			}
		} catch (IOException ex) {
			logger.log(Level.SEVERE, "Could not split " + OLD_FILE + " into the quests folder", ex);
		}
	}

	/** Turns sections into plain maps (recursively), so they can be written into another file. */
	public static Object toPlain(Object value) {
		if (value instanceof ConfigurationSection section) {
			Map<String, Object> map = new LinkedHashMap<>();
			for (String key : section.getKeys(false)) {
				map.put(key, toPlain(section.get(key)));
			}
			return map;
		}
		if (value instanceof List<?> list) {
			List<Object> out = new ArrayList<>();
			for (Object o : list) {
				out.add(toPlain(o));
			}
			return out;
		}
		if (value instanceof Map<?, ?> map) {
			Map<String, Object> out = new LinkedHashMap<>();
			for (Map.Entry<?, ?> e : map.entrySet()) {
				out.put(String.valueOf(e.getKey()), toPlain(e.getValue()));
			}
			return out;
		}
		return value;
	}

	/**
	 * Checks a quest without loading it (used by the editor before saving).
	 * @return The problems found (the same warnings loading would log); empty if the quest is fine.
	 */
	public List<String> check(String id, ConfigurationSection section) {
		List<String> problems = new ArrayList<>();
		Handler collector = new Handler() {
			@Override
			public void publish(LogRecord record) {
				if (record.getLevel().intValue() >= Level.WARNING.intValue()) {
					problems.add(record.getMessage());
				}
			}
			@Override public void flush() { }
			@Override public void close() { }
		};
		logger.addHandler(collector);
		try {
			if (loadQuest(id, section) == null && problems.isEmpty()) {
				problems.add("The quest could not be loaded.");
			}
		} catch (RuntimeException ex) {
			problems.add("The quest failed to load: " + ex);
		} finally {
			logger.removeHandler(collector);
		}
		return problems;
	}

	/**
	 * Loads one quest from its file into memory (replacing the old version), e.g. after the editor saved it.
	 * @return true if it loaded.
	 */
	public boolean reloadQuest(String id) {
		File f = getFile(id);
		Quest quest = f.exists() ? loadQuest(id, YamlConfiguration.loadConfiguration(f)) : null;
		if (quest == null) {
			quests.remove(id);
			return false;
		}
		quests.put(id, quest);
		checkReferences();
		return true;
	}

	/** Forgets a quest (its file is handled by the caller). */
	public void unloadQuest(String id) {
		quests.remove(id);
	}

	/** @return The quest's file (it may not exist yet). */
	public File getFile(String id) {
		return new File(folder, id + ".yml");
	}

	/** @return The quests folder. */
	public File getFolder() {
		return folder;
	}

	/** @return The objective types, for the editor. */
	public TypeRegistry<Objective> getObjectiveTypes() {
		return objectives;
	}

	/** @return The reward types, for the editor. */
	public TypeRegistry<Reward> getRewardTypes() {
		return rewards;
	}

	/** @return The prerequisite (condition) types, for the editor. */
	public TypeRegistry<Condition> getConditionTypes() {
		return conditions;
	}

	/** @return The quest, or null (after logging why) if it must be skipped. */
	private Quest loadQuest(String id, ConfigurationSection s) {
		if (s == null) {
			logger.warning("Quest (" + id + "): not a section.");
			return null;
		}
		String name = s.getString("name", id);
		String description = s.getString("description", "");
		int maxCompletions = s.getInt("max_completions", 1);
		long cooldown = s.getLong("cooldown", 0L);
		if (maxCompletions < 0 || cooldown < 0) {
			logger.warning("Quest (" + id + "): max_completions and cooldown can't be negative.");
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

		// Quest items (quest_items: key -> { material, name, lore, glint }); a broken one skips the quest.
		Map<String, QuestItemDef> questItems = new LinkedHashMap<>();
		ConfigurationSection itemSection = s.getConfigurationSection("quest_items");
		if (itemSection != null) {
			for (String key : itemSection.getKeys(false)) {
				if (!ID_PATTERN.matcher(key).matches() || !itemSection.isConfigurationSection(key)) {
					logger.warning("Quest (" + id + "): quest item '" + key + "' must be a-z, 0-9, _ with { material, name }.");
					return null;
				}
				try {
					questItems.put(key, QuestItemDef.parse(key, toPlainMap(itemSection.getConfigurationSection(key)),
							Math.max(1, s.getInt("level", 1))));
				} catch (IllegalArgumentException ex) {
					logger.warning("Quest (" + id + "): " + ex.getMessage());
					return null;
				}
			}
		}
		int level = Math.max(1, s.getInt("level", 1));
		Map<String, String> itemNames = new LinkedHashMap<>();
		questItems.forEach((k, d) -> itemNames.put(k, d.name()));

		// Stages: at least one, each with at least one objective; any broken objective skips the quest.
		List<Stage> stages = new ArrayList<>();
		List<Map<?, ?>> stageMaps = s.getMapList("stages");
		if (stageMaps.isEmpty()) {
			logger.warning("Quest (" + id + "): has no stages.");
			return null;
		}
		Set<String> stageIds = new HashSet<>();
		for (int i = 0; i < stageMaps.size(); i++) {
			String where = id + ", stage " + (i + 1);
			ConfigurationSection stageSection = toSection(stageMaps.get(i));
			String stageId = stageSection.getString("id");
			if (stageId != null && (!ID_PATTERN.matcher(stageId).matches() || !stageIds.add(stageId))) {
				logger.warning("Quest (" + where + "): stage id '" + stageId + "' must be a-z, 0-9, _ and not used by another stage.");
				return null;
			}
			Map<String, Conversation> conversations = new LinkedHashMap<>();
			ConfigurationSection objSection = stageSection.getConfigurationSection("objectives");
			if (objSection == null || objSection.getKeys(false).isEmpty()) {
				logger.warning("Quest (" + where + "): has no objectives.");
				return null;
			}
			Map<String, Objective> stageObjectives = new LinkedHashMap<>();
			for (String objId : objSection.getKeys(false)) {
				ConfigurationSection os = objSection.getConfigurationSection(objId);
				if (os != null) {
					// What some types need to know about their quest (quest items, boss strength).
					os.set("quest_id", id);
					os.set("objective_id", objId);
					os.set("quest_level", level);
					// createSection, not set: set() stores a Map as-is and getConfigurationSection() can't read it back.
					os.createSection("quest_item_names", itemNames);
				}
				Objective o = objectives.create(os, where + ", " + objId);
				if (o == null) {
					return null;
				}
				stageObjectives.put(objId, o);
				if (os != null && os.isSet("conversation")) {
					if (!(o instanceof TalkObjective) && !(o instanceof DeliverObjective) && !(o instanceof PayObjective)) {
						logger.warning("Quest (" + where + ", " + objId + "): only TALK, DELIVER and PAY objectives can have a conversation.");
						return null;
					}
					try {
						conversations.put(objId, Conversation.parse(os.get("conversation")));
					} catch (IllegalArgumentException ex) {
						logger.warning("Quest (" + where + ", " + objId + "): " + ex.getMessage());
						return null;
					}
				}
			}
			Map<String, String> stageDialogue = new HashMap<>();
			ConfigurationSection sd = stageSection.getConfigurationSection("dialogue");
			if (sd != null) {
				for (String key : Stage.DIALOGUE_KEYS) {
					if (sd.isString(key)) {
						stageDialogue.put(key, sd.getString(key));
					}
				}
			}
			stages.add(new Stage(stageId, stageSection.getString("description", "Stage " + (i + 1)), stageObjectives,
					stageSection.getString("next"), stageSection.getBoolean("end", false), stageDialogue, conversations));
		}
		if (!checkBranches(id, stages)) {
			return null;
		}

		// Complexity: the objectives' work plus travel (generated quests set travel = blocks from the giver).
		double complexity = s.getDouble("travel", 0) / 400.0;
		for (Stage st : stages) {
			for (Objective o : st.getObjectives().values()) {
				complexity += o.complexity();
			}
		}
		if (s.isSet("complexity")) {
			complexity = s.getDouble("complexity");
		}

		// Gear rewards: boss quests always give good gear; others roll for it. The giver's job sets what it is.
		boolean hasBoss = stages.stream().anyMatch(st -> st.getObjectives().values().stream()
				.anyMatch(o -> o instanceof BossObjective));

		// Rewards: a broken one is skipped on its own.
		List<Reward> questRewards = new ArrayList<>();
		List<Map<?, ?>> rewardMaps = s.getMapList("rewards");
		for (int i = 0; i < rewardMaps.size(); i++) {
			ConfigurationSection rewardSection = toSection(rewardMaps.get(i));
			rewardSection.set("quest_level", level); // XP and gear rewards scale with the quest's level
			rewardSection.set("quest_complexity", complexity);
			rewardSection.set("quest_boss", hasBoss);
			if (s.isString("giver_job") && !rewardSection.isSet("job")) {
				rewardSection.set("giver_job", s.getString("giver_job"));
			}
			Reward r = rewards.create(rewardSection, id + ", reward " + (i + 1));
			if (r != null && rewardSection.isSet("if")) {
				try {
					FlagTest test = FlagTest.parse(rewardSection.getString("if"));
					r = test == null ? r : new ConditionalReward(r, test);
				} catch (IllegalArgumentException ex) {
					logger.warning("Quest (" + id + ", reward " + (i + 1) + "): " + ex.getMessage());
					r = null;
				}
			}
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

		Quest quest = new Quest(id, name, description, maxCompletions, cooldown, prerequisites, stages, questRewards, dialogue,
				s.getBoolean("hidden", false), s.getBoolean("announce", true), s.getBoolean("announce_repeat", false));
		quest.setExtras(level, complexity, questItems);
		quest.setHideStageTotal(s.getBoolean("hide_stage_total", false));
		return quest;
	}

	/**
	 * Checks goto / next targets (a missing one skips the quest) and warns about stages that can't be reached
	 * or that can't lead to the quest's end (a loop with no way out).
	 * @return false if the quest must be skipped.
	 */
	private boolean checkBranches(String id, List<Stage> stages) {
		Map<String, Integer> index = new HashMap<>();
		for (int i = 0; i < stages.size(); i++) {
			if (stages.get(i).getId() != null) {
				index.put(stages.get(i).getId(), i);
			}
		}
		int end = stages.size(); // a node for "quest complete"
		List<Set<Integer>> edges = new ArrayList<>();
		for (int i = 0; i < stages.size(); i++) {
			Stage st = stages.get(i);
			String where = "Quest (" + id + ", stage " + (i + 1) + "): ";
			Set<Integer> to = new HashSet<>();
			if (st.getNext() != null) {
				if (!index.containsKey(st.getNext())) {
					logger.warning(where + "next: '" + st.getNext() + "' isn't the id of a stage.");
					return false;
				}
				if (st.isEnd()) {
					logger.warning(where + "has both next and end; next is used.");
				}
				to.add(index.get(st.getNext()));
			} else {
				to.add(st.isEnd() ? end : i + 1);
			}
			for (Conversation c : st.getConversations().values()) {
				for (Conversation.Choice choice : c.getChoices()) {
					if (choice.gotoStage() != null) {
						if (!index.containsKey(choice.gotoStage())) {
							logger.warning(where + "choice '" + choice.text() + "' goes to '" + choice.gotoStage()
									+ "', which isn't the id of a stage.");
							return false;
						}
						to.add(index.get(choice.gotoStage()));
					}
				}
			}
			edges.add(to);
		}
		// Reachable from the first stage.
		boolean[] reached = new boolean[end + 1];
		java.util.ArrayDeque<Integer> queue = new java.util.ArrayDeque<>(List.of(0));
		reached[0] = true;
		while (!queue.isEmpty()) {
			int n = queue.poll();
			if (n == end) {
				continue;
			}
			for (int t : edges.get(n)) {
				if (!reached[t]) {
					reached[t] = true;
					queue.add(t);
				}
			}
		}
		// Can reach the end: repeat until nothing changes.
		boolean[] canEnd = new boolean[end + 1];
		canEnd[end] = true;
		for (boolean changed = true; changed; ) {
			changed = false;
			for (int i = 0; i < stages.size(); i++) {
				if (!canEnd[i] && edges.get(i).stream().anyMatch(t -> canEnd[t])) {
					canEnd[i] = changed = true;
				}
			}
		}
		for (int i = 0; i < stages.size(); i++) {
			String where = "Quest (" + id + ", stage " + (i + 1) + "): ";
			if (!reached[i]) {
				logger.warning(where + "can never be reached (no stage before it moves on to it, and none goes to it).");
			} else if (!canEnd[i]) {
				logger.warning(where + "can't lead to the end of the quest (a loop with no way out).");
			}
		}
		return true;
	}

	private static Map<String, Object> toPlainMap(ConfigurationSection section) {
		Map<String, Object> map = new LinkedHashMap<>();
		for (String key : section.getKeys(false)) {
			map.put(key, toPlain(section.get(key)));
		}
		return map;
	}

	/** Warns about QUEST_COMPLETED prerequisites naming quests that don't exist (only checkable once all are loaded). */
	private void checkReferences() {
		for (Quest quest : quests.values()) {
			for (Condition c : quest.getPrerequisites()) {
				if (c instanceof QuestCompletedCondition qc && !quests.containsKey(qc.getQuestId())) {
					logger.warning("Quest (" + quest.getId() + "): prerequisite quest '" + qc.getQuestId()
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
							: e.getValue() instanceof DeliverObjective d ? d.getNpcId()
							: e.getValue() instanceof PayObjective p ? p.getNpcId() : -1;
					if (npcId >= 0 && Npcs.get(npcId) == null) {
						logger.warning("Quest (" + quest.getId() + ", stage " + (i + 1) + ", " + e.getKey()
								+ "): there is no NPC with id " + npcId + " (use /npc select, then /npc id).");
					}
				}
				for (Map.Entry<String, Conversation> e : quest.getStages().get(i).getConversations().entrySet()) {
					for (int speaker : e.getValue().getSpeakerNpcs()) {
						if (Npcs.get(speaker) == null) {
							logger.warning("Quest (" + quest.getId() + ", stage " + (i + 1) + ", " + e.getKey()
									+ "): conversation speaker " + speaker + " isn't an NPC id.");
						}
					}
				}
			}
		}
	}

	/**
	 * Warns about ENTER objectives whose place can't be found (e.g. after the world was regenerated).
	 * Run once the server has started (worlds loaded) and after a reload.
	 */
	public void checkPlaces() {
		Places places = si.getPlaces();
		int enterCount = 0;
		for (Quest quest : quests.values()) {
			for (int i = 0; i < quest.getStages().size(); i++) {
				for (Map.Entry<String, Objective> e : quest.getStages().get(i).getObjectives().entrySet()) {
					if (!(e.getValue() instanceof EnterObjective enter)) {
						continue;
					}
					enterCount++;
					if (enter.getId() == null || !places.isAvailable()) {
						continue;
					}
					String where = "Quest (" + quest.getId() + ", stage " + (i + 1) + ", " + e.getKey() + "): ";
					World world = Bukkit.getWorld(enter.getWorld());
					if (world == null) {
						logger.warning(where + "world '" + enter.getWorld() + "' isn't loaded.");
					} else if (!places.isActive(world)) {
						logger.warning(where + "world '" + enter.getWorld() + "' doesn't use the SignolegisRPG world generator (or isn't in swg.worlds).");
					} else if (places.find(world, enter.getPlace(), enter.getId(), enter.getX(), enter.getZ()).isEmpty()) {
						logger.warning(where + "there is no " + enter.getPlace().name().toLowerCase() + " with id " + enter.getId()
								+ " near " + enter.getX() + ", " + enter.getZ() + " (was the world regenerated? Copy a new line from /sg quest here).");
					}
				}
			}
		}
		if (enterCount > 0 && !places.isAvailable()) {
			logger.warning(enterCount + " ENTER objective(s) can't be completed: " + places.describe());
		}
	}

	/**
	 * Short { ... } entries inside a list come back from the YAML loader as Maps, not sections.
	 * This turns one into a section (nested maps become nested sections too).
	 */
	private ConfigurationSection toSection(Map<?, ?> map) {
		return new MemoryConfiguration().createSection("entry", map);
	}

	/** @return The quest (hand-written or generated), or null if there is none with this id. */
	public Quest getQuest(String id) {
		if (id == null) {
			return null;
		}
		Quest quest = quests.get(id);
		return quest != null ? quest : generated.get(id);
	}

	/** @return true if a hand-written or generated quest with this id is loaded. */
	public boolean isQuest(String id) {
		return id != null && (quests.containsKey(id) || generated.containsKey(id));
	}

	/** @return All hand-written quests, in file name order (read-only). Generated quests are left out. */
	public Collection<Quest> getQuests() {
		return Collections.unmodifiableCollection(quests.values());
	}

	// -- Generated quests (see quests.generated.GeneratedQuests) --

	/**
	 * Loads a generated quest from its settings (replacing one with the same id).
	 * @return The quest, or null (after logging why) if it couldn't be loaded.
	 */
	public Quest addGenerated(String id, ConfigurationSection section) {
		Quest quest = loadQuest(id, section);
		if (quest != null) {
			generated.put(id, quest);
		}
		return quest;
	}

	/** Forgets a generated quest. */
	public void removeGenerated(String id) {
		generated.remove(id);
	}

	/** Forgets every generated quest (before loading them again). */
	public void clearGenerated() {
		generated.clear();
	}

	public boolean isGenerated(String id) {
		return id != null && generated.containsKey(id);
	}

	/** @return All generated quests (read-only). */
	public Collection<Quest> getGeneratedQuests() {
		return Collections.unmodifiableCollection(generated.values());
	}
}
