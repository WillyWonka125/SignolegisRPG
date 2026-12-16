package io.github.willywonka125.SignolegisRPG.quests.progress;

import java.util.Set;
import java.util.HashSet;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import org.bukkit.configuration.InvalidConfigurationException;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.core.PlayerStore;

/**
 * Loads and saves each player's quest progress in playerdata/&lt;uuid&gt;.yml.
 * <pre>
 * active:
 *   &lt;quest id&gt;:
 *     started: &lt;millis&gt;
 *     giver: &lt;npc id or -1&gt;
 *     stage: 0
 *     stage_started: &lt;millis&gt;
 *     progress: { &lt;objective id&gt;: 4 }
 *     flags: { path: fight }     # set by dialogue choices
 *     goto: &lt;stage id&gt;          # picked by a choice, used when the stage is done
 * completed:
 *   &lt;quest id&gt;: { count: 1, last: &lt;millis&gt; }
 * templates:            # generated quests completed, by template
 *   &lt;template id&gt;: { count: 1, last: &lt;millis&gt; }
 * tracked: &lt;quest id shown in the HUD&gt;
 * hud: true
 * </pre>
 * Players are loaded when they join (or when first needed) and saved/unloaded when they quit.
 */
public class QuestProgressStore {

	private final Signolegis si;
	private final File folder;
	private final Map<UUID, PlayerQuestData> loaded = new HashMap<>();
	/** Players whose saved data couldn't be read at all. Nothing is written over it until someone has looked. */
	private final Set<UUID> unreadable = new HashSet<>();

	public QuestProgressStore(Signolegis instance) {
		si = instance;
		folder = new File(si.getDataFolder(), "playerdata");
	}

	/** @return The player's data, loading it from file first if needed. Never null. */
	public PlayerQuestData get(UUID uuid) {
		return loaded.computeIfAbsent(uuid, this::load);
	}

	private File file(UUID uuid) {
		return new File(folder, uuid + ".yml");
	}

	private PlayerQuestData load(UUID uuid) {
		PlayerQuestData data = new PlayerQuestData();
		YamlConfiguration yml = new YamlConfiguration();
		PlayerStore db = si.getPlayerStore();
		String saved = db == null ? null : db.get(PlayerStore.QUESTS, uuid);
		boolean read = false;
		if (saved != null) {
			try {
				yml.loadFromString(saved);
				read = true;
			} catch (InvalidConfigurationException ex) {
				si.getLogger().log(Level.SEVERE, "Could not read quest progress for " + uuid + " from the database. Trying the YAML copy.", ex);
				yml = new YamlConfiguration();
			}
		}
		if (!read) {
			File file = file(uuid);
			if (!file.exists()) {
				if (saved != null) {
					unreadable.add(uuid);
				}
				return data;
			}
			try {
				yml.load(file);
			} catch (IOException | InvalidConfigurationException ex) {
				si.getLogger().log(Level.SEVERE, "Could not read quest progress for " + uuid + ". It won't be overwritten; check " + file, ex);
				unreadable.add(uuid);
				return data;
			}
		}

		ConfigurationSection active = yml.getConfigurationSection("active");
		if (active != null) {
			for (String questId : active.getKeys(false)) {
				ConfigurationSection s = active.getConfigurationSection(questId);
				if (s == null) {
					continue;
				}
				ActiveQuest aq = new ActiveQuest(questId, s.getLong("started", System.currentTimeMillis()), s.getInt("giver", -1));
				aq.setStage(s.getInt("stage", 0), s.getLong("stage_started", aq.getStartedAt()));
				aq.setStep(s.getInt("step", aq.getStage() + 1));
				ConfigurationSection progress = s.getConfigurationSection("progress");
				if (progress != null) {
					for (String objectiveId : progress.getKeys(false)) {
						aq.setProgress(objectiveId, progress.getInt(objectiveId));
					}
				}
				ConfigurationSection flags = s.getConfigurationSection("flags");
				if (flags != null) {
					for (String key : flags.getKeys(false)) {
						aq.setFlag(key, flags.getString(key));
					}
				}
				aq.setPendingGoto(s.getString("goto"));
				ConfigurationSection back = s.getConfigurationSection("choice");
				if (back != null) {
					Map<String, String> backFlags = new java.util.HashMap<>();
					Map<String, Integer> backProgress = new java.util.HashMap<>();
					ConfigurationSection f = back.getConfigurationSection("flags");
					if (f != null) {
						f.getKeys(false).forEach(k -> backFlags.put(k, f.getString(k)));
					}
					ConfigurationSection p = back.getConfigurationSection("progress");
					if (p != null) {
						p.getKeys(false).forEach(k -> backProgress.put(k, p.getInt(k)));
					}
					aq.setChoicePoint(new ActiveQuest.ChoicePoint(back.getInt("stage"), back.getInt("step", 1), backFlags, backProgress));
				}
				data.addActive(aq);
			}
		}

		ConfigurationSection completed = yml.getConfigurationSection("completed");
		if (completed != null) {
			for (String questId : completed.getKeys(false)) {
				data.setCompletion(questId, new PlayerQuestData.Completion(
						completed.getInt(questId + ".count", 1), completed.getLong(questId + ".last", 0L)));
			}
		}
		ConfigurationSection templates = yml.getConfigurationSection("templates");
		if (templates != null) {
			for (String templateId : templates.getKeys(false)) {
				data.setTemplateCompletion(templateId, new PlayerQuestData.Completion(
						templates.getInt(templateId + ".count", 1), templates.getLong(templateId + ".last", 0L)));
			}
		}
		data.setTracked(yml.getString("tracked"));
		data.setHudEnabled(yml.getBoolean("hud", true));
		data.setNotifyEnabled(yml.getBoolean("notify", true));
		data.setWaypointsEnabled(yml.getBoolean("waypoints", true));
		data.setLevel(yml.getInt("level.level", 1), yml.getLong("level.xp", 0));
		data.setBoost(yml.getDouble("level.boost.multiplier", 1.0), yml.getInt("level.boost.levels_left", 0));
		for (String questId : yml.getStringList("notified")) {
			data.setNotified(questId, true);
		}
		data.setDirty(false);
		return data;
	}

	/** Saves one player's data if it is loaded (whether or not it changed). */
	public void save(UUID uuid) {
		PlayerQuestData data = loaded.get(uuid);
		if (data == null) {
			return;
		}
		YamlConfiguration yml = new YamlConfiguration();
		yml.set("tracked", data.getTracked());
		yml.set("hud", data.isHudEnabled());
		yml.set("notify", data.isNotifyEnabled());
		yml.set("waypoints", data.isWaypointsEnabled());
		yml.set("level.level", data.getLevel());
		yml.set("level.xp", data.getXp());
		if (data.getBoostLevelsLeft() > 0) {
			yml.set("level.boost.multiplier", data.getBoostMultiplier());
			yml.set("level.boost.levels_left", data.getBoostLevelsLeft());
		}
		yml.set("notified", new ArrayList<>(data.getNotified()));
		for (ActiveQuest aq : data.getActive().values()) {
			String base = "active." + aq.getQuestId();
			yml.set(base + ".started", aq.getStartedAt());
			yml.set(base + ".giver", aq.getGiverNpc());
			yml.set(base + ".stage", aq.getStage());
			yml.set(base + ".stage_started", aq.getStageStartedAt());
			yml.set(base + ".step", aq.getStep());
			for (Map.Entry<String, Integer> p : aq.getAllProgress().entrySet()) {
				yml.set(base + ".progress." + p.getKey(), p.getValue());
			}
			for (Map.Entry<String, String> f : aq.getFlags().entrySet()) {
				yml.set(base + ".flags." + f.getKey(), f.getValue());
			}
			yml.set(base + ".goto", aq.getPendingGoto());
			ActiveQuest.ChoicePoint back = aq.getChoicePoint();
			if (back != null) {
				yml.set(base + ".choice.stage", back.stage());
				yml.set(base + ".choice.step", back.step());
				back.flags().forEach((k, v) -> yml.set(base + ".choice.flags." + k, v));
				back.progress().forEach((k, v) -> yml.set(base + ".choice.progress." + k, v));
			}
		}
		for (Map.Entry<String, PlayerQuestData.Completion> c : data.getCompleted().entrySet()) {
			yml.set("completed." + c.getKey() + ".count", c.getValue().count());
			yml.set("completed." + c.getKey() + ".last", c.getValue().last());
		}
		for (Map.Entry<String, PlayerQuestData.Completion> c : data.getTemplateCompletions().entrySet()) {
			yml.set("templates." + c.getKey() + ".count", c.getValue().count());
			yml.set("templates." + c.getKey() + ".last", c.getValue().last());
		}
		if (unreadable.contains(uuid)) {
			return;
		}
		PlayerStore db = si.getPlayerStore();
		if (db != null) {
			db.saveQuests(uuid, yml.saveToString());
			data.setDirty(false);
			return;
		}
		try {
			folder.mkdirs();
			yml.save(file(uuid));
			data.setDirty(false);
		} catch (IOException ex) {
			si.getLogger().log(Level.SEVERE, "Could not save quest progress for " + uuid, ex);
		}
	}

	/** Saves every loaded player whose data changed since the last save. */
	public void saveDirty() {
		for (Map.Entry<UUID, PlayerQuestData> e : loaded.entrySet()) {
			if (e.getValue().isDirty()) {
				save(e.getKey());
			}
		}
	}

	/** Saves every loaded player. */
	public void saveAll() {
		for (UUID uuid : new ArrayList<>(loaded.keySet())) {
			save(uuid);
		}
	}

	/** @return Every player with progress: loaded ones and saved files. */
	public Set<UUID> allPlayers() {
		Set<UUID> all = new HashSet<>(loaded.keySet());
		PlayerStore db = si.getPlayerStore();
		if (db != null) {
			all.addAll(db.players(PlayerStore.QUESTS));
		}
		String[] names = folder.list();
		if (names != null) {
			for (String name : names) {
				if (name.endsWith(".yml")) {
					try {
						all.add(UUID.fromString(name.substring(0, name.length() - 4)));
					} catch (IllegalArgumentException ignored) {
						// not a player file
					}
				}
			}
		}
		return all;
	}

	/** @return The player's data, without keeping it in memory if it wasn't already. */
	public PlayerQuestData peek(UUID uuid) {
		PlayerQuestData data = loaded.get(uuid);
		return data != null ? data : load(uuid);
	}

	public boolean isLoaded(UUID uuid) {
		return loaded.containsKey(uuid);
	}

	/** @return true if this player has a saved progress file. */
	public boolean hasFile(UUID uuid) {
		PlayerStore db = si.getPlayerStore();
		return loaded.containsKey(uuid) || (db != null && db.get(PlayerStore.QUESTS, uuid) != null) || file(uuid).exists();
	}

	/** Saves the player and forgets them (call when they quit). */
	public void unload(UUID uuid) {
		save(uuid);
		loaded.remove(uuid);
	}
}
