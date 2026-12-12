package io.github.willywonka125.SignolegisRPG.combat;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.scheduler.BukkitTask;

import io.github.willywonka125.SignolegisRPG.Signolegis;

/**
 * Particles on levelled mobs (combat.mobs.particles), only near players:
 * <ul>
 * <li>each modifier has its own look: Sluggish drips honey, Swift kicks up dust, Venomous oozes slime, Vampiric
 * trails red mist, Explosive smoulders, Ancient swirls with soul light...;</li>
 * <li>a death burst, bigger for higher levels.</li>
 * </ul>
 */
public class MobEffects implements Listener {

	private static final double RANGE = 24;
	private static final Particle.DustOptions BLOOD = new Particle.DustOptions(Color.fromRGB(150, 0, 20), 1.1f);
	private static final Particle.DustOptions IRON = new Particle.DustOptions(Color.fromRGB(170, 175, 185), 0.9f);

	private final Signolegis si;
	private final MobLevels mobs;
	private final Random random = new Random();
	private BukkitTask task;
	private int tick;

	public MobEffects(Signolegis instance, MobLevels mobs) {
		si = instance;
		this.mobs = mobs;
	}

	private boolean enabled() {
		return si.getConfig().getBoolean("combat.enabled", true) && si.getConfig().getBoolean("combat.mobs.particles", true);
	}

	public void start() {
		task = Bukkit.getScheduler().runTaskTimer(si, this::run, 40L, 5L);
	}

	public void stop() {
		if (task != null) {
			task.cancel();
		}
	}

	private void run() {
		if (!enabled()) {
			return;
		}
		tick++;
		Set<UUID> done = new HashSet<>();
		for (Player p : Bukkit.getOnlinePlayers()) {
			for (Entity e : p.getNearbyEntities(RANGE, RANGE / 2, RANGE)) {
				if (e instanceof LivingEntity le && !le.isDead() && done.add(le.getUniqueId())) {
					MobModifier mod = mobs.modifierOf(le);
					if (mod != null) {
						ambient(le, mod);
					}
				}
			}
		}
	}

	/** One puff of the modifier's look (runs every 5 ticks). */
	private void ambient(LivingEntity le, MobModifier mod) {
		World w = le.getWorld();
		double h = le.getHeight();
		Location feet = le.getLocation().add(0, 0.1, 0);
		Location mid = le.getLocation().add(0, h * 0.55, 0);
		Location head = le.getLocation().add(0, h + 0.15, 0);
		double r = le.getWidth() * 0.5;
		switch (mod) {
			case SLUGGISH -> {
				if (tick % 2 == 0) w.spawnParticle(Particle.FALLING_HONEY, mid, 1, r, h * 0.3, r, 0);
			}
			case FRAIL -> w.spawnParticle(Particle.WHITE_ASH, mid, 3, r, h * 0.4, r, 0);
			case SWIFT -> {
				if (le.getVelocity().lengthSquared() > 0.003) w.spawnParticle(Particle.CLOUD, feet, 2, r * 0.6, 0.05, r * 0.6, 0.01);
			}
			case BRUTAL -> {
				if (tick % 6 == 0) w.spawnParticle(Particle.ANGRY_VILLAGER, head, 1, 0.2, 0.1, 0.2, 0);
			}
			case ARMORED -> {
				if (tick % 2 == 0) w.spawnParticle(Particle.DUST, mid, 2, r, h * 0.35, r, 0, IRON);
				if (tick % 8 == 0) w.spawnParticle(Particle.WAX_ON, mid, 2, r, h * 0.35, r, 0);
			}
			case GIANT -> {
				if (le.getVelocity().lengthSquared() > 0.003 && tick % 2 == 0) w.spawnParticle(Particle.POOF, feet, 2, r, 0.05, r, 0.01);
			}
			case VENOMOUS -> w.spawnParticle(Particle.ITEM_SLIME, mid, 2, r, h * 0.3, r, 0);
			case VAMPIRIC -> w.spawnParticle(Particle.DUST, mid, 3, r, h * 0.4, r, 0, BLOOD);
			case FRENZIED -> {
				w.spawnParticle(Particle.SMALL_FLAME, mid, 1, r, h * 0.3, r, 0.01);
				if (tick % 4 == 0) w.spawnParticle(Particle.CRIMSON_SPORE, head, 3, r, 0.2, r, 0);
			}
			case REGENERATING -> {
				if (tick % 3 == 0) w.spawnParticle(Particle.HAPPY_VILLAGER, mid, 2, r, h * 0.35, r, 0);
			}
			case EXPLOSIVE -> {
				w.spawnParticle(Particle.SMOKE, head, 2, 0.15, 0.05, 0.15, 0.01);
				if (random.nextInt(4) == 0) w.spawnParticle(Particle.ELECTRIC_SPARK, mid, 2, r, h * 0.3, r, 0.05);
			}
			case ANCIENT -> {
				double a = tick * 0.4;
				for (int i = 0; i < 2; i++) {
					double ang = a + i * Math.PI;
					w.spawnParticle(Particle.SOUL_FIRE_FLAME, le.getLocation().add(Math.cos(ang) * (r + 0.4), h * 0.5,
							Math.sin(ang) * (r + 0.4)), 1, 0, 0, 0, 0);
				}
				if (tick % 4 == 0) w.spawnParticle(Particle.ENCHANT, head, 6, r, 0.3, r, 0.5);
			}
		}
	}

	/** A burst on death; higher levels (and modifiers) get a bigger one. */
	@EventHandler(priority = EventPriority.MONITOR)
	public void onDeath(EntityDeathEvent e) {
		LivingEntity le = e.getEntity();
		int level = mobs.levelOf(le);
		if (!enabled() || level <= 0) {
			return;
		}
		World w = le.getWorld();
		Location mid = le.getLocation().add(0, le.getHeight() * 0.5, 0);
		int count = Math.min(40, 6 + level / 2);
		w.spawnParticle(Particle.POOF, mid, count / 2, 0.3, 0.3, 0.3, 0.05);
		if (level >= 20) {
			w.spawnParticle(Particle.SOUL, mid, count / 3, 0.3, 0.4, 0.3, 0.03);
		}
		if (mobs.modifierOf(le) != null) {
			w.spawnParticle(Particle.TOTEM_OF_UNDYING, mid, count, 0.3, 0.4, 0.3, 0.3);
		}
	}
}
