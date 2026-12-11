package io.github.willywonka125.SignolegisRPG.quests;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceRef;
import io.github.willywonka125.SignolegisRPG.quests.generated.GeneratedQuests;
import io.github.willywonka125.SignolegisRPG.quests.generated.Giver;
import io.github.willywonka125.SignolegisRPG.quests.objectives.EnterObjective;
import io.github.willywonka125.SignolegisRPG.util.QuestNPC;
import io.github.willywonka125.SignolegisRPG.util.Text;
import net.citizensnpcs.api.CitizensAPI;
import net.citizensnpcs.api.npc.NPC;

/**
 * Admin quest commands, under /sg:
 * <ul>
 * <li>/sg quest edit [id] | reload | list | here | start &lt;player&gt; &lt;id&gt; | reset &lt;player&gt; [id]</li>
 * <li>/sg npcquest add &lt;id&gt; | remove &lt;id&gt; | pool &lt;name|none&gt; | list - on the NPC selected with /npc select</li>
 * </ul>
 */
public class QuestAdminCommand {

	private final Signolegis si;

	public QuestAdminCommand(Signolegis instance) {
		si = instance;
	}

	/** /sg quest ... (args[0] is "quest"). */
	public void handleQuest(Player player, String[] args) {
		QuestRegister qr = si.getQuestRegister();
		QuestManager qm = si.getQuestManager();
		String sub = args.length > 1 ? args[1].toLowerCase() : "";

		switch (sub) {
		case "edit" -> {
			if (args.length > 2) {
				si.getQuestEditor().edit(player, args[2].toLowerCase());
			} else {
				si.getQuestEditor().openList(player);
			}
		}

		case "reload" -> {
			int count = qr.loadAll();
			int templates = si.getGeneratedQuests().loadTemplates();
			qr.checkNpcs();
			qr.checkPlaces();
			qm.validateAll();
			player.sendMessage(ChatColor.GREEN + "Reloaded the quests folder: " + count + " quest(s) and " + templates
					+ " template(s) loaded. Check the console for warnings.");
		}

		case "list" -> {
			if (qr.getQuests().isEmpty()) {
				player.sendMessage(ChatColor.RED + "No quests are loaded.");
				return;
			}
			player.sendMessage(ChatColor.GOLD + "Quests (" + qr.getQuests().size() + "):");
			for (Quest quest : qr.getQuests()) {
				player.sendMessage(ChatColor.YELLOW + " " + quest.getId() + ChatColor.GRAY + " - " + Text.color(quest.getName())
						+ ChatColor.GRAY + " (" + quest.getStages().size() + " stage(s))");
			}
			if (!qr.getGeneratedQuests().isEmpty()) {
				player.sendMessage(ChatColor.GRAY + "Plus " + qr.getGeneratedQuests().size() + " generated quest(s): /sg gen list");
			}
		}

		case "here" -> {
			// Prints a LOCATION objective for where you stand, to paste into a quest file.
			org.bukkit.Location loc = player.getLocation();
			String line = "{ type: LOCATION, world: " + loc.getWorld().getName() + ", x: " + loc.getBlockX()
					+ ", y: " + loc.getBlockY() + ", z: " + loc.getBlockZ() + ", radius: 5 }";
			player.sendMessage(ChatColor.YELLOW + "You are in world '" + ChatColor.WHITE + loc.getWorld().getName()
					+ ChatColor.YELLOW + "'. LOCATION objective for this spot (click to copy):");
			sendCopyable(player, line);
			// ENTER objectives for the generated places you're in (towns, dungeons, buildings...).
			java.util.List<PlaceRef> places = new java.util.ArrayList<>(si.getPlaces().placesAt(loc));
			si.getPlaces().buildingAt(loc).ifPresent(places::add);
			if (!places.isEmpty()) {
				player.sendMessage(ChatColor.YELLOW + "ENTER objectives for the generated places you're in (click to copy):");
				for (PlaceRef p : places) {
					sendCopyable(player, EnterObjective.yamlLine(p));
				}
			}
		}

		case "start" -> {
			if (args.length < 4) {
				player.sendMessage(ChatColor.RED + "Usage: /sg quest start <player> <quest id>  (skips prerequisites and cooldowns)");
				return;
			}
			Player target = Bukkit.getPlayerExact(args[2]);
			Quest quest = qr.getQuest(args[3]);
			if (target == null || quest == null) {
				player.sendMessage(ChatColor.RED + (target == null ? "Player not online: " + args[2] : "No quest with id '" + args[3] + "'."));
				return;
			}
			qm.start(target, quest, -1, true);
			player.sendMessage(ChatColor.GREEN + "Started '" + quest.getId() + "' for " + target.getName() + ".");
		}

		case "reset" -> {
			if (args.length < 3) {
				player.sendMessage(ChatColor.RED + "Usage: /sg quest reset <player> [quest id]  (no id = all quests)");
				return;
			}
			String questId = args.length > 3 ? args[3] : null;
			String what = questId == null ? "all quests" : "'" + questId + "'";
			Player target = Bukkit.getPlayerExact(args[2]);
			if (target != null) {
				qm.reset(target, questId);
				player.sendMessage(ChatColor.GREEN + "Reset " + what + " for " + target.getName() + ".");
				return;
			}
			// Offline: only players who have played here before (no lookup on Mojang's servers).
			for (org.bukkit.OfflinePlayer offline : Bukkit.getOfflinePlayers()) {
				if (offline.getName() != null && offline.getName().equalsIgnoreCase(args[2])) {
					if (qm.resetOffline(offline.getUniqueId(), questId)) {
						player.sendMessage(ChatColor.GREEN + "Reset " + what + " for " + offline.getName() + " (offline).");
					} else {
						player.sendMessage(ChatColor.YELLOW + offline.getName() + " has no quest progress.");
					}
					return;
				}
			}
			player.sendMessage(ChatColor.RED + "No player named " + args[2] + " has played on this server.");
		}

		default -> {
			player.sendMessage(ChatColor.AQUA + "/sg quest edit [id]" + ChatColor.GREEN + " - Open the quest editor.");
			player.sendMessage(ChatColor.AQUA + "/sg quest reload" + ChatColor.GREEN + " - Reload all quest files.");
			player.sendMessage(ChatColor.AQUA + "/sg quest list" + ChatColor.GREEN + " - List loaded quests.");
			player.sendMessage(ChatColor.AQUA + "/sg quest here" + ChatColor.GREEN + " - LOCATION objective line for where you stand.");
			player.sendMessage(ChatColor.AQUA + "/sg quest start <player> <id>" + ChatColor.GREEN + " - Force-start a quest.");
			player.sendMessage(ChatColor.AQUA + "/sg quest reset <player> [id]" + ChatColor.GREEN + " - Forget a player's quest progress (online or offline).");
		}
		}
	}

	/** Sends a line the player can click to copy to the clipboard. */
	private static void sendCopyable(Player player, String line) {
		net.md_5.bungee.api.chat.TextComponent copy = new net.md_5.bungee.api.chat.TextComponent(ChatColor.WHITE + line);
		copy.setClickEvent(new net.md_5.bungee.api.chat.ClickEvent(net.md_5.bungee.api.chat.ClickEvent.Action.COPY_TO_CLIPBOARD, line));
		player.spigot().sendMessage(copy);
	}

	/** /sg npcquest ... (args[0] is "npcquest"). */
	public void handleNpcQuest(Player player, String[] args) {
		NPC npc = CitizensAPI.getDefaultNPCSelector().getSelected(player);
		if (npc == null) {
			player.sendMessage(ChatColor.RED + "Select an NPC first with /npc select.");
			return;
		}
		String sub = args.length > 1 ? args[1].toLowerCase() : "";

		switch (sub) {
		case "add" -> {
			if (args.length < 3) {
				player.sendMessage(ChatColor.RED + "Usage: /sg npcquest add <quest id>");
				return;
			}
			String questId = args[2];
			if (!si.getQuestRegister().isQuest(questId)) {
				player.sendMessage(ChatColor.RED + "No quest with id '" + questId + "' is loaded (see /sg quest list).");
				return;
			}
			if (npc.getOrAddTrait(QuestNPC.class).addQuest(questId)) {
				player.sendMessage(ChatColor.GREEN + npc.getName() + " now offers '" + questId + "'.");
			} else {
				player.sendMessage(ChatColor.RED + npc.getName() + " already offers '" + questId + "'.");
			}
		}

		case "remove" -> {
			if (args.length < 3) {
				player.sendMessage(ChatColor.RED + "Usage: /sg npcquest remove <quest id>");
				return;
			}
			QuestNPC trait = npc.getTraitNullable(QuestNPC.class);
			if (trait == null || !trait.removeQuest(args[2])) {
				player.sendMessage(ChatColor.RED + npc.getName() + " doesn't offer '" + args[2] + "'.");
				return;
			}
			if (trait.isEmpty()) {
				npc.removeTrait(QuestNPC.class);
			}
			player.sendMessage(ChatColor.GREEN + npc.getName() + " no longer offers '" + args[2] + "'.");
		}

		case "pool" -> {
			QuestNPC trait = npc.getTraitNullable(QuestNPC.class);
			GeneratedQuests generated = si.getGeneratedQuests();
			if (args.length < 3) {
				List<String> pools = trait == null ? List.of() : trait.getPools();
				player.sendMessage(ChatColor.YELLOW + npc.getName() + (pools.isEmpty() ? " has no generated quest pools."
						: "'s generated quest pools: " + ChatColor.WHITE + String.join(", ", pools)));
				player.sendMessage(ChatColor.GRAY + "Usage: /sg npcquest pool <pool> [more pools...] | none");
				return;
			}
			if (args[2].equalsIgnoreCase("none")) {
				if (trait == null || trait.getPools().isEmpty()) {
					player.sendMessage(ChatColor.RED + npc.getName() + " has no generated quest pools.");
					return;
				}
				trait.setPools(List.of());
				if (trait.isEmpty()) {
					npc.removeTrait(QuestNPC.class);
				}
				generated.clearOffers(Giver.npcKey(npc.getId()));
				player.sendMessage(ChatColor.GREEN + npc.getName() + " no longer offers generated quests.");
				return;
			}
			List<String> pools = new ArrayList<>();
			for (int i = 2; i < args.length; i++) {
				String pool = args[i].toLowerCase();
				if (!QuestRegister.ID_PATTERN.matcher(pool).matches()) {
					player.sendMessage(ChatColor.RED + "Pool names may only use a-z, 0-9 and _ ('" + args[i] + "').");
					return;
				}
				if (!pools.contains(pool)) {
					pools.add(pool);
				}
			}
			npc.getOrAddTrait(QuestNPC.class).setPools(pools);
			generated.clearOffers(Giver.npcKey(npc.getId()));
			long templates = generated.getTemplates().values().stream().filter(t -> t.inAnyPool(pools)).count();
			player.sendMessage(ChatColor.GREEN + npc.getName() + " now offers generated quests from " + String.join(", ", pools) + " (" + templates + " template(s)).");
			if (templates == 0) {
				player.sendMessage(ChatColor.GOLD + "No loaded template is in those pools yet: add one to a template's template.pools (see quests/templates/README.txt).");
			}
		}

		case "list" -> {
			QuestNPC trait = npc.getTraitNullable(QuestNPC.class);
			if (trait == null || trait.isEmpty()) {
				player.sendMessage(ChatColor.YELLOW + npc.getName() + " (#" + npc.getId() + ") offers no quests.");
				return;
			}
			player.sendMessage(ChatColor.GOLD + npc.getName() + " (#" + npc.getId() + ") offers:");
			for (String questId : trait.getQuests()) {
				boolean loaded = si.getQuestRegister().isQuest(questId);
				player.sendMessage((loaded ? ChatColor.YELLOW : ChatColor.RED) + " " + questId + (loaded ? "" : " (not loaded!)"));
			}
			if (!trait.getPools().isEmpty()) {
				player.sendMessage(ChatColor.YELLOW + " Generated quests from " + String.join(", ", trait.getPools()) + ChatColor.GRAY + " (today's offers: /sg gen offers)");
			}
		}

		default -> {
			player.sendMessage(ChatColor.AQUA + "/sg npcquest add <id>" + ChatColor.GREEN + " - Selected NPC offers this quest.");
			player.sendMessage(ChatColor.AQUA + "/sg npcquest remove <id>" + ChatColor.GREEN + " - Selected NPC stops offering it.");
			player.sendMessage(ChatColor.AQUA + "/sg npcquest pool <pool> [pools...] | none" + ChatColor.GREEN + " - Selected NPC offers generated quests from these pools.");
			player.sendMessage(ChatColor.AQUA + "/sg npcquest list" + ChatColor.GREEN + " - Quests the selected NPC offers.");
		}
		}
	}
}
