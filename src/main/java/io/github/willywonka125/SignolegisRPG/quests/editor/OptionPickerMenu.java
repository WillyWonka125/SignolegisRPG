package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * A paged list of allowed values to click, instead of typing one in chat.
 * Single pick: a click chooses the value and goes back. Multi pick: each click switches a value on or off.
 */
class OptionPickerMenu extends EditorMenu {

	private static final int PER_PAGE = 45;

	private final String title;
	private final List<String> options;
	private final Function<String, Material> icon;
	private final boolean multi;
	private final Supplier<List<String>> selected;
	private final Consumer<List<String>> onSet;
	private final Runnable back;
	private final int page;

	OptionPickerMenu(QuestEditor editor, Player player, String title, List<String> options, Function<String, Material> icon,
			boolean multi, Supplier<List<String>> selected, Consumer<List<String>> onSet, Runnable back, int page) {
		super(editor, player, 54, title);
		this.title = title;
		this.options = options;
		this.icon = icon;
		this.multi = multi;
		this.selected = selected;
		this.onSet = onSet;
		this.back = back;
		this.page = page;
	}

	private OptionPickerMenu atPage(int p) {
		return new OptionPickerMenu(editor, player, title, options, icon, multi, selected, onSet, back, p);
	}

	@Override
	protected void draw() {
		inv.clear();
		List<String> chosen = selected.get();
		for (int i = 0; i < PER_PAGE && page * PER_PAGE + i < options.size(); i++) {
			String o = options.get(page * PER_PAGE + i);
			boolean on = chosen.contains(o);
			Material m = icon.apply(o);
			button(i, m != null ? m : on ? Material.LIME_DYE : Material.GRAY_DYE, (on ? ChatColor.GREEN : ChatColor.YELLOW) + Text.pretty(o),
					on ? ChatColor.GREEN + "Chosen" : ChatColor.DARK_GRAY + (multi ? "Off" : ""), "",
					ChatColor.DARK_GRAY + (multi ? "Click to switch" : "Click to choose"));
		}
		pageButtons(page, PER_PAGE, options.size());
		if (multi) {
			button(ADD_SLOT, Material.BARRIER, ChatColor.YELLOW + "Clear all", ChatColor.GRAY + "Nothing chosen.");
		}
		backButton();
	}

	@Override
	public void handleClick(HumanEntity who, int slot, ClickType click) {
		if (slot == BACK_SLOT) {
			back.run();
		} else if (slot == PREV_SLOT && page > 0) {
			atPage(page - 1).show();
		} else if (slot == NEXT_SLOT && (page + 1) * PER_PAGE < options.size()) {
			atPage(page + 1).show();
		} else if (multi && slot == ADD_SLOT) {
			onSet.accept(new ArrayList<>());
			draw();
		} else if (slot < PER_PAGE && page * PER_PAGE + slot < options.size()) {
			String o = options.get(page * PER_PAGE + slot);
			if (multi) {
				List<String> list = new ArrayList<>(selected.get());
				if (!list.remove(o)) {
					list.add(o);
				}
				onSet.accept(list);
				draw();
			} else {
				onSet.accept(new ArrayList<>(List.of(o)));
				back.run();
			}
		}
	}
}
