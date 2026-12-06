package io.github.willywonka125.SignolegisRPG.quests.conditions;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import io.github.willywonka125.SignolegisRPG.quests.Condition;

/**
 * PERMISSION: the player has a permission (e.g. a group permission, signolegis.group.&lt;name&gt;).
 * <pre>{ type: PERMISSION, permission: "signolegis.group.townsfolk", description: "Be one of the townsfolk" }</pre>
 * description is optional but recommended: it's what players see when the quest is locked.
 */
public class PermissionCondition implements Condition {

	private final String permission;
	private final String description;

	public PermissionCondition(ConfigurationSection section) {
		permission = section.getString("permission");
		if (permission == null || permission.isBlank()) {
			throw new IllegalArgumentException("'permission' is required");
		}
		description = section.getString("description", "Permission " + permission);
	}

	@Override
	public boolean test(Player player) {
		return player.hasPermission(permission);
	}

	@Override
	public String getDescription() {
		return description;
	}
}
