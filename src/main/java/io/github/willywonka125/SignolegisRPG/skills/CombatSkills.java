package io.github.willywonka125.SignolegisRPG.skills;

import java.util.Set;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.GameMode;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Golem;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.combat.Stat;

/**
 * The combat skills: Swords, Axes, Archery, Unarmed and Acrobatics. Their damage bonuses are applied after
 * SignolegisRPG's own combat maths (CombatListener), so they stack on top of Attack, Crit and Defense.
 * XP comes from damage dealt to hostile mobs (skills.combat_xp_per_damage). Friendly mobs give a little when
 * killed (skills.passive_mob_xp).
 */
public class CombatSkills implements Listener {

	private final Signolegis si;
	private final Skills skills;
	private Abilities abilities;
	private final NamespacedKey projectileKey;
	private final NamespacedKey explosiveKey;
	private final NamespacedKey speedKey;
	private final NamespacedKey furyKey;

	private static final Set<String> FARMED = Set.of("BREEDING", "EGG", "DISPENSE_EGG", "SPAWNER", "TRIAL_SPAWNER",
			"SPAWNER_EGG", "BUCKET");
	private final NamespacedKey farmedKey;

	public CombatSkills(Signolegis instance, Skills skills) {
		si = instance;
		this.skills = skills;
		farmedKey = new NamespacedKey(instance, "farmed");
		projectileKey = new NamespacedKey(instance, "projectile_attack"); // same key CombatListener uses
		explosiveKey = new NamespacedKey(instance, "explosive_shot");
		speedKey = new NamespacedKey(instance, "skill_speed");
		furyKey = new NamespacedKey(instance, "skill_fury");
	}

	public void setAbilities(Abilities abilities) {
		this.abilities = abilities;
	}

	private boolean active(Player p, Skill s) {
		return abilities != null && abilities.isActive(p, s);
	}

	private double power(Player p, Skill s) {
		return abilities == null ? 0 : abilities.power(p, s);
	}

	/** true while an ability hurts a mob in the player's name (so the combat maths don't run again on that hit). */
	public static boolean crediting = false;

	/** @return true for mobs an ability may hurt: not villagers, tamed pets, golems or armor stands. */
	private static boolean hurtable(Entity e) {
		return isMob(e) && !(e instanceof org.bukkit.entity.AbstractVillager) && !(e instanceof org.bukkit.entity.ArmorStand)
				&& !(e instanceof org.bukkit.entity.IronGolem) && !(e instanceof org.bukkit.entity.Tameable t && t.isTamed());
	}

	/** Hurts a mob as the player, so a kill counts for them (XP, quests, drops). */
	private static void hurt(LivingEntity mob, double amount, Player p) {
		crediting = true;
		try {
			mob.damage(amount, p);
		} finally {
			crediting = false;
		}
	}

	private static boolean isMob(Entity e) {
		return e instanceof LivingEntity && !(e instanceof Player) && !e.hasMetadata("NPC");
	}

	/** @return The skill a hit by this player with this damager trains, or null. */
	private static Skill skillFor(Player p, Entity damager) {
		if (damager instanceof Projectile) {
			return damager instanceof AbstractArrow ? Skill.ARCHERY : null;
		}
		ItemStack hand = p.getInventory().getItemInMainHand();
		Material m = Tools.type(hand);
		if (Tools.isSword(m)) return Skill.SWORDS;
		if (Tools.isAxe(m)) return Skill.AXES;
		if (Tools.isEmpty(hand)) return Skill.UNARMED;
		return null;
	}

	private static Player playerFor(Entity damager) {
		if (damager instanceof Player p) {
			return p;
		}
		if (damager instanceof Projectile pr && pr.getShooter() instanceof Player p) {
			return p;
		}
		return null;
	}

	/** @return Damage after the mob's Defense (the same formula CombatListener uses). */
	private double afterDefense(LivingEntity mob, double damage) {
		return damage * 100 / (100 + Math.max(0, si.getMobLevels().defenseOf(mob)));
	}

	// -- Hits dealt ---------------------------------

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onHit(EntityDamageByEntityEvent e) {
		if (crediting) {
			return;
		}
		Player p = playerFor(e.getDamager());
		if (p == null || !isMob(e.getEntity())) {
			return;
		}
		LivingEntity victim = (LivingEntity) e.getEntity();
		Skill skill = skillFor(p, e.getDamager());
		if (skill == null) {
			return;
		}
		double mult = 1;
		double critBonus = 0;
		double critDamage = 1 + si.getPlayerStats().total(p, skill == Skill.ARCHERY).get(Stat.CRIT_DAMAGE);
		boolean rare = skills.rareUnlocked(p, skill);
		Location at = victim.getLocation().add(0, victim.getHeight() * 0.6, 0);
		switch (skill) {
		case SWORDS -> {
			mult *= 1 + skills.perk(p, skill, "keen_edge_damage", 0.15) + (active(p, skill) ? 0.10 + 0.20 * power(p, skill) : 0);
			critBonus = skills.perk(p, skill, "keen_edge_crit", 0.10) + (active(p, skill) ? 0.15 + 0.20 * power(p, skill) : 0);
			if (skills.roll(skills.perk(p, skill, "rupture", 0.25))) {
				bleed(victim, si.getPlayerStats().total(p, false).get(Stat.ATTACK) * 0.3, p);
			}
			if (rare && skills.roll(skills.perk(p, skill, "blade_dance", 0.10))) {
				mult *= 1.8;
				victim.getWorld().spawnParticle(Particle.SWEEP_ATTACK, at, 3, 0.4, 0.3, 0.4, 0);
				Skills.actionBar(p, skill.color() + "Blade Dance!");
			}
		}
		case AXES -> {
			double max = victim.getAttribute(Attribute.MAX_HEALTH) != null ? victim.getAttribute(Attribute.MAX_HEALTH).getValue() : victim.getHealth();
			if (victim.getHealth() < max * 0.35) {
				mult *= 1 + skills.perk(p, skill, "executioner", 0.40);
			}
			if (active(p, skill)) {
				mult *= 1.2 + 0.3 * power(p, skill);
			}
			if (skills.roll(skills.perk(p, skill, "cleave", 0.30))) {
				cleave(p, victim, e.getDamage() * 0.5);
			}
			if (rare && skills.roll(skills.perk(p, skill, "skullsplitter", 0.08))) {
				mult *= 2.0;
				victim.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 30, 10, false, true, false));
				victim.getWorld().spawnParticle(Particle.CRIT, at, 25, 0.4, 0.4, 0.4, 0.3);
				Skills.actionBar(p, skill.color() + "Skullsplitter!");
			}
		}
		case ARCHERY -> {
			double d = p.getLocation().distance(victim.getLocation());
			mult *= 1 + skills.perk(p, skill, "steady_aim", 0.5) * (0.3 + 0.7 * Math.min(1.0, d / 30.0));
			critBonus = skills.perk(p, skill, "killshot", 0.15);
		}
		case UNARMED -> {
			mult *= 1 + skills.perk(p, skill, "iron_fists", 1.0);
			if (rare && skills.roll(skills.perk(p, skill, "haymaker", 0.10))) {
				mult *= 1.5;
				Vector away = victim.getLocation().toVector().subtract(p.getLocation().toVector()).setY(0);
				if (away.lengthSquared() > 0) {
					victim.setVelocity(away.normalize().multiply(1.6).setY(0.45));
				}
				victim.getWorld().spawnParticle(Particle.CRIT, at, 20, 0.3, 0.3, 0.3, 0.3);
				Skills.actionBar(p, skill.color() + "Haymaker!");
			}
		}
		default -> { }
		}
		if (critBonus > 0 && skills.roll(critBonus)) {
			mult *= critDamage;
			victim.getWorld().spawnParticle(Particle.CRIT, at, 10, 0.3, 0.3, 0.3, 0.2);
		}
		e.setDamage(e.getDamage() * mult);
	}

	/** Combat XP, from the damage a hit really did. */
	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onHitXp(EntityDamageByEntityEvent e) {
		if (crediting) {
			return;
		}
		Player p = playerFor(e.getDamager());
		if (p == null || !isMob(e.getEntity()) || !hostile(e.getEntity())) {
			return;
		}
		Skill skill = skillFor(p, e.getDamager());
		if (skill == null) {
			return;
		}
		// Real damage only (no overkill), worth more against higher-level mobs than against weak ones.
		LivingEntity victim = (LivingEntity) e.getEntity();
		double real = Math.min(e.getFinalDamage(), Math.max(0, victim.getHealth()));
		int mobLevel = si.getMobLevels().levelOf(victim);
		double factor = Math.max(0.2, Math.min(2.0, mobLevel / (5.0 + skills.getLevel(p, skill) * 0.5)));
		double xp = Math.min(40, real * si.getConfig().getDouble("skills.combat_xp_per_damage", 0.5) * factor);
		if (xp >= 1) {
			skills.addXp(p, skill, xp);
		}
	}

	/** @return true for monsters, and anything given a mob level (a quest's boss can be any kind of mob). */
	private boolean hostile(Entity e) {
		return e instanceof Enemy || si.getMobLevels().levelOf(e) > 0;
	}

	/** Remembers animals from farms (bred, eggs, spawners, buckets), which give no XP. */
	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onFarmSpawn(CreatureSpawnEvent e) {
		if (FARMED.contains(e.getSpawnReason().name())) {
			e.getEntity().getPersistentDataContainer().set(farmedKey, PersistentDataType.BYTE, (byte) 1);
		}
	}

	/** A friendly mob was killed: a little XP for the skill of the weapon that did it. */
	@EventHandler(priority = EventPriority.MONITOR)
	public void onPassiveKill(EntityDeathEvent e) {
		LivingEntity victim = e.getEntity();
		// Never villagers, golems, armor stands, NPCs, pets or named mobs.
		if (!isMob(victim) || hostile(victim) || victim instanceof AbstractVillager || victim instanceof ArmorStand
				|| victim instanceof Golem || victim instanceof Tameable t && t.isTamed() || victim.getCustomName() != null
				|| victim.getPersistentDataContainer().has(farmedKey, PersistentDataType.BYTE)
				|| !(victim.getLastDamageCause() instanceof EntityDamageByEntityEvent hit)) {
			return;
		}
		Player p = playerFor(hit.getDamager());
		Skill skill = p == null || p.getGameMode() == GameMode.CREATIVE ? null : skillFor(p, hit.getDamager());
		double share = si.getConfig().getDouble("skills.passive_mob_xp", 0.2);
		AttributeInstance health = victim.getAttribute(Attribute.MAX_HEALTH);
		if (skill != null && share > 0 && health != null) {
			// What fighting that much health would give, scaled down; at least 1.
			double full = health.getValue() * si.getConfig().getDouble("skills.combat_xp_per_damage", 0.5);
			skills.addXp(p, skill, Math.max(1, Math.min(40, full * share)));
		}
	}

	/** Bleeding: damage once a second for 4 seconds. */
	private void bleed(LivingEntity victim, double perSecond, Player owner) {
		double dmg = Math.max(0.5, perSecond);
		new org.bukkit.scheduler.BukkitRunnable() {
			int left = 4;

			@Override
			public void run() {
				if (left-- <= 0 || victim.isDead() || !victim.isValid()) {
					cancel();
					return;
				}
				if (owner.isOnline()) {
					hurt(victim, dmg, owner);
				} else {
					victim.damage(dmg);
				}
				victim.getWorld().spawnParticle(Particle.CRIT, victim.getLocation().add(0, victim.getHeight() * 0.5, 0), 4, 0.2, 0.2, 0.2, 0);
			}
		}.runTaskTimer(si, 20L, 20L);
	}

	/** Cleave: a second nearby mob takes some of the damage. */
	private void cleave(Player p, LivingEntity first, double damage) {
		for (Entity n : first.getNearbyEntities(3, 2, 3)) {
			if (hurtable(n) && n != first) {
				hurt((LivingEntity) n, afterDefense((LivingEntity) n, damage), p);
				n.getWorld().spawnParticle(Particle.SWEEP_ATTACK, n.getLocation().add(0, 1, 0), 1);
				return;
			}
		}
	}

	// -- Hits taken: Nimble, Glancing Blow, Thick Skin, Berserker Rage ----

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onDamaged(EntityDamageEvent e) {
		if (!(e.getEntity() instanceof Player p)) {
			return;
		}
		DamageCause c = e.getCause();
		if (c == DamageCause.FALL) {
			if (skills.roll(skills.perk(p, Skill.ACROBATICS, "nimble_roll", 0.60))) {
				e.setCancelled(true);
				Skills.actionBar(p, Skill.ACROBATICS.color() + "You rolled out of the fall!");
				skills.addXp(p, Skill.ACROBATICS, Math.max(3, e.getDamage()));
			} else {
				skills.addXp(p, Skill.ACROBATICS, Math.max(1, e.getDamage() * 0.5));
			}
			return;
		}
		if (c != DamageCause.ENTITY_ATTACK && c != DamageCause.ENTITY_SWEEP_ATTACK && c != DamageCause.PROJECTILE) {
			return;
		}
		if (skills.roll(skills.perk(p, Skill.ACROBATICS, "nimble_dodge", 0.25))) {
			e.setCancelled(true);
			p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation().add(0, 1, 0), 8, 0.3, 0.4, 0.3, 0.02);
			Skills.actionBar(p, Skill.ACROBATICS.color() + "Dodged!");
			skills.addXp(p, Skill.ACROBATICS, 5);
			return;
		}
		double factor = 1;
		if (skills.rareUnlocked(p, Skill.ACROBATICS) && skills.roll(skills.perk(p, Skill.ACROBATICS, "glancing_blow", 0.10))) {
			factor *= 0.3;
			Skills.actionBar(p, Skill.ACROBATICS.color() + "Glancing Blow!");
			skills.addXp(p, Skill.ACROBATICS, 5);
		}
		if (Tools.isEmpty(p.getInventory().getItemInMainHand())) {
			factor *= 1 - skills.perk(p, Skill.UNARMED, "thick_skin", 0.20);
		}
		if (active(p, Skill.AXES)) {
			factor *= 0.85 - 0.15 * power(p, Skill.AXES);
		}
		if (factor != 1) {
			e.setDamage(e.getDamage() * factor);
		}
	}

	// -- Archery: Piercing Volley and Explosive Shot -----

	@EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
	public void onShoot(EntityShootBowEvent e) {
		if (!(e.getEntity() instanceof Player p) || !(e.getProjectile() instanceof AbstractArrow orig)) {
			return;
		}
		boolean explosive = active(p, Skill.ARCHERY);
		int extra = 0;
		if (skills.rareUnlocked(p, Skill.ARCHERY) && skills.roll(skills.perk(p, Skill.ARCHERY, "piercing_volley", 0.12))) {
			extra = skills.roll(0.4) ? 2 : 1;
			Skills.actionBar(p, Skill.ARCHERY.color() + "Piercing Volley!");
		}
		if (explosive) {
			orig.getPersistentDataContainer().set(explosiveKey, PersistentDataType.BYTE, (byte) 1);
		}
		skills.addXp(p, Skill.ARCHERY, 1);
		if (extra == 0) {
			return;
		}
		Vector v = orig.getVelocity();
		List<Arrow> arrows = new ArrayList<>();
		for (int i = 0; i < extra; i++) {
			Arrow a = p.getWorld().spawnArrow(orig.getLocation(), v.clone().normalize(), (float) v.length(), 7f);
			a.setShooter(p);
			a.setCritical(orig.isCritical());
			a.setPickupStatus(AbstractArrow.PickupStatus.CREATIVE_ONLY);
			if (explosive) {
				a.getPersistentDataContainer().set(explosiveKey, PersistentDataType.BYTE, (byte) 1);
			}
			arrows.add(a);
		}
		// CombatListener stores the arrow's Attack once this event ends: copy it next tick.
		Bukkit.getScheduler().runTask(si, () -> {
			Double attack = orig.getPersistentDataContainer().get(projectileKey, PersistentDataType.DOUBLE);
			if (attack != null) {
				for (Arrow a : arrows) {
					a.getPersistentDataContainer().set(projectileKey, PersistentDataType.DOUBLE, attack);
				}
			}
		});
	}

	@EventHandler(priority = EventPriority.HIGH)
	public void onArrowLand(ProjectileHitEvent e) {
		Projectile pr = e.getEntity();
		if (!pr.getPersistentDataContainer().has(explosiveKey, PersistentDataType.BYTE)) {
			return;
		}
		Player shooter = pr.getShooter() instanceof Player p ? p : null;
		Double stored = pr.getPersistentDataContainer().get(projectileKey, PersistentDataType.DOUBLE);
		double attack = stored != null ? stored : 5;
		double radius = 2.5 + 2.0 * (shooter == null ? 0 : power(shooter, Skill.ARCHERY));
		Location loc = pr.getLocation();
		for (Entity n : pr.getNearbyEntities(radius, radius, radius)) {
			if (hurtable(n)) {
				hurt((LivingEntity) n, afterDefense((LivingEntity) n, attack * 0.8), shooter);
			}
		}
		loc.getWorld().spawnParticle(Particle.EXPLOSION, loc, 1);
		loc.getWorld().playSound(loc, Sound.ENTITY_GENERIC_EXPLODE, 0.8f, 1.2f);
		pr.remove();
	}

	// -- Unarmed: Shockwave -------------------------

	/** Shockwave: damages and launches nearby mobs. @return false if there were none. */
	boolean shockwave(Player p) {
		double power = power(p, Skill.UNARMED);
		double radius = 3.5 + 3.0 * power;
		double damage = si.getPlayerStats().total(p, false).get(Stat.ATTACK) * (1.0 + 2.0 * power);
		int hit = 0;
		for (Entity n : p.getNearbyEntities(radius, 2, radius)) {
			if (!hurtable(n)) {
				continue;
			}
			LivingEntity mob = (LivingEntity) n;
			hurt(mob, afterDefense(mob, damage), p);
			Vector away = mob.getLocation().toVector().subtract(p.getLocation().toVector()).setY(0);
			if (away.lengthSquared() > 0) {
				mob.setVelocity(away.normalize().multiply(0.6).setY(0.9));
			} else {
				mob.setVelocity(new Vector(0, 0.9, 0));
			}
			hit++;
		}
		if (hit == 0) {
			Skills.actionBar(p, ChatColor.GRAY + "No mobs nearby.");
			return false;
		}
		p.getWorld().spawnParticle(Particle.EXPLOSION, p.getLocation(), 1);
		p.getWorld().playSound(p.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 0.7f, 0.8f);
		skills.addXp(p, Skill.UNARMED, 5 + hit * 3);
		return true;
	}

	// -- Light Feet and Battle Fury (attributes) -----

	/** Once a second: Light Feet's speed and Battle Fury's attack speed. */
	public void tick() {
		for (Player p : Bukkit.getOnlinePlayers()) {
			setModifier(p.getAttribute(Attribute.MOVEMENT_SPEED), speedKey, skills.perk(p, Skill.ACROBATICS, "light_feet", 0.12));
			double fury = active(p, Skill.SWORDS) ? 0.25 + 0.35 * power(p, Skill.SWORDS) : 0;
			setModifier(p.getAttribute(Attribute.ATTACK_SPEED), furyKey, fury);
		}
	}

	private static void setModifier(AttributeInstance attr, NamespacedKey key, double amount) {
		if (attr == null) {
			return;
		}
		AttributeModifier current = null;
		for (AttributeModifier m : attr.getModifiers()) {
			if (key.equals(m.getKey())) {
				current = m;
			}
		}
		if (current != null && Math.abs(current.getAmount() - amount) < 0.0001) {
			return;
		}
		if (current != null) {
			attr.removeModifier(current);
		}
		if (amount > 0) {
			attr.addModifier(new AttributeModifier(key, amount, AttributeModifier.Operation.MULTIPLY_SCALAR_1, EquipmentSlotGroup.ANY));
		}
	}
}
