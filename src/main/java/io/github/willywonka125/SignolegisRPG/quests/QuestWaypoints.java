package io.github.willywonka125.SignolegisRPG.quests;

import io.github.willywonka125.SignolegisRPG.util.Locations;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceRef;
import io.github.willywonka125.SignolegisRPG.quests.QuestMarkers.GiverState;
import io.github.willywonka125.SignolegisRPG.quests.objectives.DeliverObjective;
import io.github.willywonka125.SignolegisRPG.quests.objectives.EnterObjective;
import io.github.willywonka125.SignolegisRPG.quests.objectives.LocationObjective;
import io.github.willywonka125.SignolegisRPG.quests.objectives.TalkObjective;
import io.github.willywonka125.SignolegisRPG.quests.progress.ActiveQuest;
import io.github.willywonka125.SignolegisRPG.quests.progress.PlayerQuestData;
import io.github.willywonka125.SignolegisRPG.util.QuestNPC;
import io.github.willywonka125.SignolegisRPG.util.WaypointPackets;
import net.citizensnpcs.api.CitizensAPI;
import net.citizensnpcs.api.npc.NPC;

/**
 * Quest waypoints on each player's locator bar (sent with {@link WaypointPackets}, so only they see them):
 * <ul>
 * <li>Yellow: quest givers within giver_range that have a quest the player can start now.</li>
 * <li>Aqua: where to go for the unfinished objectives of the quest shown on the player's screen (tracked):
 * LOCATION spots, ENTER places (for "any town" etc. the nearest one), and TALK / DELIVER NPCs. Any distance,
 * same world only.</li>
 * </ul>
 * Updated twice a second; only changes are sent. config.yml: quests.locator_bar; per player: /quests waypoints.
 * <p>
 * The aqua targets are drawn above other icons: the client draws the bar farthest first and only shows a
 * direction, so a target is sent as a point close to the player on the line to it (see {@link #near}), and
 * moved along as the player does.
 * If Minecraft's code changed (after an update), the feature turns itself off with one console warning.
 */
public class QuestWaypoints implements Listener {

	private static final long PERIOD_TICKS = 10L;
	private static final int GIVER_COLOR = 0xFFD700; // yellow
	private static final int TARGET_COLOR = 0x55FFFF; // aqua
	/** How far to look for the nearest place for "any place" ENTER objectives (blocks). */
	private static final int ANY_PLACE_RADIUS = 3000;
	/** How long the nearest "any place" is remembered before looking again (ms). */
	private static final long ANY_PLACE_CACHE_MS = 5000;

	private record Sent(int x, int y, int z, int rgb) { }
	private record Nearest(PlaceRef place, long at) { }

	private final Signolegis si;
	/** What each player's locator bar has from us, by waypoint id. */
	private final Map<UUID, Map<UUID, Sent>> sent = new HashMap<>();
	/** Where each player's targets really are (what they're shown is the nearer point on the way). */
	private final Map<UUID, Map<UUID, Location>> targets = new HashMap<>();
	/** Nearest place for "any place" ENTER objectives, by player + quest + objective. */
	private final Map<String, Nearest> nearestCache = new HashMap<>();
	private boolean broken = false;

	public QuestWaypoints(Signolegis instance) {
		si = instance;
	}

	public void start() {
		Bukkit.getScheduler().runTaskTimer(si, this::update, PERIOD_TICKS, PERIOD_TICKS);
		Bukkit.getScheduler().runTaskTimer(si, this::follow, 2L, 2L);
	}

	/** Keeps the nearby stand-ins of targets pointing the right way while the player moves. */
	private void follow() {
		if (!enabled()) {
			return;
		}
		for (Map.Entry<UUID, Map<UUID, Location>> mine : targets.entrySet()) {
			Player player = Bukkit.getPlayer(mine.getKey());
			Map<UUID, Sent> had = sent.get(mine.getKey());
			if (player == null || had == null) {
				continue;
			}
			for (Map.Entry<UUID, Location> t : mine.getValue().entrySet()) {
				Sent before = had.get(t.getKey());
				if (before == null || t.getValue().getWorld() != player.getWorld()) {
					continue;
				}
				Sent now = near(player, t.getValue());
				if (!now.equals(before)) {
					safely(() -> WaypointPackets.update(player, t.getKey(), now.x(), now.y(), now.z(), now.rgb()));
					had.put(t.getKey(), now);
				}
			}
		}
	}

	/** @return What to send for a target: a point on the line from the player's eyes to it, or itself if close. */
	private Sent near(Player player, Location target) {
		double range = si.getConfig().getDouble("quests.locator_bar.targets_on_top_distance", 24);
		Location eye = player.getEyeLocation();
		int[] at = standIn(eye.getX(), eye.getY(), eye.getZ(), target.getBlockX(), target.getBlockY(), target.getBlockZ(), range);
		return new Sent(at[0], at[1], at[2], TARGET_COLOR);
	}

	/** @return The block range blocks from the eye towards the target block, or the target if it's not further (or range is 0). */
	static int[] standIn(double eyeX, double eyeY, double eyeZ, int x, int y, int z, double range) {
		double dx = x + 0.5 - eyeX, dy = y + 0.5 - eyeY, dz = z + 0.5 - eyeZ;
		double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (range <= 0 || distance <= range) {
			return new int[] { x, y, z };
		}
		double f = range / distance;
		return new int[] { (int) Math.floor(eyeX + dx * f), (int) Math.floor(eyeY + dy * f), (int) Math.floor(eyeZ + dz * f) };
	}

	private boolean enabled() {
		return !broken && si.getConfig().getBoolean("quests.locator_bar.enabled", true);
	}

	// The client forgets its waypoints on death/world change, and on leaving: start over.
	@EventHandler
	public void onQuit(PlayerQuitEvent e) {
		forget(e.getPlayer());
	}

	@EventHandler
	public void onWorldChange(PlayerChangedWorldEvent e) {
		clear(e.getPlayer());
	}

	@EventHandler
	public void onRespawn(PlayerRespawnEvent e) {
		forget(e.getPlayer());
	}

	private void forget(Player player) {
		sent.remove(player.getUniqueId());
		targets.remove(player.getUniqueId());
		nearestCache.keySet().removeIf(k -> k.startsWith(player.getUniqueId().toString()));
	}

	/** Removes every waypoint we gave the player (e.g. after /quests waypoints off). */
	public void clear(Player player) {
		targets.remove(player.getUniqueId());
		Map<UUID, Sent> mine = sent.remove(player.getUniqueId());
		if (mine == null || broken) {
			return;
		}
		for (UUID id : mine.keySet()) {
			safely(() -> WaypointPackets.remove(player, id));
		}
	}

	private void update() {
		if (!enabled()) {
			for (Player player : Bukkit.getOnlinePlayers()) {
				clear(player);
			}
			return;
		}
		for (Player player : Bukkit.getOnlinePlayers()) {
			Map<UUID, Sent> wanted = new HashMap<>();
			targets.remove(player.getUniqueId());
			if (si.getQuestManager().getData(player).isWaypointsEnabled()) {
				addGivers(player, wanted);
				addTargets(player, wanted);
			}
			apply(player, wanted);
			if (broken) {
				return;
			}
		}
	}

	/** Sends only what changed since last time. */
	private void apply(Player player, Map<UUID, Sent> wanted) {
		Map<UUID, Sent> mine = sent.computeIfAbsent(player.getUniqueId(), k -> new HashMap<>());
		for (Map.Entry<UUID, Sent> e : wanted.entrySet()) {
			Sent now = e.getValue();
			Sent before = mine.get(e.getKey());
			if (before == null) {
				safely(() -> WaypointPackets.add(player, e.getKey(), now.x(), now.y(), now.z(), now.rgb()));
			} else if (!before.equals(now)) {
				safely(() -> WaypointPackets.update(player, e.getKey(), now.x(), now.y(), now.z(), now.rgb()));
			}
			mine.put(e.getKey(), now);
		}
		for (UUID id : mine.keySet().toArray(new UUID[0])) {
			if (!wanted.containsKey(id)) {
				safely(() -> WaypointPackets.remove(player, id));
				mine.remove(id);
			}
		}
	}

	private void addGivers(Player player, Map<UUID, Sent> wanted) {
		double range = si.getConfig().getDouble("quests.locator_bar.giver_range", 300);
		Location here = player.getLocation();
		for (NPC npc : CitizensAPI.getNPCRegistry()) {
			QuestNPC trait = npc.getTraitNullable(QuestNPC.class);
			if (trait == null) {
				continue;
			}
			Location at = npc.isSpawned() && npc.getEntity() != null ? npc.getEntity().getLocation() : npc.getStoredLocation();
			if (at == null || Locations.world(at) != here.getWorld() || at.distanceSquared(here) > range * range) {
				continue;
			}
			if (si.getQuestMarkers().giverState(player, npc, trait) == GiverState.AVAILABLE) {
				wanted.put(id("giver:" + npc.getId()), new Sent(at.getBlockX(), at.getBlockY() + 2, at.getBlockZ(), GIVER_COLOR));
			}
		}
	}

	/** The tracked quest's unfinished objectives in its current stage that have a place to go. */
	private void addTargets(Player player, Map<UUID, Sent> wanted) {
		QuestManager qm = si.getQuestManager();
		PlayerQuestData data = qm.getData(player);
		String questId = data.getTracked();
		ActiveQuest aq = questId == null ? null : data.getActive(questId);
		Quest quest = questId == null ? null : si.getQuestRegister().getQuest(questId);
		if (aq == null || quest == null) {
			return;
		}
		Stage stage = qm.currentStage(quest, aq);
		if (stage == null) {
			return;
		}
		World world = player.getWorld();
		for (Map.Entry<String, Objective> e : stage.getObjectives().entrySet()) {
			Objective obj = e.getValue();
			if (qm.getProgress(player, aq, e.getKey(), obj) >= obj.getRequired()) {
				continue;
			}
			Location target = targetOf(player, questId + "/" + e.getKey(), obj);
			if (target != null && Locations.world(target) == world) {
				UUID id = id("target:" + questId + "/" + e.getKey());
				targets.computeIfAbsent(player.getUniqueId(), k -> new HashMap<>()).put(id, target);
				wanted.put(id, near(player, target));
			}
		}
	}

	/** @return Where to go for this objective, or null if it has no place (e.g. KILL) or can't be found. */
	private Location targetOf(Player player, String key, Objective obj) {
		if (obj instanceof LocationObjective loc) {
			World w = Bukkit.getWorld(loc.getWorld());
			// Without a y, height doesn't matter: use the player's, so the bar shows no up/down arrow.
			double y = loc.getY() != null ? loc.getY() : player.getLocation().getY();
			return w == null ? null : new Location(w, loc.getX(), y, loc.getZ());
		}
		if (obj instanceof io.github.willywonka125.SignolegisRPG.quests.objectives.BossObjective boss) {
			World w = Bukkit.getWorld(boss.getWorld());
			return w == null ? null : new Location(w, boss.getX(), player.getLocation().getY(), boss.getZ());
		}
		if (obj instanceof io.github.willywonka125.SignolegisRPG.quests.objectives.FindObjective find) {
			World w = Bukkit.getWorld(find.getWorld());
			double y = find.getY() != null ? find.getY() : player.getLocation().getY();
			return w == null ? null : new Location(w, find.getX(), y, find.getZ());
		}
		if (obj instanceof TalkObjective talk) {
			return npcLocation(talk.getNpcId());
		}
		if (obj instanceof DeliverObjective deliver) {
			return npcLocation(deliver.getNpcId());
		}
		if (obj instanceof io.github.willywonka125.SignolegisRPG.quests.objectives.PayObjective pay) {
			return npcLocation(pay.getNpcId());
		}
		if (obj instanceof EnterObjective enter) {
			if (enter.getId() != null) {
				World w = Bukkit.getWorld(enter.getWorld());
				return w == null ? null : new Location(w, enter.getX(), player.getLocation().getY(), enter.getZ());
			}
			PlaceRef nearest = nearestPlace(player, key, enter);
			return nearest == null ? null : new Location(player.getWorld(), nearest.x(), player.getLocation().getY(), nearest.z());
		}
		return null;
	}

	private Location npcLocation(int npcId) {
		NPC npc = CitizensAPI.getNPCRegistry().getById(npcId);
		if (npc == null) {
			return null;
		}
		return npc.isSpawned() && npc.getEntity() != null ? npc.getEntity().getLocation() : npc.getStoredLocation();
	}

	/** "Any town / any dungeon..." objectives: the nearest matching place, looked up at most every 5 seconds. */
	private PlaceRef nearestPlace(Player player, String objectiveKey, EnterObjective enter) {
		World world = player.getWorld();
		if (enter.getWorld() != null && !enter.getWorld().equalsIgnoreCase(world.getName())) {
			return null;
		}
		if (!si.getPlaces().isActive(world)) {
			return null;
		}
		String cacheKey = player.getUniqueId() + "|" + objectiveKey;
		long now = System.currentTimeMillis();
		Nearest cached = nearestCache.get(cacheKey);
		if (cached != null && now - cached.at() < ANY_PLACE_CACHE_MS) {
			return cached.place();
		}
		Location here = player.getLocation();
		PlaceRef best = null;
		for (PlaceRef p : si.getPlaces().near(world, enter.getPlace(), here.getBlockX(), here.getBlockZ(), ANY_PLACE_RADIUS)) {
			if (enter.matches(p) && (best == null || p.distance(here.getX(), here.getZ()) < best.distance(here.getX(), here.getZ()))) {
				best = p;
			}
		}
		nearestCache.put(cacheKey, new Nearest(best, now));
		return best;
	}

	/** Same text, same id: a waypoint keeps its id between updates. */
	private static UUID id(String what) {
		return UUID.nameUUIDFromBytes(("signolegis:" + what).getBytes(StandardCharsets.UTF_8));
	}

	/** Runs a WaypointPackets call; if Minecraft's code changed, turns the feature off instead of failing every tick. */
	private void safely(Runnable call) {
		if (broken) {
			return;
		}
		try {
			call.run();
		} catch (LinkageError | RuntimeException ex) {
			broken = true;
			si.getLogger().warning("Locator bar quest waypoints are turned off: this Minecraft version's server code "
					+ "doesn't match util/WaypointPackets (" + ex + "). Everything else works as usual.");
		}
	}
}
