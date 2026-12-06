package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;

import io.github.willywonka125.SignolegisRPG.quests.QuestMenuItems;
import io.github.willywonka125.SignolegisRPG.util.Menu;

/**
 * Shared parts of the quest editor menus: the inventory, opening/redrawing, buttons, and two-click confirms.
 */
abstract class EditorMenu implements Menu {

	/** Bottom-left slot of a 54-slot menu. */
	static final int BACK_SLOT = 45;
	/** Bottom-middle slot of a 54-slot menu. */
	static final int ADD_SLOT = 49;
	/** How long a "click again to delete" stays armed. */
	private static final long CONFIRM_MS = 5000;

	protected final QuestEditor editor;
	protected final Player player;
	protected final Inventory inv;

	private int armedSlot = -1;
	private long armedTime = 0;

	protected EditorMenu(QuestEditor editor, Player player, int size, String title) {
		this.editor = editor;
		this.player = player;
		// Inventory titles are cut off after 32 characters.
		this.inv = Bukkit.createInventory(this, size, title.length() > 32 ? title.substring(0, 32) : title);
	}

	/** Fills the inventory from the current draft. */
	protected abstract void draw();

	/** Draws and opens the menu (on the next tick, so it is safe to call from a click). */
	public void show() {
		Bukkit.getScheduler().runTask(editor.getPlugin(), () -> {
			draw();
			player.openInventory(inv);
		});
	}

	/** @return Something that reopens this menu, for prompts. */
	protected Runnable reopen() {
		return this::show;
	}

	/** @return The player's draft; closes the menu if it's gone (saved or discarded elsewhere). */
	protected QuestDraft draft() {
		QuestDraft draft = editor.getDraft(player);
		if (draft == null) {
			Bukkit.getScheduler().runTask(editor.getPlugin(), () -> player.closeInventory());
		}
		return draft;
	}

	protected void button(int slot, Material material, String name, String... lore) {
		button(slot, material, name, Arrays.asList(lore));
	}

	protected void button(int slot, Material material, String name, List<String> lore) {
		inv.setItem(slot, QuestMenuItems.item(material, name, new ArrayList<>(lore)));
	}

	protected void backButton() {
		button(BACK_SLOT, Material.ARROW, ChatColor.YELLOW + "Back");
	}

	/**
	 * Two-click confirm for deleting: the first click arms the slot, a second click on it within 5 seconds confirms.
	 * @return true on the confirming click.
	 */
	protected boolean confirmClick(int slot) {
		long now = System.currentTimeMillis();
		if (armedSlot == slot && now - armedTime < CONFIRM_MS) {
			armedSlot = -1;
			return true;
		}
		armedSlot = slot;
		armedTime = now;
		return false;
	}

	/** @return true if this slot is armed (show "click again to delete"). */
	protected boolean isArmed(int slot) {
		return armedSlot == slot && System.currentTimeMillis() - armedTime < CONFIRM_MS;
	}

	/** The lore line for a delete hint, depending on whether the slot is armed. */
	protected String deleteHint(int slot) {
		return isArmed(slot) ? ChatColor.RED + "" + ChatColor.BOLD + "Shift + right-click again to delete!"
				: ChatColor.DARK_GRAY + "Shift + right-click to delete";
	}

	/** Gray text wrapped to menu width. */
	protected static List<String> wrapped(String text) {
		List<String> lines = new ArrayList<>();
		for (String line : QuestMenuItems.wrap(text, 40)) {
			lines.add(ChatColor.GRAY + line);
		}
		return lines;
	}

	@Override
	public Inventory getInventory() {
		return inv;
	}
}
