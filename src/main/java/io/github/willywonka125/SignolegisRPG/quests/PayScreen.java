package io.github.willywonka125.SignolegisRPG.quests;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.quests.objectives.PayObjective;
import io.github.willywonka125.SignolegisRPG.quests.progress.ActiveQuest;
import io.github.willywonka125.SignolegisRPG.quests.rewards.MoneyReward;
import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * The confirm screen of a PAY objective: Pay or Cancel. The money is taken and the progress saved in the
 * same click, and only while the objective is still unfinished, so it can't be taken twice.
 */
public class PayScreen implements Listener {

	private static final int PAY = 11, INFO = 13, CANCEL = 15, BACK = 22;

	private static final class Holder implements InventoryHolder {
		Inventory inv;
		String questId;
		int stage;
		String objectiveId;
		Runnable onPaid;
		boolean done;

		@Override
		public Inventory getInventory() {
			return inv;
		}
	}

	private final Signolegis si;

	public PayScreen(Signolegis si) {
		this.si = si;
	}

	/** @return What the player has, or -1 without an economy. */
	private static double balance(Object economy, Player player) {
		if (economy == null) {
			return -1;
		}
		try {
			return MoneyReward.balance(economy, player);
		} catch (ReflectiveOperationException ex) {
			return -1;
		}
	}

	/**
	 * Opens the screen for the first PAY objective of this NPC that the player can afford.
	 * @return true if a screen opened. If they can't afford any, they are told.
	 */
	public boolean openFor(Player player, int npcId, String npcName) {
		QuestManager qm = si.getQuestManager();
		for (ActiveQuest aq : qm.getData(player).getActive().values()) {
			Stage stage = qm.currentStage(si.getQuestRegister().getQuest(aq.getQuestId()), aq);
			if (stage == null) {
				continue;
			}
			for (Map.Entry<String, Objective> e : stage.getObjectives().entrySet()) {
				if (e.getValue() instanceof PayObjective p && p.getNpcId() == npcId && aq.getProgress(e.getKey()) < p.getRequired()) {
					String questId = aq.getQuestId(), objectiveId = e.getKey();
					return open(player, questId, aq.getStage(), objectiveId, npcName,
							() -> qm.completeObjective(player, questId, objectiveId));
				}
			}
		}
		return false;
	}

	/** @param onPaid Run once the money has been taken and the progress saved. @return false if nothing opened. */
	boolean open(Player player, String questId, int stage, String objectiveId, String npcName, Runnable onPaid) {
		Holder h = new Holder();
		h.questId = questId;
		h.stage = stage;
		h.objectiveId = objectiveId;
		h.onPaid = onPaid;
		PayObjective p = objective(player, h);
		if (p == null) {
			return false;
		}
		Object economy = MoneyReward.economy();
		double has = balance(economy, player);
		ActiveQuest aq = si.getQuestManager().getData(player).getActive(questId);
		boolean canGoBack = aq != null && aq.getChoicePoint() != null;
		boolean affordable = has >= p.getAmount();
		if (!affordable && !canGoBack) {
			QuestManager.speak(player, npcName, has < 0 ? "I can't take payments right now."
					: "That's " + MoneyReward.format(economy, p.getAmount()) + ". You only have " + MoneyReward.format(economy, has) + ".");
			return false;
		}
		h.inv = Bukkit.createInventory(h, 27, "Pay " + Text.strip(npcName));
		h.inv.setItem(PAY, QuestMenuItems.item(Material.LIME_CONCRETE,
				(affordable ? ChatColor.GREEN : ChatColor.RED) + "Pay " + MoneyReward.format(economy, p.getAmount()),
				new ArrayList<>(affordable ? List.of() : List.of(ChatColor.GRAY + "You can't afford this."))));
		if (!affordable) {
			h.inv.getItem(PAY).setType(Material.GRAY_CONCRETE);
		}
		if (canGoBack) {
			h.inv.setItem(BACK, QuestMenuItems.item(Material.ARROW, ChatColor.YELLOW + "Go back to your last choice",
					new ArrayList<>(List.of(ChatColor.GRAY + "Choose differently instead of paying."))));
		}
		h.inv.setItem(INFO, QuestMenuItems.item(Material.GOLD_INGOT, ChatColor.GOLD + MoneyReward.format(economy, p.getAmount()),
				new ArrayList<>(List.of(ChatColor.GRAY + "You have " + MoneyReward.format(economy, has) + "."))));
		h.inv.setItem(CANCEL, QuestMenuItems.item(Material.BARRIER, ChatColor.RED + "Cancel", new ArrayList<>()));
		player.openInventory(h.inv);
		return true;
	}

	/** @return The objective the screen is for, or null if the quest has moved on or it's paid. */
	private PayObjective objective(Player player, Holder h) {
		QuestManager qm = si.getQuestManager();
		ActiveQuest aq = qm.getData(player).getActive(h.questId);
		if (aq == null || aq.getStage() != h.stage) {
			return null;
		}
		Stage stage = qm.currentStage(si.getQuestRegister().getQuest(h.questId), aq);
		return stage != null && stage.getObjectives().get(h.objectiveId) instanceof PayObjective p
				&& aq.getProgress(h.objectiveId) < p.getRequired() ? p : null;
	}

	@EventHandler
	public void onDrag(InventoryDragEvent e) {
		if (e.getView().getTopInventory().getHolder() instanceof Holder) {
			e.setCancelled(true);
		}
	}

	@EventHandler
	public void onClick(InventoryClickEvent e) {
		if (!(e.getView().getTopInventory().getHolder() instanceof Holder h) || !(e.getWhoClicked() instanceof Player player)) {
			return;
		}
		e.setCancelled(true);
		int slot = e.getRawSlot();
		if (h.done || slot != PAY && slot != CANCEL && (slot != BACK || h.inv.getItem(BACK) == null)) {
			return;
		}
		h.done = true;
		// Next tick: an inventory can't be closed from inside its own click.
		Bukkit.getScheduler().runTask(si, () -> {
			if (player.getOpenInventory().getTopInventory().getHolder() == h) {
				player.closeInventory();
			}
			if (slot == PAY && player.isOnline()) {
				pay(player, h);
			} else if (slot == BACK && player.isOnline() && objective(player, h) != null) {
				si.getQuestManager().goBack(player, h.questId);
			}
		});
	}

	private void pay(Player player, Holder h) {
		PayObjective p = objective(player, h);
		if (p == null) {
			return;
		}
		Object economy = MoneyReward.economy();
		try {
			if (economy == null || MoneyReward.balance(economy, player) < p.getAmount()
					|| !MoneyReward.withdraw(economy, player, p.getAmount())) {
				Chat.send(player, ChatColor.RED + "The payment didn't go through; nothing was taken.");
				return;
			}
		} catch (ReflectiveOperationException ex) {
			si.getLogger().warning("PAY for " + player.getName() + " failed: " + ex);
			Chat.send(player, ChatColor.RED + "The payment didn't go through.");
			return;
		}
		// Saved at once, before anything else can go wrong, so it's never charged again.
		si.getQuestManager().markPaid(player, h.questId, h.objectiveId);
		player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_TRADE, 1f, 1f);
		Chat.send(player, ChatColor.GREEN + "Paid " + MoneyReward.format(economy, p.getAmount()) + ".");
		h.onPaid.run();
	}
}
