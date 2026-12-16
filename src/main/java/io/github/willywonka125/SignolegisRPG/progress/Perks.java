package io.github.willywonka125.SignolegisRPG.progress;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.combat.Stat;
import io.github.willywonka125.SignolegisRPG.combat.StatBlock;
import io.github.willywonka125.SignolegisRPG.core.PlayerStore;
import io.github.willywonka125.SignolegisRPG.core.Rewards;
import io.github.willywonka125.SignolegisRPG.quests.rewards.MoneyReward;
import io.github.willywonka125.SignolegisRPG.skills.Skill;

import io.github.willywonka125.SignolegisRPG.util.Chat;

/**
 * Skill perk choices. At levels 25, 50, 75 and 100 in a skill the player picks one of two perks. Fighting
 * skills choose between two stats, which count while using that weapon. Other skills choose between faster
 * progress in the skill and a permanent stat.
 */
public final class Perks implements Listener {

	static final int[] LEVELS = { 25, 50, 75, 100 };

	/** One of the two options. A null stat means "XP in this skill", with amount as the extra fraction. */
	record Option(Stat stat, double amount) { }

	private static final Option[][] FIGHTING = {
			{ new Option(Stat.ATTACK, 2), new Option(Stat.HEALTH, 2) },
			{ new Option(Stat.CRIT_CHANCE, 0.03), new Option(Stat.DEFENSE, 15) },
			{ new Option(Stat.CRIT_DAMAGE, 0.10), new Option(Stat.LIFESTEAL, 0.02) },
			{ new Option(Stat.SPEED, 0.04), new Option(Stat.DODGE, 0.03) } };

	private static final Option[][] WORKING = {
			{ new Option(null, 0.05), new Option(Stat.HEALTH, 1) },
			{ new Option(null, 0.10), new Option(Stat.DEFENSE, 10) },
			{ new Option(null, 0.15), new Option(Stat.ATTACK, 1.5) },
			{ new Option(null, 0.20), new Option(Stat.SPEED, 0.03) } };

	static boolean fighting(Skill s) {
		return switch (s) {
			case SWORDS, AXES, ARCHERY, UNARMED, ACROBATICS -> true;
			default -> false;
		};
	}

	static Option option(Skill skill, int step, int choice) {
		return (fighting(skill) ? FIGHTING : WORKING)[step][choice];
	}

	private final Signolegis si;
	/** Each player's choices: "SWORDS.25" -> 0 or 1. Read on every hit, so kept in memory while they're online. */
	private final Map<UUID, Map<String, Integer>> chosen = new HashMap<>();

	public Perks(Signolegis instance) {
		si = instance;
	}

	public boolean on() {
		return si.getConfig().getBoolean("features.skill_perks", true) && si.getPlayerStore() != null && si.getSkills() != null;
	}

	private Map<String, Integer> choices(UUID id) {
		return chosen.computeIfAbsent(id, k -> {
			Map<String, Integer> out = new HashMap<>();
			String saved = si.getPlayerStore().get(PlayerStore.PERKS, k);
			if (saved != null) {
				YamlConfiguration yml = new YamlConfiguration();
				try {
					yml.loadFromString(saved);
				} catch (InvalidConfigurationException ex) {
					si.getLogger().severe("Could not read skill perks for " + k + ": " + ex.getMessage());
				}
				for (String path : yml.getKeys(true)) {
					if (yml.isInt(path)) {
						out.put(path, yml.getInt(path));
					}
				}
			}
			return out;
		});
	}

	private void save(UUID id) {
		YamlConfiguration yml = new YamlConfiguration();
		choices(id).forEach(yml::set);
		si.getPlayerStore().save(PlayerStore.PERKS, id, yml.saveToString());
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent e) {
		chosen.remove(e.getPlayer().getUniqueId());
	}

	/** @return Whether a fighting skill's perks count right now, for what the player is holding. */
	private static boolean using(Skill skill, ItemStack hand, boolean ranged) {
		return switch (skill) {
			case SWORDS -> !ranged && hand.getType().name().endsWith("_SWORD");
			case AXES -> !ranged && hand.getType().name().endsWith("_AXE");
			case UNARMED -> !ranged && hand.getType().isAir();
			case ARCHERY -> hand.getType() == Material.BOW || hand.getType() == Material.CROSSBOW;
			default -> true;
		};
	}

	public void addBonus(Player player, boolean ranged, StatBlock stats) {
		if (!on()) {
			return;
		}
		ItemStack hand = player.getInventory().getItemInMainHand();
		choices(player.getUniqueId()).forEach((path, choice) -> {
			int dot = path.indexOf('.');
			Skill skill = Skill.parse(path.substring(0, dot));
			int step = stepOf(Integer.parseInt(path.substring(dot + 1)));
			if (skill == null || step < 0 || (fighting(skill) && !using(skill, hand, ranged))) {
				return;
			}
			Option o = option(skill, step, choice);
			if (o.stat() != null) {
				stats.add(o.stat(), o.amount());
			}
		});
	}

	/** @return What XP in this skill is multiplied by for this player. */
	public double xpFactor(Player player, Skill skill) {
		if (!on() || fighting(skill)) {
			return 1;
		}
		double factor = 1;
		Map<String, Integer> mine = choices(player.getUniqueId());
		for (int step = 0; step < LEVELS.length; step++) {
			Integer choice = mine.get(skill.name() + "." + LEVELS[step]);
			if (choice != null && option(skill, step, choice).stat() == null) {
				factor += option(skill, step, choice).amount();
			}
		}
		return factor;
	}

	static int stepOf(int level) {
		for (int i = 0; i < LEVELS.length; i++) {
			if (LEVELS[i] == level) {
				return i;
			}
		}
		return -1;
	}

	private static String describe(Skill skill, Option o) {
		if (o.stat() == null) {
			return ChatColor.AQUA + "+" + Math.round(o.amount() * 100) + "% " + skill.label() + " XP";
		}
		return o.stat().color() + "+" + o.stat().format(o.amount()) + " " + o.stat().label();
	}

	private static Material icon(Skill s) {
		return switch (s) {
			case MINING -> Material.IRON_PICKAXE;
			case WOODCUTTING -> Material.IRON_AXE;
			case HERBALISM -> Material.WHEAT;
			case EXCAVATION -> Material.IRON_SHOVEL;
			case FISHING -> Material.FISHING_ROD;
			case SWORDS -> Material.IRON_SWORD;
			case AXES -> Material.STONE_AXE;
			case ARCHERY -> Material.BOW;
			case UNARMED -> Material.LEATHER;
			case ACROBATICS -> Material.FEATHER;
			case SMITHING -> Material.ANVIL;
			case WOODWORKING -> Material.CRAFTING_TABLE;
			case TAILORING -> Material.LEATHER_CHESTPLATE;
			case ENCHANTING -> Material.ENCHANTING_TABLE;
		};
	}

	/** The list of skills, with how many choices are waiting in each. */
	public void open(Player player) {
		Panel panel = new Panel(si, player, "Skill perks");
		int[] slots = { 10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25 };
		Map<String, Integer> mine = choices(player.getUniqueId());
		Skill[] all = Skill.values();
		for (int i = 0; i < all.length && i < slots.length; i++) {
			Skill s = all[i];
			int level = si.getSkills().getLevel(player, s);
			int waiting = 0;
			for (int at : LEVELS) {
				if (level >= at && !mine.containsKey(s.name() + "." + at)) {
					waiting++;
				}
			}
			panel.button(slots[i], icon(s), s.color() + s.label() + ChatColor.WHITE + " " + level, List.of(
					waiting > 0 ? ChatColor.GREEN + "" + waiting + (waiting == 1 ? " perk" : " perks") + " to pick" : ChatColor.GRAY + "Nothing to pick right now",
					ChatColor.YELLOW + "Click to see the choices"), () -> open(player, s));
		}
		panel.show(4, Material.EXPERIENCE_BOTTLE, ChatColor.GOLD + "How perks work", List.of(
				ChatColor.GRAY + "At levels 25, 50, 75 and 100 in a skill,",
				ChatColor.GRAY + "you pick one of two perks."));
		panel.open();
	}

	private void open(Player player, Skill skill) {
		Panel panel = new Panel(si, player, skill.label() + " perks");
		panel.back(() -> open(player));
		UUID id = player.getUniqueId();
		Map<String, Integer> mine = choices(id);
		int level = si.getSkills().getLevel(player, skill);
		for (int step = 0; step < LEVELS.length; step++) {
			int at = LEVELS[step];
			String path = skill.name() + "." + at;
			Integer picked = mine.get(path);
			int row = 9 * (step + 1);
			panel.show(row + 2, level >= at ? Material.LIME_DYE : Material.GRAY_DYE, ChatColor.WHITE + "Level " + at, List.of());
			for (int choice = 0; choice < 2; choice++) {
				List<String> lore = new ArrayList<>();
				if (fighting(skill) && skill != Skill.ACROBATICS) {
					lore.add(ChatColor.GRAY + "Counts while you fight with " + skill.label().toLowerCase() + ".");
				}
				String name = describe(skill, option(skill, step, choice));
				int slot = row + 4 + 2 * choice;
				if (picked != null) {
					lore.add(picked == choice ? ChatColor.GREEN + "You picked this" : ChatColor.DARK_GRAY + "You picked the other one");
					panel.show(slot, picked == choice ? Material.ENCHANTED_BOOK : Material.BOOK, name, lore);
				} else if (level < at) {
					lore.add(ChatColor.RED + "Needs " + skill.label() + " level " + at);
					panel.show(slot, Material.BOOK, name, lore);
				} else {
					int pick = choice;
					lore.add(ChatColor.YELLOW + "Click to pick this");
					panel.button(slot, Material.WRITABLE_BOOK, name, lore, () -> Panel.confirm(si, player, "Pick this perk?",
							List.of(name, ChatColor.GRAY + "Changing your mind later costs "
									+ si.getConfig().getInt("skill_perks.reset_cost", 500) + " coins."), "Pick it", () -> {
						choices(id).putIfAbsent(path, pick);
						save(id);
						si.getPlayerStats().apply(player);
						open(player, skill);
					}, () -> open(player, skill)));
				}
			}
		}
		boolean any = mine.keySet().stream().anyMatch(k -> k.startsWith(skill.name() + "."));
		if (any) {
			int cost = si.getConfig().getInt("skill_perks.reset_cost", 500);
			panel.button(53, Material.WATER_BUCKET, ChatColor.RED + "Pick again", List.of(
					ChatColor.GRAY + "Clears your " + skill.label() + " perks so you can choose again.",
					ChatColor.GRAY + "Costs " + ChatColor.GOLD + cost + " coins"), () -> Panel.confirm(si, player, "Pick again?",
					List.of(ChatColor.GRAY + "This clears every " + skill.label() + " perk you've picked.",
							ChatColor.GRAY + "Price: " + ChatColor.GOLD + cost + " coins"), "Pay " + cost + " coins", () -> {
				if (MoneyReward.economy() != null && !Rewards.takeCoins(player, cost, "Skill perk reset")) {
					Chat.error(player, "You need " + cost + " coins to pick again.");
					return;
				}
				choices(id).keySet().removeIf(k -> k.startsWith(skill.name() + "."));
				save(id);
				si.getPlayerStats().apply(player);
				open(player, skill);
			}, () -> open(player, skill)));
		}
		panel.open();
	}
}
