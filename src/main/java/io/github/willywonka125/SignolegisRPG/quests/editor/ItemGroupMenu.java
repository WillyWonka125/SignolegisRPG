package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import io.github.willywonka125.SignolegisRPG.quests.ItemSpec;

/** Picks an item group (a Minecraft item tag such as logs) for an item list: "any log". */
class ItemGroupMenu extends EditorMenu {

	/** Common groups; ones this Minecraft version doesn't have are left out. */
	private static final List<String> GROUPS = List.of("logs", "planks", "wool", "leaves", "saplings", "flowers", "sand", "coals",
			"fishes", "beds", "boats", "terracotta", "candles", "wool_carpets", "signs", "stone_crafting_materials",
			"swords", "pickaxes", "axes", "shovels", "hoes", "doors", "fences", "slabs", "stairs");

	private final Consumer<String> onPick;
	private final Runnable back;
	private final List<String> shown = new ArrayList<>();

	ItemGroupMenu(QuestEditor editor, Player player, Consumer<String> onPick, Runnable back) {
		super(editor, player, 54, "Pick an item group");
		this.onPick = onPick;
		this.back = back;
	}

	@Override
	protected void draw() {
		inv.clear();
		shown.clear();
		for (String g : GROUPS) {
			Material icon = ItemSpec.previewMaterial("#" + g);
			if (icon != null && shown.size() < 45) {
				button(shown.size(), icon, ChatColor.YELLOW + ItemSpec.labelFor("#" + g), ChatColor.DARK_GRAY + "#" + g, "", ChatColor.DARK_GRAY + "Click to add");
				shown.add(g);
			}
		}
		button(ADD_SLOT, Material.NETHER_STAR, ChatColor.GREEN + "Other group", ChatColor.GRAY + "Type a Minecraft item tag name.");
		backButton();
	}

	@Override
	public void handleClick(HumanEntity who, int slot, ClickType click) {
		if (slot == BACK_SLOT) {
			back.run();
		} else if (slot == ADD_SLOT) {
			editor.prompt(player, "Type the item tag name (e.g. logs, planks, wool).", text -> {
				String name = text.trim().toLowerCase(Locale.ROOT).replace("#", "");
				if (ItemSpec.previewMaterial("#" + name) == null) {
					return "There's no item group called '" + name + "'.";
				}
				onPick.accept(name);
				return null;
			}, back);
		} else if (slot < shown.size()) {
			onPick.accept(shown.get(slot));
			back.run();
		}
	}
}
