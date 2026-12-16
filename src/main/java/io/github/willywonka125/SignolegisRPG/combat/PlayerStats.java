package io.github.willywonka125.SignolegisRPG.combat;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.progression.Gear;

/**
 * A player's combat stats: from their level, plus their gear (weapon in the main hand, armour worn), each
 * piece x how well it works at their level. Health and Speed are put on the player every second.
 */
public class PlayerStats {

	private final Signolegis si;
	private final NamespacedKey speedKey;

	public PlayerStats(Signolegis instance) {
		si = instance;
		speedKey = new NamespacedKey(instance, "combat_speed");
	}

	private FileConfiguration config() {
		return si.getConfig();
	}

	public void start() {
		Bukkit.getScheduler().runTaskTimer(si, () -> {
			if (config().getBoolean("combat.enabled", true)) {
				Bukkit.getOnlinePlayers().forEach(this::apply);
			}
		}, 20L, 20L);
	}

	/** @return Max health (HP) from level: base + 2 per health_per_levels levels, up to max_health. */
	public double healthFromLevel(int level) {
		double base = config().getDouble("combat.player.base_health", 20);
		int per = Math.max(1, config().getInt("combat.player.health_per_levels", 3));
		double max = config().getDouble("combat.player.max_health", 40);
		return Math.min(max, base + 2.0 * (level / per));
	}

	/** @return The stats a player has from their level alone. */
	public StatBlock fromLevel(int level) {
		double power = si.getProgression().power(level);
		FileConfiguration c = config();
		return new StatBlock()
				.set(Stat.HEALTH, healthFromLevel(level))
				.set(Stat.ATTACK, c.getDouble("combat.player.base_attack", 1) + c.getDouble("combat.player.attack_per_power", 0.2) * power)
				.set(Stat.DEFENSE, c.getDouble("combat.player.defense_per_power", 0.5) * power)
				.set(Stat.CRIT_CHANCE, c.getDouble("combat.player.crit_chance", 0.05))
				.set(Stat.CRIT_DAMAGE, c.getDouble("combat.player.crit_damage", 0.5));
	}

	/**
	 * @param ranged true = for an arrow or thrown trident (the bow/crossbow/trident's Attack counts); false = melee
	 * (a bow or crossbow in hand adds nothing to melee Attack).
	 * @return The player's total stats right now.
	 */
	public StatBlock total(Player p, boolean ranged) {
		int level = si.getLevels().getLevel(p);
		StatBlock out = fromLevel(level);
		Gear gear = si.getGear();
		PlayerInventory inv = p.getInventory();
		ItemStack hand = inv.getItemInMainHand();
		Gear.Kind k = Gear.kindOf(hand.getType());
		if (k != null && k.hand) {
			StatBlock s = gear.stats(hand);
			if (k.ranged && !ranged) {
				s.set(Stat.ATTACK, 0);
			}
			out.add(s, gear.effectiveness(hand, level));
		}
		java.util.EnumMap<io.github.willywonka125.SignolegisRPG.progression.GearSet, Integer> sets = new java.util.EnumMap<>(io.github.willywonka125.SignolegisRPG.progression.GearSet.class);
		for (ItemStack armor : inv.getArmorContents()) {
			Gear.Kind ak = armor == null ? null : Gear.kindOf(armor.getType());
			if (ak != null && !ak.hand) {
				out.add(gear.stats(armor), gear.effectiveness(armor, level));
				io.github.willywonka125.SignolegisRPG.progression.GearSet set = gear.getSet(armor);
				if (set != null) {
					sets.merge(set, 1, Integer::sum);
				}
			}
		}
		sets.forEach((set, n) -> out.add(set.bonus(n), 1));
		// Collections, accessories and skill perks together, with a ceiling so they can't outgrow levels and gear.
		StatBlock extra = new StatBlock();
		if (si.getCollections() != null) {
			si.getCollections().addBonus(p, extra);
		}
		if (si.getAccessories() != null) {
			si.getAccessories().addBonus(p, extra);
		}
		if (si.getPerks() != null) {
			si.getPerks().addBonus(p, ranged, extra);
		}
		extra.set(Stat.ATTACK, Math.min(config().getDouble("combat.player.max_bonus_attack", 12), extra.get(Stat.ATTACK)));
		extra.set(Stat.DEFENSE, Math.min(config().getDouble("combat.player.max_bonus_defense", 120), extra.get(Stat.DEFENSE)));
		extra.set(Stat.SPEED, Math.min(config().getDouble("combat.player.max_bonus_speed", 0.2), extra.get(Stat.SPEED)));
		out.add(extra, 1);
		// The level part is already capped (max_health); gear Health adds on top, up to a safety limit.
		double limit = config().getDouble("combat.player.max_total_health", 200);
		out.set(Stat.HEALTH, Math.min(limit, out.get(Stat.HEALTH)));
		out.set(Stat.CRIT_CHANCE, Math.min(1, out.get(Stat.CRIT_CHANCE)));
		out.set(Stat.DODGE, Math.min(config().getDouble("combat.player.max_dodge", 0.3), out.get(Stat.DODGE)));
		out.set(Stat.LIFESTEAL, Math.min(config().getDouble("combat.player.max_lifesteal", 0.3), out.get(Stat.LIFESTEAL)));
		return out;
	}

	/** Puts Health (max health) and Speed (movement speed bonus) on the player. */
	public void apply(Player p) {
		StatBlock s = total(p, false);
		AttributeInstance hp = p.getAttribute(Attribute.MAX_HEALTH);
		if (hp != null && Math.abs(hp.getBaseValue() - s.get(Stat.HEALTH)) > 0.01) {
			hp.setBaseValue(s.get(Stat.HEALTH));
			if (p.getHealth() > hp.getValue()) {
				p.setHealth(hp.getValue());
			}
		}
		AttributeInstance speed = p.getAttribute(Attribute.MOVEMENT_SPEED);
		if (speed != null) {
			double want = s.get(Stat.SPEED);
			AttributeModifier current = find(speed);
			if (current == null || Math.abs(current.getAmount() - want) > 0.0001) {
				if (current != null) {
					speed.removeModifier(current);
				}
				if (want != 0) {
					speed.addModifier(new AttributeModifier(speedKey, want, AttributeModifier.Operation.MULTIPLY_SCALAR_1, EquipmentSlotGroup.ANY));
				}
			}
		}
	}

	/** Puts a player back to vanilla health and speed (combat turned off). */
	public void reset(Player p) {
		AttributeInstance hp = p.getAttribute(Attribute.MAX_HEALTH);
		if (hp != null) {
			hp.setBaseValue(20);
		}
		AttributeInstance speed = p.getAttribute(Attribute.MOVEMENT_SPEED);
		AttributeModifier current = speed == null ? null : find(speed);
		if (current != null) {
			speed.removeModifier(current);
		}
	}

	private AttributeModifier find(AttributeInstance a) {
		for (AttributeModifier m : a.getModifiers()) {
			if (speedKey.equals(m.getKey())) {
				return m;
			}
		}
		return null;
	}
}
