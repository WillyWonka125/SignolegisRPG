package io.github.willywonka125.SignolegisRPG.progression;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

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
	 * /sg level set &lt;player&gt; &lt;level&gt;, /sg level give &lt;player&gt; &lt;xp&gt; (no pace), /sg level zone.
	 */
	public void handleLevel(Player player, String[] args) {
		String action = args.length > 1 ? args[1].toLowerCase() : "";
		Levels levels = si.getLevels();
		Progression progression = si.getProgression();
		switch (action) {
		case "set", "give" -> {
			if (args.length < 4) {
				player.sendMessage(ChatColor.RED + "Usage: /sg level " + action + " <player> <" + (action.equals("set") ? "level" : "xp") + ">");
				return;
			}
			Player target = Bukkit.getPlayerExact(args[2]);
			if (target == null) {
				player.sendMessage(ChatColor.RED + "No online player called " + args[2] + ".");
				return;
			}
			long amount;
			try {
				amount = Long.parseLong(args[3]);
			} catch (NumberFormatException e) {
				player.sendMessage(ChatColor.RED + args[3] + " isn't a whole number.");
				return;
			}
			if (action.equals("set")) {
				if (amount < 1 || amount > 100000) {
					player.sendMessage(ChatColor.RED + "The level must be 1 to 100000.");
					return;
				}
				levels.setLevel(target, (int) amount);
				player.sendMessage(ChatColor.GREEN + target.getName() + " is now level " + amount + ".");
			} else {
				if (amount < 1) {
					player.sendMessage(ChatColor.RED + "Give at least 1 XP.");
					return;
				}
				levels.addXp(target, amount);
				player.sendMessage(ChatColor.GREEN + "Gave " + target.getName() + " " + Levels.format(amount) + " XP (no pace multiplier).");
			}
		}
		case "zone" -> {
			Zone zone = progression.zoneAt(player.getLocation());
			double distance = Math.hypot(player.getLocation().getX(), player.getLocation().getZ());
			player.sendMessage(ChatColor.AQUA + zone.label() + ChatColor.GRAY + " - " + Levels.format(Math.round(distance))
					+ " blocks from 0,0, quests around level " + zone.questLevel() + ".");
		}
		default -> {
			Player target = player;
			if (!action.isEmpty()) {
				target = Bukkit.getPlayerExact(args[1]);
				if (target == null) {
					player.sendMessage(ChatColor.RED + "No online player called " + args[1] + ". (Also: set, give, zone)");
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
		to.sendMessage(ChatColor.GOLD + target.getName() + ": level " + level + ChatColor.GRAY + " ("
				+ Levels.format(d.getXp()) + " / " + Levels.format(need) + " XP)");
		to.sendMessage(ChatColor.GRAY + "Power " + Levels.trim(progression.power(level)) + ", XP multiplier x"
				+ Levels.trim(si.getLevels().getMultiplier(target))
				+ (d.getBoostLevelsLeft() > 0 ? " (story boost x" + Levels.trim(d.getBoostMultiplier()) + " for "
						+ d.getBoostLevelsLeft() + " more levels)" : ""));
		to.sendMessage(ChatColor.GRAY + "In " + zone.label() + " (quests around level " + zone.questLevel() + ")");
	}

	/** /sg gear - the held item's level and how well it works for you; /sg gear level &lt;n&gt;; /sg gear clear. */
	public void handleGear(Player player, String[] args) {
		Gear gear = si.getGear();
		ItemStack item = player.getInventory().getItemInMainHand();
		if (item.getType().isAir()) {
			player.sendMessage(ChatColor.RED + "Hold an item first.");
			return;
		}
		String action = args.length > 1 ? args[1].toLowerCase() : "";
		switch (action) {
		case "level", "setlevel" -> {
			int level;
			try {
				level = Integer.parseInt(args.length > 2 ? args[2] : "");
			} catch (NumberFormatException e) {
				player.sendMessage(ChatColor.RED + "Usage: /sg gear level <level>");
				return;
			}
			if (level < 1 || level > 100000) {
				player.sendMessage(ChatColor.RED + "The level must be 1 to 100000 (use /sg gear clear to remove it).");
				return;
			}
			gear.setLevel(item, level);
			player.sendMessage(ChatColor.GREEN + "The item in your hand is now level " + level + ".");
		}
		case "clear" -> {
			gear.setLevel(item, 0);
			player.sendMessage(ChatColor.GREEN + "Removed the gear level from the item in your hand.");
		}
		default -> {
			int level = gear.getLevel(item);
			if (level <= 0) {
				player.sendMessage(ChatColor.GRAY + "This item has no gear level. /sg gear level <n> sets one.");
				return;
			}
			int playerLevel = si.getLevels().getLevel(player);
			double eff = gear.effectiveness(item, playerLevel);
			player.sendMessage(ChatColor.GOLD + "Gear level " + level + ChatColor.GRAY + ": " + Math.round(eff * 100)
					+ "% effective for you (level " + playerLevel + "), power " + Levels.trim(level * eff) + ".");
		}
		}
	}
}
