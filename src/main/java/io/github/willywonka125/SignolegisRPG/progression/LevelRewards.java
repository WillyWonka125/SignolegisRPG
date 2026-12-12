package io.github.willywonka125.SignolegisRPG.progression;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.quests.rewards.MoneyReward;
import io.github.willywonka125.SignolegisRPG.util.Chat;

/**
 * Money (through Vault) for each level gained, with a bonus at every Nth level.
 * Settings: progression.level_rewards in config.yml, read each time so reloads apply.
 */
public class LevelRewards implements Listener {

	private static final String PATH = "progression.level_rewards.";

	private final Signolegis si;
	private boolean warned;

	public LevelRewards(Signolegis instance) {
		si = instance;
	}

	/** Money for reaching a level, without the milestone bonus: base + per_level x level. */
	static double amount(double base, double perLevel, int level) {
		return Math.max(0, base + perLevel * level);
	}

	static boolean isMilestone(int level, int every) {
		return every > 0 && level % every == 0;
	}

	private double regular(int level) {
		FileConfiguration c = si.getConfig();
		return amount(c.getDouble(PATH + "money.base"), c.getDouble(PATH + "money.per_level"), level);
	}

	private double bonus(int level) {
		FileConfiguration c = si.getConfig();
		return isMilestone(level, c.getInt(PATH + "milestone.every"))
				? Math.max(0, c.getDouble(PATH + "milestone.money")) : 0;
	}

	@EventHandler
	public void onLevelUp(LevelUpEvent e) {
		if (!si.getConfig().getBoolean(PATH + "enabled", true)) {
			return;
		}
		Player player = e.getPlayer();
		Object economy = MoneyReward.economy();
		if (economy == null) {
			warnOnce("Level rewards not given: Vault or an economy plugin is missing.");
			return;
		}
		double regular = 0;
		double total = 0;
		StringBuilder milestones = new StringBuilder();
		for (int level = e.getOldLevel() + 1; level <= e.getNewLevel(); level++) {
			regular += regular(level);
			double bonus = bonus(level);
			total += regular(level) + bonus;
			if (bonus > 0) {
				if (milestones.length() > 0) {
					milestones.append('\n');
				}
				milestones.append(ChatColor.LIGHT_PURPLE).append(ChatColor.BOLD).append("★ Level ").append(level)
						.append(" bonus! ").append(ChatColor.YELLOW).append('+').append(MoneyReward.format(economy, bonus));
			}
		}
		if (total <= 0) {
			return;
		}
		try {
			if (!MoneyReward.deposit(economy, player, total)) {
				si.getLogger().warning("Level reward for " + player.getName() + " not given: the economy refused it.");
				return;
			}
		} catch (ReflectiveOperationException ex) {
			si.getLogger().warning("Level reward for " + player.getName() + " not given: " + ex);
			return;
		}
		String line = regular > 0 ? ChatColor.GOLD + "+" + MoneyReward.format(economy, regular) : "";
		String message = line.isEmpty() || milestones.length() == 0 ? line + milestones : line + "\n" + milestones;
		// Next tick, so it comes after the "Level up!" message.
		Bukkit.getScheduler().runTask(si, () -> {
			if (player.isOnline()) {
				Chat.send(player, message);
			}
		});
	}

	/** @return A /level line about the next level's reward, or null if there is none to show. */
	String nextRewardLine(int level) {
		if (!si.getConfig().getBoolean(PATH + "enabled", true)) {
			return null;
		}
		Object economy = MoneyReward.economy();
		double bonus = bonus(level + 1);
		double total = regular(level + 1) + bonus;
		if (economy == null || total <= 0) {
			return null;
		}
		return ChatColor.GRAY + "Next reward: " + ChatColor.GOLD + "+" + MoneyReward.format(economy, total)
				+ (bonus > 0 ? ChatColor.LIGHT_PURPLE + " ★ bonus level" : "");
	}

	private void warnOnce(String message) {
		if (!warned) {
			warned = true;
			si.getLogger().info(message);
		}
	}
}
