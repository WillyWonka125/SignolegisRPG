package io.github.willywonka125.SignolegisRPG.quests.objectives;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import io.github.willywonka125.SignolegisRPG.quests.Objective;
import io.github.willywonka125.SignolegisRPG.quests.progress.ActiveQuest;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * WAIT: wait some time after the stage starts (live; counts while offline too).
 * <pre>{ type: WAIT, seconds: 3600 }</pre>
 * Optional: description (e.g. "Let the bread bake").
 */
public class WaitObjective implements Objective {

	private final int seconds;
	private final String description;

	public WaitObjective(ConfigurationSection section) {
		seconds = section.getInt("seconds", 0);
		if (seconds < 1) {
			throw new IllegalArgumentException("'seconds' must be at least 1");
		}
		description = section.getString("description", "Wait " + Text.formatDuration(seconds));
	}

	@Override
	public int liveProgress(Player player, ActiveQuest quest) {
		long waited = (System.currentTimeMillis() - quest.getStageStartedAt()) / 1000;
		return (int) Math.min(waited, seconds);
	}

	/** "1m 52s left" instead of a bare seconds count. */
	@Override
	public String formatProgress(int progress) {
		int left = seconds - progress;
		return left <= 0 ? "done" : Text.formatDuration(left) + " left";
	}

	@Override
	public int getRequired() {
		return seconds;
	}

	@Override
	public String getDescription() {
		return description;
	}

	/** 0.25 + 1 per 30 minutes, at most 1.5: waiting isn't much work. */
	@Override
	public double complexity() {
		return Math.min(1.5, 0.25 + seconds / 1800.0);
	}
}
