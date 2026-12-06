package io.github.willywonka125.SignolegisRPG.quests;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One step of a quest. Complete when all of its objectives are complete.
 */
public class Stage {

	private final String description;
	private final Map<String, Objective> objectives;

	/**
	 * @param description Shown in the quest log.
	 * @param objectives Objectives by their id from quests.yml, in order.
	 */
	public Stage(String description, Map<String, Objective> objectives) {

		this.description = description;
		// Map.copyOf would lose the order; LinkedHashMap keeps it.
		this.objectives = Collections.unmodifiableMap(new LinkedHashMap<>(objectives));

	}

	public String getDescription() {
		return description;
	}

	/** @return Objectives by id, in the order they are listed in quests.yml. */
	public Map<String, Objective> getObjectives() {
		return objectives;
	}

}
