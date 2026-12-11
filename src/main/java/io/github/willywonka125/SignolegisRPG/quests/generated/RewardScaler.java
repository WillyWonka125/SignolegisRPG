package io.github.willywonka125.SignolegisRPG.quests.generated;

/**
 * Turns a template's reward amounts into the numbers put into a generated quest ({reward.&lt;name&gt;}).
 * <p>
 * Templates decide which reward types get the amounts (XP, MONEY, ITEMS... and later custom ones, e.g. a
 * skill-XP reward fed by a "mining_xp" amount), so a new experience system only needs a new Reward type
 * and, if it wants its own balancing, its own scaler set with {@link GeneratedQuests#setRewardScaler}.
 */
@FunctionalInterface
public interface RewardScaler {

	/**
	 * @param template The template being generated.
	 * @param name The amount's name in the template (e.g. "xp", "money").
	 * @param formula The template's formula for it.
	 * @param tier The target's tier (0 if none, or no target).
	 * @param distance Blocks from the giver to the target (0 if no target).
	 * @return The amount to put in the quest (at least 1).
	 */
	int amount(QuestTemplate template, String name, RewardFormula formula, int tier, double distance);

	/** The default: the formula times a multiplier (config: quests.generated.reward_multiplier), rounded, at least 1. */
	static RewardScaler linear(double multiplier) {
		return (template, name, formula, tier, distance) -> (int) Math.max(1, Math.round(formula.raw(tier, distance) * multiplier));
	}
}
