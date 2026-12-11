package io.github.willywonka125.SignolegisRPG.quests.conditions;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import io.github.willywonka125.SignolegisRPG.quests.Condition;

/**
 * LEVEL: the player is at least this SignolegisRPG level (not the vanilla XP level).
 * <pre>{ type: LEVEL, level: 5 }</pre>
 */
public class LevelCondition implements Condition {

	private final int level;

	public LevelCondition(ConfigurationSection section) {
		level = section.getInt("level", 0);
		if (level < 1) {
			throw new IllegalArgumentException("'level' must be at least 1");
		}
	}

	@Override
	public boolean test(Player player) {
		return org.bukkit.plugin.java.JavaPlugin.getPlugin(io.github.willywonka125.SignolegisRPG.Signolegis.class).getLevels().getLevel(player) >= level;
	}

	@Override
	public String getDescription() {
		return "Level " + level;
	}
}
