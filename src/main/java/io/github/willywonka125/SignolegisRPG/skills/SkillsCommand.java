package io.github.willywonka125.SignolegisRPG.skills;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import io.github.willywonka125.SignolegisRPG.util.Chat;

/**
 * /skills: your skill levels. /skills &lt;skill&gt;: its perks and ability.
 * Admin (signolegis.admin): /skills set &lt;player&gt; &lt;skill&gt; &lt;level&gt;, /skills give &lt;player&gt; &lt;skill&gt; &lt;xp&gt;.
 */
public class SkillsCommand implements CommandExecutor, TabCompleter {

	private final Skills skills;
	private final Abilities abilities;

	public SkillsCommand(Skills skills, Abilities abilities) {
		this.skills = skills;
		this.abilities = abilities;
	}

	@Override
	public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
		String first = args.length > 0 ? args[0].toLowerCase() : "";
		if (first.equals("set") || first.equals("give")) {
			admin(sender, first, args);
			return true;
		}
		if (!(sender instanceof Player p)) {
			Chat.error(sender, "Players only.");
			return true;
		}
		Skill one = first.isEmpty() ? null : Skill.parse(first);
		if (!first.isEmpty() && one == null) {
			Chat.error(sender, "No skill called " + args[0] + ". Skills: " + names());
			return true;
		}
		if (one != null) {
			detail(p, one);
			return true;
		}
		Chat.Lines lines = Chat.lines().add(Chat.title("Skills") + ChatColor.GRAY + " - power level " + skills.powerLevel(p));
		for (Skill s : Skill.values()) {
			int level = skills.getLevel(p, s);
			String progress = level >= skills.maxLevel() ? ChatColor.GOLD + "MAX"
					: ChatColor.GRAY + "" + skills.getXp(p, s) + "/" + skills.xpToNext(level) + " XP";
			lines.add(s.color() + s.label() + ChatColor.WHITE + " " + level + " " + ChatColor.DARK_GRAY + "(" + progress + ChatColor.DARK_GRAY + ")");
		}
		lines.add(ChatColor.GRAY + "/skills <skill> shows its perks and ability.");
		lines.send(sender);
		return true;
	}

	private void detail(Player p, Skill s) {
		int level = skills.getLevel(p, s);
		Chat.lines()
				.add(Chat.title(s.label()) + ChatColor.GRAY + " - level " + level)
				.add(ChatColor.YELLOW + "Passives: " + ChatColor.WHITE + s.perks())
				.add(ChatColor.YELLOW + "Rare passive: " + (skills.rareUnlocked(p, s) ? ChatColor.GREEN + "unlocked"
						: ChatColor.DARK_GRAY + "unlocks at level " + skills.rareUnlock()))
				.add(ChatColor.YELLOW + "Ability: " + s.color() + s.abilityName() + ChatColor.GRAY + " (" + s.trigger() + ") "
						+ abilities.status(p, s))
				.send(p);
	}

	private void admin(CommandSender sender, String action, String[] args) {
		if (!sender.hasPermission("signolegis.admin")) {
			Chat.error(sender, "Only admins can do that.");
			return;
		}
		if (args.length < 4) {
			Chat.usage(sender, "/skills " + action + " <player> <skill> <" + (action.equals("set") ? "level" : "xp") + ">");
			return;
		}
		Player target = Bukkit.getPlayerExact(args[1]);
		Skill skill = Skill.parse(args[2]);
		if (target == null) {
			Chat.error(sender, args[1] + " isn't online.");
			return;
		}
		if (skill == null) {
			Chat.error(sender, "No skill called " + args[2] + ". Skills: " + names());
			return;
		}
		long amount;
		try {
			amount = Long.parseLong(args[3]);
		} catch (NumberFormatException e) {
			Chat.error(sender, args[3] + " isn't a whole number.");
			return;
		}
		if (action.equals("set")) {
			skills.setLevel(target, skill, (int) Math.max(1, Math.min(skills.maxLevel(), amount)));
			Chat.ok(sender, target.getName() + "'s " + skill.label() + " is now level " + skills.getLevel(target, skill) + ".");
		} else {
			skills.addXp(target, skill, amount);
			Chat.ok(sender, "Gave " + target.getName() + " " + amount + " " + skill.label() + " XP.");
		}
	}

	private static String names() {
		List<String> out = new ArrayList<>();
		for (Skill s : Skill.values()) {
			out.add(s.key());
		}
		return String.join(", ", out);
	}

	@Override
	public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
		List<String> out = new ArrayList<>();
		if (args.length == 1) {
			for (Skill s : Skill.values()) {
				out.add(s.key());
			}
			if (sender.hasPermission("signolegis.admin")) {
				out.add("set");
				out.add("give");
			}
		} else if (args.length == 2 && (args[0].equalsIgnoreCase("set") || args[0].equalsIgnoreCase("give"))) {
			Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
		} else if (args.length == 3 && (args[0].equalsIgnoreCase("set") || args[0].equalsIgnoreCase("give"))) {
			for (Skill s : Skill.values()) {
				out.add(s.key());
			}
		}
		String prefix = args.length == 0 ? "" : args[args.length - 1].toLowerCase();
		out.removeIf(s -> !s.toLowerCase().startsWith(prefix));
		return out;
	}
}
