package io.github.willywonka125.SignolegisRPG.quests.generated;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.quests.Quest;
import io.github.willywonka125.SignolegisRPG.util.QuestNPC;
import io.github.willywonka125.SignolegisRPG.util.Text;
import net.citizensnpcs.api.CitizensAPI;
import net.citizensnpcs.api.npc.NPC;

/**
 * /sg gen ... : generated quests, for admins.
 * <ul>
 * <li>/sg gen templates - loaded templates</li>
 * <li>/sg gen generate &lt;template&gt; [player] - make one now (around you) and offer it to you or the player</li>
 * <li>/sg gen offers - the selected NPC's offers today (made now if needed), and why there are fewer than expected</li>
 * <li>/sg gen list - every generated quest: who offers it, how many are doing it</li>
 * <li>/sg gen refresh - replace every giver's offers now</li>
 * </ul>
 */
public class GenCommand {

	private final Signolegis si;

	public GenCommand(Signolegis instance) {
		si = instance;
	}

	/** /sg gen ... (args[0] is "gen"). */
	public void handle(Player player, String[] args) {
		GeneratedQuests gen = si.getGeneratedQuests();
		String sub = args.length > 1 ? args[1].toLowerCase() : "";
		switch (sub) {
		case "templates" -> {
			if (gen.getTemplates().isEmpty()) {
				player.sendMessage(ChatColor.RED + "No templates are loaded (quests/templates; problems are in the console).");
				return;
			}
			player.sendMessage(ChatColor.GOLD + "Quest templates (" + gen.getTemplates().size() + "):");
			for (QuestTemplate t : gen.getTemplates().values()) {
				StringBuilder line = new StringBuilder();
				line.append(ChatColor.YELLOW).append(' ').append(t.id()).append(ChatColor.GRAY).append(" - pools ")
						.append(String.join(", ", t.pools())).append(", weight ").append(t.weight());
				if (t.shared()) {
					line.append(", shared");
				}
				line.append(", by ").append(t.creator().equals("claude") ? "Claude" : "Human");
				if (t.cooldown() > 0) {
					line.append(", cooldown ").append(Text.formatDuration(t.cooldown()));
				}
				if (t.maxCompletions() > 0) {
					line.append(", max ").append(t.maxCompletions());
				}
				player.sendMessage(line.toString());
				player.sendMessage(ChatColor.DARK_GRAY + "   target: " + (t.target() == null ? "none" : t.target().describe()));
			}
		}

		case "generate" -> {
			if (args.length < 3) {
				player.sendMessage(ChatColor.RED + "Usage: /sg gen generate <template> [player]");
				return;
			}
			Player target = player;
			if (args.length > 3) {
				target = Bukkit.getPlayerExact(args[3]);
				if (target == null) {
					player.sendMessage(ChatColor.RED + "No player named '" + args[3] + "' is online.");
					return;
				}
			}
			List<String> problems = new ArrayList<>();
			Giver giver = new Giver("admin:" + player.getUniqueId(), player.getName(), player.getLocation(), -1, List.of());
			Quest quest = gen.generateForAdmin(args[2].toLowerCase(), giver, problems);
			if (quest == null) {
				player.sendMessage(ChatColor.RED + "Couldn't generate it: " + String.join("; ", problems));
				return;
			}
			player.sendMessage(ChatColor.GREEN + "Generated " + quest.getId() + ": " + Text.color(quest.getName())
					+ ChatColor.GRAY + " (quests/generated/" + quest.getId() + ".yml; removed at the next refresh if nobody takes it)");
			si.getQuestManager().offerInChat(target, quest, -1, player.getName());
		}

		case "offers" -> {
			NPC npc = CitizensAPI.getDefaultNPCSelector().getSelected(player);
			QuestNPC trait = npc == null ? null : npc.getTraitNullable(QuestNPC.class);
			if (trait == null || trait.getPools().isEmpty()) {
				player.sendMessage(ChatColor.RED + "Select an NPC with a generated quest pool first (/npc select, /sg npcquest pool <name>).");
				return;
			}
			String key = Giver.npcKey(npc.getId());
			org.bukkit.Location at = npc.isSpawned() ? npc.getEntity().getLocation() : npc.getStoredLocation();
			List<Quest> offers = gen.offers(new Giver(key, npc.getName(), at, npc.getId(), trait.getPools()));
			player.sendMessage(ChatColor.GOLD + npc.getName() + "'s offers today (pools " + String.join(", ", trait.getPools()) + "; " + offers.size() + "):");
			for (Quest q : offers) {
				player.sendMessage(ChatColor.YELLOW + " " + q.getId() + ChatColor.GRAY + " - " + Text.color(q.getName())
						+ ChatColor.GRAY + " (" + gen.holderCount(q.getId()) + " doing it)");
			}
			for (String problem : gen.getLastProblems(key)) {
				player.sendMessage(ChatColor.DARK_GRAY + " Skipped " + problem);
			}
			player.sendMessage(ChatColor.GRAY + "Next refresh in " + Text.formatDuration(Math.max(0, gen.nextRefresh() - System.currentTimeMillis()) / 1000) + ".");
		}

		case "list" -> {
			if (gen.getIds().isEmpty()) {
				player.sendMessage(ChatColor.YELLOW + "There are no generated quests right now.");
				return;
			}
			player.sendMessage(ChatColor.GOLD + "Generated quests (" + gen.getIds().size() + "):");
			for (String id : gen.getIds()) {
				Quest q = si.getQuestRegister().getQuest(id);
				GeneratedInfo info = gen.getInfo(id);
				StringBuilder line = new StringBuilder();
				line.append(ChatColor.YELLOW).append(' ').append(id).append(ChatColor.GRAY).append(" - ")
						.append(q != null ? Text.strip(q.getName()) : "?").append(" (").append(gen.holderCount(id)).append(" doing it");
				List<String> by = gen.offeredBy(id);
				if (!by.isEmpty()) {
					line.append(", offered by ").append(String.join(", ", by));
				}
				if (info.shared()) {
					line.append(", shared");
				}
				GeneratedQuests.Claim claim = gen.getClaim(id);
				if (claim != null) {
					line.append(", claimed by ").append(claim.name());
				} else if (gen.getEnded(id) != null) {
					line.append(", ended");
				}
				line.append(")");
				player.sendMessage(line.toString());
			}
		}

		case "install" -> {
			int copied = gen.installBundledTemplates();
			int loaded = gen.loadTemplates();
			int skipped = gen.getLastSkipped();
			int leftOut = gen.getLastLeftOut();
			player.sendMessage(ChatColor.GREEN + "Copied " + copied + " bundled template(s) the server didn't have. "
					+ "Existing files were not changed.");
			player.sendMessage(ChatColor.GREEN + "Templates in the folder: " + loaded + " loaded"
					+ (skipped > 0 ? ChatColor.RED + ", " + skipped + " skipped" + ChatColor.GREEN : "")
					+ (leftOut > 0 ? ", " + leftOut + " left out by quests.generated.creators" : "") + ".");
			if (skipped > 0) {
				player.sendMessage(ChatColor.RED + "Check the console for why each skipped template didn't load.");
			}
		}

		case "refresh" -> {
			gen.refresh();
			player.sendMessage(ChatColor.GREEN + "Every giver's offers were dropped; new ones are made when someone talks to them.");
		}

		default -> {
			player.sendMessage(ChatColor.AQUA + "/sg gen templates" + ChatColor.GREEN + " - Loaded quest templates.");
			player.sendMessage(ChatColor.AQUA + "/sg gen generate <template> [player]" + ChatColor.GREEN + " - Make one around you now and offer it.");
			player.sendMessage(ChatColor.AQUA + "/sg gen offers" + ChatColor.GREEN + " - The selected NPC's offers today.");
			player.sendMessage(ChatColor.AQUA + "/sg gen list" + ChatColor.GREEN + " - Every generated quest.");
			player.sendMessage(ChatColor.AQUA + "/sg gen install" + ChatColor.GREEN + " - Copy bundled templates the server doesn't have yet.");
			player.sendMessage(ChatColor.AQUA + "/sg gen refresh" + ChatColor.GREEN + " - Replace every giver's offers now.");
			player.sendMessage(ChatColor.GRAY + "NPC pools: /sg npcquest pool <name|none>. Templates reload with /sg quest reload.");
		}
		}
	}
}
