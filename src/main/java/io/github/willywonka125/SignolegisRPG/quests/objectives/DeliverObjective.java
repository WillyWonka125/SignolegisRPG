package io.github.willywonka125.SignolegisRPG.quests.objectives;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import io.github.willywonka125.SignolegisRPG.quests.ItemSpec;
import io.github.willywonka125.SignolegisRPG.quests.Npcs;
import io.github.willywonka125.SignolegisRPG.quests.Objective;
import io.github.willywonka125.SignolegisRPG.quests.QuestWorth;

/**
 * DELIVER: right-click a Citizens NPC while carrying items; the items are taken (counted).
 * <pre>{ type: DELIVER, npc: 12, items: [ { material: WHEAT, amount: 16 } ] }</pre>
 * Optional: description.
 */
public class DeliverObjective implements Objective {

	private final int npc;
	private final List<ItemSpec> items;
	private final String description; // null = generated with the current NPC name

	public DeliverObjective(ConfigurationSection section) {
		if (!section.isInt("npc") || section.getInt("npc") < 0) {
			throw new IllegalArgumentException("'npc' must be a Citizens NPC id");
		}
		npc = section.getInt("npc");
		items = ItemSpec.parseList(section, "items");
		description = section.getString("description");
	}

	public int getNpcId() {
		return npc;
	}

	/** @return true if the player carries all the items. */
	public boolean hasItems(Player player) {
		for (ItemSpec item : items) {
			if (item.count(player.getInventory()) < item.getAmount()) {
				return false;
			}
		}
		return true;
	}

	/** Takes the items from the player. Check {@link #hasItems} first. */
	public void takeItems(Player player) {
		for (ItemSpec item : items) {
			item.remove(player.getInventory());
		}
	}

	/** @return What the player is still missing, e.g. "4 Wheat". */
	public String describeMissing(Player player) {
		List<String> missing = new ArrayList<>();
		for (ItemSpec item : items) {
			int have = item.count(player.getInventory());
			if (have < item.getAmount()) {
				missing.add((item.getAmount() - have) + " more " + item.label());
			}
		}
		return String.join(", ", missing);
	}

	@Override
	public int getRequired() {
		return 1;
	}

	@Override
	public String getDescription() {
		return description != null ? description : "Deliver " + ItemSpec.describe(items) + " to " + Npcs.name(npc);
	}

	/** 0.25 + what the items are worth (quest items count nothing: finding them already did; see QuestWorth). */
	@Override
	public double complexity() {
		return 0.25 + QuestWorth.itemPoints(items);
	}
}
