package io.github.willywonka125.SignolegisRPG.quests.rewards;

import java.util.Locale;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.progression.Levels;
import io.github.willywonka125.SignolegisRPG.progression.Progression;
import io.github.willywonka125.SignolegisRPG.quests.Reward;

/**
 * XP: SignolegisRPG level XP (not vanilla XP). Scaled by the quest's level (quest setting "level", default 1).
 * <pre>{ type: XP, size: standard }   # quick 10%, standard 25%, long 75%, story 150% of a level's XP
 * { type: XP, size: auto }       # from the quest's complexity: progression.quest_xp.per_point x points
 * { type: XP, amount: 500 }        # a fixed amount</pre>
 * Both are capped at one level's XP at the quest's level, except size: story. The player's pace multiplier and
 * story boost are applied when it's given. The quest's level reaches this reward as "quest_level".
 */
public class XpReward implements Reward {

	private final Signolegis si;
	private final String size;
	private final long amount;
	private final int questLevel;
	private final double complexity;

	public XpReward(ConfigurationSection section) {
		si = JavaPlugin.getPlugin(Signolegis.class);
		if (section.getBoolean("levels", false)) {
			throw new IllegalArgumentException("'levels: true' is gone: XP rewards now give SignolegisRPG XP. Use size or amount.");
		}
		questLevel = Math.max(1, section.getInt("quest_level", 1));
		complexity = section.getDouble("quest_complexity", 0);
		String s = section.getString("size");
		if (s != null && !s.isEmpty()) {
			size = s.toLowerCase(Locale.ROOT);
			if (!Progression.SIZES.contains(size) && !"auto".equals(size)) {
				throw new IllegalArgumentException("'size' must be auto or one of " + Progression.SIZES + ", not '" + s + "'");
			}
			amount = 0;
		} else {
			size = null;
			amount = section.getLong("amount", 0);
			if (amount < 1) {
				throw new IllegalArgumentException("needs 'size' (" + String.join(", ", Progression.SIZES) + ") or an 'amount' of at least 1");
			}
		}
	}

	/** @return XP before the player's pace multiplier. */
	private long baseXp() {
		Progression p = si.getProgression();
		if ("auto".equals(size)) {
			return p.complexityXp(questLevel, complexity);
		}
		return size != null ? p.questXp(questLevel, size) : p.cappedXp(questLevel, amount);
	}

	@Override
	public void give(Player player) {
		si.getLevels().giveXp(player, baseXp());
	}

	@Override
	public String getDescription() {
		return Levels.format(baseXp()) + " XP";
	}
}
