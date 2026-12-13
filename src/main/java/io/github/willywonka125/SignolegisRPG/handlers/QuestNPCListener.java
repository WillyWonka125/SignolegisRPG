package io.github.willywonka125.SignolegisRPG.handlers;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.quests.Quest;
import io.github.willywonka125.SignolegisRPG.quests.QuestGiverMenu;
import io.github.willywonka125.SignolegisRPG.quests.QuestManager;
import io.github.willywonka125.SignolegisRPG.quests.QuestRegister;
import io.github.willywonka125.SignolegisRPG.quests.generated.GeneratedQuests;
import io.github.willywonka125.SignolegisRPG.quests.generated.Giver;
import io.github.willywonka125.SignolegisRPG.quests.objectives.DeliverObjective;
import io.github.willywonka125.SignolegisRPG.quests.objectives.TalkObjective;
import io.github.willywonka125.SignolegisRPG.quests.progress.ActiveQuest;
import io.github.willywonka125.SignolegisRPG.util.QuestNPC;
import io.github.willywonka125.SignolegisRPG.util.Text;
import net.citizensnpcs.api.event.NPCRightClickEvent;
import net.citizensnpcs.api.npc.NPC;

/**
 * Right-clicking a Citizens NPC:
 * <ol>
 * <li>A conversation with this NPC (on a TALK / DELIVER objective) starts or continues; that's all the click does.</li>
 * <li>Otherwise TALK objectives for this NPC progress, or a DELIVER objective's hand-in screen opens. If so,
 * that's all the click does.</li>
 * <li>Otherwise, if the NPC is a quest giver (QuestNPC trait): its quests, plus today's generated offers if
 * it has a pool (and generated quests the player took from it). With one quest, it's offered in chat (with
 * a clickable [Accept]); with several, a menu opens.</li>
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

	/** Forget the player's last click when they leave, so the map doesn't grow forever. */
	@EventHandler
	public void onQuit(PlayerQuitEvent e) {
		lastClick.remove(e.getPlayer().getUniqueId());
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

		// 1. Objectives that target this NPC: a conversation first (it counts the objective when it ends).
		if (qm.getConversations().onClick(player, npc)) {
			return;
		}
		if (qm.addProgress(player, TalkObjective.class, o -> o.getNpcId() == npcId ? 1 : 0)) {
			return;
		}
		List<DeliverObjective> missing = new ArrayList<>();
		if (si.getDeliveryScreen().openFor(player, npcId, npc.getName(), missing)) {
			return;
		}
		for (DeliverObjective o : missing) {
			player.sendMessage(ChatColor.GOLD + "[" + npc.getName() + "] " + ChatColor.WHITE + "You still need to bring me "
					+ o.describeMissing(player) + ".");
		}

		if (si.getPayScreen().openFor(player, npcId, npc.getName())) {
			return;
		}

		// Enchantress: opens the enchanting menu (safe, pricey, exclusive enchants).
		io.github.willywonka125.SignolegisRPG.givers.AnchorNpc anchorNpc = npc.getTraitNullable(io.github.willywonka125.SignolegisRPG.givers.AnchorNpc.class);
		if (anchorNpc != null && "enchantress".equalsIgnoreCase(anchorNpc.getJob())) {
			si.getEnchantMenu().open(player, true);
			return;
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
		// Generated quests: today's offers from the NPC's pool, plus ones the player took from it earlier.
		GeneratedQuests generated = si.getGeneratedQuests();
		String giverKey = Giver.npcKey(npcId);
		if (!trait.getPools().isEmpty()) {
			Location at = npc.isSpawned() ? npc.getEntity().getLocation() : npc.getStoredLocation();
			for (Quest quest : generated.offers(new Giver(giverKey, npc.getName(), at, npcId, trait.getPools()))) {
				if (!quests.contains(quest)) {
					quests.add(quest);
				}
			}
		}
		for (String id : qm.getData(player).getActive().keySet()) {
			Quest quest = qr.getQuest(id);
			if (quest != null && !quests.contains(quest) && generated.isFrom(id, giverKey)) {
				quests.add(quest);
			}
		}
		if (quests.isEmpty()) {
			if (generated.isSurveying(giverKey)) {
				QuestManager.speak(player, npc.getName(), "Give me a moment, I'm asking around. Come back shortly.");
			}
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
			if (qm.sendStageDialogue(player, quest, active, "in_progress")) {
				// the stage's own line
			} else if (quest.getDialogue("in_progress") != null) {
				qm.sendDialogue(player, quest, npcId, "in_progress");
			} else {
				player.sendMessage(ChatColor.GOLD + "[" + npc.getName() + "] " + ChatColor.WHITE + "How is it going?");
			}
			qm.showStage(player, quest, active);
			return;
		}

		String reason = qm.whyCannotStart(player, quest);
		if (reason == null) {
			qm.offerInChat(player, quest, npcId, npc.getName());
			return;
		}

		if (qm.isFinishedForGood(player, quest) && quest.getDialogue("after") != null) {
			qm.sendDialogue(player, quest, npcId, "after");
		} else {
			player.sendMessage(ChatColor.GOLD + "[" + npc.getName() + "] " + ChatColor.GRAY + reason);
		}
	}
}
