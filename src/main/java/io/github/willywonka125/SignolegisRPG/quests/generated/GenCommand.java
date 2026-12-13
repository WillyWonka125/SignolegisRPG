package io.github.willywonka125.SignolegisRPG.quests.generated;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.quests.Quest;
import io.github.willywonka125.SignolegisRPG.quests.QuestMenuItems;
import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.util.ListMenu;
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
				Chat.error(player, "No templates are loaded. Problems are in the console.");
				return;
			}
			openTemplates(player);
		}

		case "generate" -> {
			if (args.length < 3) {
				Chat.usage(player, "/sg gen generate <template> [player]");
				return;
			}
			Player target = player;
			if (args.length > 3) {
				target = Bukkit.getPlayerExact(args[3]);
				if (target == null) {
					Chat.error(player, args[3] + " isn't online.");
					return;
				}
			}
			List<String> problems = new ArrayList<>();
			Giver giver = new Giver("admin:" + player.getUniqueId(), player.getName(), player.getLocation(), -1, List.of());
			Quest quest = gen.generateForAdmin(args[2].toLowerCase(), giver, problems);
			if (quest == null) {
				Chat.error(player, "Couldn't generate it: " + String.join("; ", problems));
				return;
			}
			Chat.block(player, ChatColor.GREEN + "Generated " + quest.getId() + ": " + Text.color(quest.getName()),
					ChatColor.GRAY + "Saved as quests/generated/" + quest.getId() + ".yml. It's removed at the next refresh if nobody takes it.");
			si.getQuestManager().offerInChat(target, quest, -1, player.getName());
		}

		case "offers" -> {
			NPC npc = CitizensAPI.getDefaultNPCSelector().getSelected(player);
			QuestNPC trait = npc == null ? null : npc.getTraitNullable(QuestNPC.class);
			if (trait == null || trait.getPools().isEmpty()) {
				Chat.error(player, "Select an NPC that has a generated quest pool first (/npc select, then /sg npcquest pool <name>).");
				return;
			}
			String key = Giver.npcKey(npc.getId());
			org.bukkit.Location at = npc.isSpawned() ? npc.getEntity().getLocation() : npc.getStoredLocation();
			List<Quest> offers = gen.offers(new Giver(key, npc.getName(), at, npc.getId(), trait.getPools()));
			Chat.Lines lines = Chat.lines().add(Chat.title(npc.getName() + "'s offers today (" + offers.size() + ")"))
					.add(ChatColor.GRAY + "Pools: " + String.join(", ", trait.getPools()));
			for (Quest q : offers) {
				lines.add(ChatColor.YELLOW + " " + q.getId() + ChatColor.GRAY + " - " + Text.color(q.getName())
						+ ChatColor.GRAY + " (" + gen.holderCount(q.getId()) + " doing it)");
			}
			for (String problem : gen.getLastProblems(key)) {
				lines.add(ChatColor.DARK_GRAY + " Skipped " + problem);
			}
			lines.add(ChatColor.GRAY + "Next refresh in " + Text.formatDuration(Math.max(0, gen.nextRefresh() - System.currentTimeMillis()) / 1000) + ".");
			lines.send(player);
		}

		case "list" -> {
			if (gen.getIds().isEmpty()) {
				Chat.warn(player, "There are no generated quests right now.");
				return;
			}
			openGeneratedList(player);
		}

		case "install" -> {
			int copied = gen.installBundledTemplates();
			int loaded = gen.loadTemplates();
			int skipped = gen.getLastSkipped();
			int leftOut = gen.getLastLeftOut();
			Chat.Lines lines = Chat.lines()
					.add(ChatColor.GREEN + "Copied " + copied + " bundled template(s) the server didn't have. Existing files weren't changed.")
					.add(ChatColor.GREEN + "Templates in the folder: " + loaded + " loaded"
							+ (skipped > 0 ? ChatColor.RED + ", " + skipped + " skipped" + ChatColor.GREEN : "")
							+ (leftOut > 0 ? ", " + leftOut + " left out by quests.generated.creators" : "") + ".");
			if (skipped > 0) {
				lines.add(ChatColor.RED + "The console says why each skipped template didn't load.");
			}
			lines.send(player);
		}

		case "refresh" -> {
			gen.refresh();
			Chat.ok(player, "Dropped every giver's offers. New ones are made when someone talks to them.");
		}

		default -> Chat.block(player,
				Chat.title("Generated quests"),
				Chat.cmd("/sg gen templates", "Browse loaded templates."),
				Chat.cmd("/sg gen generate <template> [player]", "Make one around you now and offer it."),
				Chat.cmd("/sg gen offers", "The selected NPC's offers today."),
				Chat.cmd("/sg gen list", "Browse every generated quest."),
				Chat.cmd("/sg gen install", "Copy bundled templates the server doesn't have yet."),
				Chat.cmd("/sg gen refresh", "Replace every giver's offers now."),
				ChatColor.GRAY + "NPC pools: /sg npcquest pool <name|none>. Templates reload with /sg quest reload.");
		}
	}

	/** Paged menu of loaded templates; click one to generate it around you. */
	private void openTemplates(Player player) {
		GeneratedQuests gen = si.getGeneratedQuests();
		List<ListMenu.Entry> entries = new ArrayList<>();
		for (QuestTemplate t : gen.getTemplates().values()) {
			List<String> lore = new ArrayList<>();
			lore.add(ChatColor.GRAY + "Pools: " + ChatColor.WHITE + String.join(", ", t.pools()));
			lore.add(ChatColor.GRAY + "Weight: " + ChatColor.WHITE + t.weight());
			lore.add(ChatColor.GRAY + "By: " + ChatColor.WHITE + (t.creator().equals("claude") ? "Claude" : "Human"));
			if (t.shared()) {
				lore.add(ChatColor.AQUA + "Shared");
			}
			if (t.cooldown() > 0) {
				lore.add(ChatColor.GRAY + "Cooldown: " + ChatColor.WHITE + Text.formatDuration(t.cooldown()));
			}
			if (t.maxCompletions() > 0) {
				lore.add(ChatColor.GRAY + "Max completions: " + ChatColor.WHITE + t.maxCompletions());
			}
			lore.add(ChatColor.GRAY + "Target: " + ChatColor.WHITE + (t.target() == null ? "none" : t.target().describe()));
			t.people().forEach(person -> lore.add(ChatColor.GRAY + "Person: " + ChatColor.WHITE + person.id() + " at " + person.at()));
			t.moreTargets().forEach(next -> lore.add(ChatColor.GRAY + "Then: " + ChatColor.WHITE + next.describe()));
			lore.add("");
			lore.add(ChatColor.DARK_GRAY + "Click to generate one here");
			entries.add(new ListMenu.Entry(ListMenu.icon(Material.PAPER, ChatColor.YELLOW + t.id(), lore), (p, click) -> {
				p.closeInventory();
				handle(p, new String[] { "gen", "generate", t.id() });
			}));
		}
		new ListMenu("Quest templates", entries,
				List.of(ChatColor.GRAY + "Click a template to generate", ChatColor.GRAY + "a quest from it where you stand.")).open(player);
	}

	/** Paged menu of every generated quest that exists right now. */
	public void openGeneratedList(Player player) {
		GeneratedQuests gen = si.getGeneratedQuests();
		List<ListMenu.Entry> entries = new ArrayList<>();
		for (String id : gen.getIds()) {
			Quest q = si.getQuestRegister().getQuest(id);
			GeneratedInfo info = gen.getInfo(id);
			List<String> lore = new ArrayList<>();
			lore.add(ChatColor.DARK_GRAY + id);
			if (q != null) {
				QuestMenuItems.addDescription(lore, q);
			}
			lore.add("");
			lore.add(ChatColor.GRAY + "Doing it: " + ChatColor.WHITE + gen.holderCount(id));
			List<String> by = gen.offeredBy(id);
			if (!by.isEmpty()) {
				lore.add(ChatColor.GRAY + "Offered by: " + ChatColor.WHITE + String.join(", ", by));
			}
			if (info.shared()) {
				lore.add(ChatColor.AQUA + "Shared");
			}
			GeneratedQuests.Claim claim = gen.getClaim(id);
			if (claim != null) {
				lore.add(ChatColor.GOLD + "Claimed by " + claim.name());
			} else if (gen.getEnded(id) != null) {
				lore.add(ChatColor.RED + "Ended");
			}
			String name = q != null ? Text.color(q.getName()) : id;
			entries.add(new ListMenu.Entry(ListMenu.icon(Material.ENCHANTED_BOOK, ChatColor.YELLOW + name, lore)));
		}
		new ListMenu("Generated quests", entries, List.of()).open(player);
	}
}
