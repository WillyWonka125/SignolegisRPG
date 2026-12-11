package io.github.willywonka125.SignolegisRPG.quests.objectives;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import io.github.willywonka125.SignolegisRPG.quests.Objective;
import io.github.willywonka125.SignolegisRPG.quests.progress.ActiveQuest;

/**
 * LEVEL: reach a SignolegisRPG level (live; not the vanilla XP level).
 * <pre>{ type: LEVEL, level: 10 }</pre>
 * Optional: description.
 */
public class LevelObjective implements Objective {

	private final int level;
	private final String description;

	public LevelObjective(ConfigurationSection section) {
		level = section.getInt("level", 0);
		if (level < 1) {
			throw new IllegalArgumentException("'level' must be at least 1");
		}
		description = section.getString("description", "Reach level " + level);
	}

	@Override
	public int liveProgress(Player player, ActiveQuest quest) {
		return org.bukkit.plugin.java.JavaPlugin.getPlugin(io.github.willywonka125.SignolegisRPG.Signolegis.class).getLevels().getLevel(player);
	}

	/** "level 7/10" so it isn't read as a count of something. */
	@Override
	public String formatProgress(int progress) {
		return "level " + progress + "/" + level;
	}

	@Override
	public int getRequired() {
		return level;
	}

	@Override
	public String getDescription() {
		return description;
	}

	@Override
	public double complexity() {
		return 0;
	}
}
