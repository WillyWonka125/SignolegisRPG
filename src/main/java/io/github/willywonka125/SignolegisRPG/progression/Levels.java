package io.github.willywonka125.SignolegisRPG.progression;

import java.text.NumberFormat;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.progression.Progression.StoryBoost;
import io.github.willywonka125.SignolegisRPG.progression.Progression.Zone;
import io.github.willywonka125.SignolegisRPG.quests.QuestCompleteEvent;
import io.github.willywonka125.SignolegisRPG.quests.progress.PlayerQuestData;

/**
 * Players' SignolegisRPG levels (separate from vanilla XP, which enchanting and anvils keep using).
 * Level and XP are saved in each player's playerdata file. Giving XP applies the pace multiplier and any
 * story boost, then handles level-ups (message, sound, {@link LevelUpEvent}). Also redraws the sidebar
 * when a player walks into another zone.
 */
public class Levels implements Listener {

	private static final long ZONE_CHECK_TICKS = 20L;

	private final Signolegis si;
	private final Progression progression;
	/** Each online player's zone at the last check, to notice when it changes. */
	private final Map<UUID, Integer> lastZone = new HashMap<>();

	public Levels(Signolegis instance, Progression progression) {
		si = instance;
		this.progression = progression;
	}

	public void start() {
		Bukkit.getScheduler().runTaskTimer(si, this::checkZones, ZONE_CHECK_TICKS, ZONE_CHECK_TICKS);
	}

	private PlayerQuestData data(Player player) {
		return si.getQuestManager().getData(player);
	}

	public int getLevel(Player player) {
		return data(player).getLevel();
	}

	public long getXp(Player player) {
		return data(player).getXp();
	}

	/** @return How far the player is towards the next level, 0-1. */
	public double getFraction(Player player) {
		return Math.min(1.0, (double) getXp(player) / progression.xpToNext(getLevel(player)));
	}

	/** @return The multiplier the player's XP gains get right now (pace x story boost). */
	public double getMultiplier(Player player) {
		PlayerQuestData d = data(player);
		return progression.pace(d.getLevel()) * (d.getBoostLevelsLeft() > 0 ? d.getBoostMultiplier() : 1.0);
	}

	/**
	 * Gives XP with the pace multiplier and story boost applied, and handles level-ups.
	 * @return The XP actually given.
	 */
	public long giveXp(Player player, long baseXp) {
		double multiplier = getMultiplier(player);
		long xp = Math.round(baseXp * multiplier);
		if (multiplier != 1.0 && xp > 0) {
			tell(player, ChatColor.GRAY + "   (x" + trim(multiplier) + " pace: " + format(xp) + " XP)");
		}
		addXp(player, xp);
		return xp;
	}

	/** Adds XP exactly as given (no pace), handling level-ups. For admin commands. */
	public void addXp(Player player, long xp) {
		if (xp <= 0) {
			return;
		}
		PlayerQuestData d = data(player);
		int oldLevel = d.getLevel();
		int level = oldLevel;
		long have = d.getXp() + xp;
		int boostLeft = d.getBoostLevelsLeft();
		while (have >= progression.xpToNext(level)) {
			have -= progression.xpToNext(level);
			level++;
			if (boostLeft > 0) {
				boostLeft--;
			}
		}
		d.setLevel(level, have);
		if (boostLeft != d.getBoostLevelsLeft()) {
			d.setBoost(d.getBoostMultiplier(), boostLeft);
			if (boostLeft == 0) {
				tell(player, ChatColor.GRAY + "Your story boost has run out.");
			}
		}
		if (level > oldLevel) {
			announceLevelUp(player, oldLevel, level);
		}
		si.getQuestManager().getHud().update(player);
	}

	/** Sets a player's level (XP towards the next level starts at 0). For admin commands. */
	public void setLevel(Player player, int level) {
		int old = getLevel(player);
		data(player).setLevel(level, 0);
		if (level > old) {
			Bukkit.getPluginManager().callEvent(new LevelUpEvent(player, old, level));
		}
		si.getQuestManager().getHud().update(player);
	}

	private void announceLevelUp(Player player, int oldLevel, int level) {
		tell(player, ChatColor.GOLD + "" + ChatColor.BOLD + "Level up! " + ChatColor.YELLOW + "You are now level " + level + ".");
		Bukkit.getScheduler().runTask(si, () -> player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.4f));
		Bukkit.getPluginManager().callEvent(new LevelUpEvent(player, oldLevel, level));
	}

	/** Sends a message next tick, so it comes after the quest's reward lines ("+ 250 XP"). */
	private void tell(Player player, String message) {
		Bukkit.getScheduler().runTask(si, () -> {
			if (player.isOnline()) {
				player.sendMessage(message);
			}
		});
	}

	/** Story boosts start the first time a player finishes their quest. */
	@EventHandler(priority = EventPriority.MONITOR)
	public void onQuestComplete(QuestCompleteEvent e) {
		Player player = e.getPlayer();
		StoryBoost boost = progression.storyBoost(e.getQuest().getId());
		PlayerQuestData.Completion done = data(player).getCompletion(e.getQuest().getId());
		if (boost == null || done == null || done.count() != 1) {
			return;
		}
		data(player).setBoost(boost.multiplier(), boost.levels());
		player.sendMessage(ChatColor.LIGHT_PURPLE + "Story boost: x" + trim(boost.multiplier()) + " XP for your next "
				+ boost.levels() + " levels.");
	}

	/** Draws the level line on the sidebar, even for players without a quest. */
	@EventHandler(priority = EventPriority.MONITOR)
	public void onJoin(PlayerJoinEvent e) {
		Player player = e.getPlayer();
		Bukkit.getScheduler().runTaskLater(si, () -> {
			if (player.isOnline()) {
				si.getQuestManager().getHud().update(player);
			}
		}, 5L);
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent e) {
		lastZone.remove(e.getPlayer().getUniqueId());
	}

	/** Redraws the sidebar when a player crosses into another zone, and tells them. */
	private void checkZones() {
		for (Player player : Bukkit.getOnlinePlayers()) {
			Zone zone = progression.zoneAt(player.getLocation());
			Integer before = lastZone.put(player.getUniqueId(), zone.number());
			if (before != null && before != zone.number()) {
				player.sendMessage(ChatColor.AQUA + "You entered " + zone.label() + ChatColor.GRAY
						+ " (quests around level " + zone.questLevel() + ").");
				si.getQuestManager().getHud().update(player);
			}
		}
	}

	public static String format(long n) {
		return NumberFormat.getIntegerInstance().format(n);
	}

	/** 3.0 → "3", 2.5 → "2.5". */
	static String trim(double d) {
		return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(Math.round(d * 100) / 100.0);
	}
}
