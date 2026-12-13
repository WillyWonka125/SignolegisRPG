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
		inv.setItem(slot, QuestMenuItems.item(material, name, fit(lore)));
	}

	/** Longest tooltip line, in visible characters, before it is wrapped. */
	private static final int LINE_WIDTH = 44;
	/** How many entries a tooltip lists before "... and N more". */
	static final int LISTED = 6;

	/** @return The lines with long ones (and ones holding a newline) broken up, colors carried over. */
	static List<String> fit(List<String> lore) {
		List<String> out = new ArrayList<>();
		for (String entry : lore) {
			for (String part : entry.split("\n")) {
				String carried = ChatColor.getLastColors(entry.substring(0, entry.indexOf(part)));
				StringBuilder line = new StringBuilder(carried);
				int width = 0;
				for (String word : part.split(" ", -1)) {
					int length = ChatColor.stripColor(word).length();
					if (width > 0 && width + 1 + length > LINE_WIDTH) {
						out.add(line.toString());
						line = new StringBuilder(ChatColor.getLastColors(line.toString()));
						width = 0;
					} else if (width > 0) {
						line.append(' ');
						width++;
					}
					line.append(word);
					width += length;
				}
				out.add(line.toString());
			}
		}
		return out;
	}

	/** Page buttons, either side of the Add button. */
	static final int PREV_SLOT = 48;
	static final int NEXT_SLOT = 50;

	/** Draws Previous/Next page buttons when there are more pages that way. */
	protected void pageButtons(int page, int perPage, int total) {
		if (page > 0) {
			button(PREV_SLOT, Material.ARROW, ChatColor.YELLOW + "Previous page", ChatColor.GRAY + "Page " + page);
		}
		if ((page + 1) * perPage < total) {
			button(NEXT_SLOT, Material.ARROW, ChatColor.YELLOW + "Next page", ChatColor.GRAY + "Page " + (page + 2));
		}
	}

	/** @return The page that shows item number index (0-based). */
	protected static int pageOf(int index, int perPage) {
		return Math.max(0, index) / perPage;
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
