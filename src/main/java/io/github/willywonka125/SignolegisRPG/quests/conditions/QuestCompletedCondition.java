package io.github.willywonka125.SignolegisRPG.quests.conditions;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.quests.Condition;
import io.github.willywonka125.SignolegisRPG.quests.Quest;
import io.github.willywonka125.SignolegisRPG.quests.progress.PlayerQuestData;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * QUEST_COMPLETED: the player has completed another quest, at least "times" times (default 1).
 * <pre>{ type: QUEST_COMPLETED, quest: bakery_delivery, times: 3 }</pre>
 */
public class QuestCompletedCondition implements Condition {

	private final Signolegis si;
	private final String questId;
	private final int times;

	public QuestCompletedCondition(ConfigurationSection section, Signolegis instance) {
		si = instance;
		questId = section.getString("quest");
		if (questId == null || questId.isBlank()) {
			throw new IllegalArgumentException("'quest' is required");
		}
		times = section.getInt("times", 1);
		if (times < 1) {
			throw new IllegalArgumentException("'times' must be at least 1");
		}
	}

	/** @return The required quest's id (checked after loading, once every quest is known). */
	public String getQuestId() {
		return questId;
	}

	@Override
	public boolean test(Player player) {
		PlayerQuestData.Completion done = si.getQuestManager().getData(player).getCompletion(questId);
		return done != null && done.count() >= times;
	}

	@Override
	public String getDescription() {
		Quest quest = si.getQuestRegister().getQuest(questId);
		return "Complete '" + (quest != null ? Text.strip(quest.getName()) : questId) + "'" + (times > 1 ? " " + times + " times" : "");
	}
}
