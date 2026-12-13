package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.logging.Level;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.quests.QuestRegister;
import net.citizensnpcs.api.event.NPCRightClickEvent;
import net.citizensnpcs.api.npc.NPC;

/**
 * The in-game quest editor (/sg quest edit).
 * <p>
 * Each admin edits one {@link QuestDraft} at a time, and unsaved drafts of other quests and templates are
 * kept until they are saved or discarded. Nothing changes for players until Save, which checks
 * the draft the same way loading does, writes quests/&lt;id&gt;.yml and reloads just that quest.
 * Closing the menu keeps the draft; /sg quest edit &lt;id&gt; picks it up again. Drafts are kept in
 * quests/drafts/&lt;player uuid&gt;__&lt;quest id&gt;.yml (every 5 minutes, when the admin leaves and on shutdown),
 * so they survive a restart.
 * <p>
 * Text is typed in chat (a "prompt"): the menu closes, the next chat message is the answer, then the menu reopens.
 */
public class QuestEditor implements Listener {

	/** Waiting for a chat message. onInput returns an error to show (and ask again), or null if the input was used. */
	private record Prompt(Function<String, String> onInput, Runnable reopen) { }

	/** Waiting for a right-click on an NPC. */
	private record NpcPick(Consumer<NPC> onPick, Runnable reopen) { }

	private final Signolegis si;
	private final QuestRegister qr;
	/** The draft each admin is editing now: what the menus work on. */
	private final Map<UUID, QuestDraft> drafts = new ConcurrentHashMap<>();
	/** Each admin's other unsaved drafts, by {@link QuestDraft#draftKey()}. */
	private final Map<UUID, Map<String, QuestDraft>> parked = new ConcurrentHashMap<>();
	// Read from the async chat thread, so these must be thread-safe maps.
	private final Map<UUID, Prompt> prompts = new ConcurrentHashMap<>();
	private final Map<UUID, NpcPick> npcPicks = new ConcurrentHashMap<>();
	/** When each player last picked an NPC: one right-click can fire the event twice. */
	private final Map<UUID, Long> lastPick = new ConcurrentHashMap<>();

	/** How often unsaved drafts are written to quests/drafts/ (ticks): 5 minutes. */
	private static final long DRAFT_SAVE_TICKS = 5 * 60 * 20L;
	private static final String DRAFT_SEPARATOR = "__";

	/** A draft file as last written or read: the draft's own text then, and the file's. */
	private record Synced(String draft, String file) { }
	private final Map<File, Synced> synced = new HashMap<>();

	public QuestEditor(Signolegis instance) {
		si = instance;
		qr = si.getQuestRegister();
		loadDrafts();
		Bukkit.getScheduler().runTaskTimer(si, this::saveDrafts, DRAFT_SAVE_TICKS, DRAFT_SAVE_TICKS);
	}

	// -- Drafts kept over restarts ------------------

	private File draftFolder() {
		return new File(qr.getFolder(), "drafts");
	}

	private File draftFile(UUID uuid, QuestDraft draft) {
		return new File(draftFolder(), uuid + DRAFT_SEPARATOR + draft.draftKey() + ".yml");
	}

	/** Loads the drafts kept in quests/drafts/. */
	private void loadDrafts() {
		File[] files = draftFolder().listFiles((dir, name) -> name.endsWith(".yml") && name.contains(DRAFT_SEPARATOR));
		if (files == null) {
			return;
		}
		for (File f : files) {
			Owned owned = owner(f);
			if (owned == null) {
				continue;
			}
			QuestDraft draft = restore(owned, f);
			put(owned.uuid(), draft);
			try {
				synced.put(f, new Synced(text(draft), Files.readString(f.toPath(), StandardCharsets.UTF_8)));
			} catch (IOException ex) {
				si.getLogger().log(Level.WARNING, "Could not read quests/drafts/" + f.getName(), ex);
			}
		}
		int restored = parked.values().stream().mapToInt(Map::size).sum();
		if (restored > 0) {
			si.getLogger().info("Restored " + restored + " unsaved quest editor draft(s).");
		}
	}

	private record Owned(UUID uuid, String id, boolean template) { }

	/** @return Whose draft of what the file is, or null (with a warning) if its name doesn't say. */
	private Owned owner(File f) {
		String name = f.getName().substring(0, f.getName().length() - ".yml".length());
		int cut = name.indexOf(DRAFT_SEPARATOR);
		try {
			UUID uuid = UUID.fromString(name.substring(0, cut));
			String id = name.substring(cut + DRAFT_SEPARATOR.length());
			boolean template = id.startsWith(QuestDraft.TEMPLATE_PREFIX);
			return new Owned(uuid, template ? id.substring(QuestDraft.TEMPLATE_PREFIX.length()) : id, template);
		} catch (IllegalArgumentException ex) {
			si.getLogger().warning("Ignoring quests/drafts/" + f.getName() + ": the name isn't <player uuid>__<quest id>.yml");
			return null;
		}
	}

	private QuestDraft restore(Owned owned, File f) {
		File saved = owned.template() ? templateFile(owned.id()) : qr.getFile(owned.id());
		return QuestDraft.restore(owned.id(), f, !saved.exists(), owned.template());
	}

	private static String text(QuestDraft draft) {
		return draft.toYaml().saveToString();
	}

	/** @return true if the player has this draft in a menu, or is about to answer something for it. */
	private boolean inUse(UUID uuid, QuestDraft draft) {
		if (drafts.get(uuid) != draft) {
			return false;
		}
		Player player = Bukkit.getPlayer(uuid);
		return prompts.containsKey(uuid) || npcPicks.containsKey(uuid)
				|| player != null && player.getOpenInventory().getTopInventory().getHolder() instanceof EditorMenu;
	}

	/**
	 * Re-reads quests/drafts/, for files edited or copied in by hand. A file that hasn't changed leaves its
	 * draft (and any edits not written yet) alone, and a draft open in a menu is never replaced.
	 * @return A line for the reload message.
	 */
	public String reloadDrafts() {
		int changed = 0, removed = 0, busy = 0, bad = 0;
		File[] files = draftFolder().listFiles((dir, name) -> name.endsWith(".yml") && name.contains(DRAFT_SEPARATOR));
		Set<File> present = new HashSet<>();
		for (File f : files == null ? new File[0] : files) {
			Owned owned = owner(f);
			if (owned == null) {
				bad++;
				continue;
			}
			present.add(f);
			try {
				String fileText = Files.readString(f.toPath(), StandardCharsets.UTF_8);
				Synced last = synced.get(f);
				if (last != null && last.file().equals(fileText)) {
					continue;
				}
				new YamlConfiguration().loadFromString(fileText); // a broken file must not blank the draft
				String key = key(owned.id(), owned.template());
				QuestDraft old = draftsOf(owned.uuid()).stream().filter(d -> d.draftKey().equals(key)).findFirst().orElse(null);
				if (old != null && inUse(owned.uuid(), old)) {
					busy++;
					continue;
				}
				QuestDraft draft = restore(owned, f);
				if (old != null && drafts.get(owned.uuid()) == old) {
					drafts.put(owned.uuid(), draft);
				} else {
					put(owned.uuid(), draft);
				}
				synced.put(f, new Synced(text(draft), fileText));
				changed++;
			} catch (IOException | InvalidConfigurationException ex) {
				si.getLogger().warning("Could not reload quests/drafts/" + f.getName() + ": " + ex.getMessage());
				bad++;
			}
		}
		// Files taken away by hand take their drafts with them.
		for (File f : new ArrayList<>(synced.keySet())) {
			if (present.contains(f) || f.exists()) {
				continue;
			}
			Owned owned = owner(f);
			String key = key(owned.id(), owned.template());
			QuestDraft current = drafts.get(owned.uuid());
			if (current != null && current.draftKey().equals(key)) {
				if (inUse(owned.uuid(), current)) {
					busy++;
					continue;
				}
				drafts.remove(owned.uuid());
			} else if (parked.containsKey(owned.uuid())) {
				parked.get(owned.uuid()).remove(key);
			}
			synced.remove(f);
			removed++;
		}
		int total = admins().stream().mapToInt(uuid -> draftsOf(uuid).size()).sum();
		return total + " editor draft(s), " + changed + " re-read from disk"
				+ (removed > 0 ? ", " + removed + " dropped (file deleted)" : "")
				+ (busy > 0 ? ", " + busy + " skipped (open in an editor)" : "")
				+ (bad > 0 ? ", " + bad + " unreadable" : "") + ".";
	}

	/** Writes every draft to quests/drafts/, and removes files of drafts that were saved or discarded. */
	public void saveDrafts() {
		Set<File> keep = new HashSet<>();
		for (UUID uuid : admins()) {
			for (QuestDraft draft : draftsOf(uuid)) {
				saveDraft(uuid, draft);
				keep.add(draftFile(uuid, draft));
			}
		}
		// Only files this editor knows: one just copied in waits for /sg reload.
		synced.keySet().removeIf(f -> {
			if (keep.contains(f)) {
				return false;
			}
			f.delete();
			return true;
		});
	}

	private void saveDraft(UUID uuid, QuestDraft draft) {
		File file = draftFile(uuid, draft);
		String text = text(draft);
		Synced last = synced.get(file);
		// Nothing new here: don't write over a file that may have been edited by hand.
		if (last != null && last.draft().equals(text)) {
			return;
		}
		try {
			draftFolder().mkdirs();
			Files.writeString(file.toPath(), text, StandardCharsets.UTF_8);
			synced.put(file, new Synced(text, text));
		} catch (IOException ex) {
			si.getLogger().log(Level.WARNING, "Could not keep the quest editor draft of " + uuid, ex);
		}
	}

	/** Removes a player's kept draft file (after Save or Discard). */
	private void forgetDraft(UUID uuid, QuestDraft draft) {
		File file = draftFile(uuid, draft);
		file.delete();
		synced.remove(file);
	}

	public Signolegis getPlugin() {
		return si;
	}

	// -- Drafts -------------------------------------

	/** @return The player's draft, or null if they aren't editing anything. */
	public QuestDraft getDraft(Player player) {
		return drafts.get(player.getUniqueId());
	}

	/** Keeps a draft that isn't the one being edited. */
	private void put(UUID uuid, QuestDraft draft) {
		parked.computeIfAbsent(uuid, k -> new ConcurrentHashMap<>()).put(draft.draftKey(), draft);
	}

	private Set<UUID> admins() {
		Set<UUID> admins = new HashSet<>(drafts.keySet());
		admins.addAll(parked.keySet());
		return admins;
	}

	private List<QuestDraft> draftsOf(UUID uuid) {
		List<QuestDraft> all = new ArrayList<>(parked.getOrDefault(uuid, Map.of()).values());
		QuestDraft current = drafts.get(uuid);
		if (current != null) {
			all.add(current);
		}
		return all;
	}

	private static String key(String id, boolean template) {
		return template ? QuestDraft.TEMPLATE_PREFIX + id : id;
	}

	/** @return true if the player has an unsaved draft of this quest or template. */
	boolean hasDraft(Player player, String id, boolean template) {
		return draftsOf(player.getUniqueId()).stream().anyMatch(d -> d.draftKey().equals(key(id, template)) && !unchanged(d));
	}

	/** @return Ids of the player's quests (or templates) that have never been saved. */
	List<String> newDraftIds(Player player, boolean template) {
		return draftsOf(player.getUniqueId()).stream().filter(d -> d.isNew() && d.isTemplate() == template).map(QuestDraft::getId)
				.sorted().toList();
	}

	/** Goes back to the player's draft of this quest or template, if there is one. */
	private boolean resume(Player player, String id, boolean template) {
		UUID uuid = player.getUniqueId();
		String key = key(id, template);
		QuestDraft current = drafts.get(uuid);
		if (current == null || !current.draftKey().equals(key)) {
			QuestDraft kept = parked.getOrDefault(uuid, Map.of()).get(key);
			if (kept == null) {
				return false;
			}
			start(player, kept);
		} else {
			new QuestEditMenu(this, player).show();
		}
		if (!unchanged(drafts.get(uuid))) {
			Chat.send(player, ChatColor.YELLOW + "Resuming your unsaved changes to " + (template ? "template '" : "quest '") + id + "'.");
		}
		return true;
	}

	/** @return true if the draft holds nothing its file doesn't. */
	private boolean unchanged(QuestDraft draft) {
		File file = draft.isTemplate() ? templateFile(draft.getId()) : qr.getFile(draft.getId());
		if (draft.isNew() || !file.exists()) {
			return false;
		}
		QuestDraft saved = draft.isTemplate() ? QuestDraft.loadTemplate(draft.getId(), file) : QuestDraft.load(draft.getId(), file);
		return saved.toYaml().saveToString().equals(draft.toYaml().saveToString());
	}

	/** Throws away one admin's draft of this key, wherever it is kept. */
	private void drop(UUID uuid, String key) {
		QuestDraft current = drafts.get(uuid);
		if (current != null && current.draftKey().equals(key)) {
			drafts.remove(uuid);
			forgetDraft(uuid, current);
		}
		QuestDraft kept = parked.getOrDefault(uuid, Map.of()).get(key);
		if (kept != null) {
			parked.get(uuid).remove(key);
			forgetDraft(uuid, kept);
		}
	}

	/** Opens the list of all quests. */
	public void openList(Player player) {
		new QuestListEditMenu(this, player, 0).show();
	}

	/** Starts (or resumes) editing a quest and opens its menu. */
	public void edit(Player player, String id) {
		if (resume(player, id, false)) {
			return;
		}
		File file = qr.getFile(id);
		if (!file.exists()) {
			Chat.send(player, ChatColor.RED + "There's no quest file at quests/" + id + ".yml.");
			return;
		}
		start(player, QuestDraft.load(id, file));
	}

	/** Starts a new, empty quest. */
	public void create(Player player, String id) {
		if (!resume(player, id, false)) {
			start(player, QuestDraft.blank(id));
		}
	}

	/** Starts a new quest that is a copy of an existing one. */
	public void copy(Player player, String sourceId, String newId) {
		if (resume(player, newId, false)) {
			return;
		}
		QuestDraft source = QuestDraft.load(sourceId, qr.getFile(sourceId));
		QuestDraft copy = source.copyAs(newId);
		copy.name = source.name + " (copy)";
		start(player, copy);
	}

	// -- Quest templates (quests/templates) ---------

	private File templateFile(String id) {
		return new File(si.getGeneratedQuests().getTemplateFolder(), id + ".yml");
	}

	/** Opens the list of quest templates. */
	public void openTemplateList(Player player) {
		new TemplateListMenu(this, player, 0).show();
	}

	/** Starts (or resumes) editing a quest template. */
	public void editTemplate(Player player, String id) {
		if (resume(player, id, true)) {
			return;
		}
		File file = templateFile(id);
		if (!file.exists()) {
			Chat.send(player, ChatColor.RED + "There's no template file at quests/templates/" + id + ".yml.");
			return;
		}
		start(player, QuestDraft.loadTemplate(id, file));
	}

	/** Starts a new, empty quest template. */
	public void createTemplate(Player player, String id) {
		if (!resume(player, id, true)) {
			start(player, QuestDraft.blankTemplate(id));
		}
	}

	/** Starts a new template that is a copy of an existing one. */
	public void copyTemplate(Player player, String sourceId, String newId) {
		if (resume(player, newId, true)) {
			return;
		}
		File file = templateFile(sourceId);
		if (!file.exists()) {
			Chat.send(player, ChatColor.RED + "There's no template file at quests/templates/" + sourceId + ".yml.");
			return;
		}
		QuestDraft source = QuestDraft.loadTemplate(sourceId, file);
		QuestDraft copy = source.copyAs(newId);
		copy.name = source.name + " (copy)";
		start(player, copy);
	}

	/** @return true if the id is free for a new template (and valid); otherwise tells the player why not. */
	public boolean checkNewTemplateId(Player player, String id) {
		if (!QuestRegister.ID_PATTERN.matcher(id).matches()) {
			Chat.send(player, ChatColor.RED + "Template ids can only use a-z, 0-9 and _, like lost_ring.");
			return false;
		}
		if (templateFile(id).exists()) {
			Chat.send(player, ChatColor.RED + "A template with id '" + id + "' already exists.");
			return false;
		}
		return true;
	}

	/** Deletes a template (after /sg confirm). The file is moved to quests/templates/deleted/. */
	public void deleteTemplate(Player player, String id) {
		si.queueConfirm(player, () -> {
			File folder = new File(si.getGeneratedQuests().getTemplateFolder(), "deleted");
			folder.mkdirs();
			File target = new File(folder, id + "-" + System.currentTimeMillis() + ".yml");
			if (templateFile(id).exists() && !templateFile(id).renameTo(target)) {
				Chat.send(player, ChatColor.RED + "Couldn't move the template file, so nothing was deleted.");
				return;
			}
			drop(player.getUniqueId(), key(id, true));
			si.getGeneratedQuests().loadTemplates();
			Chat.send(player, ChatColor.GREEN + "Deleted template '" + id + "'. The file was moved to quests/templates/deleted/" + target.getName() + ".");
		}, "delete template " + id, "Delete template '" + id + "'? Its file moves to quests/templates/deleted/.");
	}

	private void start(Player player, QuestDraft draft) {
		UUID uuid = player.getUniqueId();
		QuestDraft old = drafts.put(uuid, draft);
		if (parked.containsKey(uuid)) {
			parked.get(uuid).remove(draft.draftKey());
		}
		if (old != null && !old.draftKey().equals(draft.draftKey())) {
			if (unchanged(old)) {
				forgetDraft(uuid, old);
			} else {
				put(uuid, old);
			}
		}
		warnOtherEditors(player, draft);
		new QuestEditMenu(this, player).show();
	}

	/** Two admins editing the same quest: whoever saves last overwrites the other. */
	private void warnOtherEditors(Player player, QuestDraft draft) {
		String id = draft.getId();
		for (UUID uuid : admins()) {
			if (!uuid.equals(player.getUniqueId()) && draftsOf(uuid).stream().anyMatch(d -> d.draftKey().equals(draft.draftKey()) && !unchanged(d))) {
				Player other = Bukkit.getPlayer(uuid);
				String name = other != null ? other.getName() : "someone";
				Chat.send(player, ChatColor.GOLD + name + " is also editing '" + id + "'. Whoever saves last overwrites the other's changes.");
			}
		}
	}

	/** @return true if the id is free for a new quest (and valid); otherwise tells the player why not. */
	public boolean checkNewId(Player player, String id) {
		if (!QuestRegister.ID_PATTERN.matcher(id).matches()) {
			Chat.send(player, ChatColor.RED + "Quest ids can only use a-z, 0-9 and _, like lost_ring.");
			return false;
		}
		if (id.startsWith(QuestRegister.GENERATED_PREFIX)) {
			Chat.send(player, ChatColor.RED + "Ids starting with " + QuestRegister.GENERATED_PREFIX + " are kept for generated quests.");
			return false;
		}
		if (qr.getFile(id).exists() || qr.isQuest(id)) {
			Chat.send(player, ChatColor.RED + "A quest with id '" + id + "' already exists.");
			return false;
		}
		return true;
	}

	/**
	 * Checks the draft and, if it's fine, writes the file and makes it live.
	 * @return true if saved; false if there were problems (they are listed to the player).
	 */
	public boolean save(Player player) {
		QuestDraft draft = getDraft(player);
		if (draft == null) {
			return false;
		}
		String id = draft.getId();
		if (draft.isTemplate()) {
			AmountMenu.prune(draft);
		}
		List<String> problems = draft.isTemplate() ? si.getGeneratedQuests().checkTemplate(id, draft.toYaml())
				: qr.check(id, draft.toYaml());
		if (!problems.isEmpty()) {
			Chat.Lines lines = Chat.lines().add(ChatColor.RED + "Not saved. Fix these first:");
			for (int i = 0; i < problems.size() && i < 8; i++) {
				String problem = problems.get(i);
				if (problem.startsWith("Quest (")) {
					problem = problem.substring("Quest ".length()); // the player knows which quest
				}
				lines.add(ChatColor.RED + " - " + ChatColor.GRAY + problem);
			}
			if (problems.size() > 8) {
				lines.add(ChatColor.GRAY + " ...and " + (problems.size() - 8) + " more. The console has the full list.");
			}
			lines.send(player);
			return false;
		}
		if (draft.isTemplate()) {
			try {
				File file = templateFile(id);
				file.getParentFile().mkdirs();
				backup(file);
				draft.save(file);
			} catch (IOException ex) {
				si.getLogger().log(Level.SEVERE, "Could not save quests/templates/" + id + ".yml", ex);
				Chat.send(player, ChatColor.RED + "Couldn't write the file. See the console.");
				return false;
			}
			si.getGeneratedQuests().loadTemplates();
			drafts.remove(player.getUniqueId());
			forgetDraft(player.getUniqueId(), draft);
			if (si.getGeneratedQuests().hasTemplate(id)) {
				Chat.send(player, ChatColor.GREEN + "Saved template '" + id + "' and reloaded templates. Try it: /sg gen generate " + id);
			} else {
				Chat.send(player, ChatColor.YELLOW + "Saved template '" + id + "', but it isn't loaded: its creator isn't listed in quests.generated.creators in config.yml (or it has a problem, see the console).");
			}
			return true;
		}
		try {
			backup(qr.getFile(id));
			draft.save(qr.getFile(id));
		} catch (IOException ex) {
			si.getLogger().log(Level.SEVERE, "Could not save quests/" + id + ".yml", ex);
			Chat.send(player, ChatColor.RED + "Couldn't write the file. See the console.");
			return false;
		}
		qr.reloadQuest(id);
		qr.checkNpcs();
		si.getQuestManager().validateAll(); // players mid-quest: fix stages/progress that no longer exist
		drafts.remove(player.getUniqueId());
		forgetDraft(player.getUniqueId(), draft);
		Chat.send(player, ChatColor.GREEN + "Saved quest '" + id + "'. It's live now.");
		return true;
	}

	/** Keeps a copy of the file about to be overwritten as <name>.yml.bak (one backup, the previous version). */
	private void backup(File file) {
		if (!file.exists()) {
			return;
		}
		try {
			java.nio.file.Files.copy(file.toPath(), new File(file.getParentFile(), file.getName() + ".bak").toPath(),
					java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException ex) {
			si.getLogger().warning("Could not back up " + file.getName() + ": " + ex.getMessage());
		}
	}

	/** Throws the player's draft away. */
	public void discard(Player player) {
		QuestDraft draft = drafts.remove(player.getUniqueId());
		if (draft != null) {
			forgetDraft(player.getUniqueId(), draft);
			Chat.send(player, ChatColor.YELLOW + "Discarded your changes to '" + draft.getId() + "'.");
		}
	}

	/**
	 * Deletes a quest (after /sg confirm). The file is moved to quests/deleted/, not erased, so it can be restored.
	 * Players' saved progress is kept; it is ignored while the quest doesn't exist.
	 */
	public void delete(Player player, String id) {
		si.queueConfirm(player, () -> {
			File file = qr.getFile(id);
			File deletedFolder = new File(qr.getFolder(), "deleted");
			deletedFolder.mkdirs();
			File target = new File(deletedFolder, id + "-" + System.currentTimeMillis() + ".yml");
			if (file.exists() && !file.renameTo(target)) {
				Chat.send(player, ChatColor.RED + "Couldn't move quests/" + id + ".yml, so nothing was deleted.");
				return;
			}
			drop(player.getUniqueId(), key(id, false));
			qr.unloadQuest(id);
			Chat.send(player, ChatColor.GREEN + "Deleted quest '" + id + "'. The file was moved to quests/deleted/" + target.getName() + ".");
		}, "delete quest " + id, "Delete quest '" + id + "'? Its file moves to quests/deleted/. NPCs that offer it will list it as not loaded.");
	}

	// -- Chat prompts and NPC picking ---------------

	/**
	 * Closes the menu and asks the player to type something in chat.
	 * @param question What to ask.
	 * @param onInput Uses the answer. Returns an error message to ask again, or null when done.
	 * @param reopen Reopens the menu afterwards (also after "cancel").
	 */
	public void prompt(Player player, String question, Function<String, String> onInput, Runnable reopen) {
		npcPicks.remove(player.getUniqueId());
		Prompt created = new Prompt(onInput, reopen);
		prompts.put(player.getUniqueId(), created);
		// A forgotten prompt would swallow the player's chat: cancel it after 2 minutes.
		Bukkit.getScheduler().runTaskLater(si, () -> {
			if (prompts.get(player.getUniqueId()) == created) {
				prompts.remove(player.getUniqueId());
				npcPicks.remove(player.getUniqueId());
				if (player.isOnline()) {
					Chat.send(player, ChatColor.GRAY + "That question timed out, so chat is back to normal.");
					created.reopen().run();
				}
			}
		}, 20L * 120);
		Bukkit.getScheduler().runTask(si, () -> {
			player.closeInventory();
			Chat.block(player, ChatColor.YELLOW + question,
					ChatColor.GRAY + "Type it in chat (& color codes work), or type 'cancel' to go back.");
		});
	}

	/**
	 * Closes the menu and waits for the player to right-click an NPC (or type its id in chat).
	 * @param onPick Uses the NPC.
	 * @param reopen Reopens the menu afterwards (also after "cancel").
	 */
	public void pickNpc(Player player, String question, Consumer<NPC> onPick, Runnable reopen) {
		prompt(player, question + " Right-click the NPC, or type its id.", text -> {
			NPC npc;
			try {
				npc = io.github.willywonka125.SignolegisRPG.quests.Npcs.get(Integer.parseInt(text.trim()));
			} catch (NumberFormatException ex) {
				return "That's not an NPC id (a number).";
			}
			if (npc == null) {
				return "There is no NPC with id " + text.trim() + ".";
			}
			onPick.accept(npc);
			return null;
		}, reopen);
		npcPicks.put(player.getUniqueId(), new NpcPick(onPick, reopen));
	}

	@EventHandler(priority = EventPriority.LOWEST)
	public void onChat(AsyncPlayerChatEvent e) {
		Prompt prompt = prompts.get(e.getPlayer().getUniqueId());
		if (prompt == null) {
			return;
		}
		e.setCancelled(true); // the answer isn't shown to anyone else
		String text = e.getMessage();
		Player player = e.getPlayer();
		// Chat arrives on another thread; Bukkit may only be used on the main thread.
		Bukkit.getScheduler().runTask(si, () -> answer(player, prompt, text));
	}

	private void answer(Player player, Prompt prompt, String text) {
		if (prompts.get(player.getUniqueId()) != prompt) {
			return; // answered or replaced in the meantime
		}
		if (text.trim().equalsIgnoreCase("cancel")) {
			prompts.remove(player.getUniqueId());
			npcPicks.remove(player.getUniqueId());
			prompt.reopen().run();
			return;
		}
		String error = prompt.onInput().apply(text.trim());
		if (error != null) {
			Chat.send(player, ChatColor.RED + error + ChatColor.GRAY + " Try again, or type 'cancel'.");
			return;
		}
		prompts.remove(player.getUniqueId());
		npcPicks.remove(player.getUniqueId());
		prompt.reopen().run();
	}

	/** Runs before QuestNPCListener; cancelling stops the normal quest giver/objective handling. */
	@EventHandler(priority = EventPriority.LOWEST)
	public void onNpcClick(NPCRightClickEvent e) {
		UUID uuid = e.getClicker().getUniqueId();
		NpcPick pick = npcPicks.remove(uuid);
		if (pick == null) {
			// The second event of the same click must not open the NPC's quest menu.
			Long last = lastPick.get(uuid);
			if (last != null && System.currentTimeMillis() - last < 500) {
				e.setCancelled(true);
			}
			return;
		}
		lastPick.put(uuid, System.currentTimeMillis());
		e.setCancelled(true);
		prompts.remove(e.getClicker().getUniqueId());
		pick.onPick().accept(e.getNPC());
		pick.reopen().run();
	}

	/** Closing the editor with unsaved changes: tell the player the draft is kept, and how to get back to it. */
	@EventHandler
	public void onMenuClose(org.bukkit.event.inventory.InventoryCloseEvent e) {
		if (!(e.getInventory().getHolder() instanceof EditorMenu) || !(e.getPlayer() instanceof Player player)) {
			return;
		}
		// Wait a moment: moving between editor menus (or asking for chat input) also closes the old menu.
		Bukkit.getScheduler().runTaskLater(si, () -> {
			UUID uuid = player.getUniqueId();
			QuestDraft draft = drafts.get(uuid);
			if (draft == null || prompts.containsKey(uuid) || !player.isOnline()
					|| player.getOpenInventory().getTopInventory().getHolder() instanceof EditorMenu) {
				return;
			}
			String command = draft.isTemplate() ? "/sg quest template " + draft.getId() : "/sg quest edit " + draft.getId();
			Chat.send(player, ChatColor.YELLOW + "Your unsaved changes to " + (draft.isTemplate() ? "template '" : "quest '") + draft.getId()
					+ "' are kept as a draft (not live yet). Reopen with " + command + ".");
		}, 2L);
	}

	/** Prompts end when the player leaves; the draft stays (and is written to quests/drafts/). */
	@EventHandler
	public void onQuit(PlayerQuitEvent e) {
		for (QuestDraft draft : draftsOf(e.getPlayer().getUniqueId())) {
			saveDraft(e.getPlayer().getUniqueId(), draft);
		}
		prompts.remove(e.getPlayer().getUniqueId());
		npcPicks.remove(e.getPlayer().getUniqueId());
		lastPick.remove(e.getPlayer().getUniqueId());
	}
}
