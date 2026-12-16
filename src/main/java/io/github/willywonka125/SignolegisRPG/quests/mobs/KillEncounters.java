package io.github.willywonka125.SignolegisRPG.quests.mobs;

import io.github.willywonka125.SignolegisRPG.util.Locations;
import org.bukkit.World;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.quests.Objective;
import io.github.willywonka125.SignolegisRPG.quests.Quest;
import io.github.willywonka125.SignolegisRPG.quests.QuestManager;
import io.github.willywonka125.SignolegisRPG.quests.Stage;
import io.github.willywonka125.SignolegisRPG.quests.objectives.KillObjective;
import io.github.willywonka125.SignolegisRPG.quests.progress.ActiveQuest;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * Mobs for KILL objectives that have a spot. When the quest holder comes within the objective's radius, its mobs
 * appear nearby (a few at a time, more as they die, until enough are dead). Only these mobs count for that
 * objective, and a kill counts for the holder whoever lands it.
 * <p>
 * Safety:
 * <ul>
 * <li>They only appear for a holder in survival/adventure, with the spot's chunk loaded, and not while a player
 * who isn't on the quest is close to the spot (it waits until they've moved on).</li>
 * <li>They only target or hurt players on the quest (see {@link MobGuards}).</li>
 * <li>They're pulled back if they stray from the spot, and vanish if the holder dies, logs out, finishes or drops
 * the objective, or stays away too long. They're never saved with the world; crash leftovers are removed.</li>
 * <li>Per-encounter and server-wide caps, a spawn budget, and a cooldown after an encounter ends.</li>
 * </ul>
 */
public class KillEncounters implements Listener {

	private static final long TICK = 20L;
	/** No new mob within this many blocks of an involved player. */
	private static final double SPAWN_GAP = 6;
	/** Players not on the quest this close to the spot hold off spawning. */
	private static final double BYSTANDER_RANGE = 12;

	private final Signolegis si;
	private final MobGuards guards;
	private final Random random = new Random();
	/** "holder uuid|quest id:objective id" -> encounter. */
	private final Map<String, Encounter> encounters = new HashMap<>();
	/** Encounter keys that just ended -> when they may start again (ms). */
	private final Map<String, Long> cooldowns = new HashMap<>();
	/** Holders already told that a bystander is holding things up (so it's said once). */
	private final Map<String, Long> waitingTold = new HashMap<>();
	private BukkitTask task;

	private static final class Encounter {
		final String key;
		final UUID holder;
		final KillObjective obj;
		final Location spot;
		final List<LivingEntity> mobs = new ArrayList<>();
		int spawned;
		long outsideSince = -1;
		long nextSpawn;

		Encounter(String key, UUID holder, KillObjective obj, Location spot) {
			this.key = key;
			this.holder = holder;
			this.obj = obj;
			this.spot = spot;
		}
	}

	public KillEncounters(Signolegis instance, MobGuards guards) {
		si = instance;
		this.guards = guards;
	}

	public void start() {
		task = Bukkit.getScheduler().runTaskTimer(si, this::tick, 40L, TICK);
	}

	/** Removes every encounter mob (plugin disable). */
	public void stop() {
		if (task != null) {
			task.cancel();
		}
		encounters.values().forEach(this::clear);
		encounters.clear();
	}

	/** @return Number of encounters going on right now. */
	public int count() {
		return encounters.size();
	}

	private int maxAlive() {
		return Math.max(1, si.getConfig().getInt("quest_mobs.max_alive", 6));
	}

	private int maxTotal() {
		return Math.max(1, si.getConfig().getInt("quest_mobs.max_total", 80));
	}

	private int leaveTimeout() {
		return Math.max(5, si.getConfig().getInt("quest_mobs.leave_timeout", 30));
	}

	private int totalAlive() {
		int n = 0;
		for (Encounter en : encounters.values()) {
			n += en.mobs.size();
		}
		return n;
	}

	// -- Main loop ----------------------------------

	private void tick() {
		long now = System.currentTimeMillis();
		cooldowns.values().removeIf(t -> t < now);
		waitingTold.values().removeIf(t -> t < now);
		QuestManager qm = si.getQuestManager();
		for (Player p : Bukkit.getOnlinePlayers()) {
			for (ActiveQuest aq : new ArrayList<>(qm.getData(p).getActive().values())) {
				Quest quest = si.getQuestRegister().getQuest(aq.getQuestId());
				Stage stage = quest == null ? null : qm.currentStage(quest, aq);
				if (stage == null) {
					continue;
				}
				for (Map.Entry<String, Objective> e : stage.getObjectives().entrySet()) {
					if (e.getValue() instanceof KillObjective kill && kill.spawns()
							&& qm.getProgress(p, aq, e.getKey(), kill) < kill.getRequired()) {
						maybeStart(p, kill, now);
					}
				}
			}
		}
		for (Iterator<Encounter> it = encounters.values().iterator(); it.hasNext();) {
			Encounter en = it.next();
			String why = update(en, now);
			if (why != null) {
				it.remove();
				end(en, why);
			}
		}
	}

	private void maybeStart(Player p, KillObjective obj, long now) {
		String key = p.getUniqueId() + "|" + obj.getKey();
		if (encounters.containsKey(key) || cooldowns.containsKey(key) || !canFight(p)
				|| !p.getWorld().getName().equals(obj.getWorld())) {
			return;
		}
		double dx = p.getLocation().getX() - obj.getX(), dz = p.getLocation().getZ() - obj.getZ();
		if (dx * dx + dz * dz > (double) obj.getRadius() * obj.getRadius()) {
			return;
		}
		if (!p.getWorld().isChunkLoaded((int) Math.floor(obj.getX()) >> 4, (int) Math.floor(obj.getZ()) >> 4)) {
			return;
		}
		Location spot = obj.spot();
		if (spot == null || Math.abs(p.getLocation().getY() - spot.getY()) > obj.getRadius() + 8) {
			return; // e.g. walking over a cave spot on the surface
		}
		Player bystander = bystanderNear(spot, key);
		if (bystander != null) {
			if (!waitingTold.containsKey(key)) {
				waitingTold.put(key, now + 60_000);
				Chat.send(p, ChatColor.GRAY + "Your enemies are nearby, but they won't appear while " + bystander.getName()
						+ " is around.");
			}
			return;
		}
		if (totalAlive() >= maxTotal()) {
			return;
		}
		Encounter en = new Encounter(key, p.getUniqueId(), obj, spot);
		encounters.put(key, en);
		waitingTold.remove(key);
		int wave = spawnUpTo(en, p);
		if (wave == 0) {
			encounters.remove(key);
			cooldowns.put(key, now + 30_000);
			si.getLogger().warning("Couldn't find room to spawn " + obj.getEntity() + " for " + obj.getKey()
					+ " near " + (int) obj.getX() + ", " + (int) obj.getZ());
			return;
		}
		en.nextSpawn = now + 3000;
		spot.getWorld().playSound(spot, Sound.EVENT_RAID_HORN, 0.6f, 1.4f);
		Chat.send(p, ChatColor.RED + Text.strip(obj.getDescription()) + ChatColor.GRAY
				+ ": they're here. Leaving for " + leaveTimeout() + " seconds sends them away.");
	}

	/** @return null to keep going, or why it's over ("" = quietly). */
	private String update(Encounter en, long now) {
		Player holder = Bukkit.getPlayer(en.holder);
		if (holder == null) {
			return "";
		}
		if (!guards.objectiveOpen(holder, en.obj.getKey())) {
			return ""; // done, dropped, or the stage moved on
		}
		en.mobs.removeIf(m -> !m.isValid());
		boolean near = holder.getWorld().equals(en.spot.getWorld())
				&& holder.getLocation().distanceSquared(en.spot) <= (double) en.obj.getLeash() * en.obj.getLeash();
		if (near) {
			en.outsideSince = -1;
		} else if (en.outsideSince < 0) {
			en.outsideSince = now;
		} else if (now - en.outsideSince > leaveTimeout() * 1000L) {
			return "you left the area";
		}
		// Keep them home.
		for (LivingEntity m : en.mobs) {
			if (!m.getWorld().equals(en.spot.getWorld()) || m.getLocation().distanceSquared(en.spot)
					> (double) en.obj.getLeash() * en.obj.getLeash()) {
				Location back = QuestMobs.safeSpot(en.spot, 0, 4, null, 0, !en.obj.hasY(), random);
				si.getMobLevels().teleport(m, back != null ? back : en.spot); // keeps its label
				if (m instanceof Mob mob) {
					mob.setTarget(null);
				}
			}
		}
		List<Player> fighters = fighters(en);
		target(en, holder, fighters);
		// More as they fall, while the holder is around.
		if (near && canFight(holder) && now >= en.nextSpawn) {
			if (en.spawned >= budget(en)) {
				return en.mobs.isEmpty() ? "they scattered" : null;
			}
			if (spawnUpTo(en, holder) > 0) {
				en.nextSpawn = now + 3000;
			}
		}
		return null;
	}

	/** @return Most mobs this encounter may ever spawn (kills still needed, plus room for mobs lost to falls etc.). */
	private int budget(Encounter en) {
		return en.obj.getRequired() * 2 + 4;
	}

	/** @return How many the holder still has to kill. */
	private int stillNeeded(Encounter en, Player holder) {
		QuestManager qm = si.getQuestManager();
		String questId = en.obj.getKey().substring(0, en.obj.getKey().lastIndexOf(':'));
		String objectiveId = en.obj.getKey().substring(en.obj.getKey().lastIndexOf(':') + 1);
		ActiveQuest aq = qm.getData(holder).getActive(questId);
		return aq == null ? 0 : Math.max(0, en.obj.getRequired() - qm.getProgress(holder, aq, objectiveId, en.obj));
	}

	private static boolean canFight(Player p) {
		return p.isOnline() && !p.isDead() && (p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE);
	}

	/** @return A player not on the quest near the spot (NPCs and spectators don't count), or null. */
	private Player bystanderNear(Location spot, String key) {
		for (Player p : spot.getWorld().getPlayers()) {
			if (MobGuards.isNpc(p) || p.getGameMode() == GameMode.SPECTATOR || p.getGameMode() == GameMode.CREATIVE) {
				continue;
			}
			if (p.getLocation().distanceSquared(spot) <= BYSTANDER_RANGE * BYSTANDER_RANGE && !guards.isInvolved(p, key)) {
				return p;
			}
		}
		return null;
	}

	/** @return Players on the quest within the leash who can fight. */
	private List<Player> fighters(Encounter en) {
		List<Player> out = new ArrayList<>();
		double leash = en.obj.getLeash();
		for (Player p : en.spot.getWorld().getPlayers()) {
			if (canFight(p) && p.getLocation().distanceSquared(en.spot) <= leash * leash && guards.isInvolved(p, en.key)) {
				out.add(p);
			}
		}
		return out;
	}

	/** Idle mobs (or ones after someone who isn't fighting) go for the holder, else the nearest fighter. */
	private void target(Encounter en, Player holder, List<Player> fighters) {
		for (LivingEntity m : en.mobs) {
			if (!(m instanceof Mob mob)) {
				continue;
			}
			if (mob.getTarget() instanceof Player t && fighters.contains(t)) {
				continue;
			}
			Player pick = fighters.contains(holder) ? holder : nearest(m.getLocation(), fighters);
			mob.setTarget(pick);
		}
	}

	private static Player nearest(Location from, List<Player> players) {
		Player best = null;
		double bestD = Double.MAX_VALUE;
		for (Player p : players) {
			double d = p.getLocation().distanceSquared(from);
			if (d < bestD) {
				bestD = d;
				best = p;
			}
		}
		return best;
	}

	// -- Spawning -----------------------------------

	/**
	 * Tops the encounter up to min(kills still needed, max_alive), within the server cap and spawn budget.
	 * @return How many were spawned.
	 */
	private int spawnUpTo(Encounter en, Player holder) {
		int want = Math.min(stillNeeded(en, holder), maxAlive()) - en.mobs.size();
		want = Math.min(want, maxTotal() - totalAlive());
		want = Math.min(want, budget(en) - en.spawned);
		int made = 0;
		for (int i = 0; i < want; i++) {
			Location at = QuestMobs.safeSpot(en.spot, 2, Math.min(12, en.obj.getRadius()), holder.getLocation(), SPAWN_GAP,
					!en.obj.hasY(), random);
			if (at == null) {
				break;
			}
			Entity e;
			try {
				e = at.getWorld().spawnEntity(at, en.obj.getEntity(), false);
			} catch (IllegalArgumentException ex) {
				break;
			}
			if (!(e instanceof LivingEntity le)) {
				e.remove();
				break;
			}
			QuestMobs.prepare(le);
			if (si.getMobLevels().enabled()) {
				si.getMobLevels().applyNatural(le); // the level a mob of its kind would have here
			}
			le.getPersistentDataContainer().set(guards.questMobKey(), PersistentDataType.STRING, en.key);
			at.getWorld().spawnParticle(Particle.LARGE_SMOKE, at.clone().add(0, 1, 0), 12, 0.3, 0.6, 0.3, 0.01);
			en.mobs.add(le);
			en.spawned++;
			made++;
		}
		return made;
	}

	// -- Ending -------------------------------------

	private void clear(Encounter en) {
		for (LivingEntity m : en.mobs) {
			if (m.isValid()) {
				m.getWorld().spawnParticle(Particle.SMOKE, m.getLocation().add(0, 1, 0), 8, 0.2, 0.4, 0.2, 0.01);
				m.remove();
			}
		}
		en.mobs.clear();
	}

	/** @param why "" = quietly. */
	private void end(Encounter en, String why) {
		clear(en);
		cooldowns.put(en.key, System.currentTimeMillis() + ("they scattered".equals(why) ? 60_000 : 10_000));
		Player holder = Bukkit.getPlayer(en.holder);
		if (!why.isEmpty() && holder != null) {
			Chat.send(holder, ChatColor.RED + Text.strip(en.obj.getDescription()) + ": " + why
					+ ". Come back to try again.");
		}
	}

	private void endFor(UUID holder, String why) {
		for (Iterator<Encounter> it = encounters.values().iterator(); it.hasNext();) {
			Encounter en = it.next();
			if (en.holder.equals(holder)) {
				it.remove();
				end(en, why);
			}
		}
	}

	/** The world is unloading: its encounters end and their mobs go. */
	public void endInWorld(World world) {
		for (Iterator<Encounter> it = encounters.values().iterator(); it.hasNext();) {
			Encounter en = it.next();
			if (world.equals(Locations.world(en.spot))) {
				it.remove();
				end(en, "");
			}
		}
	}

	/** A kill counts for the holder, whoever lands it. Drops are normal. */
	@EventHandler(priority = EventPriority.MONITOR)
	public void onDeath(EntityDeathEvent e) {
		String key = e.getEntity().getPersistentDataContainer().get(guards.questMobKey(), PersistentDataType.STRING);
		Encounter en = key == null ? null : encounters.get(key);
		if (en == null || !en.mobs.remove(e.getEntity())) {
			return; // e.g. a vex an encounter evoker summoned: it doesn't count
		}
		Player holder = Bukkit.getPlayer(en.holder);
		if (holder == null || e.getEntity().getKiller() == null) {
			return; // fell, burned... a new one comes instead
		}
		si.getQuestManager().addProgress(holder, KillObjective.class, o -> o.getKey().equals(en.obj.getKey()) ? 1 : 0);
	}

	@EventHandler
	public void onPlayerDeath(PlayerDeathEvent e) {
		endFor(e.getEntity().getUniqueId(), "you died");
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent e) {
		endFor(e.getPlayer().getUniqueId(), "");
	}

	/** Leftovers from a crash (they're normally not saved): removed when their chunk loads. */
	@EventHandler
	public void onEntitiesLoad(EntitiesLoadEvent e) {
		for (Entity en : e.getEntities()) {
			String key = en.getPersistentDataContainer().get(guards.questMobKey(), PersistentDataType.STRING);
			if (key == null) {
				continue;
			}
			Encounter live = encounters.get(key);
			if (live == null || !live.mobs.contains(en)) {
				en.remove();
			}
		}
	}
}
