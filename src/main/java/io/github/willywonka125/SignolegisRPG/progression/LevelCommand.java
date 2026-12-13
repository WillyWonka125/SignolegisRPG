package io.github.willywonka125.SignolegisRPG.progression;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.progression.Progression.Zone;
import io.github.willywonka125.SignolegisRPG.quests.progress.PlayerQuestData;

/** /sg level and /sg gear (admin). */
public class LevelCommand {

	private final Signolegis si;

	public LevelCommand(Signolegis instance) {
		si = instance;
	}

	/**
	 * /sg level [player] - level, XP, power, multiplier and zone.
	 * /sg level set &lt;player&gt; &lt;level&gt;, /sg level give &lt;player&gt; &lt;xp&gt; (no boost), /sg level zone.
	 */
	public void handleLevel(Player player, String[] args) {
		String action = args.length > 1 ? args[1].toLowerCase() : "";
		Levels levels = si.getLevels();
		Progression progression = si.getProgression();
		switch (action) {
		case "set", "give" -> {
			if (args.length < 4) {
				Chat.usage(player, "/sg level " + action + " <player> <" + (action.equals("set") ? "level" : "xp") + ">");
				return;
			}
			Player target = Bukkit.getPlayerExact(args[2]);
			if (target == null) {
				Chat.error(player, args[2] + " isn't online.");
				return;
			}
			long amount;
			try {
				amount = Long.parseLong(args[3]);
			} catch (NumberFormatException e) {
				Chat.error(player, args[3] + " isn't a whole number.");
				return;
			}
			if (action.equals("set")) {
				if (amount < 1 || amount > 100000) {
					Chat.error(player, "The level must be from 1 to 100000.");
					return;
				}
				levels.setLevel(target, (int) amount);
				// Lowering a level fires no LevelUpEvent.
				si.getGearListener().refreshWarnings(target);
				Chat.ok(player, target.getName() + " is now level " + amount + ".");
			} else {
				if (amount < 1) {
					Chat.error(player, "Give at least 1 XP.");
					return;
				}
				levels.addXp(target, amount);
				Chat.ok(player, "Gave " + target.getName() + " " + Levels.format(amount) + " XP (no story boost).");
			}
		}
		case "zone" -> {
			Zone zone = progression.zoneAt(player.getLocation());
			double distance = Math.hypot(player.getLocation().getX(), player.getLocation().getZ());
			Chat.send(player, ChatColor.AQUA + zone.label() + ChatColor.GRAY + " - " + Levels.formatFull(Math.round(distance))
					+ " blocks from 0,0, quests around level " + zone.questLevel() + ".");
		}
		default -> {
			Player target = player;
			if (!action.isEmpty()) {
				target = Bukkit.getPlayerExact(args[1]);
				if (target == null) {
					Chat.error(player, args[1] + " isn't online. Other options: set, give, zone.");
					return;
				}
			}
			show(player, target);
		}
		}
	}

	private void show(Player to, Player target) {
		Progression progression = si.getProgression();
		PlayerQuestData d = si.getQuestManager().getData(target);
		int level = d.getLevel();
		long need = progression.xpToNext(level);
		Zone zone = progression.zoneAt(target.getLocation());
		Chat.block(to,
				Chat.title(target.getName()) + ChatColor.GRAY + " - Level " + level,
				ChatColor.GRAY + "XP: " + ChatColor.WHITE + Levels.format(d.getXp()) + " / " + Levels.format(need),
				ChatColor.GRAY + "Power: " + ChatColor.WHITE + Levels.trim(progression.power(level)),
				ChatColor.GRAY + "XP multiplier: " + ChatColor.WHITE + "x" + Levels.trim(si.getLevels().getMultiplier(target))
						+ (d.getBoostLevelsLeft() > 0 ? ChatColor.LIGHT_PURPLE + " (story boost x" + Levels.trim(d.getBoostMultiplier())
								+ " for " + d.getBoostLevelsLeft() + " more levels)" : ""),
				ChatColor.GRAY + "Zone: " + ChatColor.AQUA + zone.label() + ChatColor.GRAY + " (quests around level " + zone.questLevel() + ")");
	}

	/** /sg gear - the held item's level and how well it works for you; /sg gear level &lt;n&gt;; /sg gear clear. */
	public void handleGear(Player player, String[] args) {
		Gear gear = si.getGear();
		ItemStack item = player.getInventory().getItemInMainHand();
		if (item.getType().isAir()) {
			Chat.error(player, "Hold an item first.");
			return;
		}
		String action = args.length > 1 ? args[1].toLowerCase() : "";
		switch (action) {
		case "level", "setlevel" -> {
			int level;
			try {
				level = Integer.parseInt(args.length > 2 ? args[2] : "");
			} catch (NumberFormatException e) {
				Chat.usage(player, "/sg gear level <level>");
				return;
			}
			if (level < 1 || level > 100000) {
				Chat.error(player, "The level must be from 1 to 100000. To remove it, use /sg gear clear.");
				return;
			}
			int set = gear.setLevel(item, level);
			if (set == 0) {
				Chat.error(player, "Only weapons, tools and armour have gear levels.");
				return;
			}
			si.getGearListener().refreshWarnings(player);
			Chat.ok(player, "The item in your hand is now level " + set + "."
					+ (set < level ? ChatColor.GRAY + " Its material caps it at " + set + "." : ""));
		}
		case "rarity" -> {
			Rarity r = Rarity.parse(args.length > 2 ? args[2] : "");
			if (r == null) {
				Chat.usage(player, "/sg gear rarity <crappy|common|uncommon|rare|epic|legendary|mythic|godlike>");
				return;
			}
			if (!gear.setRarity(item, r)) {
				Chat.error(player, "Only weapons, tools and armour have a rarity.");
				return;
			}
			si.getGearListener().refreshWarnings(player);
			Chat.ok(player, "The item in your hand is now " + r.display() + ChatColor.GREEN + " (level " + gear.getLevel(item) + ", cap " + gear.cap(item) + ").");
		}
		case "set" -> {
			GearSet set = GearSet.parse(args.length > 2 ? args[2] : "");
			if (!gear.setSet(item, args.length > 2 && args[2].equalsIgnoreCase("none") ? null : set)) {
				Chat.error(player, "Hold a piece of armour. Usage: /sg gear set <duelist|warden|wanderer|bloodthirster|nightstalker|ironbound|none>");
				return;
			}
			Chat.ok(player, "Set changed.");
		}
		case "essence" -> {
			int n = 1;
			try {
				n = args.length > 2 ? Math.max(1, Math.min(64, Integer.parseInt(args[2]))) : 1;
			} catch (NumberFormatException ignored) {
				// keep 1
			}
			player.getInventory().addItem(si.getGearUpgrades().essence(n));
			Chat.ok(player, "Given " + n + " Arcane Essence.");
		}
		case "stone" -> {
			int n = 1;
			try {
				n = args.length > 2 ? Math.max(1, Math.min(64, Integer.parseInt(args[2]))) : 1;
			} catch (NumberFormatException ignored) {
				// keep 1
			}
			player.getInventory().addItem(si.getGearUpgrades().stone(n));
			Chat.ok(player, "Given " + n + " upgrade stone" + (n == 1 ? "" : "s") + ".");
		}
		case "clear" -> {
			gear.clear(item);
			Chat.ok(player, "The item in your hand is a plain level 1 item again. Its stats re-roll when it's set up.");
		}
		default -> {
			int level = gear.getLevel(item);
			if (level <= 0) {
				Chat.warn(player, "That isn't gear. Only weapons, tools and armour have levels.");
				return;
			}
			int playerLevel = si.getLevels().getLevel(player);
			double eff = gear.effectiveness(item, playerLevel);
			int cap = gear.cap(item);
			Chat.Lines lines = Chat.lines().add(Chat.title("Gear level " + level + (cap == Integer.MAX_VALUE ? "" : " / " + cap))
					+ ChatColor.GRAY + " - " + Math.round(eff * 100) + "% effective at your level (" + playerLevel + ")");
			gear.stats(item).asMap().forEach((stat, v) -> {
				if (v != 0) {
					lines.add(ChatColor.GRAY + "  +" + stat.format(v * eff) + " " + stat.color() + stat.label());
				}
			});
			lines.send(player);
		}
		}
	}
}
