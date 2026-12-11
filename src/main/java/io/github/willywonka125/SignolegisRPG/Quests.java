package io.github.willywonka125.SignolegisRPG;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.util.StringUtil;

import io.github.willywonka125.SignolegisRPG.quests.Quest;
import io.github.willywonka125.SignolegisRPG.quests.QuestLogMenu;
import io.github.willywonka125.SignolegisRPG.quests.QuestManager;
import io.github.willywonka125.SignolegisRPG.util.Text;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.TextComponent;

/**
 * /quests - the player's quest command.
 * <ul>
 * <li>/quests - open the quest log</li>
 * <li>/quests accept &lt;id&gt; - accept a quest an NPC just offered (the [Accept] button runs this)</li>
 * <li>/quests abandon &lt;id&gt; - abandon a quest (asks to confirm)</li>
 * <li>/quests track &lt;id&gt; | hud | notify | waypoints - HUD, message and locator bar settings</li>
 * </ul>
 */
public class Quests implements CommandExecutor, TabCompleter {

	private final Signolegis si;

	ChatColor primaryColor;
	ChatColor secondaryColor;

	public Quests (Signolegis instance) {
		si = instance;
		primaryColor = si.primaryColor;
		secondaryColor = si.secondaryColor;
	}

	private String[] help() {
		return new String[] {
				primaryColor + "/quests" + secondaryColor + " - Opens your quest log.",
				primaryColor + "/quests track <quest id>" + secondaryColor + " - Shows a quest on your screen.",
				primaryColor + "/quests hud" + secondaryColor + " - Turns the on-screen quest display on/off.",
				primaryColor + "/quests notify" + secondaryColor + " - Turns 'new quest available' messages on/off.",
				primaryColor + "/quests waypoints" + secondaryColor + " - Turns quest givers and targets on your locator bar on/off.",
				primaryColor + "/quests abandon <quest id>" + secondaryColor + " - Abandons a quest (progress is lost)."
		};
	}

	@Override
	public boolean onCommand(CommandSender sender, Command cmd, String commandLabel, String[] args) {
		if (!(sender instanceof Player player)) {
			sender.sendMessage("The Signolegis plugin can only be used by players.");
			return true;
		}
		QuestManager qm = si.getQuestManager();
		String sub = args.length > 0 ? args[0].toLowerCase() : "";

		switch (sub) {
		case "" -> player.openInventory(new QuestLogMenu(si, player).getInventory());

		case "track" -> {
			if (args.length < 2) {
				player.sendMessage(ChatColor.RED + "Usage: /quests track <quest id>  (or left-click it in /quests)");
				return true;
			}
			if (!qm.track(player, args[1])) {
				player.sendMessage(ChatColor.RED + "You are not on a quest with id '" + args[1] + "'.");
			}
		}

		case "hud" -> {
			boolean on = !qm.getData(player).isHudEnabled();
			qm.getData(player).setHudEnabled(on);
			qm.getHud().update(player);
			player.sendMessage(on ? ChatColor.GREEN + "Quest display on." : ChatColor.YELLOW + "Quest display off. /quests hud to turn it back on.");
		}

		case "notify" -> {
			boolean on = !qm.getData(player).isNotifyEnabled();
			qm.getData(player).setNotifyEnabled(on);
			player.sendMessage(on ? ChatColor.GREEN + "You'll be told when new quests are available."
					: ChatColor.YELLOW + "No more 'new quest available' messages. /quests notify to turn them back on.");
		}

		case "waypoints" -> {
			boolean on = !qm.getData(player).isWaypointsEnabled();
			qm.getData(player).setWaypointsEnabled(on);
			if (!on) {
				si.getQuestWaypoints().clear(player);
			}
			player.sendMessage(on ? ChatColor.GREEN + "Quest givers and targets will show on your locator bar."
					: ChatColor.YELLOW + "Quest waypoints off. /quests waypoints to turn them back on.");
		}

		case "accept" -> {
			if (args.length < 2) {
				player.sendMessage(ChatColor.RED + "Usage: /quests accept <quest id>");
				return true;
			}
			Quest quest = si.getQuestRegister().getQuest(args[1]);
			// Only quests an NPC actually offered can be accepted this way.
			Integer npcId = quest == null ? null : qm.getOfferNpc(player, quest.getId());
			if (npcId == null) {
				player.sendMessage(ChatColor.RED + "That quest hasn't been offered to you (or the offer expired). Talk to the NPC again.");
				return true;
			}
			qm.start(player, quest, npcId, false);
		}

		case "abandon" -> {
			if (args.length < 2) {
				player.sendMessage(ChatColor.RED + "Usage: /quests abandon <quest id>");
				return true;
			}
			String questId = args[1];
			if (!qm.getData(player).isActive(questId)) {
				player.sendMessage(ChatColor.RED + "You are not on a quest with id '" + questId + "'.");
				return true;
			}
			if (args.length >= 3 && args[2].equalsIgnoreCase("confirm")) {
				qm.abandon(player, questId);
				return true;
			}
			Quest quest = si.getQuestRegister().getQuest(questId);
			String name = quest != null ? Text.color(quest.getName()) : questId;
			TextComponent confirm = new TextComponent(ChatColor.RED + "" + ChatColor.BOLD + "[Click to abandon]");
			confirm.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/quests abandon " + questId + " confirm"));
			player.sendMessage(ChatColor.RED + "Abandon " + name + ChatColor.RED + "? All progress will be lost.");
			player.spigot().sendMessage(confirm);
		}

		default -> player.sendMessage(help());
		}
		return true;
	}

	/** Subcommands, then the ids of the player's active quests for track/abandon. */
	@Override
	public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
		List<String> options = new ArrayList<>();
		if (args.length == 1) {
			options.addAll(List.of("track", "hud", "notify", "waypoints", "abandon"));
		} else if (args.length == 2 && sender instanceof Player player
				&& (args[0].equalsIgnoreCase("track") || args[0].equalsIgnoreCase("abandon"))) {
			options.addAll(si.getQuestManager().getData(player).getActive().keySet());
		}
		return StringUtil.copyPartialMatches(args[args.length - 1], options, new ArrayList<>());
	}

}
