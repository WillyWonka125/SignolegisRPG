package io.github.willywonka125.SignolegisRPG.skills;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.util.Chat;

/**
 * Active abilities. Right-click with the skill's tool to use it (see {@link Skill#trigger()}). Timed abilities
 * (Frenzy, Timber!, Spade Storm, Feeding Frenzy, Battle Fury, Berserker Rage, Explosive Shot, Second Wind)
 * last longer the higher the skill; instant ones (Harvest Sweep, Shockwave) hit harder or wider.
 * After use there is a cooldown (skills.cooldown_seconds).
 */
public class Abilities implements Listener {

	private final Signolegis si;
	private final Skills skills;
	private final GatheringSkills gathering;
	private final CombatSkills combat;
	private final Map<UUID, Map<Skill, Long>> activeUntil = new HashMap<>();
	private final Map<UUID, Map<Skill, Long>> readyAt = new HashMap<>();

	public Abilities(Signolegis instance, Skills skills, GatheringSkills gathering, CombatSkills combat) {
		si = instance;
		this.skills = skills;
		this.gathering = gathering;
		this.combat = combat;
	}

	/** @return true if the player's ability for this skill is running right now. */
	public boolean isActive(Player p, Skill skill) {
		Map<Skill, Long> m = activeUntil.get(p.getUniqueId());
		Long until = m == null ? null : m.get(skill);
		return until != null && until > System.currentTimeMillis();
	}

	/** @return Seconds of the timed ability at this level: base + per_level x level. */
	public double durationSeconds(Player p, Skill skill) {
		double base = si.getConfig().getDouble("skills.ability.duration_base", 6);
		double perLevel = si.getConfig().getDouble("skills.ability.duration_per_level", 0.12);
		return base + perLevel * skills.getLevel(p, skill);
	}

	/** @return 0 at level 1 up to 1 at the max level: how strong the ability is. */
	public double power(Player p, Skill skill) {
		return Math.max(0, Math.min(1.0, (skills.getLevel(p, skill) - 1) / (double) (skills.maxLevel() - 1)));
	}

	private long cooldownMillis() {
		return Math.round(1000 * si.getConfig().getDouble("skills.ability.cooldown_seconds", 60));
	}

	/** Stops an ability early (e.g. when the player quits). */
	public void clear(Player p) {
		activeUntil.remove(p.getUniqueId());
	}

	/** Called once a second: tells players when a timed ability ends. */
	public void tick() {
		long now = System.currentTimeMillis();
		startEffects();
		for (Player p : Bukkit.getOnlinePlayers()) {
			Map<Skill, Long> cd = readyAt.get(p.getUniqueId());
			if (cd == null) {
				continue;
			}
			cd.entrySet().removeIf(en -> {
				if (en.getValue() <= now) {
					sparkle(p, en.getKey());
					return true;
				}
				return false;
			});
		}
		for (Player p : Bukkit.getOnlinePlayers()) {
			Map<Skill, Long> m = activeUntil.get(p.getUniqueId());
			if (m == null || m.isEmpty()) {
				continue;
			}
			m.entrySet().removeIf(e -> {
				if (e.getValue() <= now) {
					Skills.actionBar(p, e.getKey().color() + e.getKey().abilityName() + ChatColor.GRAY + " ended.");
					return true;
				}
				return false;
			});
		}
	}

	@EventHandler(priority = EventPriority.HIGH)
	public void onInteract(PlayerInteractEvent e) {
		if (e.getHand() != EquipmentSlot.HAND) {
			return;
		}
		Player p = e.getPlayer();
		ItemStack hand = p.getInventory().getItemInMainHand();
		Material m = Tools.type(hand);
		Action action = e.getAction();
		// Bows: left-click (right-click draws the bow).
		if (action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK) {
			if (Tools.isBow(m)) {
				use(p, Skill.ARCHERY);
			}
			return;
		}
		if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
			return;
		}
		Block clicked = e.getClickedBlock();
		if (clicked != null && clicked.getType().isInteractable() && !p.isSneaking()) {
			return; // opening a chest, a door...
		}
		boolean sneak = p.isSneaking();
		Material target = clicked == null ? Material.AIR : clicked.getType();
		boolean onLog = Tag.LOGS.isTagged(target);
		Skill skill = null;
		if (Tools.isPickaxe(m)) {
			skill = Skill.MINING;
		} else if (Tools.isShovel(m)) {
			// Right-clicking grass or dirt makes a path: only sneak + click uses the ability there.
			if (sneak || !isGround(target)) {
				skill = Skill.EXCAVATION;
			}
		} else if (Tools.isHoe(m)) {
			// Right-clicking grass or dirt tills it.
			if (sneak || !isGround(target)) {
				skill = Skill.HERBALISM;
			}
		} else if (Tools.isAxe(m)) {
			// Right-clicking a log strips it: Timber! needs sneaking, Berserker Rage isn't used on logs.
			if (sneak) {
				skill = Skill.WOODCUTTING;
			} else if (!onLog) {
				skill = Skill.AXES;
			}
		} else if (Tools.isRod(m)) {
			skill = Skill.FISHING;
		} else if (Tools.isSword(m)) {
			skill = Skill.SWORDS;
		} else if (Tools.isEmpty(hand) && p.isSneaking()) {
			skill = Skill.UNARMED;
		}
		if (skill != null) {
			boolean used = use(p, skill);
			if (used && skill == Skill.WOODCUTTING && onLog) {
				e.setUseItemInHand(org.bukkit.event.Event.Result.DENY); // don't strip the log as well
			}
		}
	}

	/** @return true for blocks a shovel makes paths of or a hoe tills. */
	private static boolean isGround(Material m) {
		return m == Material.GRASS_BLOCK || m == Material.DIRT || m == Material.COARSE_DIRT || m == Material.ROOTED_DIRT
				|| m == Material.PODZOL || m == Material.MYCELIUM || m == Material.DIRT_PATH;
	}

	/** @return false for skills with no active ability (Acrobatics). */
	public static boolean hasAbility(Skill skill) {
		return skill != Skill.ACROBATICS;
	}

	/** Uses the skill's ability if it is unlocked, not running and not cooling down. */
	public boolean use(Player p, Skill skill) {
		if (!hasAbility(skill) || !skills.activeUnlocked(p, skill)) {
			return false; // quiet: players use these tools all the time
		}
		long now = System.currentTimeMillis();
		if (isActive(p, skill)) {
			return false;
		}
		Long ready = readyAt.computeIfAbsent(p.getUniqueId(), k -> new EnumMap<>(Skill.class)).get(skill);
		if (ready != null && ready > now) {
			Skills.actionBar(p, ChatColor.GRAY + skill.abilityName() + " is cooling down: " + ((ready - now) / 1000 + 1) + "s");
			return false;
		}
		boolean instant = isInstant(skill);
		if (instant) {
			boolean done = skill == Skill.HERBALISM ? gathering.harvestSweep(p) : combat.shockwave(p);
			if (!done) {
				return false; // nothing to do (no crops nearby, no mobs): no cooldown
			}
		} else {
			long until = now + Math.round(durationSeconds(p, skill) * 1000);
			activeUntil.computeIfAbsent(p.getUniqueId(), k -> new EnumMap<>(Skill.class)).put(skill, until);
			start(p, skill);
		}
		readyAt.get(p.getUniqueId()).put(skill, now + cooldownMillis());
		p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 0.6f, 1.4f);
		burst(p, skill);
		Skills.actionBar(p, skill.color() + "" + ChatColor.BOLD + skill.abilityName() + "!");
		return true;
	}

	private static boolean isInstant(Skill skill) {
		return skill == Skill.HERBALISM || skill == Skill.UNARMED;
	}

	/** Effects a timed ability applies the moment it starts. */
	private void start(Player p, Skill skill) {
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent e) {
		UUID id = e.getPlayer().getUniqueId();
		activeUntil.remove(id);
		readyAt.remove(id);
	}

	// -- Particle effects ---------------------------

	private BukkitRunnable effects;
	private int fxTick = 0;
	private boolean flashWorks = true;

	private static Particle particleFor(Skill s) {
		return switch (s) {
		case MINING -> Particle.CRIT;
		case WOODCUTTING, HERBALISM -> Particle.HAPPY_VILLAGER;
		case EXCAVATION -> Particle.SMOKE;
		case FISHING -> Particle.ENCHANT;
		case SWORDS -> Particle.CRIT;
		case AXES -> Particle.FLAME;
		case ARCHERY -> Particle.FIREWORK;
		case UNARMED -> Particle.CLOUD;
		case ACROBATICS -> Particle.END_ROD;
		default -> Particle.CRIT;
		};
	}

	/** Starts the 4-tick effects loop the first time tick() runs. */
	private void startEffects() {
		if (effects != null) {
			return;
		}
		effects = new BukkitRunnable() {
			@Override
			public void run() {
				fxTick++;
				for (Player p : Bukkit.getOnlinePlayers()) {
					Map<Skill, Long> m = activeUntil.get(p.getUniqueId());
					if (m == null || m.isEmpty()) {
						continue;
					}
					for (Skill s : m.keySet()) {
						if (isActive(p, s)) {
							ambient(p, s);
						}
					}
				}
			}
		};
		effects.runTaskTimer(si, 4L, 4L);
	}

	/** Spins a few particles around the player. */
	private void ring(Player p, Particle particle, double radius, double height, int points, double speed) {
		Location base = p.getLocation();
		double phase = fxTick * speed;
		for (int i = 0; i < points; i++) {
			double a = phase + i * (2 * Math.PI / points);
			p.getWorld().spawnParticle(particle, base.getX() + Math.cos(a) * radius, base.getY() + height, base.getZ() + Math.sin(a) * radius,
					1, 0, 0, 0, 0);
		}
	}

	/** Effects while a timed ability runs. */
	private void ambient(Player p, Skill s) {
		Particle particle = particleFor(s);
		switch (s) {
		case MINING, SWORDS -> {
			ring(p, particle, 0.9, 1.0, 3, 0.5);
			p.getWorld().spawnParticle(Particle.FLAME, p.getLocation().add(0, 0.1, 0), 1, 0.3, 0, 0.3, 0.01);
		}
		case WOODCUTTING, EXCAVATION, FISHING -> {
			ring(p, particle, 1.0, 0.2, 3, 0.4);
			ring(p, particle, 0.7, 1.6, 2, -0.6);
		}
		case AXES -> {
			ring(p, Particle.FLAME, 0.8, 0.9, 3, 0.7);
			p.getWorld().spawnParticle(Particle.ANGRY_VILLAGER, p.getLocation().add(0, 2.2, 0), 1, 0.2, 0, 0.2, 0);
		}
		case ARCHERY, ACROBATICS -> {
			ring(p, particle, 0.8, 1.0, 3, 0.8);
			p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation().add(0, 0.1, 0), 2, 0.25, 0, 0.25, 0.01);
		}
		default -> ring(p, particle, 0.9, 1.0, 3, 0.5);
		}
	}

	/** An expanding ring when an ability goes off. */
	private void burst(Player p, Skill s) {
		Particle particle = particleFor(s);
		Location center = p.getLocation().add(0, 0.15, 0);
		double maxRadius = s == Skill.UNARMED ? 5 : 3.5;
		new BukkitRunnable() {
			int step = 0;

			@Override
			public void run() {
				step++;
				double r = 0.4 + step * (maxRadius / 8.0);
				for (int i = 0; i < 24; i++) {
					double a = i * (2 * Math.PI / 24);
					center.getWorld().spawnParticle(particle, center.getX() + Math.cos(a) * r, center.getY(), center.getZ() + Math.sin(a) * r,
							1, 0, 0.05, 0, 0.02);
				}
				if (step == 1) {
					if (flashWorks) {
						try {
							center.getWorld().spawnParticle(Particle.FLASH, center.clone().add(0, 1, 0), 1);
						} catch (RuntimeException ex) {
							flashWorks = false; // this version wants extra data for the flash: skip it from now on
						}
					}
				}
				if (step >= 8 || !p.isOnline()) {
					cancel();
				}
			}
		}.runTaskTimer(si, 0L, 2L);
	}

	/** A little sparkle when an ability is ready again. */
	private void sparkle(Player p, Skill s) {
		p.getWorld().spawnParticle(Particle.END_ROD, p.getLocation().add(0, 1.0, 0), 14, 0.5, 0.7, 0.5, 0.05);
		p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.5f, 1.6f);
		Skills.actionBar(p, s.color() + s.abilityName() + ChatColor.GREEN + " is ready!");
	}

	/** Shows the ability's cooldown state for /skills: "ready", "running" or "12s". */
	public String status(Player p, Skill skill) {
		if (!skills.activeUnlocked(p, skill)) {
			return ChatColor.DARK_GRAY + "unlocks at level " + skills.activeUnlock();
		}
		if (isActive(p, skill)) {
			return ChatColor.GREEN + "running";
		}
		Map<Skill, Long> m = readyAt.get(p.getUniqueId());
		Long ready = m == null ? null : m.get(skill);
		long now = System.currentTimeMillis();
		return ready != null && ready > now ? ChatColor.YELLOW + "cooldown " + ((ready - now) / 1000 + 1) + "s" : ChatColor.GREEN + "ready";
	}
}
