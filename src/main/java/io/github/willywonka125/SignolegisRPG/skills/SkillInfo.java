package io.github.willywonka125.SignolegisRPG.skills;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import io.github.willywonka125.SignolegisRPG.Signolegis;

/**
 * The lines /skills &lt;skill&gt; shows: each passive, the rare passive and the ability on its own line, with its
 * effect at the player's level. The default numbers here must match the ones the perks use in the listeners.
 */
public class SkillInfo {

	private static final String[] ROMAN = { "I", "II", "III", "IV", "V", "VI", "VII" };

	private final Signolegis si;
	private final Skills skills;
	private final Abilities abilities;

	public SkillInfo(Signolegis instance, Skills skills, Abilities abilities) {
		si = instance;
		this.skills = skills;
		this.abilities = abilities;
	}

	/** @return The lines for this skill at this player's level. */
	public List<String> lines(Player p, Skill s) {
		int level = skills.getLevel(p, s);
		double pow = abilities.power(p, s);
		List<String> out = new ArrayList<>();
		switch (s) {
		case MINING -> {
			out.add(passive("Lucky Strike", "chance of extra ore drops", chance(p, s, "lucky_strike", 0.40)));
			out.add(passive("Hardened Hands", "mine faster", haste(level)));
			out.add(rare(p, s, "Vein Miner", "chance to mine the whole vein (" + (6 + level / 8) + " blocks max)", chance(p, s, "vein_miner", 0.08)));
		}
		case WOODCUTTING -> {
			out.add(passive("Heartwood", "chance of extra logs", chance(p, s, "heartwood", 0.35)));
			out.add(passive("Sapling Sense", "leaves drop saplings/apples; replant chance " + pct(current(p, s, "replant", 0.5)),
					chance(p, s, "sapling_sense", 0.12)));
			out.add(rare(p, s, "Tree Feller", "chance to fell the whole tree", chance(p, s, "tree_feller", 0.08)));
		}
		case HERBALISM -> {
			out.add(passive("Double Harvest", "chance of extra crops", chance(p, s, "double_harvest", 0.50)));
			out.add(passive("Green Thumb", "chance a harvested crop replants itself", chance(p, s, "green_thumb", 0.95)));
			out.add(rare(p, s, "Fertile Touch", "chance nearby crops ripen instantly", chance(p, s, "fertile_touch", 0.10)));
		}
		case EXCAVATION -> {
			out.add(passive("Buried Treasure", "chance to find items while digging", chance(p, s, "buried_treasure", 0.12)));
			out.add(passive("Sharp Spade", "dig faster", haste(level)));
			out.add(rare(p, s, "Motherlode", "chance a find is a jackpot (3-5 items)", chance(p, s, "motherlode", 0.15)));
		}
		case FISHING -> {
			out.add(passive("Master Angler", "fish bite faster", chance(p, s, "master_angler", 0.5)));
			out.add(passive("Treasure Hunter", "chance to reel in treasure", chance(p, s, "treasure_hunter", 0.25)));
			out.add(rare(p, s, "Bountiful Haul", "chance a catch is tripled", chance(p, s, "bountiful_haul", 0.08)));
		}
		case SWORDS -> {
			out.add(passive("Keen Edge", "sword damage, plus crit chance " + pct(current(p, s, "keen_edge_crit", 0.10)),
					chance(p, s, "keen_edge_damage", 0.15), true));
			out.add(passive("Rupture", "chance a hit makes the mob bleed", chance(p, s, "rupture", 0.25)));
			out.add(rare(p, s, "Blade Dance", "chance a hit lands as a double strike (x1.8)", chance(p, s, "blade_dance", 0.10)));
		}
		case AXES -> {
			out.add(passive("Executioner", "damage to mobs below 35% health", chance(p, s, "executioner", 0.40), true));
			out.add(passive("Cleave", "chance a hit also hits a second mob", chance(p, s, "cleave", 0.30)));
			out.add(rare(p, s, "Skullsplitter", "chance for a x2 hit that stuns", chance(p, s, "skullsplitter", 0.08)));
		}
		case ARCHERY -> {
			double steady = current(p, s, "steady_aim", 0.5);
			out.add(passive("Steady Aim", "arrow damage up close; " + pct(steady) + " at 30+ blocks",
					new Value(steady * 0.3, skills.perk(s, "steady_aim", 100, 0.5, 100) * 0.3, false, null), true));
			out.add(passive("Killshot", "extra crit chance with arrows", chance(p, s, "killshot", 0.15)));
			out.add(rare(p, s, "Piercing Volley", "chance to fire 1-2 extra arrows", chance(p, s, "piercing_volley", 0.12)));
		}
		case UNARMED -> {
			out.add(passive("Iron Fists", "punch damage", chance(p, s, "iron_fists", 1.0), true));
			out.add(passive("Thick Skin", "less damage taken while unarmed", chance(p, s, "thick_skin", 0.20)));
			out.add(rare(p, s, "Haymaker", "chance for a x1.5 hit with big knockback", chance(p, s, "haymaker", 0.10)));
		}
		case SMITHING, WOODWORKING, TAILORING -> {
			out.add(ChatColor.YELLOW + "Fine Craft" + ChatColor.GRAY + " - new gear starts at level " + ChatColor.WHITE
					+ CraftingSkills.startLevel(level, 1000));
			out.add(passive("Frugal Smith", "chance an upgrade at a smithing table costs no materials", chance(p, s, "frugal", 0.30)));
			out.add(rare(p, s, "Masterwork", "chance new gear is crafted a rarity tier luckier", chance(p, s, "masterwork", 0.25)));
		}
		case ENCHANTING -> {
			out.add(passive("Calm Hands", "less chance an enchant fails or curses (reduction)", chance(p, s, "calm_hands", 0.60)));
			out.add(passive("Thrifty Caster", "chance an enchant costs no lapis or essence", chance(p, s, "thrifty", 0.30)));
			out.add(rare(p, s, "Arcane Surge", "chance a successful enchant gives one extra level", chance(p, s, "arcane_surge", 0.15)));
		}
		case ACROBATICS -> {
			out.add(passive("Nimble", "chance to dodge a hit; roll out of a fall " + pct(current(p, s, "nimble_roll", 0.60)),
					chance(p, s, "nimble_dodge", 0.25)));
			out.add(passive("Light Feet", "move faster", chance(p, s, "light_feet", 0.12), true));
			out.add(rare(p, s, "Glancing Blow", "chance a hit does only 30% damage", chance(p, s, "glancing_blow", 0.10)));
		}
		}
		if (!s.crafting() && Abilities.hasAbility(s)) {
			out.add(ability(p, s, level, pow));
		}
		return out;
	}

	// -- Formatting ---------------------------------

	/** A value now and at level 100 (config overrides apply). */
	private record Value(double now, double max, boolean haste, String hasteText) { }

	private Value chance(Player p, Skill s, String key, double def) {
		return new Value(current(p, s, key, def), skills.perk(s, key, 100, def, 100), false, null);
	}

	private double current(Player p, Skill s, String key, double def) {
		return skills.perk(p, s, key, def);
	}

	private Value haste(int level) {
		String text = level >= 80 ? "Haste III" : level >= 50 ? "Haste II" : level >= 20 ? "Haste I" : "none yet (Haste I at level 20)";
		return new Value(0, 0, true, text);
	}

	private static String pct(double v) {
		double r = Math.round(v * 1000) / 10.0;
		return (r == Math.rint(r) ? String.valueOf((long) r) : String.valueOf(r)) + "%";
	}

	private String passive(String name, String what, Value v) {
		return passive(name, what, v, false);
	}

	/** @param bonus true for "+12%" (a bonus), false for "12%" (a chance). */
	private String passive(String name, String what, Value v, boolean bonus) {
		String value = v.haste() ? ChatColor.WHITE + v.hasteText()
				: ChatColor.WHITE + (bonus ? "+" : "") + pct(v.now()) + ChatColor.DARK_GRAY + " (max " + (bonus ? "+" : "") + pct(v.max()) + ")";
		return ChatColor.YELLOW + name + ChatColor.GRAY + " - " + what + ": " + value;
	}

	private String rare(Player p, Skill s, String name, String what, Value v) {
		if (!skills.rareUnlocked(p, s)) {
			return ChatColor.DARK_GRAY + "[Rare] " + name + " - " + what + " (unlocks at level " + skills.rareUnlock()
					+ ", up to " + pct(v.max()) + ")";
		}
		return ChatColor.LIGHT_PURPLE + "[Rare] " + ChatColor.YELLOW + name + ChatColor.GRAY + " - " + what + ": " + ChatColor.WHITE
				+ pct(v.now()) + ChatColor.DARK_GRAY + " (max " + pct(v.max()) + ")";
	}

	private String ability(Player p, Skill s, int level, double pow) {
		String head = ChatColor.GOLD + "Ability: " + s.color() + s.abilityName() + ChatColor.GRAY + " (" + s.trigger() + ") ";
		if (!skills.activeUnlocked(p, s)) {
			return ChatColor.DARK_GRAY + "Ability: " + s.abilityName() + " (unlocks at level " + skills.activeUnlock() + ")";
		}
		double secs = Math.round(abilities.durationSeconds(p, s) * 10) / 10.0;
		String time = secs + "s";
		String cooldown = Math.round(si.getConfig().getDouble("skills.ability.cooldown_seconds", 60)) + "s cooldown";
		String effect = switch (s) {
		case MINING -> "Haste " + ROMAN[pow >= 0.5 ? 4 : 3] + " and +25% Lucky Strike for " + time;
		case WOODCUTTING -> "every log you chop fells the whole tree, for " + time;
		case HERBALISM -> "harvests and replants ripe crops within " + (2 + level / 25) + " blocks";
		case EXCAVATION -> "Haste " + ROMAN[pow >= 0.5 ? 5 : 4] + " and +12% Buried Treasure for " + time;
		case FISHING -> "near-instant bites and +20% treasure for " + time;
		case SWORDS -> "+" + Math.round(10 + 20 * pow) + "% damage, +" + Math.round(15 + 20 * pow) + "% crit chance, +"
				+ Math.round(25 + 35 * pow) + "% attack speed for " + time;
		case AXES -> "+" + Math.round(20 + 30 * pow) + "% damage and " + Math.round(15 + 15 * pow) + "% less damage taken for " + time;
		case ARCHERY -> "arrows explode (radius " + (Math.round((2.5 + 2 * pow) * 10) / 10.0) + ") for " + time;
		case UNARMED -> "slam: damages and launches mobs within " + (Math.round((3.5 + 3 * pow) * 10) / 10.0) + " blocks (x" + (Math.round((1 + 2 * pow) * 10) / 10.0) + " Attack)";
		case ACROBATICS -> "Speed and Jump Boost " + ROMAN[pow > 0.5 ? 2 : 1] + " for " + time;
		case SMITHING, WOODWORKING, TAILORING, ENCHANTING -> "";
		};
		return head + ChatColor.WHITE + effect + ChatColor.DARK_GRAY + " (" + cooldown + ") " + abilities.status(p, s);
	}
}
