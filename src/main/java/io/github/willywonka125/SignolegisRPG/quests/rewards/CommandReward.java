package io.github.willywonka125.SignolegisRPG.quests.rewards;

import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import io.github.willywonka125.SignolegisRPG.quests.Reward;

/**
 * COMMAND: run a command from the console. {player} is replaced with the player's name.
 * <pre>{ type: COMMAND, command: "give {player} diamond 1", description: "A diamond" }</pre>
 * description is optional; without it the reward isn't listed in menus (commands are often behind-the-scenes).
 */
public class CommandReward implements Reward {

	private final String command;
	private final String description;

	public CommandReward(ConfigurationSection section) {
		String cmd = section.getString("command");
		if (cmd == null || cmd.isBlank()) {
			throw new IllegalArgumentException("'command' is required");
		}
		command = cmd.startsWith("/") ? cmd.substring(1) : cmd;
		description = section.getString("description");
	}

	@Override
	public void give(Player player) {
		Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command.replace("{player}", player.getName()));
	}

	/** @return The description from quests.yml, or null (not shown in menus). */
	@Override
	public String getDescription() {
		return description;
	}
}
