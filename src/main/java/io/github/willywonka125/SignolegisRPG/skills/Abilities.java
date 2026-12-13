package io.github.willywonka125.SignolegisRPG.skills;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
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
		if (e.getHand() != EquipmentSlot.HAND || (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK)) {
			return;
		}
		Player p = e.getPlayer();
		Block clicked = e.getClickedBlock();
		if (clicked != null && clicked.getType().isInteractable() && !p.isSneaking()) {
			return; // opening a chest, a door...
		}
		ItemStack hand = p.getInventory().getItemInMainHand();
		Material m = Tools.type(hand);
		Skill skill = null;
		if (Tools.isPickaxe(m)) {
			skill = Skill.MINING;
		} else if (Tools.isShovel(m)) {
			skill = Skill.EXCAVATION;
		} else if (Tools.isHoe(m)) {
			skill = Skill.HERBALISM;
		} else if (Tools.isAxe(m)) {
			skill = clicked != null && Tag.LOGS.isTagged(clicked.getType()) ? Skill.WOODCUTTING : Skill.AXES;
		} else if (Tools.isRod(m)) {
			skill = Skill.FISHING;
		} else if (Tools.isSword(m)) {
			skill = Skill.SWORDS;
		} else if (Tools.isBow(m)) {
			skill = Skill.ARCHERY;
		} else if (m == Material.FEATHER) {
			skill = Skill.ACROBATICS;
		} else if (Tools.isEmpty(hand) && p.isSneaking()) {
			skill = Skill.UNARMED;
		}
		if (skill != null) {
			use(p, skill);
		}
	}

	/** Uses the skill's ability if it is unlocked, not running and not cooling down. */
	public void use(Player p, Skill skill) {
		if (!skills.activeUnlocked(p, skill)) {
			return; // quiet: players use these tools all the time
		}
		long now = System.currentTimeMillis();
		if (isActive(p, skill)) {
			return;
		}
		Long ready = readyAt.computeIfAbsent(p.getUniqueId(), k -> new EnumMap<>(Skill.class)).get(skill);
		if (ready != null && ready > now) {
			Skills.actionBar(p, ChatColor.GRAY + skill.abilityName() + " is cooling down: " + ((ready - now) / 1000 + 1) + "s");
			return;
		}
		boolean instant = isInstant(skill);
		if (instant) {
			boolean done = skill == Skill.HERBALISM ? gathering.harvestSweep(p) : combat.shockwave(p);
			if (!done) {
				return; // nothing to do (no crops nearby, no mobs): no cooldown
			}
		} else {
			long until = now + Math.round(durationSeconds(p, skill) * 1000);
			activeUntil.computeIfAbsent(p.getUniqueId(), k -> new EnumMap<>(Skill.class)).put(skill, until);
			start(p, skill);
		}
		readyAt.get(p.getUniqueId()).put(skill, now + cooldownMillis());
		p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 0.6f, 1.4f);
		Skills.actionBar(p, skill.color() + "" + ChatColor.BOLD + skill.abilityName() + "!");
	}

	private static boolean isInstant(Skill skill) {
		return skill == Skill.HERBALISM || skill == Skill.UNARMED;
	}

	/** Effects a timed ability applies the moment it starts. */
	private void start(Player p, Skill skill) {
		int ticks = (int) Math.round(durationSeconds(p, skill) * 20);
		double power = power(p, skill);
		if (skill == Skill.ACROBATICS) {
			p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, ticks, power > 0.5 ? 2 : 1, true, false, true));
			p.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, ticks, power > 0.5 ? 2 : 1, true, false, true));
		}
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent e) {
		UUID id = e.getPlayer().getUniqueId();
		activeUntil.remove(id);
		readyAt.remove(id);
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
