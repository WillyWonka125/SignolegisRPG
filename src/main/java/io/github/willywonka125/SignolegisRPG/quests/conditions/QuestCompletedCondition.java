package io.github.willywonka125.SignolegisRPG.quests.conditions;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.quests.Condition;
import io.github.willywonka125.SignolegisRPG.quests.Quest;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * QUEST_COMPLETED: the player has completed another quest (at least once).
 * <pre>{ type: QUEST_COMPLETED, quest: meet_the_baker }</pre>
 */
public class QuestCompletedCondition implements Condition {

	private final Signolegis si;
	private final String questId;

	public QuestCompletedCondition(ConfigurationSection section, Signolegis instance) {
		si = instance;
		questId = section.getString("quest");
		if (questId == null || questId.isBlank()) {
			throw new IllegalArgumentException("'quest' is required");
		}
	}

	/** @return The required quest's id (checked after loading, once every quest is known). */
	public String getQuestId() {
		return questId;
	}

	@Override
	public boolean test(Player player) {
		return si.getQuestManager().getData(player).getCompletion(questId) != null;
	}

	@Override
	public String getDescription() {
		Quest quest = si.getQuestRegister().getQuest(questId);
		return "Complete '" + (quest != null ? Text.strip(quest.getName()) : questId) + "'";
	}
}
