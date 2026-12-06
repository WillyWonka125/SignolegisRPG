package io.github.willywonka125.SignolegisRPG.quests;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerLevelChangeEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.quests.progress.PlayerQuestData;
import io.github.willywonka125.SignolegisRPG.util.QuestNPC;
import io.github.willywonka125.SignolegisRPG.util.Text;
import net.citizensnpcs.api.CitizensAPI;
import net.citizensnpcs.api.npc.NPC;

/**
 * Tells players when they can start a quest they couldn't before, without spamming:
 * <ul>
 * <li>Each quest is announced once (remembered in the player's file). Quests with announce_repeat are
 * announced again each time their cooldown runs out.</li>
 * <li>Quests that become available together are announced in one message.</li>
 * <li>On join: at most one summary line.</li>
 * <li>Only quests with announce on (the default) and offered by at least one NPC are announced.</li>
 * <li>Players can turn it off with /quests notify.</li>
 * </ul>
 * Checked after a quest is completed, on a level-up, on join, and once a minute (permissions, cooldowns).
 */
public class QuestNotifier implements Listener {

	/** Wait this long after a trigger, so everything that changes at once (e.g. a quest and its XP reward) is one message. */
	private static final long GROUP_DELAY_TICKS = 10L;
	/** The join summary comes a moment after joining, so it isn't lost among join messages. */
	private static final long JOIN_DELAY_TICKS = 60L;
	private static final long PERIODIC_TICKS = 20L * 60;
	/** How many quests one message names before saying "and N more". */
	private static final int MAX_NAMED = 3;

	private final Signolegis si;
	private final Set<UUID> scheduled = new HashSet<>();

	public QuestNotifier(Signolegis instance) {
		si = instance;
	}

	/** Starts the once-a-minute check. Call once, after the QuestManager has started. */
	public void start() {
		Bukkit.getScheduler().runTaskTimer(si, () -> {
			for (Player p : Bukkit.getOnlinePlayers()) {
				check(p, false);
			}
		}, PERIODIC_TICKS, PERIODIC_TICKS);
	}

	/** Checks the player a moment from now; several calls in that moment are one check. */
	public void schedule(Player player) {
		if (scheduled.add(player.getUniqueId())) {
			Bukkit.getScheduler().runTaskLater(si, () -> {
				scheduled.remove(player.getUniqueId());
				if (player.isOnline()) {
					check(player, false);
				}
			}, GROUP_DELAY_TICKS);
		}
	}

	@EventHandler
	public void onJoin(PlayerJoinEvent e) {
		Player player = e.getPlayer();
		Bukkit.getScheduler().runTaskLater(si, () -> {
			if (player.isOnline()) {
				check(player, true);
			}
		}, JOIN_DELAY_TICKS);
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent e) {
		scheduled.remove(e.getPlayer().getUniqueId());
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onQuestComplete(QuestCompleteEvent e) {
		Quest quest = e.getQuest();
		// announce_repeat: announce it again once the cooldown runs out (no cooldown = the player already knows).
		if (quest.isAnnounceRepeat() && quest.getCooldown() > 0) {
			si.getQuestManager().getData(e.getPlayer()).setNotified(quest.getId(), false);
		}
		schedule(e.getPlayer());
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onLevelChange(PlayerLevelChangeEvent e) {
		if (e.getNewLevel() > e.getOldLevel()) {
			schedule(e.getPlayer());
		}
	}

	/**
	 * Finds quests the player can start now and hasn't been told about, marks them as told, and sends one message.
	 * @param join true for the join summary wording.
	 */
	public void check(Player player, boolean join) {
		QuestManager qm = si.getQuestManager();
		PlayerQuestData data = qm.getData(player);
		Map<String, List<String>> givers = giversByQuest();
		List<String> fresh = new ArrayList<>();
		for (Quest quest : si.getQuestRegister().getQuests()) {
			String id = quest.getId();
			if (!quest.isAnnounce() || data.isNotified(id) || !givers.containsKey(id) || qm.whyCannotStart(player, quest) != null) {
				continue;
			}
			// Marked even if the player turned messages off, so turning them back on doesn't dump old news.
			data.setNotified(id, true);
			fresh.add(ChatColor.YELLOW + Text.strip(quest.getName()) + ChatColor.GRAY + " (" + String.join(", ", givers.get(id)) + ")");
		}
		if (fresh.isEmpty() || !data.isNotifyEnabled()) {
			return;
		}
		String list = String.join(ChatColor.GRAY + ", ", fresh.subList(0, Math.min(MAX_NAMED, fresh.size())));
		if (fresh.size() > MAX_NAMED) {
			list += ChatColor.GRAY + " and " + (fresh.size() - MAX_NAMED) + " more";
		}
		String intro = join ? "You have " + fresh.size() + " new quest" + (fresh.size() == 1 ? "" : "s") + " available: "
				: "New quest" + (fresh.size() == 1 ? "" : "s") + " available: ";
		player.sendMessage(ChatColor.GOLD + "✦ " + intro + list);
		player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.7f, 1.2f);
	}

	/** @return For each quest an NPC offers, the names of the NPCs that offer it. */
	private Map<String, List<String>> giversByQuest() {
		Map<String, List<String>> givers = new LinkedHashMap<>();
		for (NPC npc : CitizensAPI.getNPCRegistry()) {
			QuestNPC trait = npc.getTraitNullable(QuestNPC.class);
			if (trait == null) {
				continue;
			}
			for (String questId : trait.getQuests()) {
				givers.computeIfAbsent(questId, k -> new ArrayList<>()).add(npc.getName());
			}
		}
		return givers;
	}
}
