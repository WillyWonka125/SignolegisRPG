package io.github.willywonka125.SignolegisRPG.quests.generated;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.world.WorldLoadEvent;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.integration.places.AnchorRef;
import io.github.willywonka125.SignolegisRPG.integration.places.BuildingRef;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceKind;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceRef;
import io.github.willywonka125.SignolegisRPG.integration.places.Places;
import io.github.willywonka125.SignolegisRPG.quests.Quest;
import io.github.willywonka125.SignolegisRPG.quests.QuestAbandonEvent;
import io.github.willywonka125.SignolegisRPG.quests.QuestCompleteEvent;
import io.github.willywonka125.SignolegisRPG.quests.QuestManager;
import io.github.willywonka125.SignolegisRPG.quests.QuestRegister;
import io.github.willywonka125.SignolegisRPG.quests.QuestStartEvent;
import io.github.willywonka125.SignolegisRPG.quests.progress.PlayerQuestData;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * Generated quests: made from templates (quests/templates) for givers, saved as ordinary quest files in
 * quests/generated (with a generated: section on top), and loaded into the QuestRegister like any quest,
 * so the quest log, HUD and objectives work as usual.
 * <ul>
 * <li><b>Offers.</b> Each giver with a pool has a few offers (quests.generated.offers), made the
 * first time someone talks to it, the same for everyone. They are replaced every day at refresh_hour
 * (server time), or when more than a day has passed. Offers nobody accepted are deleted then.</li>
 * <li><b>Accepted quests never expire.</b> A generated quest's file is deleted only once it isn't offered
 * any more and nobody is doing it.</li>
 * <li><b>Shared</b> templates: the first player to finish claims the quest; it ends for everyone else.</li>
 * <li><b>Limits.</b> A player can do at most max_active generated quests at once; each template can have
 * its own cooldown and max_completions (counted per template, not per quest).</li>
 * <li><b>World resets.</b> A quest whose world now has another UID or seed is ended for everyone
 * (completions stay counted).</li>
 * </ul>
 * State (offers, who is doing what, claims) is kept in quests/generated/_state.yml.
 */
public class GeneratedQuests implements Listener {

	private static final String TEMPLATE_FOLDER = "templates";
	private static final String GENERATED_FOLDER = "generated";
	private static final String STATE_FILE = "_state.yml";
	private static final String JAR_TEMPLATES = "quest_templates/";
	/** A giver whose pool had nothing to offer tries again after this long (not on every click). */
	private static final long RETRY_EMPTY_MS = 10 * 60 * 1000L;
	private static final long REFRESH_CHECK_TICKS = 20L * 60;

	/** A giver's current offers (quest ids) and when they were made. */
	private record Offers(List<String> ids, long made) { }

	/** Who finished a shared quest first. */
	public record Claim(UUID by, String name, long at) { }

	private final Signolegis si;
	private final QuestRegister qr;
	private final QuestManager qm;
	private final Logger logger;
	private final File templateFolder;
	private final File generatedFolder;
	private final File stateFile;
	private final Random random = new Random();

	private final Map<String, QuestTemplate> templates = new LinkedHashMap<>();
	/** From the last loadTemplates(): templates skipped because of a problem (logged to the console). */
	private int lastSkipped;
	/** From the last loadTemplates(): templates left out by quests.generated.creators. */
	private int lastLeftOut;
	/** Every loaded generated quest's origin, by quest id. */
	private final Map<String, GeneratedInfo> infos = new LinkedHashMap<>();
	/** Offers by giver key. */
	private final Map<String, Offers> givers = new LinkedHashMap<>();
	/** Players doing each generated quest (online or not), by quest id. */
	private final Map<String, Set<UUID>> holders = new HashMap<>();
	private final Map<String, Claim> claims = new HashMap<>();
	/** Quests ended for everyone (claimed, world reset), by quest id: the message for players still doing them. */
	private final Map<String, String> ended = new HashMap<>();
	/** Why the last offers for a giver came out short (for /sg gen offers); not saved. */
	private final Map<String, List<String>> lastProblems = new HashMap<>();

	private long lastRefresh = 0;
	private long counter = 0;
	private RewardScaler scaler;

	public GeneratedQuests(Signolegis instance) {
		si = instance;
		qr = si.getQuestRegister();
		qm = si.getQuestManager();
		logger = si.getLogger();
		templateFolder = new File(qr.getFolder(), TEMPLATE_FOLDER);
		generatedFolder = new File(qr.getFolder(), GENERATED_FOLDER);
		stateFile = new File(generatedFolder, STATE_FILE);
		scaler = RewardScaler.linear(si.getConfig().getDouble("quests.generated.reward_multiplier", 1.0));
	}

	// -- Settings -----------------------------------

	/**
	 * @return How many quests this giver offers at once: quests.generated.offers.<job> (the giver's first pool
	 *         that isn't default), else quests.generated.offers.default.
	 */
	private int offersFor(Giver giver) {
		String job = giver.pools().stream().filter(p -> !p.equalsIgnoreCase("default")).findFirst().orElse("default");
		String base = "quests.generated.offers.";
		int n = si.getConfig().isSet(base + job) ? si.getConfig().getInt(base + job) : si.getConfig().getInt(base + "default", 1);
		return Math.max(1, n);
	}

	private int maxActive() {
		return Math.max(1, si.getConfig().getInt("quests.generated.max_active", 5));
	}

	private int refreshHour() {
		return Math.floorMod(si.getConfig().getInt("quests.generated.refresh_hour", 6), 24);
	}

	/** Replaces how reward amounts are worked out (e.g. by a future experience system). */
	public void setRewardScaler(RewardScaler scaler) {
		this.scaler = Objects.requireNonNull(scaler);
	}

	public RewardScaler getRewardScaler() {
		return scaler;
	}

	// -- Loading ------------------------------------

	/** Loads templates, generated quests and the saved state. Call once on enable, before QuestManager.start(). */
	public void load() {
		loadTemplates();
		loadGeneratedQuests();
		loadState();
	}

	/** Starts the refresh timer and the start rules. Call once on enable, after QuestManager.start(). */
	public void start() {
		qm.addStartCheck(this::whyCannotStart);
		Bukkit.getScheduler().runTaskTimer(si, this::checkRefresh, REFRESH_CHECK_TICKS, REFRESH_CHECK_TICKS);
		// Next tick, once Multiverse has loaded its worlds:
		Bukkit.getScheduler().runTask(si, () -> {
			checkRefresh();
			checkWorlds();
			for (Player p : Bukkit.getOnlinePlayers()) {
				reconcile(p);
			}
		});
	}

	/** @return true if the template is loaded (not left out by creators or a problem). */
	public boolean hasTemplate(String id) {
		return templates.containsKey(id);
	}

	/**
	 * (Re)loads the templates folder; on first use, fills it with the example templates.
	 * @return How many templates loaded.
	 */
	public int loadTemplates() {
		templates.clear();
		if (!templateFolder.isDirectory()) {
			copyDefaultTemplates();
		}
		File[] files = templateFolder.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".yml"));
		if (files == null) {
			files = new File[0];
		}
		java.util.Arrays.sort(files);
		boolean vault = hasVault();
		boolean moneyLeftOut = false;
		int skippedByCreator = 0;
		for (File f : files) {
			String id = f.getName().substring(0, f.getName().length() - 4);
			String where = "Quest template (templates/" + f.getName() + "): ";
			if (!QuestRegister.ID_PATTERN.matcher(id).matches()) {
				logger.warning(where + "skipped; template file names may only use a-z, 0-9 and _.");
				continue;
			}
			try {
				QuestTemplate t = QuestTemplate.load(id, YamlConfiguration.loadConfiguration(f));
				List<String> creators = si.getConfig().getStringList("quests.generated.creators");
				if (!creators.isEmpty() && creators.stream().noneMatch(c -> c.equalsIgnoreCase(t.creator()))) {
					skippedByCreator++;
					continue;
				}
				List<String> problems = validate(t);
				if (!problems.isEmpty()) {
					logger.warning(where + "skipped: " + String.join("; ", problems));
					continue;
				}
				templates.put(id, t);
				moneyLeftOut |= !vault && hasMoney(t.body());
			} catch (RuntimeException ex) {
				logger.warning(where + "skipped: " + ex.getMessage());
			}
		}
		if (moneyLeftOut) {
			logger.info("Vault isn't installed: MONEY rewards in generated quests are left out until it is.");
		}
		logger.info("Loaded " + templates.size() + " quest template(s)."
				+ (skippedByCreator > 0 ? " " + skippedByCreator + " left out by quests.generated.creators." : ""));
		lastLeftOut = skippedByCreator;
		lastSkipped = files.length - templates.size() - skippedByCreator;
		return templates.size();
	}

	/** @return quests/templates. */
	public File getTemplateFolder() {
		return templateFolder;
	}

	/**
	 * Checks a template (from the in-game editor) the same way loadTemplates() does.
	 * @return The problems (empty = it would load fine).
	 */
	public List<String> checkTemplate(String id, ConfigurationSection yml) {
		List<String> problems = new ArrayList<>();
		if (!yml.isString("name") || !yml.isString("description")) {
			problems.add("needs a name and a description");
		}
		if (!yml.isString("dialogue.offer") || !yml.isString("dialogue.complete")) {
			problems.add("needs dialogue.offer and dialogue.complete (Dialogue page)");
		}
		try {
			QuestTemplate t = QuestTemplate.load(id, yml);
			problems.addAll(validate(t));
		} catch (RuntimeException ex) {
			problems.add(String.valueOf(ex.getMessage()));
		}
		return problems;
	}

	/** @return How many templates the last loadTemplates() skipped because of a problem (see the console). */
	public int getLastSkipped() {
		return lastSkipped;
	}

	/** @return How many templates the last loadTemplates() left out because of quests.generated.creators. */
	public int getLastLeftOut() {
		return lastLeftOut;
	}

	private void copyDefaultTemplates() {
		templateFolder.mkdirs();
		int copied = installBundledTemplates();
		logger.info("Created quests/templates with " + copied + " bundled quest templates.");
	}

	/** @return The file names of the templates (and README.txt) bundled in the plugin jar. */
	private List<String> bundledTemplateNames() {
		List<String> names = new ArrayList<>();
		try {
			File jar = new File(GeneratedQuests.class.getProtectionDomain().getCodeSource().getLocation().toURI());
			try (java.util.jar.JarFile jf = new java.util.jar.JarFile(jar)) {
				jf.stream().map(java.util.jar.JarEntry::getName)
						.filter(n -> n.startsWith(JAR_TEMPLATES) && n.length() > JAR_TEMPLATES.length() && !n.endsWith("/"))
						.map(n -> n.substring(JAR_TEMPLATES.length()))
						.filter(n -> !n.contains("/"))
						.forEach(names::add);
			}
		} catch (IOException | java.net.URISyntaxException | RuntimeException ex) {
			logger.log(Level.WARNING, "Could not list the bundled quest templates", ex);
		}
		java.util.Collections.sort(names);
		return names;
	}

	/**
	 * Copies the bundled templates the templates folder doesn't have yet. Never overwrites a template, but a
	 * bundled one you deleted comes back (only on first start and /sg gen install). README.txt is always refreshed.
	 * @return How many files were copied.
	 */
	public int installBundledTemplates() {
		templateFolder.mkdirs();
		int copied = 0;
		for (String name : bundledTemplateNames()) {
			File target = new File(templateFolder, name);
			boolean readme = name.equals("README.txt");
			if (target.exists() && !readme) {
				continue;
			}
			try (InputStream in = si.getResource(JAR_TEMPLATES + name)) {
				if (in != null) {
					Files.copy(in, target.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
					if (!readme) {
						copied++;
					}
				}
			} catch (IOException ex) {
				logger.log(Level.WARNING, "Could not copy the bundled quest template " + name, ex);
			}
		}
		return copied;
	}

	/** Fills a template with example values and checks the quest it makes loads. @return The problems (empty = fine). */
	private List<String> validate(QuestTemplate t) {
		Map<String, Object> values = new HashMap<>();
		values.put("giver.name", "Example");
		values.put("giver.place", "Example");
		values.put("giver.npc", 0); // any valid id; TALK/DELIVER reject negative ids
		for (int n : t.otherNpcs().keySet()) {
			values.put(OtherNpcSpec.prefix(n) + ".npc", 0);
			values.put(OtherNpcSpec.prefix(n) + ".name", "Example");
			values.put(OtherNpcSpec.prefix(n) + ".place", "Example");
		}
		List<TargetSpec> targets = t.targets();
		for (int n = 1; n <= targets.size(); n++) {
			TargetSpec spec = targets.get(n - 1);
			World any = Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0);
			String prefix = QuestTemplate.placePrefix(n);
			putPlace(values, prefix, new PlaceRef(spec.kind(), n, any != null ? any.getName() : "world", "Example",
					spec.subtypes().isEmpty() ? "example" : spec.subtypes().get(0), 0, 500, Math.max(1, spec.minTier()),
					false), 500, "north");
			values.put(prefix + ".boss_x", 0);
			values.put(prefix + ".boss_y", 64);
			values.put(prefix + ".boss_z", 500);
			values.put(prefix + ".hide_x", 2);
			values.put(prefix + ".hide_y", 64);
			values.put(prefix + ".hide_z", 502);
		}
		t.rewardAmounts().keySet().forEach(name -> values.put("reward." + name, 10));
		values.put("zone.level", 1);
		for (int n = 1; n <= targets.size(); n++) {
			alias(values, QuestTemplate.placePrefix(n), targets.get(n - 1).name());
		}
		putNames(values);
		t.buildings().forEach(b -> b.putExample(values, "world"));
		t.people().forEach(person -> person.putExample(values));
		@SuppressWarnings("unchecked")
		Map<String, Object> picks = ItemPools.choose(t.body(), null, values);
		Map<String, Object> pays = payments(picks, values, null);
		@SuppressWarnings("unchecked")
		Map<String, Object> body = (Map<String, Object>) Placeholders.apply(picks, values);
		setPayments(body, pays);
		List<String> problems = new ArrayList<>();
		Set<String> unknown = Placeholders.leftovers(body);
		if (!unknown.isEmpty()) {
			problems.add("unknown placeholder(s) " + String.join(", ", unknown)
					+ (t.target() == null ? " ({place.*} needs a template.target)" : " ({place2.*} needs a template.target2, and so on)"));
		}
		prepareBody(body);
		ConfigurationSection section = new MemoryConfiguration().createSection("quest", body);
		problems.addAll(qr.check(QuestRegister.GENERATED_PREFIX + t.id() + "_0", section));
		return problems;
	}

	private void loadGeneratedQuests() {
		qr.clearGenerated();
		infos.clear();
		File[] files = generatedFolder.listFiles((dir, name) -> name.startsWith(QuestRegister.GENERATED_PREFIX) && name.endsWith(".yml"));
		if (files == null) {
			return;
		}
		for (File f : files) {
			String id = f.getName().substring(0, f.getName().length() - 4);
			try {
				YamlConfiguration yml = YamlConfiguration.loadConfiguration(f);
				GeneratedInfo info = GeneratedInfo.load(yml.getConfigurationSection("generated"));
				if (qr.addGenerated(id, yml) == null) {
					setAside(f, "see above");
					continue;
				}
				infos.put(id, info);
			} catch (RuntimeException ex) {
				setAside(f, ex.getMessage());
			}
		}
		if (!infos.isEmpty()) {
			logger.info("Loaded " + infos.size() + " generated quest(s).");
		}
	}

	/** Renames a generated quest file that doesn't load to .broken, so it isn't tried on every start. */
	private void setAside(File f, String why) {
		File broken = new File(f.getPath() + ".broken");
		boolean moved = !broken.exists() && f.renameTo(broken);
		logger.warning("Generated quest " + f.getName() + " failed to load (" + why + ")" + (moved ? "; renamed to " + broken.getName() : "")
				+ ". Players doing it will have it ended.");
	}

	private void loadState() {
		givers.clear();
		holders.clear();
		claims.clear();
		ended.clear();
		if (!stateFile.exists()) {
			return;
		}
		YamlConfiguration yml = YamlConfiguration.loadConfiguration(stateFile);
		lastRefresh = yml.getLong("last_refresh", 0);
		counter = yml.getLong("counter", 0);
		ConfigurationSection g = yml.getConfigurationSection("givers");
		if (g != null) {
			for (String key : g.getKeys(false)) {
				List<String> ids = new ArrayList<>(g.getStringList(key + ".offers"));
				ids.removeIf(id -> !infos.containsKey(id));
				givers.put(key, new Offers(ids, g.getLong(key + ".made")));
			}
		}
		ConfigurationSection h = yml.getConfigurationSection("holders");
		if (h != null) {
			for (String id : h.getKeys(false)) {
				Set<UUID> set = new LinkedHashSet<>();
				for (String u : h.getStringList(id)) {
					try {
						set.add(UUID.fromString(u));
					} catch (IllegalArgumentException ignored) {
						// a broken entry: forget it
					}
				}
				if (!set.isEmpty()) {
					holders.put(id, set);
				}
			}
		}
		ConfigurationSection c = yml.getConfigurationSection("claims");
		if (c != null) {
			for (String id : c.getKeys(false)) {
				try {
					claims.put(id, new Claim(UUID.fromString(c.getString(id + ".by")), c.getString(id + ".name", "Someone"), c.getLong(id + ".at")));
				} catch (IllegalArgumentException | NullPointerException ignored) {
					// a broken entry: forget it
				}
			}
		}
		ConfigurationSection e = yml.getConfigurationSection("ended");
		if (e != null) {
			for (String id : e.getKeys(false)) {
				ended.put(id, e.getString(id, "this quest has ended."));
			}
		}
	}

	private boolean stateDirty = false;

	/** Marks the state as changed; it is written a few seconds later (many changes in a row make one write). */
	private void saveState() {
		stateDirty = true;
		if (si.isEnabled() && !flushScheduled) {
			flushScheduled = true;
			Bukkit.getScheduler().runTaskLater(si, () -> {
				flushScheduled = false;
				flush();
			}, 100L);
		}
	}

	private boolean flushScheduled = false;

	/** Writes the state now if it changed (also called on shutdown). */
	public void flush() {
		if (stateDirty) {
			stateDirty = false;
			writeState();
		}
	}

	private void writeState() {
		YamlConfiguration yml = new YamlConfiguration();
		yml.options().setHeader(List.of("Generated quest state: offers, who is doing what, claims. Managed by the plugin; don't edit while the server runs."));
		yml.set("last_refresh", lastRefresh);
		yml.set("counter", counter);
		for (Map.Entry<String, Offers> e : givers.entrySet()) {
			yml.set("givers." + e.getKey() + ".offers", e.getValue().ids());
			yml.set("givers." + e.getKey() + ".made", e.getValue().made());
		}
		for (Map.Entry<String, Set<UUID>> e : holders.entrySet()) {
			yml.set("holders." + e.getKey(), e.getValue().stream().map(UUID::toString).toList());
		}
		for (Map.Entry<String, Claim> e : claims.entrySet()) {
			yml.set("claims." + e.getKey() + ".by", e.getValue().by().toString());
			yml.set("claims." + e.getKey() + ".name", e.getValue().name());
			yml.set("claims." + e.getKey() + ".at", e.getValue().at());
		}
		ended.forEach((id, message) -> yml.set("ended." + id, message));
		try {
			generatedFolder.mkdirs();
			yml.save(stateFile);
		} catch (IOException ex) {
			logger.log(Level.SEVERE, "Could not save " + GENERATED_FOLDER + "/" + STATE_FILE, ex);
		}
	}

	// -- Offers -------------------------------------

	/**
	 * The giver's current offers, made now if it has none since the last refresh.
	 * @return The offered quests (empty if the giver has no pool, or nothing in its pool fits).
	 */
	public List<Quest> offers(Giver giver) {
		checkRefresh();
		if (giver.pools().isEmpty() || giver.location() == null) {
			return List.of();
		}
		Offers current = givers.get(giver.key());
		long now = System.currentTimeMillis();
		long retry = waitingForSurvey.contains(giver.key()) ? SURVEY_RETRY_MS : RETRY_EMPTY_MS;
		if (current == null || (current.ids().isEmpty() && now - current.made() > retry)) {
			current = makeOffers(giver);
			givers.put(giver.key(), current);
			saveState();
		}
		return current.ids().stream().map(qr::getQuest).filter(Objects::nonNull).toList();
	}

	/**
	 * The giver's current offers without making new ones (for quest markers, which must not generate quests
	 * just because a player walked past).
	 * @return The offered quests, or null if the giver has no offers since the last refresh.
	 */
	public List<Quest> existingOffers(String giverKey) {
		Offers current = givers.get(giverKey);
		return current == null ? null : current.ids().stream().map(qr::getQuest).filter(Objects::nonNull).toList();
	}

	// -- Giver chests -------------------------------

	/**
	 * For GIVER chests: what the player still has to do before the giver's chest opens.
	 * @return null if it opens (every current offer is done, gone, or there are none), an empty list if the giver
	 *         has no offers since the last refresh (talk to them first), else the names of the quests left.
	 */
	public List<String> chestBlockers(org.bukkit.entity.Player player, String giverKey) {
		checkRefresh();
		Offers current = givers.get(giverKey);
		if (current == null) {
			return List.of();
		}
		List<String> left = new ArrayList<>();
		var data = si.getQuestManager().getData(player);
		for (String id : current.ids()) {
			Quest q = qr.getQuest(id);
			if (q != null && data.getCompletion(id) == null) {
				left.add(q.getName());
			}
		}
		return left.isEmpty() ? null : left;
	}

	/** @return When the giver's current offers were made (ms), or 0 if it has none since the last refresh. */
	public long offersMade(String giverKey) {
		Offers current = givers.get(giverKey);
		return current == null ? 0 : current.made();
	}

	/** Givers with no offers only because settlements around them are still being surveyed. */
	private final Set<String> waitingForSurvey = new HashSet<>();
	private boolean surveyNeeded;
	private static final long SURVEY_RETRY_MS = 5000;

	/** @return true if the giver has nothing yet but will once the ground around them has been surveyed. */
	public boolean isSurveying(String giverKey) {
		return waitingForSurvey.contains(giverKey);
	}

	/** @return false (and asks for a survey) for a settlement that might still turn out never to be built. */
	private boolean surveyed(Places places, PlaceRef place) {
		if (places.isSurveyed(place)) {
			return true;
		}
		surveyNeeded = true;
		places.survey(place);
		return false;
	}

	/** Picks templates from the giver's pool (weighted, different ones first) and generates up to offersFor(giver) quests. */
	private Offers makeOffers(Giver giver) {
		List<String> problems = new ArrayList<>();
		List<QuestTemplate> pool = templates.values().stream().filter(t -> t.inAnyPool(giver.pools())).toList();
		if (pool.isEmpty()) {
			problems.add("no template is in pool(s) " + String.join(", ", giver.pools()));
		}
		List<String> ids = new ArrayList<>();
		Set<String> usedTargets = new HashSet<>();
		int wanted = offersFor(giver);
		surveyNeeded = false;
		// First pass: different templates. Second pass: repeat targeted templates (with other targets) if still short.
		for (int pass = 0; pass < 2 && ids.size() < wanted; pass++) {
			List<QuestTemplate> left = new ArrayList<>(pass == 0 ? pool : pool.stream().filter(t -> t.target() != null).toList());
			while (ids.size() < wanted && !left.isEmpty()) {
				QuestTemplate t = pickWeighted(left, giver);
				left.remove(t);
				List<String> why = new ArrayList<>();
				Quest quest = generate(t, giver, usedTargets, why);
				if (quest != null) {
					ids.add(quest.getId());
				} else if (pass == 0) {
					why.forEach(w -> problems.add(t.id() + ": " + w));
				}
			}
		}
		lastProblems.put(giver.key(), problems);
		if (ids.isEmpty() && surveyNeeded) {
			waitingForSurvey.add(giver.key());
		} else {
			waitingForSurvey.remove(giver.key());
		}
		return new Offers(ids, System.currentTimeMillis());
	}

	/**
	 * Weighted pick. Shallow templates (no BOSS or FIND) count less, and less again further from 0,0:
	 * quests.generated.shallow_weight.near (at 0,0) down to .far (at .far_distance blocks and beyond).
	 * Templates that aren't in one of the giver's job pools (so only here through "default") share at most
	 * quests.generated.default_pool_weight x the job templates' total weight, however many there are; with no
	 * job templates to compete with, their weights are left as they are.
	 */
	private QuestTemplate pickWeighted(List<QuestTemplate> list, Giver giver) {
		Location at = giver.location();
		double fallback = Math.max(0.01, si.getConfig().getDouble("quests.generated.default_pool_weight", 0.2));
		double distance = at == null ? 0 : Math.hypot(at.getX(), at.getZ());
		double near = si.getConfig().getDouble("quests.generated.shallow_weight.near", 0.6);
		double far = si.getConfig().getDouble("quests.generated.shallow_weight.far", 0.15);
		double farDistance = Math.max(1, si.getConfig().getDouble("quests.generated.shallow_weight.far_distance", 20000));
		double shallow = near + (far - near) * Math.min(1, distance / farDistance);
		double[] weights = new double[list.size()];
		boolean[] ownJob = new boolean[list.size()];
		double jobTotal = 0, defaultTotal = 0;
		for (int i = 0; i < list.size(); i++) {
			QuestTemplate t = list.get(i);
			ownJob[i] = giver.pools().stream()
					.anyMatch(p -> !p.equalsIgnoreCase(QuestTemplate.DEFAULT_POOL) && t.inPool(p));
			weights[i] = t.weight() * (t.deep() ? 1 : Math.max(0.01, shallow));
			if (ownJob[i]) {
				jobTotal += weights[i];
			} else {
				defaultTotal += weights[i];
			}
		}
		double cut = jobTotal > 0 && defaultTotal > 0 ? fallback * Math.min(1, jobTotal / defaultTotal) : 1;
		double total = 0;
		for (int i = 0; i < list.size(); i++) {
			weights[i] *= ownJob[i] ? 1 : cut;
			total += weights[i];
		}
		double roll = random.nextDouble() * total;
		for (int i = 0; i < list.size(); i++) {
			roll -= weights[i];
			if (roll < 0) {
				return list.get(i);
			}
		}
		return list.get(list.size() - 1);
	}

	/** @return The PAY objectives of a quest body, by objective id. */
	@SuppressWarnings("unchecked")
	private static Map<String, Map<String, Object>> payObjectives(Map<String, Object> body) {
		Map<String, Map<String, Object>> out = new java.util.LinkedHashMap<>();
		if (body.get("stages") instanceof List<?> stages) {
			for (Object stage : stages) {
				if (stage instanceof Map<?, ?> m && m.get("objectives") instanceof Map<?, ?> objectives) {
					objectives.forEach((id, o) -> {
						if (o instanceof Map<?, ?> om && "PAY".equalsIgnoreCase(String.valueOf(om.get("type")))) {
							out.put(String.valueOf(id), (Map<String, Object>) om);
						}
					});
				}
			}
		}
		return out;
	}

	/**
	 * Settles what each PAY objective asks (random from min_amount up to amount, if it has one) and adds the
	 * {pay.&lt;objective&gt;} values. @param random null = checking a template.
	 */
	static Map<String, Object> payments(Map<String, Object> body, Map<String, Object> values, Random random) {
		Map<String, Object> out = new HashMap<>();
		payObjectives(body).forEach((id, o) -> {
			Object amount = Placeholders.apply(o.get("amount"), values);
			Object min = Placeholders.apply(o.get("min_amount"), values);
			if (amount instanceof Number high && min instanceof Number low && random != null && high.intValue() > low.intValue()) {
				amount = low.intValue() + random.nextInt(high.intValue() - low.intValue() + 1);
			}
			if (amount != null) {
				out.put(id, amount);
				values.put("pay." + id, amount);
			}
		});
		return out;
	}

	private static void setPayments(Map<String, Object> body, Map<String, Object> pays) {
		payObjectives(body).forEach((id, o) -> {
			if (pays.containsKey(id)) {
				o.put("amount", pays.get(id));
				o.remove("min_amount");
			}
		});
	}

	/** Gives a target's placeholders its own name too: {camp.name} like {place2.name}. */
	private static void alias(Map<String, Object> values, String prefix, String name) {
		if (!name.isEmpty()) {
			new ArrayList<>(values.keySet()).stream().filter(k -> k.startsWith(prefix + "."))
					.forEach(k -> values.put(name + k.substring(prefix.length()), values.get(k)));
		}
	}

	private void putNames(Map<String, Object> values) {
		values.put("boss.name", NameGen.boss(random));
		values.put("relic.name", NameGen.relic(random));
	}

	/**
	 * Fills {place.boss_*} and {place.hide_*} if the template uses them: the boss dais / a hiding spot when the
	 * place has one, else its middle on the surface (y "surface", worked out when the player gets there).
	 */
	private void putSpots(QuestTemplate t, Map<String, Object> values, String prefix, String name, PlaceRef target) {
		String text = String.valueOf(t.body());
		if (text.contains(prefix + ".boss_") || !name.isEmpty() && text.contains(name + ".boss_")) {
			List<AnchorRef> bosses = si.getPlaces().spotsOf(target, "BOSS_SPAWN");
			if (!bosses.isEmpty()) {
				AnchorRef a = bosses.get(0);
				values.put(prefix + ".boss_x", a.x());
				values.put(prefix + ".boss_y", a.y());
				values.put(prefix + ".boss_z", a.z());
			} else {
				values.put(prefix + ".boss_x", target.x());
				values.put(prefix + ".boss_y", "surface");
				values.put(prefix + ".boss_z", target.z());
			}
		}
		if (text.contains(prefix + ".hide_") || !name.isEmpty() && text.contains(name + ".hide_")) {
			List<AnchorRef> spots = si.getPlaces().spotsOf(target, "HIDING_SPOT");
			if (!spots.isEmpty()) {
				AnchorRef a = spots.get(random.nextInt(spots.size()));
				values.put(prefix + ".hide_x", a.x());
				values.put(prefix + ".hide_y", a.y());
				values.put(prefix + ".hide_z", a.z());
			} else {
				values.put(prefix + ".hide_x", target.x() + random.nextInt(17) - 8);
				values.put(prefix + ".hide_y", "surface");
				values.put(prefix + ".hide_z", target.z() + random.nextInt(17) - 8);
			}
		}
	}

	/**
	 * Generates one quest from a template for an admin (/sg gen generate). It counts as an offer of the
	 * admin's own giver key, so it's deleted at the next refresh if nobody takes it.
	 * @param problems Filled with the reasons, if it fails.
	 * @return The quest, or null.
	 */
	public Quest generateForAdmin(String templateId, Giver giver, List<String> problems) {
		QuestTemplate t = templates.get(templateId);
		if (t == null) {
			problems.add("there is no loaded template '" + templateId + "'");
			return null;
		}
		Offers current = givers.get(giver.key());
		Set<String> used = new HashSet<>();
		if (current != null) {
			current.ids().stream().map(infos::get).filter(Objects::nonNull).map(GeneratedInfo::target).filter(Objects::nonNull).forEach(used::add);
		}
		Quest quest = generate(t, giver, used, problems);
		if (quest != null) {
			List<String> ids = new ArrayList<>(current != null ? current.ids() : List.of());
			ids.add(quest.getId());
			givers.put(giver.key(), new Offers(ids, current != null ? current.made() : System.currentTimeMillis()));
			saveState();
		}
		return quest;
	}

	/**
	 * Makes one quest from a template: picks a target around the giver, fills in the placeholders, saves
	 * quests/generated/&lt;id&gt;.yml and loads it.
	 * @param usedTargets Targets of the giver's other offers (skipped); the new target is added.
	 * @param problems Filled with the reasons, if it fails.
	 * @return The quest, or null.
	 */
	private Quest generate(QuestTemplate t, Giver giver, Set<String> usedTargets, List<String> problems) {
		Location at = giver.location();
		World world = at.getWorld();
		if (world == null) {
			problems.add("the giver's world isn't loaded");
			return null;
		}
		Places places = si.getPlaces();
		List<PlaceRef> giverPlaces = places.isActive(world) ? places.placesAt(at) : List.of();
		Map<String, Object> values = new HashMap<>();
		values.put("giver.name", giver.name());
		values.put("giver.npc", giver.npcId());
		values.put("giver.place", giverPlaces.stream().filter(p -> p.kind() == PlaceKind.SETTLEMENT).map(PlaceRef::name).findFirst()
				.orElse(giverPlaces.isEmpty() ? "these parts" : giverPlaces.get(0).name()));

		Set<Integer> takenNpcs = new HashSet<>(List.of(giver.npcId()));
		for (Map.Entry<Integer, OtherNpcSpec> e : t.otherNpcs().entrySet()) {
			OtherNpcSpec spec = e.getValue();
			net.citizensnpcs.api.npc.NPC other = spec.pick(at, takenNpcs, random);
			if (other == null) {
				problems.add("no " + (e.getKey() == 1 ? "other quest giver " : "quest giver for " + OtherNpcSpec.prefix(e.getKey()) + " ")
						+ spec.minDistance() + "-" + spec.maxDistance() + " blocks from the giver"
						+ (spec.pools().isEmpty() ? "" : " with job " + String.join("/", spec.pools())));
				return null;
			}
			takenNpcs.add(other.getId());
			Location otherAt = other.isSpawned() ? other.getEntity().getLocation() : other.getStoredLocation();
			List<PlaceRef> otherPlaces = otherAt != null && places.isActive(world) ? places.placesAt(otherAt) : List.of();
			String prefix = OtherNpcSpec.prefix(e.getKey());
			values.put(prefix + ".npc", other.getId());
			values.put(prefix + ".name", other.getName());
			values.put(prefix + ".place", otherPlaces.stream().filter(p -> p.kind() == PlaceKind.SETTLEMENT).map(PlaceRef::name).findFirst()
					.orElse(otherPlaces.isEmpty() ? "these parts" : otherPlaces.get(0).name()));
		}

		// Buildings the quest talks about: in the giver's town, or (below) in the target settlement.
		List<BuildingRef> giverBuildings = List.of();
		if (t.buildings().stream().anyMatch(BuildingSpec::atGiver)) {
			giverBuildings = giverPlaces.stream().filter(p -> p.kind() == PlaceKind.SETTLEMENT).findFirst()
					.map(p -> places.buildingsOf(world, p.id())).orElse(List.of());
			// Checked alone first, so the reason is right when the giver's town is what's missing.
			if (BuildingSpec.pickAll(t.buildings().stream().filter(BuildingSpec::atGiver).toList(), Map.of("giver", giverBuildings),
					random).isEmpty()) {
				problems.add("the giver's town hasn't the buildings it needs");
				return null;
			}
		}
		Map<String, List<BuildingRef>> towns = new HashMap<>(); // each town's buildings, by giver/target/target2...
		towns.put("giver", giverBuildings);
		boolean wantsTargetBuildings = t.buildings().stream().anyMatch(b -> !b.atGiver());
		Map<String, BuildingRef> picked = null;

		PlaceRef target = null;
		List<PlaceRef> chain = List.of(); // target 1, 2, ...
		double distance = 0; // the whole journey: giver to target 1, then on to each further one
		if (t.target() != null) {
			TargetSpec spec = t.target();
			if (!places.isAvailable() || !places.isActive(world)) {
				problems.add("needs generated places, which aren't available in " + world.getName());
				return null;
			}
			Set<String> skip = new HashSet<>(usedTargets);
			if (spec.skipGiverPlace()) {
				giverPlaces.forEach(p -> skip.add(p.key()));
			}
			int gx = at.getBlockX(), gz = at.getBlockZ();
			List<PlaceRef> candidates = new ArrayList<>(places.near(world, spec.kind(), gx, gz, spec.maxDistance()).stream()
					.filter(p -> !skip.contains(p.key()) && spec.accepts(p, p.distance(gx, gz))).toList());
			if (candidates.isEmpty()) {
				problems.add("no " + spec.describe() + " around " + gx + ", " + gz);
				return null;
			}
			// In random order, the first place that has every building and has the further targets around it.
			Collections.shuffle(candidates, random);
			String missing = "no " + spec.describe() + " around " + gx + ", " + gz + " has the buildings it needs";
			for (PlaceRef c : candidates) {
				if (!surveyed(places, c)) {
					missing = "the ground around " + gx + ", " + gz + " is still being surveyed; try again in a few seconds";
					continue;
				}
				List<PlaceRef> found = new ArrayList<>(List.of(c));
				for (TargetSpec next : t.moreTargets()) {
					PlaceRef from = found.get(found.size() - 1);
					Set<String> taken = new HashSet<>();
					found.forEach(p -> taken.add(p.key()));
					if (next.skipGiverPlace()) {
						giverPlaces.forEach(p -> taken.add(p.key()));
					}
					List<PlaceRef> around = places.near(world, next.kind(), from.x(), from.z(), next.maxDistance()).stream()
							.filter(p -> !taken.contains(p.key()) && next.accepts(p, p.distance(from.x(), from.z())))
							.filter(p -> surveyed(places, p)).toList();
					if (around.isEmpty()) {
						missing = QuestTemplate.targetKey(found.size() + 1) + ": no " + next.describe() + " (from the target before it)";
						break;
					}
					found.add(around.get(random.nextInt(around.size())));
				}
				if (found.size() == t.moreTargets().size() + 1) {
					if (wantsTargetBuildings) {
						for (int n = 1; n <= found.size(); n++) {
							String key = QuestTemplate.targetKey(n);
							if (t.buildings().stream().anyMatch(b -> b.in().equals(key))) {
								towns.put(key, places.buildingsOf(world, found.get(n - 1).id()));
							}
						}
						picked = BuildingSpec.pickAll(t.buildings(), towns, random).orElse(null);
						if (picked == null) {
							missing = "no " + spec.describe() + " around " + gx + ", " + gz + " has the buildings it needs";
							continue;
						}
					}
					target = c;
					chain = found;
					break;
				}
			}
			if (target == null) {
				problems.add(missing);
				return null;
			}
			int fromX = gx, fromZ = gz;
			for (int n = 1; n <= chain.size(); n++) {
				PlaceRef p = chain.get(n - 1);
				double leg = p.distance(fromX, fromZ);
				distance += leg;
				String prefix = QuestTemplate.placePrefix(n), name = t.targets().get(n - 1).name();
				putPlace(values, prefix, p, leg, direction(p.x() - fromX, p.z() - fromZ));
				putSpots(t, values, prefix, name, p);
				alias(values, prefix, name);
				fromX = p.x();
				fromZ = p.z();
			}
		}
		if (!t.buildings().isEmpty()) {
			if (picked == null) {
				picked = BuildingSpec.pickAll(t.buildings(), towns, random).orElseThrow();
			}
			for (BuildingSpec b : t.buildings()) {
				b.put(values, picked.get(b.id()), towns.get(b.in()), world.getName());
			}
		}
		putNames(values);
		int tier = chain.stream().mapToInt(PlaceRef::tier).max().orElse(0);
		// The quest's level: the highest zone among its targets (or the giver's, without a target).
		int zoneLevel = chain.stream().mapToInt(p -> si.getProgression().zoneAt(p.x(), p.z()).questLevel()).max()
				.orElseGet(() -> si.getProgression().zoneAt(at).questLevel());
		values.put("zone.level", zoneLevel);
		for (Map.Entry<String, RewardFormula> e : t.rewardAmounts().entrySet()) {
			if (!e.getValue().paysItemValue()) {
				values.put("reward." + e.getKey(), scaler.amount(t, e.getKey(), e.getValue(), tier, distance));
			}
		}
		List<QuestActors.Actor> actors = new ArrayList<>();
		PlaceRef giverTown = giverPlaces.stream().filter(p -> p.kind() == PlaceKind.SETTLEMENT).findFirst().orElse(null);
		for (PersonSpec person : t.people()) {
			BuildingSpec building = t.buildings().stream().filter(b -> b.id().equals(person.at())).findFirst().orElse(null);
			String where = building != null ? building.in() : person.at();
			PlaceRef town = where.equals("giver") ? giverTown : chain.get(where.equals("target") ? 0 : where.charAt(where.length() - 1) - '1');
			BuildingRef door = building != null ? picked.get(building.id()) : null;
			int x = door != null ? door.x() : town != null ? town.x() : at.getBlockX();
			int z = door != null ? door.z() : town != null ? town.z() : at.getBlockZ();
			net.citizensnpcs.api.npc.NPC npc = null;
			if (!person.source().equals(PersonSpec.SPAWN)) {
				npc = QuestActors.existing(si, person, world, x, z, door != null ? 12 : town != null ? 400 : 100,
						door == null && town != null ? town.key() : null, takenNpcs, random);
			}
			if (npc == null && !person.source().equals(PersonSpec.EXISTING)) {
				npc = QuestActors.create(si, person, world, x, z);
				if (npc != null) {
					actors.add(new QuestActors.Actor(npc.getId(), x, z, town != null ? town.id() : 0, door != null));
				}
			}
			if (npc == null) {
				problems.add("no NPC for " + person.id() + (person.source().equals(PersonSpec.EXISTING) ? " (nobody fitting lives there)" : ""));
				actors.forEach(QuestActors::destroy);
				return null;
			}
			takenNpcs.add(npc.getId());
			values.put(person.id() + ".npc", npc.getId());
			values.put(person.id() + ".name", npc.getName());
			values.put(person.id() + ".place", town != null ? town.name() : "these parts");
		}

		Map<String, Object> picks = ItemPools.choose(t.body(), random, values);
		// Paid by item value: only known once the items are picked.
		if (t.rewardAmounts().values().stream().anyMatch(RewardFormula::paysItemValue)) {
			@SuppressWarnings("unchecked")
			Map<String, Object> filled = (Map<String, Object>) Placeholders.apply(picks, values);
			double worth = ItemPrices.delivered(filled, ItemPrices.load(si));
			for (Map.Entry<String, RewardFormula> e : t.rewardAmounts().entrySet()) {
				if (e.getValue().paysItemValue()) {
					values.put("reward." + e.getKey(), scaler.amount(t, e.getKey(), e.getValue().forItems(worth), tier, distance));
				}
			}
		}

		@SuppressWarnings("unchecked")
		Map<String, Object> pays = payments(picks, values, random); // fills in {pay.<objective>}
		@SuppressWarnings("unchecked")
		Map<String, Object> body = (Map<String, Object>) Placeholders.apply(picks, values);
		setPayments(body, pays);
		prepareBody(body);
		body.putIfAbsent("level", zoneLevel);
		body.put("travel", (int) Math.round(distance)); // counts toward the quest's complexity
		String job = giverJob(giver, t);
		if (job != null) {
			body.put("giver_job", job); // GEAR rewards suit the giver (a farmer gives hoes)
		}
		String id = QuestRegister.GENERATED_PREFIX + t.id() + "_" + (++counter);
		GeneratedInfo info = new GeneratedInfo(t.id(), giver.key(), giver.npcId(), System.currentTimeMillis(), world.getName(),
				world.getUID().toString(), world.getSeed(), t.shared(), target != null ? target.key() : null, actors);

		YamlConfiguration out = new YamlConfiguration();
		info.write(out.createSection("generated"));
		body.forEach((key, value) -> out.set(key, value));
		File file = file(id);
		try {
			generatedFolder.mkdirs();
			out.save(file);
		} catch (IOException ex) {
			logger.log(Level.SEVERE, "Could not save generated quest " + id, ex);
			problems.add("couldn't save the quest file (see the console)");
			actors.forEach(QuestActors::destroy);
			return null;
		}
		// Load it back from the file, exactly as it will load after a restart.
		Quest quest = qr.addGenerated(id, YamlConfiguration.loadConfiguration(file));
		if (quest == null) {
			file.delete();
			actors.forEach(QuestActors::destroy);
			problems.add("the quest it made doesn't load (see the console)");
			return null;
		}
		infos.put(id, info);
		QuestActors.assign(actors, id);
		if (target != null) {
			usedTargets.add(target.key());
		}
		saveState(); // the counter
		return quest;
	}

	/**
	 * @return The giver's job for this quest: the template's pool the giver has, else the giver's first pool that
	 *         isn't "default"; null if there's none.
	 */
	static String giverJob(Giver giver, QuestTemplate t) {
		for (String pool : t.pools()) {
			if (!pool.equals("default") && giver.pools().contains(pool)) {
				return pool;
			}
		}
		return giver.pools().stream().filter(p -> !p.equalsIgnoreCase("default")).findFirst().orElse(null);
	}

	private static void putPlace(Map<String, Object> values, String prefix, PlaceRef p, double distance, String direction) {
		values.put(prefix + ".name", p.name());
		values.put(prefix + ".id", p.id());
		values.put(prefix + ".world", p.world());
		values.put(prefix + ".x", p.x());
		values.put(prefix + ".z", p.z());
		values.put(prefix + ".kind", p.kind().name().toLowerCase(Locale.ROOT));
		values.put(prefix + ".type", p.type().replace('_', ' ').toLowerCase(Locale.ROOT)); // for text: "wizard tower"
		values.put(prefix + ".tier", p.tier());
		values.put(prefix + ".distance", (int) (Math.round(distance / 10.0) * 10));
		values.put(prefix + ".direction", direction);
	}

	/** @return e.g. "north-east" for a target dx, dz away (north is -z). */
	static String direction(int dx, int dz) {
		if (dx == 0 && dz == 0) {
			return "right here";
		}
		double angle = Math.toDegrees(Math.atan2(dx, -dz));
		if (angle < 0) {
			angle += 360;
		}
		String[] names = { "north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west" };
		return names[(int) Math.round(angle / 45) % 8];
	}

	/** Settings every generated quest has, whatever the template says; MONEY left out without Vault. */
	private void prepareBody(Map<String, Object> body) {
		body.put("max_completions", 1);
		body.put("cooldown", 0);
		body.put("announce", false);
		body.put("hidden", false);
		if (!hasVault() && body.get("rewards") instanceof List<?> list) {
			List<Object> kept = new ArrayList<>();
			for (Object o : list) {
				if (!(o instanceof Map<?, ?> m && "MONEY".equalsIgnoreCase(String.valueOf(m.get("type"))))) {
					kept.add(o);
				}
			}
			body.put("rewards", kept);
		}
	}

	private static boolean hasVault() {
		return Bukkit.getPluginManager().getPlugin("Vault") != null;
	}

	private static boolean hasMoney(Map<String, Object> body) {
		return body.get("rewards") instanceof List<?> list
				&& list.stream().anyMatch(o -> o instanceof Map<?, ?> m && "MONEY".equalsIgnoreCase(String.valueOf(m.get("type"))));
	}

	private File file(String id) {
		return new File(generatedFolder, id + ".yml");
	}

	/** Forgets a giver's offers (e.g. its pool changed); quests nobody is doing are deleted. */
	public void clearOffers(String giverKey) {
		Offers old = givers.remove(giverKey);
		lastProblems.remove(giverKey);
		if (old != null) {
			old.ids().forEach(this::maybeDelete);
		}
		saveState();
	}

	// -- Daily refresh -------------------------------

	/** Refreshes if refresh_hour has passed since the last refresh (which also covers "more than a day ago"). */
	private void checkRefresh() {
		long now = System.currentTimeMillis();
		if (lastRefresh < lastRefreshTime(now)) {
			refresh();
		}
	}

	/** @return The most recent refresh_hour:00 (server time) at or before now. */
	private long lastRefreshTime(long now) {
		ZoneId zone = ZoneId.systemDefault();
		ZonedDateTime time = Instant.ofEpochMilli(now).atZone(zone);
		ZonedDateTime boundary = time.toLocalDate().atTime(refreshHour(), 0).atZone(zone);
		if (boundary.isAfter(time)) {
			boundary = boundary.minusDays(1);
		}
		return boundary.toInstant().toEpochMilli();
	}

	/** Drops every giver's offers (new ones are made when someone next talks to them) and deletes quests nobody is doing. */
	public void refresh() {
		lastRefresh = System.currentTimeMillis();
		givers.clear();
		lastProblems.clear();
		int before = infos.size();
		for (String id : new ArrayList<>(infos.keySet())) {
			maybeDelete(id);
		}
		checkWorlds();
		saveState();
		logger.info("Generated quest offers refreshed (" + (before - infos.size()) + " unaccepted quest(s) removed).");
	}

	// -- Rules --------------------------------------

	/** The QuestManager start check for generated quests. */
	private String whyCannotStart(Player player, Quest quest) {
		GeneratedInfo info = infos.get(quest.getId());
		if (info == null) {
			return null;
		}
		Claim claim = claims.get(quest.getId());
		if (claim != null) {
			return claim.name() + " already finished this quest.";
		}
		if (ended.containsKey(quest.getId())) {
			return "This quest is no longer available.";
		}
		PlayerQuestData data = qm.getData(player);
		long active = data.getActive().keySet().stream().filter(qr::isGenerated).count();
		if (active >= maxActive()) {
			return "You can only take " + maxActive() + " of these quests at once. Finish or abandon one first.";
		}
		QuestTemplate t = templates.get(info.template());
		PlayerQuestData.Completion done = data.getTemplateCompletion(info.template());
		if (t != null && done != null) {
			if (t.maxCompletions() > 0 && done.count() >= t.maxCompletions()) {
				return "You have done quests like this as many times as you can.";
			}
			long readyAt = done.last() + t.cooldown() * 1000L;
			long now = System.currentTimeMillis();
			if (now < readyAt) {
				return "You can take another quest like this in " + Text.formatDuration((readyAt - now + 999) / 1000) + ".";
			}
		}
		return null;
	}

	// -- Events -------------------------------------

	@EventHandler
	public void onStart(QuestStartEvent e) {
		if (infos.containsKey(e.getQuest().getId())) {
			holders.computeIfAbsent(e.getQuest().getId(), k -> new LinkedHashSet<>()).add(e.getPlayer().getUniqueId());
			saveState();
		}
	}

	@EventHandler
	public void onComplete(QuestCompleteEvent e) {
		String id = e.getQuest().getId();
		GeneratedInfo info = infos.get(id);
		if (info == null) {
			return;
		}
		Player player = e.getPlayer();
		qm.getData(player).recordTemplateCompletion(info.template(), System.currentTimeMillis());
		removeHolder(id, player.getUniqueId());
		if (info.shared() && !claims.containsKey(id)) {
			claims.put(id, new Claim(player.getUniqueId(), player.getName(), System.currentTimeMillis()));
			endForEveryone(id, player.getName() + " finished it first.");
		}
		saveState();
		maybeDelete(id);
	}

	@EventHandler
	public void onAbandon(QuestAbandonEvent e) {
		if (infos.containsKey(e.getQuestId()) || holders.containsKey(e.getQuestId())) {
			removeHolder(e.getQuestId(), e.getPlayer().getUniqueId());
			saveState();
			maybeDelete(e.getQuestId());
		}
	}

	@EventHandler
	public void onJoin(PlayerJoinEvent e) {
		reconcile(e.getPlayer());
	}

	@EventHandler
	public void onWorldLoad(WorldLoadEvent e) {
		checkWorlds();
	}

	/**
	 * Brings the state in line with a player's quests: ends generated quests that ended while they were
	 * away (claimed, world reset, or gone), and fixes who-is-doing-what after an admin reset.
	 */
	private void reconcile(Player player) {
		UUID uuid = player.getUniqueId();
		PlayerQuestData data = qm.getData(player);
		boolean changed = false;
		for (String id : new ArrayList<>(data.getActive().keySet())) {
			if (!id.startsWith(QuestRegister.GENERATED_PREFIX)) {
				continue;
			}
			String message = ended.get(id);
			if (message != null) {
				qm.end(player, id, message);
			} else if (!qr.isGenerated(id)) {
				qm.end(player, id, "this quest no longer exists.");
			} else if (holders.computeIfAbsent(id, k -> new LinkedHashSet<>()).add(uuid)) {
				changed = true;
			}
		}
		for (String id : new ArrayList<>(holders.keySet())) {
			if (holders.get(id).contains(uuid) && !data.isActive(id)) {
				removeHolder(id, uuid);
				changed = true;
				maybeDelete(id);
			}
		}
		if (changed) {
			saveState();
		}
	}

	// -- People -------------------------------------

	private final Set<QuestActors.Actor> leaving = new HashSet<>();

	/** Makes quest NPCs appear as players doing their quest come near; also removes left-over ones once. */
	public void startActorTask() {
		Bukkit.getScheduler().runTaskLater(si, () -> QuestActors.removeOrphans(infos.keySet()), 200L);
		Bukkit.getScheduler().runTaskTimer(si, () -> infos.forEach((id, info) -> {
			World world = info.actors().isEmpty() ? null : Bukkit.getWorld(info.world());
			if (world != null) {
				List<Player> doing = holders.getOrDefault(id, Set.of()).stream().map(Bukkit::getPlayer).filter(Objects::nonNull)
						.map(Player.class::cast).toList();
				if (!doing.isEmpty()) {
					QuestActors.appear(si, world, info.actors(), doing);
				}
			}
		}), 100L, 40L);
	}

	/** Server stopping: removes the NPCs still waiting to go, then writes the state. */
	public void shutdown() {
		leaving.forEach(QuestActors::destroy);
		leaving.clear();
		flush();
	}

	// -- Ending and cleanup ----------------------------

	/** Ends generated quests whose world was reset (other UID or seed). Completions stay counted. */
	private void checkWorlds() {
		for (Map.Entry<String, GeneratedInfo> e : new ArrayList<>(infos.entrySet())) {
			GeneratedInfo info = e.getValue();
			if (ended.containsKey(e.getKey())) {
				continue;
			}
			World w = Bukkit.getWorld(info.world());
			if (w != null && (!w.getUID().toString().equals(info.worldUid()) || w.getSeed() != info.seed())) {
				logger.info("Generated quest " + e.getKey() + " ended: world '" + info.world() + "' was reset.");
				endForEveryone(e.getKey(), "its world (" + info.world() + ") has been reset.");
				maybeDelete(e.getKey());
			}
		}
	}

	/** @return Ids of the generated quests made in this world (not ones that already ended). */
	public List<String> idsInWorld(String world) {
		return infos.entrySet().stream().filter(e -> e.getValue().world().equalsIgnoreCase(world) && !ended.containsKey(e.getKey()))
				.map(Map.Entry::getKey).toList();
	}

	/** The world is being deleted: ends its quests for everyone and drops them (offline players: when they join). */
	public void removeWorld(String world, String message) {
		for (String id : idsInWorld(world)) {
			endForEveryone(id, message);
			maybeDelete(id);
		}
	}

	/** Takes the quest out of every offer and ends it for everyone doing it (offline players: when they join). */
	private void endForEveryone(String id, String message) {
		ended.put(id, message);
		for (Map.Entry<String, Offers> e : givers.entrySet()) {
			if (e.getValue().ids().contains(id)) {
				List<String> ids = new ArrayList<>(e.getValue().ids());
				ids.remove(id);
				e.setValue(new Offers(ids, e.getValue().made()));
			}
		}
		for (UUID uuid : new ArrayList<>(holders.getOrDefault(id, Set.of()))) {
			Player p = Bukkit.getPlayer(uuid);
			if (p != null) {
				qm.end(p, id, message); // fires QuestAbandonEvent, which removes the holder
			}
		}
		saveState();
	}

	private void removeHolder(String id, UUID uuid) {
		Set<UUID> set = holders.get(id);
		if (set != null && set.remove(uuid) && set.isEmpty()) {
			holders.remove(id);
		}
	}

	private boolean isOffered(String id) {
		return givers.values().stream().anyMatch(o -> o.ids().contains(id));
	}

	/** Deletes a generated quest once it isn't offered and nobody is doing it. */
	private void maybeDelete(String id) {
		if (isOffered(id) || holders.containsKey(id)) {
			return;
		}
		GeneratedInfo gone = infos.get(id);
		if (gone != null && !gone.actors().isEmpty()) {
			// A little later, so an NPC doesn't vanish while the player is still talking to it.
			leaving.addAll(gone.actors());
			if (si.isEnabled()) {
				Bukkit.getScheduler().runTaskLater(si, () -> gone.actors().forEach(a -> {
					if (leaving.remove(a)) {
						QuestActors.destroy(a);
					}
				}), 600L);
			}
		}
		file(id).delete();
		qr.removeGenerated(id);
		boolean had = infos.remove(id) != null;
		claims.remove(id);
		ended.remove(id);
		if (had) {
			saveState();
		}
	}

	// -- For commands and other parts of the plugin ----

	/** @return Loaded templates by id (read-only). */
	public Map<String, QuestTemplate> getTemplates() {
		return Collections.unmodifiableMap(templates);
	}

	/** @return Where a generated quest came from, or null if it isn't one. */
	public GeneratedInfo getInfo(String questId) {
		return infos.get(questId);
	}

	/** @return Ids of every loaded generated quest. */
	public Collection<String> getIds() {
		return Collections.unmodifiableSet(infos.keySet());
	}

	/** @return How many players (online or not) are doing it. */
	public int holderCount(String questId) {
		return holders.getOrDefault(questId, Set.of()).size();
	}

	/** @return The giver keys currently offering it. */
	public List<String> offeredBy(String questId) {
		return givers.entrySet().stream().filter(e -> e.getValue().ids().contains(questId)).map(Map.Entry::getKey).toList();
	}

	public Claim getClaim(String questId) {
		return claims.get(questId);
	}

	/** @return The message for players if it ended for everyone, else null. */
	public String getEnded(String questId) {
		return ended.get(questId);
	}

	/** @return Why the giver's last offers came out short (empty if they didn't, or none were made yet). */
	public List<String> getLastProblems(String giverKey) {
		return lastProblems.getOrDefault(giverKey, List.of());
	}

	/** @return true if the quest is generated and was given out by this giver. */
	public boolean isFrom(String questId, String giverKey) {
		GeneratedInfo info = infos.get(questId);
		return info != null && info.giver().equals(giverKey);
	}

	/** @return When offers are next replaced (millis). */
	public long nextRefresh() {
		return Instant.ofEpochMilli(lastRefreshTime(System.currentTimeMillis())).atZone(ZoneId.systemDefault()).plusDays(1).toInstant()
				.toEpochMilli();
	}
}
