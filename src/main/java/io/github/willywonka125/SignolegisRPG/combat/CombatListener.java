package io.github.willywonka125.SignolegisRPG.combat;

import java.util.Random;

import org.bukkit.ChatColor;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Trident;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityDamageEvent.DamageModifier;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.progression.Gear;
import io.github.willywonka125.SignolegisRPG.progression.Levels;

/**
 * Combat damage with SignolegisRPG stats.
 * <ul>
 * <li>Players hit for their Attack x the attack cooldown (vanilla's charge), x crit (Crit Chance / Crit Damage),
 * x Smite / Bane against the right mobs. Arrows and thrown tridents carry the Attack they were shot with.</li>
 * <li>Levelled mobs hit for their vanilla damage x their level's damage scale.</li>
 * <li>Whoever is hit takes damage x 100 / (100 + Defense). Vanilla armour and Protection don't count (their
 * gear stats do); Resistance, shields and absorption still work.</li>
 * <li>Fire, falls, lava... are scaled by the player's max health / 20 (combat.scale_environment).</li>
 * <li>Killing a levelled mob gives level XP by its level and strength.</li>
 * </ul>
 */
public class CombatListener implements Listener {

	private final Signolegis si;
	private final PlayerStats stats;
	private final MobLevels mobs;
	private final NamespacedKey projectileKey;
	private final NamespacedKey bossKey;
	private final Random random = new Random();
	/** The hit onHit last rolled a crit for (read by the damage popup right after, same event). */
	private EntityDamageEvent lastCrit;
	/** Each player's last damage popup text, so a kill can show it next to the XP. */
	private final java.util.Map<java.util.UUID, String> lastPopup = new java.util.HashMap<>();

	public CombatListener(Signolegis instance, PlayerStats stats, MobLevels mobs) {
		si = instance;
		this.stats = stats;
		this.mobs = mobs;
		projectileKey = new NamespacedKey(instance, "projectile_attack");
		bossKey = new NamespacedKey(instance, "boss");
	}

	private boolean enabled() {
		return si.getConfig().getBoolean("combat.enabled", true);
	}

	// -- Projectiles carry the shooter's Attack --------

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onShoot(EntityShootBowEvent e) {
		if (enabled() && e.getEntity() instanceof Player p && e.getProjectile() instanceof Projectile pr) {
			double attack = stats.total(p, true).get(Stat.ATTACK) * Math.max(0.1, Math.min(1, e.getForce()));
			pr.getPersistentDataContainer().set(projectileKey, PersistentDataType.DOUBLE, attack);
		}
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onThrow(ProjectileLaunchEvent e) {
		if (enabled() && e.getEntity() instanceof Trident t && t.getShooter() instanceof Player p) {
			t.getPersistentDataContainer().set(projectileKey, PersistentDataType.DOUBLE, stats.total(p, true).get(Stat.ATTACK));
		}
	}

	// -- Hits ---------------------------------------

	@EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
	public void onHit(EntityDamageByEntityEvent e) {
		if (!enabled() || io.github.willywonka125.SignolegisRPG.skills.CombatSkills.crediting
				|| !(e.getEntity() instanceof LivingEntity victim) || victim.hasMetadata("NPC")) {
			return; // (ability damage is already worked out)
		}
		Entity damager = e.getDamager();
		if (victim instanceof Player dodger && random.nextDouble() < stats.total(dodger, false).get(Stat.DODGE)) {
			e.setCancelled(true);
			actionBar(dodger, ChatColor.AQUA + "Dodged!");
			return;
		}
		Entity source = damager instanceof Projectile pr && pr.getShooter() instanceof Entity s ? s : damager;
		double damage;
		boolean crit = false;

		if (source instanceof Player attacker) {
			if (damager instanceof Projectile pr) {
				Double stored = pr.getPersistentDataContainer().get(projectileKey, PersistentDataType.DOUBLE);
				if (stored == null) {
					applyDefense(e, victim, e.getDamage()); // snowballs, potions...: vanilla damage, then defense
					return;
				}
				damage = stored * (pr instanceof AbstractArrow a && a.isCritical() ? 1.15 : 1);
			} else {
				StatBlock s = stats.total(attacker, false);
				damage = s.get(Stat.ATTACK) * chargeRatio(attacker, e);
				damage *= Gear.slayerBonus(attacker.getInventory().getItemInMainHand(),
						Tag.ENTITY_TYPES_SENSITIVE_TO_SMITE.isTagged(victim.getType()),
						Tag.ENTITY_TYPES_SENSITIVE_TO_BANE_OF_ARTHROPODS.isTagged(victim.getType()));
			}
			StatBlock s = stats.total(attacker, damager instanceof Projectile);
			if (random.nextDouble() < s.get(Stat.CRIT_CHANCE)) {
				crit = true;
				damage *= 1 + s.get(Stat.CRIT_DAMAGE);
			}
		} else if (source instanceof Tameable pet && pet.getOwner() instanceof Player owner) {
			// Pets grow with their owner, so they stay useful against levelled mobs.
			damage = e.getDamage() * (1 + 0.10 * (si.getLevels().getLevel(owner) - 1));
		} else if (mobs.levelOf(source) > 0) {
			damage = e.getDamage() * mobs.damageScale(source);
			if (victim instanceof Player && source instanceof LivingEntity mob) {
				afterMobHit(mob, victim);
			}
		} else {
			damage = e.getDamage();
		}

		double finalDamage = applyDefense(e, victim, damage);
		if (crit) {
			lastCrit = e;
			victim.getWorld().spawnParticle(Particle.CRIT, victim.getLocation().add(0, victim.getHeight() * 0.7, 0), 18, 0.3, 0.3, 0.3, 0.2);
			victim.getWorld().playSound(victim.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 1f, 1f);
		}
		if (source instanceof Player thief) {
			double steal = stats.total(thief, damager instanceof Projectile).get(Stat.LIFESTEAL);
			if (steal > 0) {
				heal(thief, finalDamage * steal);
			}
		}
		if (source instanceof LivingEntity mob && mobs.modifierOf(mob) == MobModifier.VAMPIRIC) {
			heal(mob, finalDamage * 0.3);
		}
	}

	/** Damage from anything else (fire, falls, lava...) is scaled to the player's bigger health pool. */
	@EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
	public void onOther(EntityDamageEvent e) {
		if (!enabled() || e instanceof EntityDamageByEntityEvent || !(e.getEntity() instanceof Player p)
				|| !si.getConfig().getBoolean("combat.scale_environment", true)) {
			return;
		}
		DamageCause c = e.getCause();
		if (c == DamageCause.VOID || c == DamageCause.KILL || c == DamageCause.WORLD_BORDER || c == DamageCause.SUICIDE) {
			return;
		}
		AttributeInstance hp = p.getAttribute(Attribute.MAX_HEALTH);
		if (hp != null && hp.getValue() > 20) {
			e.setDamage(e.getDamage() * hp.getValue() / 20.0);
		}
	}

	/** @return How charged a melee hit was (vanilla's damage / the player's full weapon damage), 0.05 to 1.5 (4 for maces). */
	private static double chargeRatio(Player p, EntityDamageByEntityEvent e) {
		if (e.getCause() == DamageCause.ENTITY_SWEEP_ATTACK) {
			return 0.35;
		}
		AttributeInstance a = p.getAttribute(Attribute.ATTACK_DAMAGE);
		double full = a != null ? Math.max(0.5, a.getValue()) : 1;
		double max = p.getInventory().getItemInMainHand().getType().name().equals("MACE") ? 4 : 1.5;
		return Math.max(0.05, Math.min(max, e.getDamage() / full));
	}

	/**
	 * Sets the hit to damage x 100 / (100 + victim's Defense), with vanilla armour and Protection taken out.
	 * @return The damage set.
	 */
	@SuppressWarnings("deprecation")
	private double applyDefense(EntityDamageEvent e, LivingEntity victim, double damage) {
		double defense = victim instanceof Player p ? stats.total(p, false).get(Stat.DEFENSE) : mobs.defenseOf(victim);
		double result = Math.max(0, damage * 100 / (100 + Math.max(0, defense)));
		e.setDamage(result);
		for (DamageModifier m : new DamageModifier[] { DamageModifier.ARMOR, DamageModifier.MAGIC }) {
			if (e.isApplicable(m)) {
				e.setDamage(m, 0);
			}
		}
		return result;
	}

	// -- Modifier effects ---------------------------

	private void afterMobHit(LivingEntity mob, LivingEntity victim) {
		MobModifier mod = mobs.modifierOf(mob);
		if (mod == MobModifier.VENOMOUS) {
			victim.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 80, mobs.levelOf(mob) >= 40 ? 1 : 0));
		}
	}

	private static void heal(LivingEntity le, double amount) {
		AttributeInstance hp = le.getAttribute(Attribute.MAX_HEALTH);
		double max = hp != null ? hp.getValue() : le.getHealth();
		le.setHealth(Math.min(max, le.getHealth() + amount));
	}

	// -- Deaths -------------------------------------

	@EventHandler(priority = EventPriority.MONITOR)
	public void onDeath(EntityDeathEvent e) {
		LivingEntity dead = e.getEntity();
		int level = mobs.levelOf(dead);
		if (!enabled() || level <= 0) {
			return;
		}
		if (mobs.modifierOf(dead) == MobModifier.EXPLOSIVE) {
			dead.getWorld().createExplosion(dead.getLocation(), 2.5f, false, false, dead);
		}
		Player killer = dead.getKiller();
		if (killer == null || dead.getPersistentDataContainer().has(bossKey, PersistentDataType.STRING)) {
			return; // bosses split their XP themselves
		}
		long xp = Math.max(1, Math.round(si.getProgression().mobXp(level, mobs.strengthOf(dead)) * mobs.xpFactor(dead)
				* si.getExploitGuards().killFactor(killer, dead.getLocation())));
		long given = si.getLevels().giveXp(killer, xp);
		for (Player friend : si.getParties().sharers(killer, dead.getLocation())) {
			if (!friend.equals(killer)) {
				si.getLevels().giveXp(friend, Math.max(1, xp / 2));
			}
		}
		String hit = lastPopup.remove(killer.getUniqueId());
		actionBar(killer, (hit != null ? hit + ChatColor.DARK_GRAY + "  ☠  " : "") + ChatColor.AQUA + "+" + Levels.format(given) + " XP");
	}

	// -- Damage popup --------------------------------

	/** Shows the damage a player just dealt in their action bar: "⚔ 12.4 CRIT  ❤ 8/20". */
	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onHitShown(EntityDamageByEntityEvent e) {
		Player attacker = e.getDamager() instanceof Player p ? p
				: e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player p ? p : null;
		if (!enabled() || attacker == null || !(e.getEntity() instanceof LivingEntity victim) || victim.hasMetadata("NPC")
				|| !si.getConfig().getBoolean("combat.damage_popup", true)) {
			return;
		}
		double dealt = e.getFinalDamage();
		boolean crit = lastCrit == e;
		lastCrit = null;
		AttributeInstance hp = victim.getAttribute(Attribute.MAX_HEALTH);
		double max = hp != null ? hp.getValue() : victim.getHealth();
		double left = Math.max(0, victim.getHealth() - dealt);
		String text = (crit ? ChatColor.GOLD + "" + ChatColor.BOLD + "⚔ " + num(dealt) + " CRIT" : ChatColor.YELLOW + "⚔ " + num(dealt))
				+ ChatColor.DARK_GRAY + "  " + ChatColor.RED + "❤ " + num(left) + ChatColor.DARK_GRAY + "/" + num(max);
		lastPopup.put(attacker.getUniqueId(), (crit ? ChatColor.GOLD + "⚔ " : ChatColor.YELLOW + "⚔ ") + num(dealt));
		actionBar(attacker, text);
	}

	private static String num(double v) {
		return v >= 100 ? String.valueOf(Math.round(v)) : String.valueOf(Math.round(v * 10) / 10.0).replaceAll("\\.0$", "");
	}

	private static void actionBar(Player p, String text) {
		p.spigot().sendMessage(net.md_5.bungee.api.ChatMessageType.ACTION_BAR, net.md_5.bungee.api.chat.TextComponent.fromLegacyText(text));
	}
}
