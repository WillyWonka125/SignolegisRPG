package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.util.function.BiConsumer;
import java.util.function.Function;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import io.github.willywonka125.SignolegisRPG.progression.Rarity;
import io.github.willywonka125.SignolegisRPG.quests.GearData;

/** Level and rarity of one saved gear item in a template (the keys are explained on GearData). */
class GearMenu extends EditorMenu {

	private static final int MODE = 10, LEVEL = 11, SPREAD = 12, LOW = 14, HIGH = 15, ENCHANTS = 16, SHOW = 22;

	private final Function<String, Object> get;
	private final BiConsumer<String, Object> set; // null removes the key
	private final Runnable back;

	GearMenu(QuestEditor editor, Player player, Function<String, Object> get, BiConsumer<String, Object> set, Runnable back) {
		super(editor, player, 54, "Gear level and rarity");
		this.get = get;
		this.set = set;
		this.back = back;
	}

	private int number(String key, int otherwise) {
		return get.apply(key) instanceof Number n ? n.intValue() : otherwise;
	}

	private Rarity rarity(String key, Rarity otherwise) {
		Rarity r = get.apply(key) == null ? null : Rarity.parse(String.valueOf(get.apply(key)));
		return r == null ? otherwise : r;
	}

	private boolean matching() {
		return get.apply("gear_match") != null;
	}

	@Override
	protected void draw() {
		if (draft() == null) {
			return;
		}
		inv.clear();
		boolean match = matching();
		button(MODE, match ? Material.LIME_DYE : Material.GRAY_DYE, ChatColor.LIGHT_PURPLE + "Level follows",
				ChatColor.WHITE + (match ? "The quest's level" : "Nothing: fixed"),
				ChatColor.GRAY + "Quest level = the zone's level in", ChatColor.GRAY + "auto templates.",
				ChatColor.DARK_GRAY + "Click to switch");
		int offset = number("gear_match", 0);
		button(LEVEL, Material.EXPERIENCE_BOTTLE, ChatColor.YELLOW + (match ? "Above or below quest level" : "Level"),
				ChatColor.WHITE + (match ? (offset > 0 ? "+" : "") + offset : String.valueOf(number("gear_level", 1))),
				ChatColor.DARK_GRAY + "Left-click +1, right-click -1", ChatColor.DARK_GRAY + "Shift = 5 at a time");
		button(SPREAD, Material.TARGET, ChatColor.YELLOW + "Random spread",
				ChatColor.WHITE + "±" + number("gear_spread", 0), ChatColor.GRAY + "Rolled for each item given.",
				ChatColor.DARK_GRAY + "Left-click +1, right-click -1", ChatColor.DARK_GRAY + "Shift = 5 at a time");
		Rarity low = rarity("rarity", Rarity.COMMON);
		Rarity high = rarity("rarity_max", low);
		button(LOW, Material.IRON_INGOT, ChatColor.YELLOW + "Lowest rarity", low.display(),
				ChatColor.DARK_GRAY + "Left-click higher, right-click lower");
		button(HIGH, Material.GOLD_INGOT, ChatColor.YELLOW + "Highest rarity", high.display(),
				ChatColor.GRAY + "Same as lowest = always that one.", ChatColor.GRAY + "The material still caps the level.",
				ChatColor.DARK_GRAY + "Left-click higher, right-click lower");
		boolean enchants = Boolean.TRUE.equals(get.apply("gear_enchants"));
		button(ENCHANTS, enchants ? Material.ENCHANTED_BOOK : Material.BOOK, ChatColor.LIGHT_PURPLE + "Random enchants",
				ChatColor.WHITE + (enchants ? "Yes" : "No"), ChatColor.GRAY + "More and stronger the higher the",
				ChatColor.GRAY + "quest's level; none in the first zone.", ChatColor.DARK_GRAY + "Click to switch");
		button(SHOW, Material.PAPER, ChatColor.AQUA + "Result", ChatColor.WHITE + describe());
		backButton();
	}

	private String describe() {
		java.util.Map<String, Object> keys = new java.util.HashMap<>();
		for (String key : new String[] { "gear_level", "gear_match", "gear_spread", "rarity", "rarity_max", "gear_enchants" }) {
			keys.put(key, get.apply(key));
		}
		return GearData.describe(keys);
	}

	@Override
	public void handleClick(HumanEntity who, int slot, ClickType click) {
		if (draft() == null) {
			return;
		}
		if (slot == BACK_SLOT) {
			back.run();
			return;
		}
		int up = click.isRightClick() ? -1 : 1;
		int step = up * (click.isShiftClick() ? 5 : 1);
		if (slot == MODE) {
			set.accept("gear_match", matching() ? null : 0);
			if (!matching() && get.apply("gear_level") == null) {
				set.accept("gear_level", 1);
			}
		} else if (slot == ENCHANTS) {
			set.accept("gear_enchants", Boolean.TRUE.equals(get.apply("gear_enchants")) ? null : true);
		} else if (slot == LEVEL && matching()) {
			set.accept("gear_match", number("gear_match", 0) + step);
		} else if (slot == LEVEL) {
			set.accept("gear_level", Math.max(1, number("gear_level", 1) + step));
		} else if (slot == SPREAD) {
			int spread = Math.max(0, number("gear_spread", 0) + step);
			set.accept("gear_spread", spread == 0 ? null : spread);
		} else if (slot == LOW || slot == HIGH) {
			Rarity low = rarity("rarity", Rarity.COMMON);
			Rarity high = rarity("rarity_max", low);
			Rarity[] all = Rarity.values();
			Rarity next = all[Math.max(0, Math.min(all.length - 1, (slot == LOW ? low : high).ordinal() + up))];
			low = slot == LOW ? next : next.compareTo(low) < 0 ? next : low;
			high = slot == HIGH ? next : next.compareTo(high) > 0 ? next : high;
			set.accept("rarity", low.name().toLowerCase(java.util.Locale.ROOT));
			set.accept("rarity_max", high == low ? null : high.name().toLowerCase(java.util.Locale.ROOT));
		}
		draw();
	}
}
