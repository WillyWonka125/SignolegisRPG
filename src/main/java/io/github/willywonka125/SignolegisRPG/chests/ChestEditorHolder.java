package io.github.willywonka125.SignolegisRPG.chests;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.quests.QuestMenuItems;
import io.github.willywonka125.SignolegisRPG.util.Menu;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * Chest settings menu (/sg ce). The chest is looked up by key on every click, so the menu never edits a
 * stale copy after the chests are reloaded; if the chest was unregistered meanwhile, the menu closes.
 */
public class ChestEditorHolder implements Menu {

	private final Signolegis si;
	private final ChestRegister cr;
	private final String key;
	private final Inventory inv;

	public ChestEditorHolder(Signolegis instance, RegisteredChest registeredChest) {
		this.si = instance;
		this.cr = si.getChestRegister();
		this.key = registeredChest.getKey();
		this.inv = Bukkit.createInventory(this, 36, "Edit: " + registeredChest.getName());
		drawMenu(registeredChest);
	}

	@Override
	public void handleClick(HumanEntity who, int slot, ClickType click) {
		RegisteredChest chest = cr.getChest(key);
		if (chest == null) {
			Chat.send(who, ChatColor.RED + "This chest is no longer registered.");
			Bukkit.getScheduler().runTask(si, () -> who.closeInventory());
			return;
		}
		boolean back = click.isRightClick();
		boolean big = click.isShiftClick();
		switch (slot) {
		case ACCESS_MODE_SLOT -> chest.setAccessMode(cycle(chest.getAccessMode(), back));
		case ACCESS_GROUP_SLOT -> {
			if (click == ClickType.SHIFT_RIGHT) {
				chest.setGroupAccessName(null);
			} else {
				askText(who, "Which group may open this chest? (players need signolegis.group.<group>)",
						text -> chest.setGroupAccessName(text));
				return;
			}
		}
		case ACCESS_PERMISSION_SLOT -> {
			if (click == ClickType.SHIFT_RIGHT) {
				chest.setPermissionAccessName(null);
			} else {
				askText(who, "Which permission is needed to open this chest?", text -> chest.setPermissionAccessName(text));
				return;
			}
		}
		case INTERACTION_MODE_SLOT -> chest.setInteractionMode(cycle(chest.getInteractionMode(), back));
		case PROTECTED_SLOT -> chest.setProtection(!chest.isProtected());
		case CONTENTS_SLOT -> {
			Contents next = cycle(chest.getContents(), back);
			// Switching to SHARED throws away stored per-player/per-group contents: ask first.
			if (next == Contents.SHARED && chest.getContents() != Contents.SHARED
					&& si.getChestStateFile().hasState(key)) {
				confirmSwitchToShared(who, chest.getName());
				return; // nothing changes until /sg confirm
			}
			chest.setContents(next);
		}
		case REFILL_MODE_SLOT -> chest.setRefillMode(cycle(chest.getRefillMode(), back));
		case REFILL_TIMER_SLOT -> {
			int step = big ? 3600 : 60;
			chest.setRefillTimer(Math.max(60, chest.getRefillTimer() + (back ? -step : step)));
		}
		case TIMER_RESET_MODE_SLOT -> chest.setTimerResetMode(cycle(chest.getTimerResetMode(), back));
		case REFILL_COUNT_SLOT -> {
			int step = big ? 10 : 1;
			chest.setRefillCount(Math.max(-1, chest.getRefillCount() + (back ? -step : step)));
		}
		case REFILL_QUEST_SLOT -> {
			if (click == ClickType.SHIFT_RIGHT) {
				chest.setQuestId(null);
			} else {
				askQuest(who);
				return;
			}
		}
		default -> {
			return;
		}
		}

		cr.saveChest(chest);
		drawMenu(chest);
	}

	/** Asks for a line of text in chat, then saves it and reopens the menu. */
	private void askText(HumanEntity who, String question, Consumer<String> apply) {
		if (!(who instanceof Player player)) {
			return;
		}
		si.getQuestEditor().prompt(player, question, text -> {
			if (text.isEmpty() || text.contains(" ")) {
				return "It can't be empty or contain spaces.";
			}
			RegisteredChest chest = cr.getChest(key);
			if (chest == null) {
				return null; // unregistered meanwhile: reopen() just says so
			}
			apply.accept(text);
			cr.saveChest(chest);
			return null;
		}, () -> reopen(player));
	}

	private void askQuest(HumanEntity who) {
		if (!(who instanceof Player player)) {
			return;
		}
		si.getQuestEditor().prompt(player, "Which quest refills this chest? Type its id (see /sg q list).", text -> {
			if (si.getQuestRegister().getQuest(text) == null) {
				return "There is no quest with id '" + text + "'.";
			}
			RegisteredChest chest = cr.getChest(key);
			if (chest != null) {
				chest.setQuestId(text);
				cr.saveChest(chest);
			}
			return null;
		}, () -> reopen(player));
	}

	private void reopen(Player player) {
		RegisteredChest chest = cr.getChest(key);
		if (chest == null) {
			Chat.send(player, ChatColor.RED + "This chest is no longer registered.");
			return;
		}
		player.openInventory(new ChestEditorHolder(si, chest).getInventory());
	}

	/**
	 * Closes the menu and queues "switch to SHARED + delete stored contents" behind /sg confirm.
	 * @param who The player who clicked.
	 */
	private void confirmSwitchToShared(HumanEntity who, String name) {
		Runnable action = () -> {
			// Look the chest up again: it may have been reloaded or unregistered since the click.
			RegisteredChest current = cr.getChest(key);
			if (current == null) {
				Chat.send(who, ChatColor.RED + "Chest '" + name + "' is no longer registered.");
				return;
			}
			// Close (and save) open copies first, so nobody keeps editing contents that are about to be deleted.
			si.getChestHandler().closeVirtual(key);
			current.setContents(Contents.SHARED);
			cr.saveChest(current);
			si.getChestStateFile().deleteChest(key);
			Chat.send(who, ChatColor.GREEN + "Chest '" + name + "' is now SHARED. Its stored contents were deleted.");
		};
		// Closing an inventory inside its own click event is unreliable: do it next tick.
		Bukkit.getScheduler().runTask(si, () -> who.closeInventory());
		si.queueConfirm(who, action, "switch chest " + name + " to SHARED",
				"Switching '" + name + "' to SHARED deletes every player's and group's stored contents for this chest. This cannot be undone.");
	}

	private void drawMenu(RegisteredChest chest) {
		String cycleHint = "Click: next, right-click: previous.";
		String textHint = "Click to type it, shift + right-click to unset.";
		boolean group = chest.getAccessMode() == AccessMode.GROUP || chest.getContents() == Contents.PER_GROUP;
		boolean permission = chest.getAccessMode() == AccessMode.PERMISSION;
		boolean timer = chest.getRefillMode() == RefillMode.TIMER;
		boolean quest = chest.getRefillMode() == RefillMode.QUEST;

		String access = chest.getAccessMode().toString();
		if (chest.getAccessMode() == AccessMode.GIVER) {
			String g = chest.getGiverKey();
			access += g == null ? " (no giver set!)"
					: g.matches("npc:\\d+") ? " (" + io.github.willywonka125.SignolegisRPG.quests.Npcs.name(Integer.parseInt(g.substring(4))) + ", " + g + ")"
					: " (" + g + ")";
		}
		inv.setItem(ACCESS_MODE_SLOT, makeItem(Material.IRON_DOOR, "Access Mode", access, true, cycleHint,
				"GIVER: opens once the player has done the giver's current quests."));
		inv.setItem(ACCESS_GROUP_SLOT, makeItem(Material.NAME_TAG, "Access Group",
				orUnset(chest.getGroupAccessSetting(), RegisteredChest.DEFAULT_GROUP), group,
				"Used by GROUP access and PER_GROUP contents.", textHint));
		inv.setItem(ACCESS_PERMISSION_SLOT, makeItem(Material.TRIPWIRE_HOOK, "Access Permission",
				orUnset(chest.getPermissionAccessSetting(), RegisteredChest.DEFAULT_PERMISSION), permission,
				"Used by PERMISSION access.", textHint));
		inv.setItem(INTERACTION_MODE_SLOT, makeItem(Material.HOPPER, "Interaction Mode", chest.getInteractionMode().toString(), true, cycleHint));
		inv.setItem(CONTENTS_SLOT, makeItem(Material.ENDER_CHEST, "Contents", chest.getContents().toString(), true, cycleHint));
		inv.setItem(PROTECTED_SLOT, makeItem(Material.SHIELD, "Protected?", String.valueOf(chest.isProtected()), true, "Click to switch."));

		inv.setItem(REFILL_MODE_SLOT, makeItem(Material.REPEATER, "Refill Mode", chest.getRefillMode().toString(), true, cycleHint));
		inv.setItem(REFILL_TIMER_SLOT, makeItem(Material.CLOCK, "Refill Timer", Text.formatDuration(chest.getRefillTimer()), timer,
				"Used by the TIMER refill mode.", "Click: +1 minute, right-click: -1 minute.", "Shift: 1 hour."));
		inv.setItem(TIMER_RESET_MODE_SLOT, makeItem(Material.COMPASS, "Timer Reset Mode", chest.getTimerResetMode().toString(), timer,
				"FIXED: one schedule for everyone.", "ROLLING: from each owner's last refill.", "ONCE: a single refill.", cycleHint));
		inv.setItem(REFILL_COUNT_SLOT, makeItem(Material.EXPERIENCE_BOTTLE, "Refill Count",
				chest.getRefillCount() < 0 ? "unlimited" : String.valueOf(chest.getRefillCount()), true,
				"Most refills per owner.", "Click: +1, right-click: -1 (below 0 = unlimited).", "Shift: 10."));
		inv.setItem(REFILL_QUEST_SLOT, makeItem(Material.WRITABLE_BOOK, "Refill Quest",
				chest.getQuestId() == null ? "not set" : questLabel(chest.getQuestId()), quest,
				"Used by the QUEST refill mode.", "Click to type the quest id, shift + right-click to unset."));
	}

	private String questLabel(String id) {
		var q = si.getQuestRegister().getQuest(id);
		return q == null ? id + ChatColor.RED + " (no such quest)" : Text.color(q.getName()) + ChatColor.GRAY + " (" + id + ")";
	}

	private static String orUnset(String value, String fallback) {
		return value != null ? value : "not set (uses " + fallback + ")";
	}

	private <E extends Enum<E>> E cycle(E current, boolean backwards) {
		E[] vals = current.getDeclaringClass().getEnumConstants();
		int index = current.ordinal() + (backwards ? -1 : 1);
		return vals[Math.floorMod(index, vals.length)];
	}

	@Override
	public Inventory getInventory() {
		return inv;
	}

	public String getKey() {
		return key;
	}

	// Menu slots (0-35 for 4 rows; rows 2 and 3 are 9-17 and 18-26)
	private static final int ACCESS_MODE_SLOT = 10;
	private static final int ACCESS_GROUP_SLOT = 11;
	private static final int ACCESS_PERMISSION_SLOT = 12;
	private static final int INTERACTION_MODE_SLOT = 14;
	private static final int CONTENTS_SLOT = 15;
	private static final int PROTECTED_SLOT = 16;
	private static final int REFILL_MODE_SLOT = 19;
	private static final int REFILL_TIMER_SLOT = 20;
	private static final int TIMER_RESET_MODE_SLOT = 21;
	private static final int REFILL_COUNT_SLOT = 22;
	private static final int REFILL_QUEST_SLOT = 23;

	/**
	 * Builds a menu icon.
	 * @param used false grays the name out: the setting does nothing with the chest's other settings.
	 */
	private ItemStack makeItem(Material mat, String name, String value, boolean used, String... hints) {
		ItemStack item = new ItemStack(mat, 1);
		ItemMeta itemMeta = item.getItemMeta();
		itemMeta.setDisplayName((used ? ChatColor.YELLOW : ChatColor.GRAY) + name);

		List<String> lore = new ArrayList<>();
		lore.add(ChatColor.WHITE + "Current value: " + ChatColor.AQUA + value);
		if (!used) {
			lore.add(ChatColor.DARK_GRAY + "(Not used with the current settings.)");
		}
		for (String hint : Arrays.asList(hints)) {
			lore.add(ChatColor.GRAY + hint);
		}
		itemMeta.setLore(lore);
		QuestMenuItems.hideExtras(itemMeta);
		item.setItemMeta(itemMeta);

		return item;
	}

}
