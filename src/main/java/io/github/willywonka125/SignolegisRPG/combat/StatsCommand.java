package io.github.willywonka125.SignolegisRPG.combat;

import java.util.Map;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.Signolegis;

/** /stats [player]: a player's combat stats (others' need signolegis.admin). */
public class StatsCommand implements CommandExecutor {

	private final Signolegis si;
	private final PlayerStats stats;

	public StatsCommand(Signolegis instance, PlayerStats stats) {
		si = instance;
		this.stats = stats;
	}

	@Override
	public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
		Player target;
		if (args.length > 0) {
			if (!sender.hasPermission("signolegis.admin")) {
				Chat.error(sender, "You can only see your own stats.");
				return true;
			}
			target = Bukkit.getPlayerExact(args[0]);
			if (target == null) {
				Chat.error(sender, args[0] + " isn't online.");
				return true;
			}
		} else if (sender instanceof Player p) {
			target = p;
		} else {
			Chat.usage(sender, "/stats <player>");
			return true;
		}
		StatBlock melee = stats.total(target, false);
		StatBlock ranged = stats.total(target, true);
		int level = si.getLevels().getLevel(target);
		Chat.Lines lines = Chat.lines().add(Chat.title(target.getName()) + ChatColor.GRAY + " - Level " + level);
		for (Map.Entry<Stat, Double> e : melee.asMap().entrySet()) {
			String extra = "";
			if (e.getKey() == Stat.ATTACK && Math.abs(ranged.get(Stat.ATTACK) - e.getValue()) > 0.05) {
				extra = ChatColor.DARK_GRAY + " (ranged " + Stat.ATTACK.format(ranged.get(Stat.ATTACK)) + ")";
			}
			if (e.getKey() == Stat.DEFENSE) {
				double taken = 100 / (100 + Math.max(0, e.getValue()));
				extra = ChatColor.DARK_GRAY + " (you take " + Math.round(taken * 100) + "% damage)";
			}
			lines.add(e.getKey().color() + e.getKey().label() + ": " + ChatColor.WHITE + e.getKey().format(e.getValue()) + extra);
		}
		lines.send(sender);
		return true;
	}
}
