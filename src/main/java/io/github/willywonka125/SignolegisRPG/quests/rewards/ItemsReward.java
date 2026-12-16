package io.github.willywonka125.SignolegisRPG.quests.rewards;

import java.util.List;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import io.github.willywonka125.SignolegisRPG.quests.ItemSpec;
import io.github.willywonka125.SignolegisRPG.quests.Reward;

/**
 * ITEMS: give items. Anything that doesn't fit in the inventory is dropped at the player's feet.
 * <pre>{ type: ITEMS, items: [ { material: BREAD, amount: 8 } ] }</pre>
 */
public class ItemsReward implements Reward {

	private final List<ItemSpec> items;

	public ItemsReward(ConfigurationSection section) {
		items = ItemSpec.parseList(section, "items");
	}

	@Override
	public void give(Player player) {
		for (ItemSpec item : items) {
			for (ItemStack stack : item.createStacks()) {
				io.github.willywonka125.SignolegisRPG.core.Rewards.giveItem(player, stack);
			}
		}
	}

	@Override
	public String getDescription() {
		return ItemSpec.describe(items);
	}
}
