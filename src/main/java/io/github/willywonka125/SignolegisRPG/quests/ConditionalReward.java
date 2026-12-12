package io.github.willywonka125.SignolegisRPG.quests;

import java.util.Map;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

/**
 * A reward with an "if:" on the quest's flags: only given if the player's choices pass the test.
 * <pre>{ type: ITEMS, if: path=fight, items: [...] }</pre>
 */
public class ConditionalReward implements Reward {

	private final Reward reward;
	private final FlagTest test;

	public ConditionalReward(Reward reward, FlagTest test) {
		this.reward = reward;
		this.test = test;
	}

	/** @return true if the reward is given for these flags. */
	public boolean applies(Map<String, String> flags) {
		return test.test(flags);
	}

	public Reward getReward() {
		return reward;
	}

	@Override
	public void give(Player player) {
		reward.give(player);
	}

	@Override
	public String getDescription() {
		return reward.getDescription() + ChatColor.DARK_GRAY + " (depends on your choices)";
	}

	@Override
	public String getDescription(Player player) {
		return reward.getDescription(player) + ChatColor.DARK_GRAY + " (depends on your choices)";
	}

	@Override
	public String getReceivedDescription(Player player) {
		return reward.getReceivedDescription(player);
	}
}
