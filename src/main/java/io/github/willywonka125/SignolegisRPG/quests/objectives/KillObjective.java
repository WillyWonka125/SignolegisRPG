package io.github.willywonka125.SignolegisRPG.quests.objectives;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.EntityType;

import io.github.willywonka125.SignolegisRPG.quests.Objective;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * KILL: kill an amount of a mob type (counted).
 * <pre>{ type: KILL, entity: ZOMBIE, amount: 10 }</pre>
 * entity is optional (any mob if left out). Optional: description.
 */
public class KillObjective implements Objective {

	private final EntityType entity; // null = any
	private final int amount;
	private final String description;

	public KillObjective(ConfigurationSection section) {
		String entityName = section.getString("entity");
		if (entityName == null) {
			entity = null;
		} else {
			try {
				entity = EntityType.valueOf(entityName.toUpperCase());
			} catch (IllegalArgumentException ex) {
				throw new IllegalArgumentException("unknown entity '" + entityName + "'");
			}
		}
		amount = section.getInt("amount", 1);
		if (amount < 1) {
			throw new IllegalArgumentException("amount must be at least 1");
		}
		String what = entity == null ? "any mob" : Text.pretty(entity.name());
		description = section.getString("description", "Kill " + what + (amount > 1 ? " x" + amount : ""));
	}

	/** @return true if killing this entity type counts. */
	public boolean matches(EntityType type) {
		return entity == null || entity == type;
	}

	@Override
	public int getRequired() {
		return amount;
	}

	@Override
	public String getDescription() {
		return description;
	}

	/** 1 + 1 per 5 mobs. */
	@Override
	public double complexity() {
		return 1 + amount / 5.0;
	}
}
