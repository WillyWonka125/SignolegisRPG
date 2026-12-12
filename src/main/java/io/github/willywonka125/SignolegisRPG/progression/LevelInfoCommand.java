package io.github.willywonka125.SignolegisRPG.progression;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.quests.QuestHud;
import io.github.willywonka125.SignolegisRPG.quests.progress.PlayerQuestData;
import io.github.willywonka125.SignolegisRPG.util.Chat;

/** /level [player]: a player's level, XP and progress to the next level (others' need signolegis.admin). */
public class LevelInfoCommand implements CommandExecutor {

	private final Signolegis si;

	public LevelInfoCommand(Signolegis instance) {
		si = instance;
	}

	@Override
	public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
		Player target;
		if (args.length > 0) {
			if (!sender.hasPermission("signolegis.admin")) {
				Chat.error(sender, "You can only see your own level.");
				return true;
			}
			target = Bukkit.getPlayerExact(args[0]);
			if (target == null) {
				Chat.error(sender, "No online player " + args[0] + ".");
				return true;
			}
		} else if (sender instanceof Player p) {
			target = p;
		} else {
			Chat.usage(sender, "/level <player>");
			return true;
		}
		Levels levels = si.getLevels();
		Progression progression = si.getProgression();
		int level = levels.getLevel(target);
		long xp = levels.getXp(target);
		long needed = progression.xpToNext(level);
		double fraction = levels.getFraction(target);
		Chat.Lines out = Chat.lines()
				.add(Chat.title(target.getName() + " - Level " + level))
				.add(QuestHud.xpBar(fraction) + ChatColor.GRAY + " " + (int) Math.floor(fraction * 100) + "%")
				.add(ChatColor.GRAY + "XP: " + ChatColor.WHITE + Levels.format(xp) + ChatColor.GRAY + " / " + Levels.format(needed))
				.add(ChatColor.GRAY + "To level " + (level + 1) + ": " + ChatColor.AQUA + Levels.format(levels.xpToNextLevel(target)) + " XP");
		String reward = si.getLevelRewards().nextRewardLine(level);
		if (reward != null) {
			out.add(reward);
		}
		PlayerQuestData data = si.getQuestManager().getData(target);
		if (data.getBoostLevelsLeft() > 0) {
			out.add(ChatColor.LIGHT_PURPLE + "Story boost: x" + Levels.trim(data.getBoostMultiplier()) + " XP for "
					+ data.getBoostLevelsLeft() + " more level" + (data.getBoostLevelsLeft() == 1 ? "" : "s"));
		}
		// Hearts from levels: the next one, until the cap.
		if (si.getConfig().getBoolean("combat.enabled", true) && si.getPlayerStats() != null) {
			double hearts = si.getPlayerStats().healthFromLevel(level) / 2;
			int next = level + 1;
			while (next < level + 1000 && si.getPlayerStats().healthFromLevel(next) <= si.getPlayerStats().healthFromLevel(level)) {
				next++;
			}
			out.add(ChatColor.RED + "❤ " + Levels.trim(hearts) + " hearts" + ChatColor.GRAY
					+ (next < level + 1000 ? " (next at level " + next + ")" : " (max)"));
		}
		out.add(ChatColor.GRAY + "In " + progression.zoneAt(target.getLocation()).label());
		out.send(sender);
		return true;
	}
}
