package io.github.willywonka125.SignolegisRPG;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.util.StringUtil;

import io.github.willywonka125.SignolegisRPG.quests.Quest;
import io.github.willywonka125.SignolegisRPG.quests.QuestLogMenu;
import io.github.willywonka125.SignolegisRPG.quests.QuestManager;
import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.util.ListMenu;
import io.github.willywonka125.SignolegisRPG.util.Text;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.TextComponent;

/**
 * /quests - the player's quest command.
 * <ul>
 * <li>/quests - open the quest log</li>
 * <li>/quests accept &lt;id&gt; - accept a quest an NPC just offered (the [Accept] button runs this)</li>
 * <li>/quests abandon [id|all] - abandon a quest (asks to confirm; with no id: the only quest, or a menu to pick)</li>
 * <li>/quests track &lt;id&gt; | hud | notify | waypoints - HUD, message and locator bar settings</li>
 * </ul>
 */
public class Quests implements CommandExecutor, TabCompleter {

	private final Signolegis si;

	public Quests (Signolegis instance) {
		si = instance;
	}

	private String[] help() {
		return new String[] {
				Chat.title("Quest commands"),
				Chat.cmd("/quests", "Open your quest log."),
				Chat.cmd("/quests track <quest id>", "Show a quest on your screen."),
				Chat.cmd("/quests hud", "Turn the on-screen quest display on or off."),
				Chat.cmd("/quests notify", "Turn 'new quest available' messages on or off."),
				Chat.cmd("/quests waypoints", "Turn quest markers on your locator bar on or off."),
				Chat.cmd("/quests abandon [quest id|all]", "Drop a quest (a menu if you have several). Its progress is lost.")
		};
	}

	@Override
	public boolean onCommand(CommandSender sender, Command cmd, String commandLabel, String[] args) {
		if (!(sender instanceof Player player)) {
			Chat.error(sender, "Only players can use this command.");
			return true;
		}
		QuestManager qm = si.getQuestManager();
		String sub = args.length > 0 ? args[0].toLowerCase() : "";

		switch (sub) {
		case "" -> player.openInventory(new QuestLogMenu(si, player).getInventory());

		case "track" -> {
			if (args.length < 2) {
				Chat.usage(player, "/quests track <quest id>" + ChatColor.GRAY + " (or left-click it in /quests)");
				return true;
			}
			if (!qm.track(player, args[1])) {
				Chat.error(player, "You aren't on a quest with the id '" + args[1] + "'.");
			}
		}

		case "hud" -> {
			boolean on = !qm.getData(player).isHudEnabled();
			qm.getData(player).setHudEnabled(on);
			qm.getHud().update(player);
			Chat.send(player, on ? ChatColor.GREEN + "Quest display on." : ChatColor.YELLOW + "Quest display off. Use /quests hud to turn it back on.");
		}

		case "notify" -> {
			boolean on = !qm.getData(player).isNotifyEnabled();
			qm.getData(player).setNotifyEnabled(on);
			Chat.send(player, on ? ChatColor.GREEN + "You'll be told when new quests are available."
					: ChatColor.YELLOW + "New quest messages off. Use /quests notify to turn them back on.");
		}

		case "waypoints" -> {
			boolean on = !qm.getData(player).isWaypointsEnabled();
			qm.getData(player).setWaypointsEnabled(on);
			if (!on) {
				si.getQuestWaypoints().clear(player);
			}
			Chat.send(player, on ? ChatColor.GREEN + "Quest givers and targets now show on your locator bar."
					: ChatColor.YELLOW + "Quest waypoints off. Use /quests waypoints to turn them back on.");
		}

		case "accept" -> {
			if (args.length < 2) {
				Chat.usage(player, "/quests accept <quest id>");
				return true;
			}
			Quest quest = si.getQuestRegister().getQuest(args[1]);
			// Only quests an NPC actually offered can be accepted this way.
			Integer npcId = quest == null ? null : qm.getOfferNpc(player, quest.getId());
			if (npcId == null) {
				Chat.error(player, "That offer expired or wasn't made to you. Talk to the NPC again.");
				return true;
			}
			qm.start(player, quest, npcId, false);
		}

		case "abandon" -> abandon(player, args);

		// Clicked in chat during a conversation (not in help): talk next <token> / talk choose <token> <n>.
		case "talk" -> {
			try {
				if (args.length >= 3 && args[1].equals("next")) {
					qm.getConversations().clickNext(player, Integer.parseInt(args[2]));
				} else if (args.length >= 4 && args[1].equals("choose")) {
					qm.getConversations().clickChoice(player, Integer.parseInt(args[2]), Integer.parseInt(args[3]));
				}
			} catch (NumberFormatException ex) {
				// not a click from chat; ignore
			}
		}

		default -> Chat.block(player, help());
		}
		return true;
	}

	/**
	 * /quests abandon: with one active quest, asks to confirm abandoning it; with several, opens a menu to pick one
	 * (or all). /quests abandon &lt;id|all&gt; asks to confirm; ... confirm does it.
	 */
	private void abandon(Player player, String[] args) {
		QuestManager qm = si.getQuestManager();
		List<String> active = new ArrayList<>(qm.getData(player).getActive().keySet());
		if (active.isEmpty()) {
			Chat.error(player, "You aren't on any quests.");
			return;
		}
		if (args.length < 2) {
			if (active.size() == 1) {
				confirmAbandon(player, active.get(0));
			} else {
				abandonMenu(player, active);
			}
			return;
		}
		String questId = args[1];
		boolean all = questId.equalsIgnoreCase("all");
		if (!all && !active.contains(questId)) {
			Chat.error(player, "You aren't on a quest with the id '" + questId + "'.");
			return;
		}
		if (args.length >= 3 && args[2].equalsIgnoreCase("confirm")) {
			for (String id : all ? active : List.of(questId)) {
				qm.abandon(player, id);
			}
			return;
		}
		confirmAbandon(player, questId);
	}

	private void confirmAbandon(Player player, String questId) {
		boolean all = questId.equalsIgnoreCase("all");
		String name;
		if (all) {
			name = "all " + si.getQuestManager().getData(player).getActive().size() + " of your quests";
		} else {
			Quest quest = si.getQuestRegister().getQuest(questId);
			name = quest != null ? Text.color(quest.getName()) : questId;
		}
		TextComponent confirm = new TextComponent(ChatColor.RED + "" + ChatColor.BOLD + "[Abandon]");
		confirm.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/quests abandon " + questId + " confirm"));
		Chat.lines()
				.add(ChatColor.RED + "Abandon " + name + ChatColor.RED + "? You'll lose all progress" + (all ? "." : " on it."))
				.add(confirm, new TextComponent(ChatColor.GRAY + " Click to confirm."))
				.send(player);
	}

	/** A menu of the player's active quests; clicking one (or "Abandon all") asks to confirm in chat. */
	private void abandonMenu(Player player, List<String> active) {
		List<ListMenu.Entry> entries = new ArrayList<>();
		for (String id : active) {
			Quest quest = si.getQuestRegister().getQuest(id);
			String name = quest != null ? Text.color(quest.getName()) : id;
			entries.add(new ListMenu.Entry(ListMenu.icon(Material.WRITABLE_BOOK, ChatColor.GOLD + name,
					List.of(ChatColor.RED + "Click to abandon")), (p, click) -> {
						p.closeInventory();
						confirmAbandon(p, id);
					}));
		}
		entries.add(new ListMenu.Entry(ListMenu.icon(Material.BARRIER, ChatColor.RED + "" + ChatColor.BOLD + "Abandon all",
				List.of(ChatColor.GRAY + "Drop every quest you're on.")), (p, click) -> {
					p.closeInventory();
					confirmAbandon(p, "all");
				}));
		new ListMenu("Abandon which quest?", entries, List.of(ChatColor.GRAY + "Click a quest to abandon it.",
				ChatColor.GRAY + "You'll be asked to confirm in chat.")).open(player);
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
			if (args[0].equalsIgnoreCase("abandon")) {
				options.add("all");
			}
		}
		return StringUtil.copyPartialMatches(args[args.length - 1], options, new ArrayList<>());
	}

}
