package io.github.willywonka125.SignolegisRPG.quests.rewards;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import io.github.willywonka125.SignolegisRPG.quests.Reward;

/**
 * XP: experience points, or levels.
 * <pre>{ type: XP, amount: 50 }          # 50 experience points
 * { type: XP, amount: 2, levels: true }  # 2 levels</pre>
 */
public class XpReward implements Reward {

	private final int amount;
	private final boolean levels;

	public XpReward(ConfigurationSection section) {
		amount = section.getInt("amount", 0);
		if (amount < 1) {
			throw new IllegalArgumentException("'amount' must be at least 1");
		}
		levels = section.getBoolean("levels", false);
	}

	@Override
	public void give(Player player) {
		if (levels) {
			player.giveExpLevels(amount);
		} else {
			player.giveExp(amount);
		}
	}

	@Override
	public String getDescription() {
		return amount + (levels ? (amount == 1 ? " level" : " levels") : " XP");
	}
}
