package io.github.willywonka125.SignolegisRPG.skills;

import java.util.Locale;

import org.bukkit.ChatColor;

/**
 * The player skills. Each levels up on its own by doing its activity, has passive perks that grow with the
 * skill's level, one rare passive that unlocks at a high level, and one active ability.
 */
public enum Skill {
	MINING("Mining", ChatColor.GRAY, "Frenzy", "Right-click with a pickaxe",
			"Lucky Strike (extra ore drops), Hardened Hands (mine faster), Vein Miner (rare)"),
	WOODCUTTING("Woodcutting", ChatColor.DARK_GREEN, "Timber!", "Sneak + right-click with an axe",
			"Heartwood (extra logs), Sapling Sense (saplings, apples, replanting), Tree Feller (rare)"),
	HERBALISM("Herbalism", ChatColor.GREEN, "Harvest Sweep", "Right-click with a hoe (not at grass or dirt)",
			"Double Harvest (extra crops), Green Thumb (auto-replant), Fertile Touch (rare)"),
	EXCAVATION("Excavation", ChatColor.GOLD, "Spade Storm", "Right-click with a shovel (not at grass or dirt)",
			"Buried Treasure (finds while digging), Sharp Spade (dig faster), Motherlode (rare)"),
	FISHING("Fishing", ChatColor.AQUA, "Feeding Frenzy", "Right-click with a fishing rod",
			"Master Angler (faster bites), Treasure Hunter (treasure), Bountiful Haul (rare)"),
	SWORDS("Swords", ChatColor.RED, "Battle Fury", "Right-click with a sword",
			"Keen Edge (damage, crit), Rupture (bleed), Blade Dance (rare)"),
	AXES("Axes", ChatColor.DARK_RED, "Berserker Rage", "Right-click with an axe (not at a log)",
			"Executioner (more damage to weak mobs), Cleave (hit a second mob), Skullsplitter (rare)"),
	ARCHERY("Archery", ChatColor.YELLOW, "Explosive Shot", "Left-click with a bow or crossbow",
			"Steady Aim (damage by distance), Killshot (crit), Piercing Volley (rare)"),
	UNARMED("Unarmed", ChatColor.LIGHT_PURPLE, "Shockwave", "Sneak + right-click with an empty hand",
			"Iron Fists (punch damage), Thick Skin (take less damage), Haymaker (rare)"),
	ACROBATICS("Acrobatics", ChatColor.DARK_AQUA, "Second Wind", "Right-click with a feather",
			"Nimble (dodge hits, roll out of falls), Light Feet (speed), Glancing Blow (rare)"),
	SMITHING("Smithing", ChatColor.DARK_GRAY, "", "",
			"Fine Craft (new metal gear starts at a higher level), Frugal Smith (save materials upgrading), Masterwork (rare: better rarity)"),
	WOODWORKING("Woodworking", ChatColor.YELLOW, "", "",
			"Fine Craft (new bows and wooden gear start higher), Frugal Smith (save materials upgrading), Masterwork (rare: better rarity)"),
	TAILORING("Tailoring", ChatColor.LIGHT_PURPLE, "", "",
			"Fine Craft (new leather gear starts higher), Frugal Smith (save materials upgrading), Masterwork (rare: better rarity)"),
	ENCHANTING("Enchanting", ChatColor.DARK_PURPLE, "", "",
			"Calm Hands (enchants fail less, curses less often), Thrifty Caster (save lapis and essence), Arcane Surge (rare: free extra level)");

	private final String label;
	private final ChatColor color;
	private final String abilityName;
	private final String trigger;
	private final String perks;

	Skill(String label, ChatColor color, String abilityName, String trigger, String perks) {
		this.label = label;
		this.color = color;
		this.abilityName = abilityName;
		this.trigger = trigger;
		this.perks = perks;
	}

	/** @return true for skills without an active ability (crafting skills and Enchanting). */
	public boolean crafting() { return this == SMITHING || this == WOODWORKING || this == TAILORING || this == ENCHANTING; }

	public String label() { return label; }
	public ChatColor color() { return color; }
	/** @return The active ability's name. */
	public String abilityName() { return abilityName; }
	/** @return How the active ability is used. */
	public String trigger() { return trigger; }
	/** @return A one-line list of the passives. */
	public String perks() { return perks; }

	/** @return The key used in files and config: "mining". */
	public String key() {
		return name().toLowerCase(Locale.ROOT);
	}

	/** @return The skill for a name like "mining", or null. */
	public static Skill parse(String name) {
		try {
			return valueOf(name.trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException e) {
			return null;
		}
	}
}
