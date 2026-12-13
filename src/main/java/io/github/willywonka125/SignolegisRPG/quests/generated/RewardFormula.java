package io.github.willywonka125.SignolegisRPG.quests.generated;

import org.bukkit.configuration.ConfigurationSection;

/**
 * One named reward amount of a template (template.reward_amounts.&lt;name&gt;), before scaling:
 * base + per_tier x the target's tier + per_100_blocks x (distance from the giver / 100).
 * <pre>
 * reward_amounts:
 *   xp: { base: 30, per_tier: 10, per_100_blocks: 6 }
 *   money: 25          # just a base amount
 *   pay: { item_value: 1.5, base: 10 }   # 1.5 x what the delivered items are worth, at least 10
 * </pre>
 */
public record RewardFormula(double base, double perTier, double per100Blocks, double itemValue) {

	/** @return true if this pays for what the quest's DELIVER objectives ask for. */
	public boolean paysItemValue() {
		return itemValue > 0;
	}

	/** @return For an item value amount: the delivered items' worth times the multiplier, never below base. */
	RewardFormula forItems(double worth) {
		return new RewardFormula(Math.max(base, worth * itemValue), 0, 0, 0);
	}

	/** @return The unscaled amount for a target of this tier this far away. */
	public double raw(int tier, double distance) {
		return base + perTier * tier + per100Blocks * distance / 100.0;
	}

	/** Reads a number (a base amount) or a { base, per_tier, per_100_blocks } section. */
	static RewardFormula load(ConfigurationSection parent, String key) {
		if (parent.isConfigurationSection(key)) {
			ConfigurationSection s = parent.getConfigurationSection(key);
			return new RewardFormula(s.getDouble("base", 0), s.getDouble("per_tier", 0), s.getDouble("per_100_blocks", 0),
					s.getDouble("item_value", 0));
		}
		if (parent.isInt(key) || parent.isDouble(key) || parent.isLong(key)) {
			return new RewardFormula(parent.getDouble(key), 0, 0, 0);
		}
		throw new IllegalArgumentException("reward amount '" + key + "' must be a number or { base, per_tier, per_100_blocks }");
	}
}
