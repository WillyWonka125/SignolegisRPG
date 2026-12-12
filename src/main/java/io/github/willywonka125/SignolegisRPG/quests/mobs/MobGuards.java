package io.github.willywonka125.SignolegisRPG.quests.mobs;

import java.util.UUID;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Evoker;
import org.bukkit.entity.EvokerFangs;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Vex;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityCombustByBlockEvent;
import org.bukkit.event.entity.EntityCombustByEntityEvent;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.persistence.PersistentDataType;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.quests.Objective;
import io.github.willywonka125.SignolegisRPG.quests.Quest;
import io.github.willywonka125.SignolegisRPG.quests.QuestManager;
import io.github.willywonka125.SignolegisRPG.quests.Stage;
import io.github.willywonka125.SignolegisRPG.quests.progress.ActiveQuest;

/**
 * Keeps mobs that quests spawn (bosses, their minions, KILL encounter mobs) away from players who have nothing
 * to do with the quest.
 * <p>
 * Each such mob carries an owner key, "holder uuid|quest id:objective id". A player is <b>involved</b> if they're
 * the holder, or have the same quest with that objective open in their current stage. Quest mobs:
 * <ul>
 * <li>only target involved players (never bystanders, pets, villagers or NPCs);</li>
 * <li>can't hurt anyone else, including by arrows, explosions and splash potions;</li>
 * <li>don't hurt each other, don't break blocks when they explode, don't burn in daylight and don't transform.</li>
 * </ul>
 * Anyone may still hit a quest mob (helping is fine); the mob just won't fight back against a bystander.
 */
public class MobGuards implements Listener {

	private final Signolegis si;
	private final NamespacedKey bossKey;
	private final NamespacedKey minionKey;
	private final NamespacedKey questMobKey;

	public MobGuards(Signolegis instance) {
		si = instance;
		// The same keys BossFights tags its bosses and minions with.
		bossKey = new NamespacedKey(instance, "boss");
		minionKey = new NamespacedKey(instance, "boss_minion");
		questMobKey = new NamespacedKey(instance, "quest_mob");
	}

	/** @return The key KILL encounter mobs are tagged with. */
	public NamespacedKey questMobKey() {
		return questMobKey;
	}

	/** @return The entity's owner key if a quest spawned it (boss, minion or encounter mob), else null. */
	public String ownerKey(Entity e) {
		if (e == null) {
			return null;
		}
		var pdc = e.getPersistentDataContainer();
		String k = pdc.get(questMobKey, PersistentDataType.STRING);
		if (k == null) {
			k = pdc.get(bossKey, PersistentDataType.STRING);
		}
		if (k == null) {
			k = pdc.get(minionKey, PersistentDataType.STRING);
		}
		return k;
	}

	/** @return The holder in an owner key, or null if it's malformed. */
	public static UUID holderOf(String ownerKey) {
		int bar = ownerKey.indexOf('|');
		if (bar < 0) {
			return null;
		}
		try {
			return UUID.fromString(ownerKey.substring(0, bar));
		} catch (IllegalArgumentException ex) {
			return null;
		}
	}

	/** @return The "quest id:objective id" part of an owner key. */
	public static String objectiveOf(String ownerKey) {
		return ownerKey.substring(ownerKey.indexOf('|') + 1);
	}

	/** @return true if the player is a Citizens NPC (they're Player entities too). */
	public static boolean isNpc(Entity e) {
		return e.hasMetadata("NPC");
	}

	/**
	 * @param objectiveKey "quest id:objective id".
	 * @return true if the player has that quest, the objective is in their current stage, and it isn't done.
	 */
	public boolean objectiveOpen(Player p, String objectiveKey) {
		if (isNpc(p)) {
			return false;
		}
		int colon = objectiveKey.lastIndexOf(':');
		if (colon < 0) {
			return false;
		}
		String questId = objectiveKey.substring(0, colon);
		String objectiveId = objectiveKey.substring(colon + 1);
		QuestManager qm = si.getQuestManager();
		ActiveQuest aq = qm.getData(p).getActive(questId);
		Quest quest = aq == null ? null : si.getQuestRegister().getQuest(questId);
		Stage stage = quest == null ? null : qm.currentStage(quest, aq);
		Objective obj = stage == null ? null : stage.getObjectives().get(objectiveId);
		return obj != null && qm.getProgress(p, aq, objectiveId, obj) < obj.getRequired();
	}

	/** @return true if quest mobs with this owner key may target and hurt the player. */
	public boolean isInvolved(Player p, String ownerKey) {
		if (p == null || isNpc(p) || !p.isOnline()) {
			return false;
		}
		return p.getUniqueId().equals(holderOf(ownerKey)) || objectiveOpen(p, objectiveOf(ownerKey));
	}

	/** @return The entity behind a hit: a projectile's shooter, evoker fangs' caster, else the damager itself. */
	private static Entity source(Entity damager) {
		if (damager instanceof Projectile pr && pr.getShooter() instanceof Entity s) {
			return s;
		}
		if (damager instanceof EvokerFangs f && f.getOwner() != null) {
			return f.getOwner();
		}
		return damager;
	}

	// -- Guards ------------------------------------

	/** Quest mobs only go after involved players. */
	@EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
	public void onTarget(EntityTargetLivingEntityEvent e) {
		String key = ownerKey(e.getEntity());
		if (key == null || e.getTarget() == null) {
			return;
		}
		if (!(e.getTarget() instanceof Player p) || !isInvolved(p, key)) {
			e.setCancelled(true);
		}
	}

	/** Quest mobs only hurt involved players: not bystanders, their pets, villagers, NPCs or each other. */
	@EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
	public void onDamage(EntityDamageByEntityEvent e) {
		String key = ownerKey(source(e.getDamager()));
		if (key == null) {
			return;
		}
		if (!(e.getEntity() instanceof Player p) || !isInvolved(p, key)) {
			e.setCancelled(true);
		}
	}

	/** A quest mob's splash potion (e.g. a witch's) only affects involved players. */
	@EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
	public void onSplash(PotionSplashEvent e) {
		String key = e.getPotion().getShooter() instanceof Entity s ? ownerKey(s) : null;
		if (key == null) {
			return;
		}
		for (LivingEntity le : e.getAffectedEntities()) {
			if (!(le instanceof Player p) || !isInvolved(p, key)) {
				e.setIntensity(le, 0);
			}
		}
	}

	/** Exploding quest mobs (and their fireballs) don't break blocks; the damage is filtered by onDamage. */
	@EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
	public void onExplode(EntityExplodeEvent e) {
		if (ownerKey(source(e.getEntity())) != null) {
			e.blockList().clear();
		}
	}

	/** Vexes a quest evoker summons belong to the same quest (they get its tag, so the guards apply to them too). */
	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onSummon(CreatureSpawnEvent e) {
		if (!(e.getEntity() instanceof Vex vex) || e.getSpawnReason() != CreatureSpawnEvent.SpawnReason.SPELL) {
			return;
		}
		for (Entity near : vex.getNearbyEntities(6, 6, 6)) {
			if (!(near instanceof Evoker)) {
				continue;
			}
			var pdc = near.getPersistentDataContainer();
			for (NamespacedKey k : new NamespacedKey[] { questMobKey, bossKey, minionKey }) {
				String owner = pdc.get(k, PersistentDataType.STRING);
				if (owner != null) {
					vex.getPersistentDataContainer().set(k == bossKey ? minionKey : k, PersistentDataType.STRING, owner);
					vex.setPersistent(false);
					return;
				}
			}
		}
	}

	/** No burning in daylight. */
	@EventHandler(ignoreCancelled = true)
	public void onCombust(EntityCombustEvent e) {
		if (!(e instanceof EntityCombustByEntityEvent) && !(e instanceof EntityCombustByBlockEvent) && ownerKey(e.getEntity()) != null) {
			e.setCancelled(true);
		}
	}

	/** No zombie-to-drowned, piglin-to-zombified-piglin etc. */
	@EventHandler(ignoreCancelled = true)
	public void onTransform(EntityTransformEvent e) {
		if (ownerKey(e.getEntity()) != null) {
			e.setCancelled(true);
		}
	}
}
