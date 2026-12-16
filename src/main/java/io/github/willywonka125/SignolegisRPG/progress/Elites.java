package io.github.willywonka125.SignolegisRPG.progress;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.util.Chat;

/**
 * Elite monsters: a few strong mobs, and every dungeon boss, have one special attack. The attack is shown on
 * the ground about a second before it lands, so it can be dodged.
 */
public final class Elites implements Listener {

	enum Ability {
		/** A ring around the monster. Back away. */
		SLAM("Slamming", 4.0, 5),
		/** A circle where the player is standing. Step off it. */
		BLAST("Blasting", 2.5, 6),
		/** A wider circle where the player is standing, which also slows. Run out of it. */
		SNARE("Snaring", 3.5, 3);

		final String label;
		final double radius;
		final double damage;

		Ability(String label, double radius, double damage) {
			this.label = label;
			this.radius = radius;
			this.damage = damage;
		}
	}

	private static final int WARNING_TICKS = 25;
	private static final long COOLDOWN_MS = 7000;

	private final Signolegis si;
	private final NamespacedKey key;
	private final Random random = new Random();
	/** Loaded elites, and when each may attack again. */
	private final Map<UUID, Long> ready = new HashMap<>();

	public Elites(Signolegis instance) {
		si = instance;
		key = new NamespacedKey(instance, "elite");
	}

	private boolean on() {
		return si.getConfig().getBoolean("features.elites", true);
	}

	public void start() {
		Bukkit.getScheduler().runTaskTimer(si, this::tick, 20L, 10L);
	}

	public boolean isElite(Entity e) {
		return e.getPersistentDataContainer().has(key, PersistentDataType.STRING);
	}

	/** Gives the monster a random special attack. */
	public void give(LivingEntity le) {
		if (!on()) {
			return;
		}
		Ability ability = Ability.values()[random.nextInt(Ability.values().length)];
		le.getPersistentDataContainer().set(key, PersistentDataType.STRING, ability.name());
		ready.put(le.getUniqueId(), System.currentTimeMillis() + 3000);
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onSpawn(CreatureSpawnEvent e) {
		if (!on() || e.getSpawnReason() != CreatureSpawnEvent.SpawnReason.NATURAL || !(e.getEntity() instanceof Mob mob)) {
			return;
		}
		if (random.nextDouble() >= si.getConfig().getDouble("elites.chance", 0.06)) {
			return;
		}
		// Next tick, once the mob has its level.
		Bukkit.getScheduler().runTask(si, () -> {
			int level = si.getMobLevels().levelOf(mob);
			if (!mob.isValid() || level < si.getConfig().getInt("elites.min_level", 15)) {
				return;
			}
			boolean despawns = mob.getRemoveWhenFarAway();
			give(mob);
			Ability ability = ability(mob);
			si.getMobLevels().apply(mob, level + 3, null, 2.0, 1.1, true);
			si.getMobLevels().prefixName(mob, ChatColor.LIGHT_PURPLE + "Elite " + ability.label + " ");
			mob.setRemoveWhenFarAway(despawns);
		});
	}

	@EventHandler
	public void onLoad(EntitiesLoadEvent e) {
		for (Entity entity : e.getEntities()) {
			if (isElite(entity)) {
				ready.putIfAbsent(entity.getUniqueId(), 0L);
			}
		}
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onDeath(EntityDeathEvent e) {
		if (!isElite(e.getEntity())) {
			return;
		}
		ready.remove(e.getEntity().getUniqueId());
		Player killer = e.getEntity().getKiller();
		if (killer != null) {
			si.getAccessories().roll(killer, Accessories.Source.ELITE, 0);
		}
	}

	private Ability ability(Entity e) {
		String name = e.getPersistentDataContainer().get(key, PersistentDataType.STRING);
		try {
			return name == null ? null : Ability.valueOf(name.toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException ex) {
			return null;
		}
	}

	private void tick() {
		if (!on()) {
			return;
		}
		long now = System.currentTimeMillis();
		Iterator<Map.Entry<UUID, Long>> it = ready.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, Long> entry = it.next();
			Entity e = Bukkit.getEntity(entry.getKey());
			if (!(e instanceof Mob mob) || !e.isValid()) {
				it.remove(); // unloaded ones come back through onLoad
				continue;
			}
			if (entry.getValue() > now || !(mob.getTarget() instanceof Player target) || !canHit(target, mob.getWorld())
					|| target.getLocation().distanceSquared(mob.getLocation()) > 144 || !mob.hasLineOfSight(target)) {
				continue;
			}
			Ability ability = ability(mob);
			if (ability == null) {
				it.remove();
				continue;
			}
			entry.setValue(now + COOLDOWN_MS);
			telegraph(mob, target, ability);
		}
	}

	private static boolean canHit(Player p, World w) {
		return p.isOnline() && !p.isDead() && p.getWorld().equals(w)
				&& (p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE);
	}

	private void telegraph(Mob mob, Player target, Ability ability) {
		Location spot = (ability == Ability.SLAM ? mob.getLocation() : target.getLocation()).clone();
		World w = mob.getWorld();
		w.playSound(spot, Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 0.6f);
		int[] age = { 0 };
		Bukkit.getScheduler().runTaskTimer(si, task -> {
			if (!mob.isValid() || mob.isDead()) {
				task.cancel(); // killing it first stops the attack
				return;
			}
			if (age[0] < WARNING_TICKS) {
				for (int i = 0; i < 24; i++) {
					double a = Math.PI * 2 * i / 24;
					w.spawnParticle(Particle.FLAME, spot.getX() + Math.cos(a) * ability.radius, spot.getY() + 0.15,
							spot.getZ() + Math.sin(a) * ability.radius, 1, 0, 0, 0, 0);
				}
				age[0] += 5;
				return;
			}
			task.cancel();
			w.spawnParticle(Particle.EXPLOSION, spot.clone().add(0, 0.5, 0), 4, ability.radius / 2, 0.3, ability.radius / 2, 0);
			w.playSound(spot, Sound.ENTITY_GENERIC_EXPLODE, 0.7f, 1.3f);
			for (Player p : w.getPlayers()) {
				Location at = p.getLocation();
				if (!canHit(p, w) || Math.abs(at.getY() - spot.getY()) > 3
						|| Math.hypot(at.getX() - spot.getX(), at.getZ() - spot.getZ()) > ability.radius) {
					continue;
				}
				p.damage(ability.damage, mob);
				if (ability == Ability.SNARE) {
					p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 80, 2));
				} else if (ability == Ability.SLAM) {
					p.setVelocity(p.getVelocity().add(new Vector(0, 0.7, 0)));
				}
			}
		}, 0L, 5L);
		Chat.send(target, ChatColor.GOLD + switch (ability) {
			case SLAM -> "It's about to slam the ground. Back away!";
			case BLAST -> "The ground under you is about to blow. Move!";
			case SNARE -> "Something is closing around your feet. Run!";
		});
	}
}
