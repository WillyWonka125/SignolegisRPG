package io.github.willywonka125.SignolegisRPG.chests;

/**
 * How a TIMER refill counts time (data.yml: refill.timer_reset_mode).
 * <ul>
 * <li>FIXED: one schedule shared by everyone, starting the first time anyone opens the chest.</li>
 * <li>ROLLING: counted from each owner's own last refill.</li>
 * <li>ONCE: a single refill, the first time the timer runs out.</li>
 * </ul>
 * Older names still load: player and group mean ROLLING, never means ONCE.
 */
public enum TimerResetMode {
	FIXED, ROLLING, ONCE;

	/** @return The mode for an old or new name (any case), or null if unknown. */
	public static TimerResetMode parse(String raw) {
		return switch (raw.toUpperCase()) {
			case "FIXED" -> FIXED;
			case "ROLLING", "PLAYER", "GROUP" -> ROLLING;
			case "ONCE", "NEVER" -> ONCE;
			default -> null;
		};
	}
}
