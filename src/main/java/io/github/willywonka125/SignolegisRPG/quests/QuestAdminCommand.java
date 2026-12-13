package io.github.willywonka125.SignolegisRPG.quests;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceRef;
import io.github.willywonka125.SignolegisRPG.quests.generated.GeneratedQuests;
import io.github.willywonka125.SignolegisRPG.quests.generated.Giver;
import io.github.willywonka125.SignolegisRPG.quests.objectives.EnterObjective;
import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.util.ListMenu;
import io.github.willywonka125.SignolegisRPG.util.QuestNPC;
import io.github.willywonka125.SignolegisRPG.util.Text;
import net.citizensnpcs.api.CitizensAPI;
import net.citizensnpcs.api.npc.NPC;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;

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

	/**
	 * Reloads the quests folder and templates.
	 * @return One line saying what was loaded.
	 */
	public String reloadQuests() {
		QuestRegister qr = si.getQuestRegister();
		int count = qr.loadAll();
		int templates = si.getGeneratedQuests().loadTemplates();
		qr.checkNpcs();
		qr.checkPlaces();
		si.getQuestManager().validateAll();
		String drafts = si.getQuestEditor().reloadDrafts();
		return "Loaded " + count + " quest(s) and " + templates + " template(s), " + drafts + " Warnings are in the console.";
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

		case "template" -> {
			if (args.length > 4 && args[2].equalsIgnoreCase("copy")) {
				String to = args[4].toLowerCase();
				if (si.getQuestEditor().checkNewTemplateId(player, to)) {
					si.getQuestEditor().copyTemplate(player, args[3].toLowerCase(), to);
				}
			} else if (args.length > 2) {
				String id = args[2].toLowerCase();
				if (si.getGeneratedQuests().getTemplateFolder().toPath().resolve(id + ".yml").toFile().exists()) {
					si.getQuestEditor().editTemplate(player, id);
				} else if (si.getQuestEditor().checkNewTemplateId(player, id)) {
					si.getQuestEditor().createTemplate(player, id);
				}
			} else {
				si.getQuestEditor().openTemplateList(player);
			}
		}

		case "reload" -> Chat.ok(player, reloadQuests());

		case "list" -> {
			if (qr.getQuests().isEmpty() && qr.getGeneratedQuests().isEmpty()) {
				Chat.warn(player, "No quests are loaded.");
				return;
			}
			openQuestList(player);
		}

		case "here" -> {
			// Prints a LOCATION objective for where you stand, to paste into a quest file.
			org.bukkit.Location loc = player.getLocation();
			String line = "{ type: LOCATION, world: " + loc.getWorld().getName() + ", x: " + loc.getBlockX()
					+ ", y: " + loc.getBlockY() + ", z: " + loc.getBlockZ() + ", radius: 5 }";
			Chat.Lines lines = Chat.lines();
			lines.add(ChatColor.YELLOW + "LOCATION objective for this spot in " + ChatColor.WHITE + loc.getWorld().getName()
					+ ChatColor.YELLOW + " (click to copy):");
			lines.add(copyable(line));
			// ENTER objectives for the generated places you're in (towns, dungeons, buildings...).
			List<PlaceRef> places = new ArrayList<>(si.getPlaces().placesAt(loc));
			si.getPlaces().buildingAt(loc).ifPresent(places::add);
			if (!places.isEmpty()) {
				lines.add(ChatColor.YELLOW + "ENTER objectives for the generated places you're in:");
				for (PlaceRef p : places) {
					lines.add(copyable(EnterObjective.yamlLine(p)));
				}
			}
			lines.send(player);
		}

		case "start" -> {
			if (args.length < 4) {
				Chat.usage(player, "/sg quest start <player> <quest id>" + ChatColor.GRAY + " (skips prerequisites and cooldowns)");
				return;
			}
			Player target = Bukkit.getPlayerExact(args[2]);
			Quest quest = qr.getQuest(args[3]);
			if (target == null) {
				Chat.error(player, args[2] + " isn't online.");
				return;
			}
			if (quest == null) {
				Chat.error(player, "No quest has the id '" + args[3] + "'.");
				return;
			}
			qm.start(target, quest, -1, true);
			Chat.ok(player, "Started '" + quest.getId() + "' for " + target.getName() + ".");
		}

		case "reset" -> {
			if (args.length < 3) {
				Chat.usage(player, "/sg quest reset <player> [quest id]" + ChatColor.GRAY + " (no id resets every quest)");
				return;
			}
			String questId = args.length > 3 ? args[3] : null;
			String what = questId == null ? "every quest" : "'" + questId + "'";
			Player target = Bukkit.getPlayerExact(args[2]);
			if (target != null) {
				qm.reset(target, questId);
				Chat.ok(player, "Reset " + what + " for " + target.getName() + ".");
				return;
			}
			// Offline: only players who have played here before (no lookup on Mojang's servers).
			for (org.bukkit.OfflinePlayer offline : Bukkit.getOfflinePlayers()) {
				if (offline.getName() != null && offline.getName().equalsIgnoreCase(args[2])) {
					if (qm.resetOffline(offline.getUniqueId(), questId)) {
						Chat.ok(player, "Reset " + what + " for " + offline.getName() + " (offline).");
					} else {
						Chat.warn(player, offline.getName() + " has no quest progress.");
					}
					return;
				}
			}
			Chat.error(player, "Nobody named " + args[2] + " has played on this server.");
		}

		default -> Chat.block(player,
				Chat.title("Quest admin"),
				Chat.cmd("/sg quest edit [id]", "Open the quest editor."),
				Chat.cmd("/sg quest template [id]", "Open the template editor (new id = new template)."),
				Chat.cmd("/sg quest template copy <from> <to>", "Copy a template."),
				Chat.cmd("/sg quest reload", "Reload all quest files and templates."),
				Chat.cmd("/sg quest list", "Browse loaded quests."),
				Chat.cmd("/sg quest here", "Objective lines for where you stand."),
				Chat.cmd("/sg quest start <player> <id>", "Force-start a quest."),
				Chat.cmd("/sg quest reset <player> [id]", "Clear a player's quest progress (online or offline)."));
		}
	}

	/** Paged menu of hand-written quests; click one to edit it. Generated quests are one icon at the end. */
	private void openQuestList(Player player) {
		QuestRegister qr = si.getQuestRegister();
		List<ListMenu.Entry> entries = new ArrayList<>();
		for (Quest quest : qr.getQuests()) {
			List<String> lore = new ArrayList<>();
			lore.add(ChatColor.DARK_GRAY + quest.getId());
			QuestMenuItems.addDescription(lore, quest);
			lore.add("");
			lore.add(ChatColor.GRAY + "Stages: " + ChatColor.WHITE + quest.getStages().size());
			QuestMenuItems.addRewards(lore, quest);
			lore.add("");
			lore.add(ChatColor.DARK_GRAY + "Click to edit");
			entries.add(new ListMenu.Entry(
					ListMenu.icon(Material.WRITABLE_BOOK, ChatColor.GOLD + Text.color(quest.getName()), lore),
					(p, click) -> si.getQuestEditor().edit(p, quest.getId())));
		}
		if (!qr.getGeneratedQuests().isEmpty()) {
			entries.add(new ListMenu.Entry(
					ListMenu.icon(Material.ENCHANTED_BOOK, ChatColor.AQUA + "Generated quests",
							List.of(ChatColor.GRAY + "" + qr.getGeneratedQuests().size() + " right now",
									"", ChatColor.DARK_GRAY + "Click to list them")),
					(p, click) -> si.getGenCommand().openGeneratedList(p)));
		}
		new ListMenu("Quests", entries, List.of(ChatColor.GRAY + "Click a quest to open it in the editor.")).open(player);
	}

	/** A line the player can click to copy to the clipboard. */
	private static TextComponent copyable(String line) {
		TextComponent copy = new TextComponent(line);
		copy.setColor(net.md_5.bungee.api.ChatColor.WHITE);
		copy.setClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, line));
		copy.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
				new net.md_5.bungee.api.chat.hover.content.Text("Click to copy")));
		return copy;
	}

	/** /sg npcquest ... (args[0] is "npcquest"). */
	public void handleNpcQuest(Player player, String[] args) {
		NPC npc = CitizensAPI.getDefaultNPCSelector().getSelected(player);
		if (npc == null) {
			Chat.error(player, "Select an NPC first with /npc select.");
			return;
		}
		String sub = args.length > 1 ? args[1].toLowerCase() : "";

		switch (sub) {
		case "add" -> {
			if (args.length < 3) {
				Chat.usage(player, "/sg npcquest add <quest id>");
				return;
			}
			String questId = args[2];
			if (!si.getQuestRegister().isQuest(questId)) {
				Chat.error(player, "No quest '" + questId + "' is loaded. See /sg quest list.");
				return;
			}
			if (npc.getOrAddTrait(QuestNPC.class).addQuest(questId)) {
				Chat.ok(player, npc.getName() + " now offers '" + questId + "'.");
			} else {
				Chat.warn(player, npc.getName() + " already offers '" + questId + "'.");
			}
		}

		case "remove" -> {
			if (args.length < 3) {
				Chat.usage(player, "/sg npcquest remove <quest id>");
				return;
			}
			QuestNPC trait = npc.getTraitNullable(QuestNPC.class);
			if (trait == null || !trait.removeQuest(args[2])) {
				Chat.error(player, npc.getName() + " doesn't offer '" + args[2] + "'.");
				return;
			}
			if (trait.isEmpty()) {
				npc.removeTrait(QuestNPC.class);
			}
			Chat.ok(player, npc.getName() + " no longer offers '" + args[2] + "'.");
		}

		case "pool" -> {
			QuestNPC trait = npc.getTraitNullable(QuestNPC.class);
			GeneratedQuests generated = si.getGeneratedQuests();
			if (args.length < 3) {
				List<String> pools = trait == null ? List.of() : trait.getPools();
				Chat.block(player,
						ChatColor.YELLOW + npc.getName() + (pools.isEmpty() ? " has no generated quest pools."
								: "'s generated quest pools: " + ChatColor.WHITE + String.join(", ", pools)),
						ChatColor.GRAY + "Usage: /sg npcquest pool <pool> [more pools...] | none");
				return;
			}
			if (args[2].equalsIgnoreCase("none")) {
				if (trait == null || trait.getPools().isEmpty()) {
					Chat.warn(player, npc.getName() + " has no generated quest pools.");
					return;
				}
				trait.setPools(List.of());
				if (trait.isEmpty()) {
					npc.removeTrait(QuestNPC.class);
				}
				generated.clearOffers(Giver.npcKey(npc.getId()));
				Chat.ok(player, npc.getName() + " no longer offers generated quests.");
				return;
			}
			List<String> pools = new ArrayList<>();
			for (int i = 2; i < args.length; i++) {
				String pool = args[i].toLowerCase();
				if (!QuestRegister.ID_PATTERN.matcher(pool).matches()) {
					Chat.error(player, "'" + args[i] + "' isn't a valid pool name. Use only a-z, 0-9 and _.");
					return;
				}
				if (!pools.contains(pool)) {
					pools.add(pool);
				}
			}
			npc.getOrAddTrait(QuestNPC.class).setPools(pools);
			generated.clearOffers(Giver.npcKey(npc.getId()));
			long templates = generated.getTemplates().values().stream().filter(t -> t.inAnyPool(pools)).count();
			Chat.Lines lines = Chat.lines().add(ChatColor.GREEN + npc.getName() + " now offers generated quests from "
					+ String.join(", ", pools) + " (" + templates + " template(s)).");
			if (templates == 0) {
				lines.add(ChatColor.YELLOW + "No loaded template is in those pools yet. Add the pool to a template's "
						+ "template.pools (see quests/templates/README.txt).");
			}
			lines.send(player);
		}

		case "list" -> {
			QuestNPC trait = npc.getTraitNullable(QuestNPC.class);
			if (trait == null || trait.isEmpty()) {
				Chat.warn(player, npc.getName() + " (#" + npc.getId() + ") offers no quests.");
				return;
			}
			Chat.Lines lines = Chat.lines().add(Chat.title(npc.getName() + " (#" + npc.getId() + ") offers:"));
			for (String questId : trait.getQuests()) {
				boolean loaded = si.getQuestRegister().isQuest(questId);
				lines.add((loaded ? ChatColor.YELLOW : ChatColor.RED) + " " + questId + (loaded ? "" : " (not loaded)"));
			}
			if (!trait.getPools().isEmpty()) {
				lines.add(ChatColor.YELLOW + " Generated quests from " + String.join(", ", trait.getPools())
						+ ChatColor.GRAY + " (today's offers: /sg gen offers)");
			}
			lines.send(player);
		}

		default -> Chat.block(player,
				Chat.title("NPC quests (selected NPC)"),
				Chat.cmd("/sg npcquest add <id>", "Offer this quest."),
				Chat.cmd("/sg npcquest remove <id>", "Stop offering it."),
				Chat.cmd("/sg npcquest pool <pool> [pools...] | none", "Offer generated quests from these pools."),
				Chat.cmd("/sg npcquest list", "Quests this NPC offers."));
		}
	}
}
