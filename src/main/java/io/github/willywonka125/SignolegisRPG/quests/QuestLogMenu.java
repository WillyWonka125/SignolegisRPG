package io.github.willywonka125.SignolegisRPG.quests;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.quests.progress.ActiveQuest;
import io.github.willywonka125.SignolegisRPG.quests.progress.PlayerQuestData;
import io.github.willywonka125.SignolegisRPG.util.Menu;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * The player's quest log (/quests).
 * <ul>
 * <li>Top row: player head with stats.</li>
 * <li>Then active quests (writable books) with the current stage and progress.
 * Left-click to show it in the HUD (boss bar / sidebar); shift + right-click twice to abandon.</li>
 * <li>Then completed quests (enchanted books) with completion count and cooldown.</li>
 * </ul>
 */
public class QuestLogMenu implements Menu {

	private static final int HEAD_SLOT = 4;
	private static final int FIRST_QUEST_SLOT = 9;
	private static final long ABANDON_CONFIRM_MS = 5000;

	private final Signolegis si;
	private final QuestManager qm;
	private final Player player;
	private final Inventory inv;
	/** Which active quest is in which slot. */
	private final Map<Integer, String> activeSlots = new HashMap<>();
	private String pendingAbandon = null;
	private long pendingAbandonTime = 0;

	public QuestLogMenu(Signolegis instance, Player player) {
		this.si = instance;
		this.qm = si.getQuestManager();
		this.player = player;
		this.inv = Bukkit.createInventory(this, 54, "Quest Log");
		draw();
	}

	private void draw() {
		inv.clear();
		activeSlots.clear();
		PlayerQuestData data = qm.getData(player);
		QuestRegister qr = si.getQuestRegister();

		// Player head with stats
		ItemStack head = new ItemStack(Material.PLAYER_HEAD);
		if (head.getItemMeta() instanceof SkullMeta skull) {
			skull.setOwningPlayer(player);
			skull.setDisplayName(ChatColor.GOLD + "" + ChatColor.BOLD + player.getName());
			skull.setLore(List.of(
					ChatColor.GREEN + "Active quests: " + ChatColor.WHITE + data.getActive().size(),
					ChatColor.GREEN + "Quests completed: " + ChatColor.WHITE + data.getTotalCompleted()));
			QuestMenuItems.hideExtras(skull);
			head.setItemMeta(skull);
		}
		inv.setItem(HEAD_SLOT, head);

		int slot = FIRST_QUEST_SLOT;

		// Active quests
		for (ActiveQuest aq : data.getActive().values()) {
			if (slot >= inv.getSize()) {
				break;
			}
			Quest quest = qr.getQuest(aq.getQuestId());
			if (quest == null) {
				continue; // removed from quests.yml; progress is kept in case it comes back
			}
			List<String> lore = new ArrayList<>();
			QuestMenuItems.addDescription(lore, quest);
			QuestMenuItems.addStage(lore, qm, player, quest, aq);
			QuestMenuItems.addRewards(lore, quest);
			lore.add("");
			boolean tracked = aq.getQuestId().equals(data.getTracked());
			lore.add(tracked ? ChatColor.AQUA + "▶ Shown on your screen" : ChatColor.DARK_GRAY + "Left-click to show on your screen");
			boolean confirming = aq.getQuestId().equals(pendingAbandon)
					&& System.currentTimeMillis() - pendingAbandonTime < ABANDON_CONFIRM_MS;
			lore.add(confirming ? ChatColor.RED + "" + ChatColor.BOLD + "Shift + right-click again to abandon!"
					: ChatColor.DARK_GRAY + "Shift + right-click to abandon");
			inv.setItem(slot, QuestMenuItems.item(Material.WRITABLE_BOOK, ChatColor.GOLD + Text.color(quest.getName()), lore));
			activeSlots.put(slot, aq.getQuestId());
			slot++;
		}

		// Completed quests
		for (Map.Entry<String, PlayerQuestData.Completion> e : data.getCompleted().entrySet()) {
			if (slot >= inv.getSize()) {
				break;
			}
			Quest quest = qr.getQuest(e.getKey());
			if (quest == null || data.isActive(quest.getId())) {
				continue;
			}
			List<String> lore = new ArrayList<>();
			QuestMenuItems.addDescription(lore, quest);
			lore.add("");
			int count = e.getValue().count();
			lore.add(ChatColor.DARK_GREEN + "Completed" + (count > 1 ? " " + count + " times" : ""));
			if (!qm.isFinishedForGood(player, quest)) {
				String reason = qm.whyCannotStart(player, quest);
				lore.add(reason == null ? ChatColor.GREEN + "Available again" : ChatColor.GRAY + reason);
			}
			inv.setItem(slot, QuestMenuItems.item(Material.ENCHANTED_BOOK, ChatColor.GREEN + Text.color(quest.getName()), lore));
			slot++;
		}
	}

	@Override
	public void handleClick(HumanEntity who, int slot, ClickType click) {
		String questId = activeSlots.get(slot);
		if (questId == null || !who.equals(player)) {
			return;
		}
		if (click == ClickType.LEFT) {
			qm.track(player, questId);
			draw();
			return;
		}
		if (click != ClickType.SHIFT_RIGHT) {
			return;
		}
		long now = System.currentTimeMillis();
		if (questId.equals(pendingAbandon) && now - pendingAbandonTime < ABANDON_CONFIRM_MS) {
			pendingAbandon = null;
			qm.abandon(player, questId);
		} else {
			pendingAbandon = questId;
			pendingAbandonTime = now;
		}
		draw();
	}

	@Override
	public Inventory getInventory() {
		return inv;
	}
}
