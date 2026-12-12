package io.github.willywonka125.SignolegisRPG.quests;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;

import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.quests.progress.ActiveQuest;
import io.github.willywonka125.SignolegisRPG.util.Menu;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * Menu for an NPC that offers several quests. One icon per quest; hover for a rundown, click to hear the NPC's offer.
 * <ul>
 * <li>Book: available - click to hear the offer (with [Accept] in chat)</li>
 * <li>Writable book: in progress (shows the current stage)</li>
 * <li>Enchanted book: completed for good</li>
 * <li>Barrier: locked (shows why: prerequisites, cooldown)</li>
 * </ul>
 */
public class QuestGiverMenu implements Menu {

	private final Signolegis si;
	private final QuestManager qm;
	private final Player player;
	private final int npcId;
	private final String npcName;
	private final List<Quest> quests;
	private final Inventory inv;

	/**
	 * @param quests The NPC's quests (at most 54 are shown).
	 */
	public QuestGiverMenu(Signolegis instance, Player player, int npcId, String npcName, List<Quest> quests) {
		this.si = instance;
		this.qm = si.getQuestManager();
		this.player = player;
		this.npcId = npcId;
		this.npcName = npcName;
		this.quests = new ArrayList<>(quests.subList(0, Math.min(quests.size(), 54)));
		int rows = Math.max(1, (this.quests.size() + 8) / 9);
		this.inv = Bukkit.createInventory(this, rows * 9, npcName + "'s Quests");
		draw();
	}

	private void draw() {
		inv.clear();
		for (int slot = 0; slot < quests.size(); slot++) {
			Quest quest = quests.get(slot);
			List<String> lore = new ArrayList<>();
			QuestMenuItems.addDescription(lore, quest);
			ActiveQuest active = qm.getData(player).getActive(quest.getId());
			String reason = active == null ? qm.whyCannotStart(player, quest) : null;
			Material icon;

			if (active != null) {
				icon = Material.WRITABLE_BOOK;
				QuestMenuItems.addStage(lore, qm, player, quest, active);
				lore.add("");
				lore.add(ChatColor.AQUA + "In progress");
			} else if (reason == null) {
				icon = Material.BOOK;
				QuestMenuItems.addRewards(lore, quest, player);
				lore.add("");
				lore.add(ChatColor.GREEN + "Click to talk about this quest");
			} else if (qm.isFinishedForGood(player, quest)) {
				icon = Material.ENCHANTED_BOOK;
				lore.add("");
				lore.add(ChatColor.DARK_GREEN + "Completed");
			} else {
				icon = Material.BARRIER;
				QuestMenuItems.addRewards(lore, quest, player);
				lore.add("");
				lore.add(ChatColor.RED + reason);
			}
			inv.setItem(slot, QuestMenuItems.item(icon, ChatColor.GOLD + Text.color(quest.getName()), lore));
		}
	}

	@Override
	public void handleClick(HumanEntity who, int slot, ClickType click) {
		if (slot < 0 || slot >= quests.size() || !who.equals(player)) {
			return;
		}
		Quest quest = quests.get(slot);
		if (qm.getData(player).isActive(quest.getId())) {
			return;
		}
		String reason = qm.whyCannotStart(player, quest);
		if (reason != null) {
			Chat.send(player, ChatColor.RED + reason);
			return;
		}
		// Close first (next tick: closing inside a click event is unreliable), then the NPC makes the offer in chat.
		Bukkit.getScheduler().runTask(si, () -> {
			player.closeInventory();
			qm.offerInChat(player, quest, npcId, npcName);
		});
	}

	@Override
	public Inventory getInventory() {
		return inv;
	}
}
