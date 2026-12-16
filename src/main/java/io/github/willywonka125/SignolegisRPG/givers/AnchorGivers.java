package io.github.willywonka125.SignolegisRPG.givers;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.WorldLoadEvent;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.integration.places.AnchorRef;
import io.github.willywonka125.SignolegisRPG.quests.generated.Giver;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceEnterEvent;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceKind;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceRef;
import io.github.willywonka125.SignolegisRPG.integration.places.Places;
import io.github.willywonka125.SignolegisRPG.util.QuestNPC;
import net.citizensnpcs.api.CitizensAPI;
import net.citizensnpcs.api.event.CitizensEnableEvent;
import net.citizensnpcs.api.npc.NPC;
import net.citizensnpcs.trait.CurrentLocation;
import net.citizensnpcs.trait.LookClose;
import net.citizensnpcs.trait.VillagerProfession;

/**
 * Quest givers at generated places: the first time a player is in a town or countryside site (never a
 * ruin), Citizens NPCs are created at the spots where its townspeople work (swg's NPC anchors, e.g. the
 * inn's "innkeeper"). Each gets a name ("Mara the Innkeeper"), a matching villager profession, and the
 * generated quest pools of its job plus "default".
 * <ul>
 * <li>How many per place: swg.givers.max_per_place by settlement type ("site" for countryside sites).
 * Jobs earlier in job_order come first, different jobs before repeats.</li>
 * <li>Spots only exist once the buildings have generated, and NPCs are only created in loaded chunks, so
 * a place is tried again (at most every 30 s) while players are in it, until it's full.</li>
 * <li>A settlement with no NPC spots after a few minutes gets one giver (the fallback job) at its plaza's
 * quest-giver spot, or its centre.</li>
 * <li>NPCs of a world that was reset (other UID) are removed.</li>
 * </ul>
 * Citizens saves the NPCs (with an {@link AnchorNpc} trait); which places are finished is kept in givers.yml.
 */
public class AnchorGivers implements Listener {

	private static final long SCAN_TICKS = 20L * 10;
	private static final long RETRY_MS = 30_000L;
	/** Tries (one per RETRY_MS with a player present) before a place without NPC spots gets the fallback giver. */
	private static final int FALLBACK_AFTER = 10;
	private static final String FILE = "givers.yml";
	/** Givers made per fill step: more are made a couple of ticks later, so a capitol doesn't spawn them all at once. */
	private static final int PER_STEP = 2;
	private static final long NPC_CACHE_MS = 5_000L;
	private static final long WARM_MS = 120_000L;

	/** What's known about one place. */
	static final class PlaceState {
		final String world;
		final String worldUid;
		int attempts;
		boolean done;
		/** The monarch or lord has been seen to. */
		boolean residents;
		long lastTry;

		PlaceState(String world, String worldUid, int attempts, boolean done) {
			this.world = world;
			this.worldUid = worldUid;
			this.attempts = attempts;
			this.done = done;
		}
	}

	private final Signolegis si;
	private final Logger logger;
	private final File file;
	private final Random random = new Random();
	/** By place key. */
	private final Map<String, PlaceState> states = new LinkedHashMap<>();
	private boolean citizensReady = false;
	private boolean dirty = false;
	/** Auto-givers by place key, rebuilt at most every few seconds (the Citizens registry is walked in full to make it). */
	private Map<String, List<NPC>> npcCache = null;
	private long npcCacheAt = 0;
	/** Places whose map data was read from disk lately (off the main thread), so reading it again is quick. */
	private final Map<String, Long> warmAt = new java.util.HashMap<>();
	private final Set<String> warming = new HashSet<>();

	public AnchorGivers(Signolegis instance) {
		si = instance;
		logger = si.getLogger();
		file = new File(si.getDataFolder(), FILE);
		load();
	}

	// -- Settings -----------------------------------
	// Read without explicit fallbacks where config.yml in the jar has the value: on the first start after a
	// setting is added, it is only in the defaults, and getInt(path, fallback) would return the fallback.

	private ConfigurationSection config() {
		ConfigurationSection s = si.getConfig().getConfigurationSection("swg.givers");
		return s != null ? s : si.getConfig().createSection("swg.givers");
	}

	public boolean isEnabled() {
		return config().getBoolean("enabled", true) && si.getPlaces().isAvailable();
	}

	/** @return How many givers this place gets. */
	int cap(PlaceRef p) {
		String type = p.kind() == PlaceKind.SITE ? "site" : p.type().toLowerCase(Locale.ROOT);
		String path = "max_per_place." + type;
		return Math.max(0, config().contains(path) ? config().getInt(path) : config().getInt("default_max"));
	}

	private boolean excluded(String job) {
		return config().getStringList("excluded_jobs").stream().anyMatch(j -> j.equalsIgnoreCase(job));
	}

	/** @return true for jobs like monarch and lord: always there, but never quest givers (swg.givers.always_present). */
	private boolean resident(String job) {
		return config().getStringList("always_present").stream().anyMatch(j -> j.equalsIgnoreCase(job));
	}

	/**
	 * Spawns the place's monarch or lord, outside its cap, even if its givers are finished.
	 * @param force Try again even if it was done.
	 */
	private void residents(World w, PlaceRef p, String key, PlaceState state, boolean force) {
		if (state.residents && !force) {
			return;
		}
		Set<String> used = new HashSet<>();
		for (NPC npc : npcsOf(key)) {
			used.add(npc.getTraitNullable(AnchorNpc.class).getSpot());
		}
		boolean unloaded = false;
		for (AnchorRef a : si.getPlaces().anchorsOf(w, p.kind(), p.id(), "NPC")) {
			String job = a.hint().trim();
			if (!resident(job) || used.contains(spot(a))) {
				continue;
			}
			if (!w.isChunkLoaded(a.x() >> 4, a.z() >> 4)) {
				unloaded = true;
			} else {
				spawn(w, p, key, job, new Location(w, a.x() + 0.5, a.y(), a.z() + 0.5), spot(a));
			}
		}
		state.residents = !unloaded;
		dirty = true;
	}

	/** @return The job's place in job_order (unlisted jobs after the listed ones). */
	private int priority(String job) {
		List<String> order = config().getStringList("job_order");
		for (int i = 0; i < order.size(); i++) {
			if (order.get(i).equalsIgnoreCase(job)) {
				return i;
			}
		}
		return order.size();
	}

	private String fallbackJob() {
		String job = config().getString("fallback_job");
		return job == null || job.isBlank() ? "elder" : job;
	}

	// -- Places -------------------------------------

	/** @return e.g. "newworld/settlement:123" (dots in world names become _, so it works as a YAML key). */
	public static String placeKey(PlaceRef p) {
		return p.world().replace('.', '_') + "/" + p.key();
	}

	/** @return true if this kind of place gets givers. */
	static boolean hostsGivers(PlaceRef p) {
		return (p.kind() == PlaceKind.SETTLEMENT || p.kind() == PlaceKind.SITE) && !p.ruined();
	}

	// -- Lifecycle ----------------------------------

	/** Starts the timer that fills places players are in. Call once on enable. */
	public void start() {
		if (!isEnabled()) {
			return;
		}
		Bukkit.getScheduler().runTaskTimer(si, this::scan, SCAN_TICKS, SCAN_TICKS);
		// After /reload Citizens is already enabled and won't fire CitizensEnableEvent again.
		Bukkit.getScheduler().runTaskLater(si, () -> {
			if (!citizensReady) {
				onCitizensReady();
			}
		}, 40L);
	}

	@EventHandler
	public void onCitizensEnable(CitizensEnableEvent e) {
		onCitizensReady();
	}

	private void onCitizensReady() {
		citizensReady = true;
		removeResetWorlds();
	}

	@EventHandler
	public void onWorldLoad(WorldLoadEvent e) {
		if (citizensReady) {
			removeResetWorlds();
		}
	}

	@EventHandler
	public void onPlaceEnter(PlaceEnterEvent e) {
		if (isEnabled() && hostsGivers(e.getPlace())) {
			fill(e.getPlayer().getWorld(), e.getPlace(), false);
			linkChests(placeKey(e.getPlace()), false);
		}
	}

	/** Every few seconds: fill the places players are standing in (already inside at startup, retries). */
	private void scan() {
		flush();
		if (!citizensReady || !isEnabled()) {
			return;
		}
		Places places = si.getPlaces();
		Set<String> seen = new HashSet<>();
		for (Player p : Bukkit.getOnlinePlayers()) {
			World w = p.getWorld();
			if (!places.isActive(w)) {
				continue;
			}
			for (PlaceRef place : places.placesAt(p.getLocation())) {
				if (hostsGivers(place) && seen.add(placeKey(place))) {
					fill(w, place, false);
					linkChests(placeKey(place), false);
				}
			}
		}
	}

	// -- Filling a place ----------------------------

	/**
	 * Creates givers at the place's free NPC spots (in loaded chunks) until it has its share.
	 * @param force Try now even if it's finished or was tried a moment ago (admin command).
	 * @return How many givers were created.
	 */
	public int fill(World w, PlaceRef p, boolean force) {
		return fill(w, p, force, false);
	}

	/**
	 * @param all true = ignore the place's cap: a giver at every free NPC spot in loaded chunks
	 * (jobs in swg.givers.exclude still get none). For /sg givers fill max.
	 */
	public int fill(World w, PlaceRef p, boolean force, boolean all) {
		if (!citizensReady || !hostsGivers(p)) {
			return 0;
		}
		String key = placeKey(p);
		PlaceState state = states.computeIfAbsent(key, k -> new PlaceState(w.getName(), w.getUID().toString(), 0, false));
		long now = System.currentTimeMillis();
		if (!force && ((state.done && state.residents) || now - state.lastTry < RETRY_MS)) {
			return 0;
		}
		if (!force && !warm(w, p, key)) {
			return 0; // reading the place's data in the background; the next scan carries on
		}
		state.lastTry = now;
		residents(w, p, key, state, force);
		if (!force && state.done) {
			save();
			return 0;
		}
		state.attempts++;

		List<NPC> existing = new ArrayList<>(npcsOf(key));
		existing.removeIf(npc -> resident(npc.getTraitNullable(AnchorNpc.class).getJob()));
		int need = cap(p) - existing.size();
		int made = 0;
		Set<String> usedSpots = new HashSet<>();
		Set<String> usedJobs = new HashSet<>();
		for (NPC npc : existing) {
			AnchorNpc t = npc.getTraitNullable(AnchorNpc.class);
			usedSpots.add(t.getSpot());
			usedJobs.add(t.getJob().toLowerCase(Locale.ROOT));
		}

		List<AnchorRef> free = new ArrayList<>();
		for (AnchorRef a : si.getPlaces().anchorsOf(w, p.kind(), p.id(), "NPC")) {
			String job = a.hint().trim();
			if (!job.isEmpty() && !excluded(job) && !resident(job) && !usedSpots.contains(spot(a))) {
				free.add(a);
			}
		}
		Collections.shuffle(free, random);
		if (all) {
			need = free.size();
		}
		boolean more = false;
		while (need > 0) {
			if (made >= PER_STEP) {
				more = true;
				break;
			}
			// Best free spot in a loaded chunk: a job not here yet, then by job_order.
			AnchorRef best = free.stream().filter(a -> w.isChunkLoaded(a.x() >> 4, a.z() >> 4))
					.min(Comparator.comparingInt((AnchorRef a) -> usedJobs.contains(a.hint().trim().toLowerCase(Locale.ROOT)) ? 1 : 0)
							.thenComparingInt(a -> priority(a.hint().trim())))
					.orElse(null);
			if (best == null) {
				break;
			}
			free.remove(best);
			String job = best.hint().trim();
			NPC spawned = spawn(w, p, key, job, new Location(w, best.x() + 0.5, best.y(), best.z() + 0.5), spot(best));
			if (spawned != null) {
				linkChests(spawned, false);
				usedJobs.add(job.toLowerCase(Locale.ROOT));
				need--;
				made++;
			}
		}

		if (more) {
			// The rest a couple of ticks later (forced: it isn't a new try).
			Bukkit.getScheduler().runTaskLater(si, () -> fill(w, p, true, all), 2L);
			save();
			return made;
		}
		if (need <= 0) {
			state.done = true;
		} else if (state.attempts >= FALLBACK_AFTER) {
			if (existing.isEmpty() && made == 0 && free.isEmpty()) {
				// No NPC spots at all (e.g. a hamlet): one giver at the plaza, or the centre.
				if (p.kind() != PlaceKind.SETTLEMENT || spawnFallback(w, p, key) != null) {
					state.done = true;
				}
			} else if (free.isEmpty()) {
				state.done = true; // every spot is used; fewer spots than the cap
			}
			// Otherwise free spots are in unloaded chunks: keep trying while players are around.
		}
		save();
		return made;
	}

	private NPC spawnFallback(World w, PlaceRef p, String key) {
		for (AnchorRef a : si.getPlaces().anchorsOf(w, p.kind(), p.id(), "QUEST_GIVER")) {
			if (w.isChunkLoaded(a.x() >> 4, a.z() >> 4)) {
				return spawn(w, p, key, fallbackJob(), new Location(w, a.x() + 0.5, a.y(), a.z() + 0.5), spot(a));
			}
		}
		if (!w.isChunkLoaded(p.x() >> 4, p.z() >> 4)) {
			return null;
		}
		int y = w.getHighestBlockYAt(p.x(), p.z()) + 1;
		return spawn(w, p, key, fallbackJob(), new Location(w, p.x() + 0.5, y, p.z() + 0.5), p.x() + "," + y + "," + p.z());
	}

	private static String spot(AnchorRef a) {
		return a.x() + "," + a.y() + "," + a.z();
	}

	/** @return A villager NPC with this job that isn't in the world yet, for a quest; null if Citizens refused. */
	public NPC createActor(String job, Location at) {
		try {
			NPC npc = CitizensAPI.getNPCRegistry().createNPC(EntityType.VILLAGER, randomName() + " the " + title(job));
			npc.getOrAddTrait(VillagerProfession.class).setProfession(profession(job));
			npc.getOrAddTrait(LookClose.class).lookClose(true);
			npc.getOrAddTrait(CurrentLocation.class).setLocation(at); // so waypoints can lead there before it appears
			npcCache = null;
			return npc;
		} catch (RuntimeException ex) {
			logger.log(Level.WARNING, "Could not create a quest NPC (" + job + ")", ex);
			return null;
		}
	}

	/** Creates and spawns one giver. @return The NPC, or null if Citizens refused. */
	private NPC spawn(World w, PlaceRef p, String key, String job, Location at, String spot) {
		String name = randomName() + " the " + title(job);
		NPC npc;
		try {
			npc = CitizensAPI.getNPCRegistry().createNPC(EntityType.VILLAGER, name);
			npc.getOrAddTrait(VillagerProfession.class).setProfession(profession(job));
			npc.getOrAddTrait(LookClose.class).lookClose(true);
			String jobPool = job.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_");
			List<String> pools = new ArrayList<>(List.of(jobPool));
			if (!pools.contains("default")) {
				pools.add("default");
			}
			if (!resident(job)) {
				npc.getOrAddTrait(QuestNPC.class).setPools(pools);
			}
			npc.getOrAddTrait(AnchorNpc.class).set(key, w.getName(), w.getUID().toString(), job, spot);
			if (resident(job)) {
				npc.getOrAddTrait(AnchorNpc.class).setChestsLinked(true); // a giver chest needs quests to unlock it
			}
			Location safe = safeSpot(at);
			if (safe == null) {
				logger.warning("Quest giver spot at " + p.name() + " (" + at.getBlockX() + " " + at.getBlockY() + " " + at.getBlockZ()
						+ ") has no free space (blocked or no floor); skipped.");
				npc.destroy();
				return null;
			}
			safe.setYaw(random.nextFloat() * 360f);
			// A villager the world generator put on this spot would stand inside the giver.
			for (Entity e : safe.getWorld().getNearbyEntities(safe, 1.5, 2, 1.5, en -> en instanceof Villager && !en.hasMetadata("NPC"))) {
				e.remove();
			}
			npc.spawn(safe);
			npcCache = null;
			at = safe;
		} catch (RuntimeException ex) {
			logger.log(Level.WARNING, "Could not create a quest giver (" + job + ") at " + p.name(), ex);
			return null;
		}
		logger.info((resident(job) ? "NPC " : "Quest giver ") + name + " (#" + npc.getId() + ") created at " + p.name() + " (" + at.getBlockX() + " " + at.getBlockY()
				+ " " + at.getBlockZ() + ").");
		return npc;
	}

	/** @return The spot itself, or the first free one up to 2 blocks above it (feet and head free, floor below); null if none. */
	public static Location safeSpot(Location at) {
		Block b = at.getBlock();
		for (int dy = 0; dy <= 2; dy++) {
			Block feet = b.getRelative(0, dy, 0);
			// A carpet (the throne room's) is fine to stand on.
			if ((feet.isPassable() || Tag.WOOL_CARPETS.isTagged(feet.getType())) && !feet.isLiquid() && feet.getRelative(0, 1, 0).isPassable() && !feet.getRelative(0, 1, 0).isLiquid()
					&& feet.getRelative(0, -1, 0).getType().isSolid()) {
				return new Location(at.getWorld(), feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5);
			}
		}
		return null;
	}

	/** @return true if the place's map data is in memory; if not, starts reading it off the main thread. */
	private boolean warm(World w, PlaceRef p, String key) {
		Long t = warmAt.get(key);
		if (t != null && System.currentTimeMillis() - t < WARM_MS) {
			return true;
		}
		if (warming.add(key)) {
			Bukkit.getScheduler().runTaskAsynchronously(si, () -> {
				try {
					si.getPlaces().anchorsOf(w, p.kind(), p.id(), "NPC"); // loads the place's files; the store is thread-safe
				} catch (RuntimeException ex) {
					logger.log(Level.WARNING, "Could not read the map data of " + p.name(), ex);
				}
				Bukkit.getScheduler().runTask(si, () -> {
					warming.remove(key);
					warmAt.put(key, System.currentTimeMillis());
				});
			});
		}
		return false;
	}

	private String randomName() {
		List<String> names = new java.util.ArrayList<>(config().getStringList("names"));
		names.removeIf(n -> n.equalsIgnoreCase("Wren") || n.equalsIgnoreCase("Maud")); // story characters
		return names.isEmpty() ? "Someone" : names.get(random.nextInt(names.size()));
	}

	/** @return "gate guard" -> "Gate Guard". */
	static String title(String job) {
		StringBuilder b = new StringBuilder();
		for (String word : job.trim().split("[ _]+")) {
			if (!word.isEmpty()) {
				b.append(b.length() > 0 ? " " : "").append(Character.toUpperCase(word.charAt(0))).append(word.substring(1).toLowerCase(Locale.ROOT));
			}
		}
		return b.toString();
	}

	private Villager.Profession profession(String job) {
		String path = "professions." + job.toLowerCase(Locale.ROOT);
		String name = config().contains(path) ? config().getString(path) : "none";
		Villager.Profession prof = Registry.VILLAGER_PROFESSION.get(NamespacedKey.minecraft(name.toLowerCase(Locale.ROOT)));
		if (prof == null) {
			logger.warning("swg.givers.professions: unknown villager profession '" + name + "' for " + job + "; using none.");
			return Villager.Profession.NONE;
		}
		return prof;
	}

	// -- Chests -------------------------------------

	/** @return true if givers get the chests of their building (config swg.givers.chests). */
	private boolean chestsEnabled() {
		return config().getBoolean("chests", true);
	}

	/**
	 * Links the chests of each of a place's givers (see {@link #linkChests(NPC, boolean)}).
	 * @return How many chests were registered.
	 */
	public int linkChests(String placeKey, boolean force) {
		int n = 0;
		for (NPC npc : npcsOf(placeKey)) {
			n += linkChests(npc, force);
		}
		return n;
	}

	/**
	 * Registers the loot chests of the building the giver works in as its chest (AccessMode GIVER): each player
	 * gets their own copy, which opens once they've done the giver's current quests. Givers without a building
	 * (plaza, fallback) have none. Done once per giver, when the chests' chunks are loaded.
	 * @param force Look again even if it was done (e.g. after the chests were unregistered).
	 * @return How many chests were registered.
	 */
	public int linkChests(NPC npc, boolean force) {
		AnchorNpc t = npc.getTraitNullable(AnchorNpc.class);
		if (t == null || !chestsEnabled() || (t.isChestsLinked() && !force)) {
			return 0;
		}
		World w = Bukkit.getWorld(t.getWorld());
		String[] xyz = t.getSpot().split(",");
		if (w == null || xyz.length != 3) {
			return 0;
		}
		int x, y, z;
		try {
			x = Integer.parseInt(xyz[0]);
			y = Integer.parseInt(xyz[1]);
			z = Integer.parseInt(xyz[2]);
		} catch (NumberFormatException ex) {
			t.setChestsLinked(true);
			return 0;
		}
		if (!w.isChunkLoaded(x >> 4, z >> 4)) {
			return 0;
		}
		AnchorRef anchor = si.getPlaces().anchorsNear(new Location(w, x, y, z), 2, "NPC").stream()
				.filter(a -> a.x() == x && a.y() == y && a.z() == z).findFirst().orElse(null);
		if (anchor == null || anchor.poiId() == 0) {
			t.setChestsLinked(true); // a plaza or fallback giver: no building, no chest
			return 0;
		}
		List<Location> chests = si.getPlaces().buildingChests(w, anchor.poiId());
		if (chests.stream().anyMatch(c -> !w.isChunkLoaded(c.getBlockX() >> 4, c.getBlockZ() >> 4))) {
			return 0; // try again when they're loaded
		}
		int n = 0;
		for (Location c : chests) {
			if (si.getChestRegister().registerGiverChest(c.getBlock(), npc.getName() + "'s chest", Giver.npcKey(npc.getId()))) {
				n++;
			}
		}
		t.setChestsLinked(true);
		if (n > 0) {
			logger.info("Linked " + n + " chest(s) to quest giver " + npc.getName() + " (#" + npc.getId() + ").");
		}
		return n;
	}

	// -- NPCs ---------------------------------------

	/** @return The auto-givers of a place that still exist. */
	public List<NPC> npcsOf(String placeKey) {
		long now = System.currentTimeMillis();
		if (npcCache == null || now - npcCacheAt > NPC_CACHE_MS) {
			npcCache = allNpcs();
			npcCacheAt = now;
		}
		List<NPC> cached = npcCache.get(placeKey);
		return cached == null ? new ArrayList<>() : new ArrayList<>(cached);
	}

	/** @return Every auto-giver, by place key. */
	public Map<String, List<NPC>> allNpcs() {
		Map<String, List<NPC>> out = new LinkedHashMap<>();
		for (NPC npc : CitizensAPI.getNPCRegistry()) {
			AnchorNpc t = npc.getTraitNullable(AnchorNpc.class);
			if (t != null) {
				out.computeIfAbsent(t.getPlace(), k -> new ArrayList<>()).add(npc);
			}
		}
		return out;
	}

	/**
	 * Removes a place's auto-givers.
	 * @param again true = the place gets new givers on the next visit; false = it stays without.
	 * @return How many were removed.
	 */
	public int clear(PlaceRef p, boolean again) {
		String key = placeKey(p);
		List<NPC> npcs = npcsOf(key);
		npcs.forEach(npc -> si.getChestRegister().deleteGiverChests(Giver.npcKey(npc.getId())));
		npcs.forEach(NPC::destroy);
		npcCache = null;
		if (again) {
			states.remove(key);
		} else {
			World w = Bukkit.getWorld(p.world());
			PlaceState state = states.computeIfAbsent(key, k -> new PlaceState(p.world(), w != null ? w.getUID().toString() : "", 0, true));
			state.done = true;
			state.residents = true; // removed on purpose: don't bring the monarch or lord back either
		}
		save();
		return npcs.size();
	}

	/** Forgets the places of a world that is being deleted (the caller removes their NPCs). */
	public void forgetWorld(String world) {
		if (states.values().removeIf(state -> state.world.equalsIgnoreCase(world))) {
			save();
		}
	}

	/** @return What's known about a place (null if nobody has been there yet). */
	PlaceState state(PlaceRef p) {
		return states.get(placeKey(p));
	}

	/** Removes auto-givers (and place records) of worlds that were reset: same name, other UID. */
	private void removeResetWorlds() {
		int removed = 0;
		for (NPC npc : new ArrayList<NPC>(toList(CitizensAPI.getNPCRegistry()))) {
			AnchorNpc t = npc.getTraitNullable(AnchorNpc.class);
			if (t == null) {
				continue;
			}
			World w = Bukkit.getWorld(t.getWorld());
			if (w != null && !w.getUID().toString().equals(t.getWorldUid())) {
				si.getChestRegister().deleteGiverChests(Giver.npcKey(npc.getId()));
				npc.destroy();
				npcCache = null;
				removed++;
			}
		}
		boolean changed = states.values().removeIf(state -> {
			World w = Bukkit.getWorld(state.world);
			return w != null && !w.getUID().toString().equals(state.worldUid);
		});
		if (removed > 0) {
			logger.info("Removed " + removed + " quest giver(s) of reset world(s).");
		}
		if (changed || removed > 0) {
			save();
		}
	}

	private static List<NPC> toList(Iterable<NPC> npcs) {
		List<NPC> out = new ArrayList<>();
		npcs.forEach(out::add);
		return out;
	}

	// -- File ---------------------------------------

	private void load() {
		states.clear();
		if (!file.exists()) {
			return;
		}
		ConfigurationSection places = YamlConfiguration.loadConfiguration(file).getConfigurationSection("places");
		if (places == null) {
			return;
		}
		for (String key : places.getKeys(false)) {
			ConfigurationSection s = places.getConfigurationSection(key);
			if (s != null && key.contains("/")) {
				PlaceState state = new PlaceState(s.getString("world", key.substring(0, key.indexOf('/'))), s.getString("world_uid", ""),
						s.getInt("attempts"), s.getBoolean("done"));
				state.residents = s.getBoolean("residents");
				states.put(key, state);
			}
		}
	}

	/** Marks givers.yml as changed; it is written by the next scan (every 10 s) or on shutdown. */
	private void save() {
		dirty = true;
	}

	/** Writes givers.yml if something changed. */
	public void flush() {
		if (!dirty) {
			return;
		}
		dirty = false;
		write();
	}

	private void write() {
		YamlConfiguration yml = new YamlConfiguration();
		yml.options().setHeader(List.of("Places that got quest givers (world/kind:id). Managed by the plugin.",
				"Remove a place's entry (server stopped) or use /sg givers reset to let it get new givers."));
		for (Map.Entry<String, PlaceState> e : states.entrySet()) {
			ConfigurationSection s = yml.createSection("places." + e.getKey());
			s.set("world", e.getValue().world);
			s.set("world_uid", e.getValue().worldUid);
			s.set("attempts", e.getValue().attempts);
			s.set("done", e.getValue().done);
			s.set("residents", e.getValue().residents);
		}
		try {
			yml.save(file);
		} catch (IOException ex) {
			logger.log(Level.SEVERE, "Could not save " + FILE, ex);
		}
	}
}
