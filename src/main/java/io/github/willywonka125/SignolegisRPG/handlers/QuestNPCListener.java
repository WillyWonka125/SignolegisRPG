package io.github.willywonka125.SignolegisRPG.handlers;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.quests.Quest;
import io.github.willywonka125.SignolegisRPG.quests.QuestGiverMenu;
import io.github.willywonka125.SignolegisRPG.quests.QuestManager;
import io.github.willywonka125.SignolegisRPG.quests.QuestRegister;
import io.github.willywonka125.SignolegisRPG.quests.objectives.DeliverObjective;
import io.github.willywonka125.SignolegisRPG.quests.objectives.TalkObjective;
import io.github.willywonka125.SignolegisRPG.quests.progress.ActiveQuest;
import io.github.willywonka125.SignolegisRPG.util.QuestNPC;
import io.github.willywonka125.SignolegisRPG.util.Text;
import net.citizensnpcs.api.event.NPCRightClickEvent;
import net.citizensnpcs.api.npc.NPC;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;

/**
 * Right-clicking a Citizens NPC:
 * <ol>
 * <li>TALK / DELIVER objectives for this NPC progress first. If one did, that's all the click does.</li>
 * <li>Otherwise, if the NPC is a quest giver (QuestNPC trait): with one quest, it's offered in chat
 * (with a clickable [Accept]); with several, a menu opens.</li>
 * </ol>
 */
public class QuestNPCListener implements Listener {

	/** Ignore repeat clicks closer together than this (one right-click can fire more than once). */
	private static final long CLICK_COOLDOWN_MS = 300;

	private final Signolegis si;
	private final QuestManager qm;
	private final QuestRegister qr;
	private final Map<UUID, Long> lastClick = new HashMap<>();

	public QuestNPCListener(Signolegis instance) {
		si = instance;
		qm = si.getQuestManager();
		qr = si.getQuestRegister();
	}

	@EventHandler(ignoreCancelled = true)
	public void onNPCRightClick(NPCRightClickEvent e) {
		Player player = e.getClicker();
		long now = System.currentTimeMillis();
		Long last = lastClick.put(player.getUniqueId(), now);
		if (last != null && now - last < CLICK_COOLDOWN_MS) {
			return;
		}
		NPC npc = e.getNPC();
		int npcId = npc.getId();

		// 1. Objectives that target this NPC.
		boolean progressed = qm.addProgress(player, TalkObjective.class, o -> o.getNpcId() == npcId ? 1 : 0);
		List<DeliverObjective> missing = new ArrayList<>();
		progressed |= qm.addProgress(player, DeliverObjective.class, o -> {
			if (o.getNpcId() != npcId) {
				return 0;
			}
			if (!o.hasItems(player)) {
				missing.add(o);
				return 0;
			}
			o.takeItems(player);
			return 1;
		});
		if (progressed) {
			return;
		}
		for (DeliverObjective o : missing) {
			player.sendMessage(ChatColor.GOLD + "[" + npc.getName() + "] " + ChatColor.WHITE + "You still need to bring me "
					+ o.describeMissing(player) + ".");
		}

		// 2. Quest giver.
		QuestNPC trait = npc.getTraitNullable(QuestNPC.class);
		if (trait == null) {
			return;
		}
		List<Quest> quests = new ArrayList<>();
		for (String id : trait.getQuests()) {
			Quest quest = qr.getQuest(id);
			// Hidden quests stay secret until the player meets their prerequisites.
			if (quest != null && qm.isVisible(player, quest)) {
				quests.add(quest);
			}
		}
		if (quests.isEmpty()) {
			return;
		}
		if (quests.size() == 1) {
			talkAboutOneQuest(player, npc, quests.get(0));
		} else {
			player.openInventory(new QuestGiverMenu(si, player, npcId, npc.getName(), quests).getInventory());
		}
	}

	/** An NPC with a single quest: offer it in chat, or say how it's going. */
	private void talkAboutOneQuest(Player player, NPC npc, Quest quest) {
		int npcId = npc.getId();
		ActiveQuest active = qm.getData(player).getActive(quest.getId());
		if (active != null) {
			if (quest.getDialogue("in_progress") != null) {
				qm.sendDialogue(player, quest, npcId, "in_progress");
			} else {
				player.sendMessage(ChatColor.GOLD + "[" + npc.getName() + "] " + ChatColor.WHITE + "How is it going?");
			}
			qm.showStage(player, quest, active);
			return;
		}

		String reason = qm.whyCannotStart(player, quest);
		if (reason == null) {
			// Offer it, with a clickable [Accept] that runs /quests accept <id>.
			if (quest.getDialogue("offer") != null) {
				qm.sendDialogue(player, quest, npcId, "offer");
			} else {
				player.sendMessage(ChatColor.GOLD + "[" + npc.getName() + "] " + ChatColor.WHITE + Text.color(quest.getDescription()));
			}
			qm.offer(player, quest, npcId);
			TextComponent accept = new TextComponent(ChatColor.GREEN + "" + ChatColor.BOLD + "[Accept]");
			accept.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/quests accept " + quest.getId()));
			accept.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new net.md_5.bungee.api.chat.hover.content.Text("Start '" + Text.strip(quest.getName()) + "'")));
			TextComponent line = new TextComponent(ChatColor.YELLOW + "Quest: " + Text.color(quest.getName()) + "  ");
			line.addExtra(accept);
			player.spigot().sendMessage(line);
			return;
		}

		if (qm.isFinishedForGood(player, quest) && quest.getDialogue("after") != null) {
			qm.sendDialogue(player, quest, npcId, "after");
		} else {
			player.sendMessage(ChatColor.GOLD + "[" + npc.getName() + "] " + ChatColor.GRAY + reason);
		}
	}
}
