package io.github.willywonka125.SignolegisRPG.skills;

import java.util.Locale;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.progression.Progression;
import io.github.willywonka125.SignolegisRPG.quests.Reward;

/**
 * Quest reward: skill XP.
 * <pre>{ type: SKILL_XP, skill: mining, amount: 200 }   # a fixed amount
 * { type: SKILL_XP, skill: swords, size: standard } # quick, standard, long or story, scaled by the quest's level</pre>
 * A size gives the same XP as an { type: XP } reward of that size, times skills.quest_xp_factor (default 0.5,
 * since skill levels are small steps). The quest's level reaches this reward as "quest_level".
 */
public class SkillXpReward implements Reward {

	private final Signolegis si;
	private final Skill skill;
	private final String size;
	private final long amount;
	private final int questLevel;

	public SkillXpReward(ConfigurationSection section) {
		si = JavaPlugin.getPlugin(Signolegis.class);
		skill = Skill.parse(String.valueOf(section.getString("skill", "")));
		if (skill == null) {
			throw new IllegalArgumentException("needs 'skill': one of " + java.util.Arrays.stream(Skill.values()).map(Skill::key).toList());
		}
		questLevel = Math.max(1, section.getInt("quest_level", 1));
		String s = section.getString("size");
		if (s != null && !s.isEmpty()) {
			size = s.toLowerCase(Locale.ROOT);
			if (!Progression.SIZES.contains(size)) {
				throw new IllegalArgumentException("'size' must be one of " + Progression.SIZES + ", not '" + s + "'");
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

	private long xp() {
		if (size == null) {
			return amount;
		}
		double factor = si.getConfig().getDouble("skills.quest_xp_factor", 0.5);
		return Math.max(1, Math.round(si.getProgression().questXp(questLevel, size) * factor));
	}

	@Override
	public void give(Player player) {
		si.getSkills().addXp(player, skill, xp());
	}

	@Override
	public String getDescription() {
		return xp() + " " + skill.label() + " XP";
	}
}
