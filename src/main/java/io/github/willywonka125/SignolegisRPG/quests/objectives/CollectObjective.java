package io.github.willywonka125.SignolegisRPG.quests.objectives;

import java.util.List;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import io.github.willywonka125.SignolegisRPG.quests.ItemSpec;
import io.github.willywonka125.SignolegisRPG.quests.Objective;
import io.github.willywonka125.SignolegisRPG.quests.QuestWorth;
import io.github.willywonka125.SignolegisRPG.quests.progress.ActiveQuest;

/**
 * COLLECT: have items in your inventory (live; nothing is taken).
 * <pre>{ type: COLLECT, items: [ { material: WHEAT, amount: 16 } ] }</pre>
 * Progress is the number of matching items carried (up to the amounts needed). Optional: description.
 */
public class CollectObjective implements Objective {

	private final List<ItemSpec> items;
	private final int required;
	private final String description;

	public CollectObjective(ConfigurationSection section) {
		items = ItemSpec.parseList(section, "items");
		int total = 0;
		for (ItemSpec item : items) {
			total += item.getAmount();
		}
		required = total;
		description = section.getString("description", "Collect " + ItemSpec.describe(items));
	}

	@Override
	public int liveProgress(Player player, ActiveQuest quest) {
		int progress = 0;
		for (ItemSpec item : items) {
			progress += Math.min(item.count(player.getInventory()), item.getAmount());
		}
		return progress;
	}

	@Override
	public int getRequired() {
		return required;
	}

	@Override
	public String getDescription() {
		return description;
	}

	/** 0.25 + what the items are worth (64 wheat ~1.6, 10 diamonds ~6.3; see QuestWorth). */
	@Override
	public double complexity() {
		return 0.25 + QuestWorth.itemPoints(items);
	}
}
