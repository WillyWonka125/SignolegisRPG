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
 * <pre>{ type: XP, size: standard }   # quick, standard, long or story: progression.quest_xp points
 * { type: XP, size: auto }       # points = the quest's complexity
 * { type: XP, amount: 500 }        # a fixed amount</pre>
 * XP = quest_xp.base x level ^ quest_xp.exponent x points, where level is the quest's level or the player's,
 * whichever is lower, and at most one of the player's levels' worth (except size: story). So a low-level player
 * in a high zone gets rewards for their own level. A story boost is applied when it's given. The quest's level
 * reaches this reward as "quest_level".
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

	/** @return XP before the player's story boost, at this level. */
	private long baseXp(int level) {
		Progression p = si.getProgression();
		if ("auto".equals(size)) {
			return p.complexityXp(level, complexity);
		}
		return size != null ? p.questXp(level, size) : amount;
	}

	/** @return XP for this player: at the lower of the quest's and the player's level, at most one of their levels. */
	long xpFor(int playerLevel) {
		int level = Math.max(1, Math.min(questLevel, playerLevel));
		long xp = baseXp(level);
		if (!"story".equals(size)) {
			xp = Math.min(xp, si.getProgression().xpToNext(Math.max(1, playerLevel)));
		}
		return Math.max(1, xp);
	}

	@Override
	public void give(Player player) {
		io.github.willywonka125.SignolegisRPG.core.Rewards.giveXp(player, xpFor(si.getLevels().getLevel(player)));
	}

	@Override
	public String getDescription() {
		return Levels.format(baseXp(questLevel)) + " XP";
	}

	@Override
	public String getDescription(Player player) {
		return Levels.format(xpFor(si.getLevels().getLevel(player))) + " XP";
	}
}
