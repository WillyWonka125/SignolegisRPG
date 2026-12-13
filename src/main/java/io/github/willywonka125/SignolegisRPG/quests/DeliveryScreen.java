package io.github.willywonka125.SignolegisRPG.quests;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.progression.CustomEnchant;
import io.github.willywonka125.SignolegisRPG.progression.Gear;
import io.github.willywonka125.SignolegisRPG.quests.objectives.DeliverObjective;
import io.github.willywonka125.SignolegisRPG.quests.progress.ActiveQuest;
import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * The chest a player hands a DELIVER objective's items in with: they put items in (or press Auto-fill),
 * then Deliver takes what's needed. Everything else comes back when the screen closes, however it closes.
 * What is in an open screen is also kept in delivery_stash.yml and handed back on join after a crash.
 */
public class DeliveryScreen implements Listener {

	private static final int DEPOSIT = 45; // slots 0-44
	private static final int CANCEL = 45, NEEDED = 47, AUTO_FILL = 49, DELIVER = 51, SIZE = 54;

	private static final class Holder implements InventoryHolder {
		Inventory inv;
		String questId;
		int stage;
		String objectiveId;
		Runnable onDelivered;
		boolean done;

		@Override
		public Inventory getInventory() {
			return inv;
		}
	}

	private final Signolegis si;
	private final File stashFile;
	private final YamlConfiguration stash;

	public DeliveryScreen(Signolegis si) {
		this.si = si;
		stashFile = new File(si.getDataFolder(), "delivery_stash.yml");
		stash = YamlConfiguration.loadConfiguration(stashFile);
	}

	/** @return true if this is a delivery screen (quest items may be moved into it). */
	public static boolean isScreen(Inventory inv) {
		return inv.getHolder() instanceof Holder;
	}

	/** @param onDelivered Completes the objective; run once the items have been taken. */
	void open(Player player, String questId, int stage, String objectiveId, String npcName, Runnable onDelivered) {
		Holder h = new Holder();
		h.questId = questId;
		h.stage = stage;
		h.objectiveId = objectiveId;
		h.onDelivered = onDelivered;
		h.inv = Bukkit.createInventory(h, SIZE, "Deliver to " + Text.strip(npcName));
		for (int slot = DEPOSIT; slot < SIZE; slot++) {
			h.inv.setItem(slot, QuestMenuItems.item(Material.GRAY_STAINED_GLASS_PANE, " ", new ArrayList<>()));
		}
		h.inv.setItem(CANCEL, QuestMenuItems.item(Material.BARRIER, ChatColor.RED + "Cancel",
				new ArrayList<>(List.of(ChatColor.GRAY + "Takes your items back."))));
		h.inv.setItem(AUTO_FILL, QuestMenuItems.item(Material.HOPPER, ChatColor.AQUA + "Auto-fill",
				new ArrayList<>(List.of(ChatColor.GRAY + "Puts in what's needed from your",
						ChatColor.GRAY + "inventory, plainest items first."))));
		player.openInventory(h.inv);
		refresh(h);
	}

	/**
	 * Opens the screen for the first objective that wants items delivered to this NPC and that the player
	 * carries everything for.
	 * @param missing Gets the objectives for this NPC the player lacks items for.
	 * @return true if a screen opened.
	 */
	public boolean openFor(Player player, int npcId, String npcName, List<DeliverObjective> missing) {
		QuestManager qm = si.getQuestManager();
		for (ActiveQuest aq : qm.getData(player).getActive().values()) {
			Stage stage = qm.currentStage(si.getQuestRegister().getQuest(aq.getQuestId()), aq);
			if (stage == null) {
				continue;
			}
			for (var e : stage.getObjectives().entrySet()) {
				if (!(e.getValue() instanceof DeliverObjective d) || d.getNpcId() != npcId
						|| aq.getProgress(e.getKey()) >= d.getRequired()) {
					continue;
				}
				if (!d.hasItems(player)) {
					missing.add(d);
					continue;
				}
				String questId = aq.getQuestId(), objectiveId = e.getKey();
				open(player, questId, aq.getStage(), objectiveId, npcName,
						() -> qm.completeObjective(player, questId, objectiveId));
				return true;
			}
		}
		return false;
	}

	/** @return The objective the screen is for, or null if the quest has moved on. */
	private DeliverObjective objective(Player player, Holder h) {
		QuestManager qm = si.getQuestManager();
		ActiveQuest aq = qm.getData(player).getActive(h.questId);
		if (aq == null || aq.getStage() != h.stage) {
			return null;
		}
		Stage stage = qm.currentStage(si.getQuestRegister().getQuest(h.questId), aq);
		return stage != null && stage.getObjectives().get(h.objectiveId) instanceof DeliverObjective d
				&& aq.getProgress(h.objectiveId) < d.getRequired() ? d : null;
	}

	// -- Matching -----------------------------------

	/**
	 * Takes each spec's amount out of the stacks (changing them), the strictest specs and the plainest items
	 * first, so an "any" spec doesn't use up what a named one needs.
	 * @return How many of each spec are still missing.
	 */
	private int[] take(List<ItemSpec> specs, ItemStack[] stacks) {
		int[] missing = new int[specs.size()];
		for (int s : strictestFirst(specs)) {
			int left = specs.get(s).getAmount();
			for (int i : plainestFirst(specs.get(s), stacks)) {
				int n = Math.min(left, stacks[i].getAmount());
				stacks[i].setAmount(stacks[i].getAmount() - n);
				left -= n;
				if (left == 0) {
					break;
				}
			}
			missing[s] = left;
		}
		return missing;
	}

	private static int[] strictestFirst(List<ItemSpec> specs) {
		return IntStream.range(0, specs.size()).boxed()
				.sorted(Comparator.comparingInt((Integer i) -> specs.get(i).strictness()).reversed())
				.mapToInt(Integer::intValue).toArray();
	}

	private int[] plainestFirst(ItemSpec spec, ItemStack[] stacks) {
		return IntStream.range(0, stacks.length)
				.filter(i -> stacks[i] != null && stacks[i].getAmount() > 0 && spec.matches(stacks[i])).boxed()
				.sorted(Comparator.comparingInt((Integer i) -> worth(stacks[i])))
				.mapToInt(Integer::intValue).toArray();
	}

	/** How much a player would mind losing this one: 0 for a plain item. */
	private int worth(ItemStack item) {
		int score = 0;
		for (int level : item.getEnchantments().values()) {
			score += 100 * level;
		}
		ItemMeta meta = item.getItemMeta();
		if (meta != null) {
			score += (meta.hasDisplayName() ? 50 : 0) + (meta.hasLore() ? 1 : 0);
		}
		Gear gear = si.getGear();
		if (gear != null && Gear.isGear(item)) {
			score += 1000 * gear.getRarity(item).ordinal() + 10 * gear.getLevel(item);
			for (CustomEnchant e : CustomEnchant.values()) {
				score += 100 * gear.getCustom(item, e);
			}
		}
		return score;
	}

	private static ItemStack[] deposit(Holder h) {
		ItemStack[] out = new ItemStack[DEPOSIT];
		for (int i = 0; i < DEPOSIT; i++) {
			ItemStack item = h.inv.getItem(i);
			out[i] = item == null || item.getType().isAir() ? null : item.clone();
		}
		return out;
	}

	private void autoFill(Player player, Holder h, List<ItemSpec> specs) {
		boolean moved = false;
		for (int s : strictestFirst(specs)) {
			int want = take(specs, deposit(h))[s];
			ItemStack[] own = player.getInventory().getStorageContents();
			for (int slot : plainestFirst(specs.get(s), own)) {
				if (want <= 0) {
					break;
				}
				ItemStack from = own[slot].clone();
				int n = Math.min(want, from.getAmount());
				ItemStack part = from.clone();
				part.setAmount(n);
				// The bottom row is full, so this only fills the deposit slots.
				n -= h.inv.addItem(part).values().stream().mapToInt(ItemStack::getAmount).sum();
				if (n <= 0) {
					continue;
				}
				from.setAmount(from.getAmount() - n);
				player.getInventory().setItem(slot, from.getAmount() > 0 ? from : null);
				want -= n;
				moved = true;
			}
		}
		if (!moved) {
			Chat.send(player, ChatColor.GRAY + "You have nothing more to add.");
		}
		refresh(h);
	}

	private void deliver(Player player, Holder h, List<ItemSpec> specs) {
		ItemStack[] stacks = deposit(h);
		for (int missing : take(specs, stacks)) {
			if (missing > 0) {
				Chat.send(player, ChatColor.RED + "Not everything is in yet (see Still needed).");
				return;
			}
		}
		h.done = true;
		for (int i = 0; i < DEPOSIT; i++) {
			h.inv.setItem(i, stacks[i] == null || stacks[i].getAmount() <= 0 ? null : stacks[i]);
		}
		player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_YES, 1f, 1f);
		giveBack(player, h); // the extras
		// Next tick: an inventory can't be closed from inside its own click.
		Bukkit.getScheduler().runTask(si, () -> {
			if (player.getOpenInventory().getTopInventory().getHolder() == h) {
				player.closeInventory();
			}
			h.onDelivered.run();
		});
	}

	/** Updates the "needed" list and the Deliver button, and keeps the crash copy in step. */
	private void refresh(Holder h) {
		if (h.done || h.inv.getViewers().isEmpty() || !(h.inv.getViewers().get(0) instanceof Player player)) {
			return;
		}
		DeliverObjective d = objective(player, h);
		if (d == null) {
			return;
		}
		List<ItemSpec> specs = d.getItems();
		int[] missing = take(specs, deposit(h));
		List<String> lore = new ArrayList<>();
		boolean ready = true;
		for (int i = 0; i < specs.size(); i++) {
			ItemSpec spec = specs.get(i);
			ready &= missing[i] == 0;
			lore.add((missing[i] == 0 ? ChatColor.GREEN : ChatColor.RED) + (spec.getAmount() - missing[i] + " / " + spec.getAmount())
					+ ChatColor.WHITE + " " + spec.label());
		}
		h.inv.setItem(NEEDED, QuestMenuItems.item(Material.PAPER, ChatColor.YELLOW + "Still needed", lore));
		h.inv.setItem(DELIVER, QuestMenuItems.item(ready ? Material.LIME_CONCRETE : Material.RED_CONCRETE,
				ready ? ChatColor.GREEN + "Deliver" : ChatColor.RED + "Deliver (not ready)",
				new ArrayList<>(List.of(ChatColor.GRAY + "Takes only what's needed."))));
		keep(player.getUniqueId(), h);
	}

	// -- Events -------------------------------------

	@EventHandler
	public void onClick(InventoryClickEvent e) {
		if (!(e.getView().getTopInventory().getHolder() instanceof Holder h) || !(e.getWhoClicked() instanceof Player player)) {
			return;
		}
		int slot = e.getRawSlot();
		if (h.done || e.getAction() == InventoryAction.COLLECT_TO_CURSOR) {
			e.setCancelled(true); // double-click would pull the buttons
		} else if (slot >= DEPOSIT && slot < SIZE) {
			e.setCancelled(true);
			DeliverObjective d = objective(player, h);
			if (slot == CANCEL || d == null) {
				Bukkit.getScheduler().runTask(si, () -> player.closeInventory());
				return;
			}
			if (slot == AUTO_FILL) {
				autoFill(player, h, d.getItems());
			} else if (slot == DELIVER) {
				deliver(player, h, d.getItems());
			}
			return;
		}
		Bukkit.getScheduler().runTask(si, () -> refresh(h)); // after the items have moved
	}

	@EventHandler
	public void onDrag(InventoryDragEvent e) {
		if (!(e.getView().getTopInventory().getHolder() instanceof Holder h)) {
			return;
		}
		if (h.done || e.getRawSlots().stream().anyMatch(s -> s >= DEPOSIT && s < SIZE)) {
			e.setCancelled(true);
		}
		Bukkit.getScheduler().runTask(si, () -> refresh(h));
	}

	@EventHandler
	public void onClose(InventoryCloseEvent e) {
		if (e.getInventory().getHolder() instanceof Holder h && e.getPlayer() instanceof Player player) {
			giveBack(player, h);
		}
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent e) {
		if (e.getPlayer().getOpenInventory().getTopInventory().getHolder() instanceof Holder h) {
			giveBack(e.getPlayer(), h);
		}
	}

	/** The server normally closes the screen first; this is in case it doesn't. Before quest items are set aside. */
	@EventHandler(priority = EventPriority.LOW)
	public void onDeath(PlayerDeathEvent e) {
		Player player = e.getEntity();
		if (!(player.getOpenInventory().getTopInventory().getHolder() instanceof Holder h)) {
			return;
		}
		if (e.getKeepInventory()) {
			giveBack(player, h);
			return;
		}
		for (int i = 0; i < DEPOSIT; i++) {
			ItemStack item = h.inv.getItem(i);
			if (item != null && !item.getType().isAir()) {
				e.getDrops().add(item.clone());
				h.inv.setItem(i, null);
			}
		}
		forget(player.getUniqueId());
	}

	/** Hands back items left in a screen when the server stopped or crashed. */
	@EventHandler
	public void onJoin(PlayerJoinEvent e) {
		Player player = e.getPlayer();
		List<?> items = stash.getList(player.getUniqueId().toString());
		if (items == null) {
			return;
		}
		forget(player.getUniqueId());
		Bukkit.getScheduler().runTask(si, () -> {
			for (Object item : items) {
				if (item instanceof ItemStack stack) {
					give(player, stack);
				}
			}
			Chat.ok(player, "Items you were delivering were returned to you.");
		});
	}

	/** Call from onDisable. */
	public void closeAll() {
		for (Player player : Bukkit.getOnlinePlayers()) {
			if (player.getOpenInventory().getTopInventory().getHolder() instanceof Holder h) {
				giveBack(player, h);
				player.closeInventory();
			}
		}
	}

	// -- Returning items ----------------------------

	/** Empties the deposit slots into the player's inventory (dropping what doesn't fit). Safe to call twice. */
	private void giveBack(Player player, Holder h) {
		for (int i = 0; i < DEPOSIT; i++) {
			ItemStack item = h.inv.getItem(i);
			if (item != null && !item.getType().isAir()) {
				h.inv.setItem(i, null);
				give(player, item);
			}
		}
		forget(player.getUniqueId());
	}

	private static void give(Player player, ItemStack item) {
		for (ItemStack left : player.getInventory().addItem(item).values()) {
			player.getWorld().dropItemNaturally(player.getLocation(), left);
		}
	}

	private void keep(UUID uuid, Holder h) {
		List<ItemStack> items = new ArrayList<>();
		for (ItemStack item : deposit(h)) {
			if (item != null) {
				items.add(item);
			}
		}
		if (items.isEmpty()) {
			forget(uuid);
			return;
		}
		stash.set(uuid.toString(), items);
		save();
	}

	private void forget(UUID uuid) {
		if (stash.contains(uuid.toString())) {
			stash.set(uuid.toString(), null);
			save();
		}
	}

	private void save() {
		try {
			stash.save(stashFile);
		} catch (IOException ex) {
			si.getLogger().warning("Could not save delivery_stash.yml: " + ex.getMessage());
		}
	}
}
