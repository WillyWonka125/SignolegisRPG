package io.github.willywonka125.SignolegisRPG.quests;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import io.github.willywonka125.SignolegisRPG.quests.progress.ActiveQuest;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * Builds the item icons and hover text shared by the quest menus.
 */
public final class QuestMenuItems {

	private QuestMenuItems() {
	}

	/** @return An icon with a name and hover lines. */
	public static ItemStack item(Material material, String name, List<String> lore) {
		ItemStack item = new ItemStack(material);
		ItemMeta meta = item.getItemMeta();
		if (meta != null) {
			meta.setDisplayName(name);
			meta.setLore(lore);
			hideExtras(meta);
			item.setItemMeta(meta);
		}
		return item;
	}

	/**
	 * Hides vanilla tooltip extras (attributes, enchantments, book contents) so only our name and lore show.
	 * Not ItemFlag.values(): newer versions include HIDE_LORE, which hides our text.
	 * <p>
	 * HIDE_ATTRIBUTES only hides attributes the item sets itself, not an item type's built-in ones (e.g. a
	 * player head's "Waypoint Transmit Range"). Giving the item one harmless attribute of its own replaces the
	 * built-in ones, and the flag then hides that.
	 */
	public static void hideExtras(ItemMeta meta) {
		meta.addAttributeModifier(Attribute.LUCK, new AttributeModifier(new NamespacedKey("signolegis", "menu_icon"), 0,
				AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.ANY));
		meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_STORED_ENCHANTMENTS,
				ItemFlag.HIDE_WRITABLE_BOOK_CONTENT);
	}

	/** Adds the quest's description (if any), word-wrapped. */
	public static void addDescription(List<String> lore, Quest quest) {
		String description = Text.color(quest.getDescription());
		if (description == null || description.isBlank()) {
			return;
		}
		for (String line : wrap(description, 38)) {
			lore.add(ChatColor.GRAY + line);
		}
	}

	/** Adds "Rewards:" and one line per listed reward (rewards without a description are hidden). */
	public static void addRewards(List<String> lore, Quest quest) {
		addRewards(lore, quest, null);
	}

	/** Same, as this player would get them (XP and gear follow their level); player null = as written. */
	public static void addRewards(List<String> lore, Quest quest, org.bukkit.entity.Player player) {
		List<String> lines = new ArrayList<>();
		for (Reward reward : quest.getRewards()) {
			String text = player != null ? reward.getDescription(player) : reward.getDescription();
			if (text != null) {
				lines.add(ChatColor.GREEN + " + " + Text.strip(text));
			}
		}
		if (!lines.isEmpty()) {
			lore.add("");
			lore.add(ChatColor.YELLOW + "Rewards:");
			lore.addAll(lines);
		}
	}

	/** Adds "Stage x/y: ..." and the current stage's objectives with progress. */
	static void addStage(List<String> lore, QuestManager qm, Player player, Quest quest, ActiveQuest aq) {
		Stage stage = qm.currentStage(quest, aq);
		if (stage == null) {
			return;
		}
		lore.add("");
		lore.add(ChatColor.YELLOW + quest.stageLabel(aq.getStage(), aq.getStep()) + ": "
				+ ChatColor.WHITE + Text.strip(stage.getDescription()));
		for (Map.Entry<String, Objective> e : stage.getObjectives().entrySet()) {
			lore.add(qm.objectiveLine(player, aq, e.getKey(), e.getValue()));
		}
	}

	/**
	 * Splits text into lines of at most about maxLength visible characters, on spaces. Each line starts with the
	 * color and format codes the one before it ended with.
	 */
	public static List<String> wrap(String text, int maxLength) {
		List<String> lines = new ArrayList<>();
		StringBuilder line = new StringBuilder();
		int width = 0; // visible characters on the line
		for (String word : text.split(" ")) {
			int length = ChatColor.stripColor(word).length();
			if (width > 0 && width + 1 + length > maxLength) {
				lines.add(line.toString());
				line = new StringBuilder(ChatColor.getLastColors(line.toString()));
				width = 0;
			} else if (line.length() > 0 && width > 0) {
				line.append(' ');
				width++;
			}
			line.append(word);
			width += length;
		}
		if (width > 0) {
			lines.add(line.toString());
		}
		return lines;
	}
}
