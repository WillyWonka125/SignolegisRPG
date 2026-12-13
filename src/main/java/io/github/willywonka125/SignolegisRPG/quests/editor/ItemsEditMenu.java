package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.quests.QuestMenuItems;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * Edits an item list (COLLECT, DELIVER, ITEMS reward). Click an item in your own inventory to add it
 * (material, amount, and its name/lore if it has them); nothing is taken from you.
 */
class ItemsEditMenu extends EditorMenu {

	private static final int MAX_ITEMS = 45;

	private final QuestDraft.Entry entry;
	private final String key;
	private final Runnable back;

	ItemsEditMenu(QuestEditor editor, Player player, QuestDraft.Entry entry, String key, Runnable back) {
		super(editor, player, 54, "Items");
		this.entry = entry;
		this.key = key;
		this.back = back;
	}

	/** @return The entry's item list (created if missing). Each item is a map: material, amount, name, lore. */
	@SuppressWarnings("unchecked")
	private List<Map<String, Object>> items() {
		Object value = entry.values.get(key);
		if (!(value instanceof List<?>)) {
			value = new ArrayList<Map<String, Object>>();
			entry.values.put(key, value);
		}
		return (List<Map<String, Object>>) value;
	}

	@Override
	protected void draw() {
		if (draft() == null) {
			return;
		}
		inv.clear();
		List<Map<String, Object>> items = items();
		for (int i = 0; i < items.size() && i < MAX_ITEMS; i++) {
			Map<String, Object> item = items.get(i);
			Material material = io.github.willywonka125.SignolegisRPG.quests.ItemSpec.previewMaterial(String.valueOf(item.get("material")));
			int amount = amount(item);
			List<String> lore = new ArrayList<>();
			boolean scaling = AmountMenu.isScaling(item.get("amount"));
			lore.add(ChatColor.WHITE + "Amount: " + (scaling ? AmountMenu.describe(draft(), String.valueOf(item.get("amount"))) : String.valueOf(amount)));
			if (item.get("name") != null) {
				lore.add(ChatColor.GRAY + "Must be named: " + ChatColor.RESET + Text.color(String.valueOf(item.get("name"))));
			}
			if (item.get("lore") instanceof List<?> l && !l.isEmpty()) {
				lore.add(ChatColor.GRAY + "Must have its lore (" + l.size() + " line(s))");
			}
			if (material == null || !material.isItem()) {
				lore.add(ChatColor.RED + "Unknown material: " + item.get("material"));
			}
			lore.add("");
			if (scaling) {
				lore.add(ChatColor.DARK_GRAY + "Click to change the amount");
			} else {
				lore.add(ChatColor.DARK_GRAY + "Left-click +1, shift + left-click +10");
				lore.add(ChatColor.DARK_GRAY + "Right-click -1");
				if (draft().isTemplate()) {
					lore.add(ChatColor.DARK_GRAY + "Press Q: scale it with the target");
				}
			}
			lore.add(deleteHint(i));
			String name = ChatColor.YELLOW + io.github.willywonka125.SignolegisRPG.quests.ItemSpec.labelFor(String.valueOf(item.get("material")));
			ItemStack stack = QuestMenuItems.item(material == null || !material.isItem() ? Material.BARRIER : material, name, lore);
			stack.setAmount(Math.max(1, Math.min(amount, stack.getMaxStackSize())));
			inv.setItem(i, stack);
		}
		button(ADD_SLOT, Material.HOPPER, ChatColor.GREEN + "Add items",
				ChatColor.GRAY + "Click an item in your own inventory",
				ChatColor.GRAY + "to add it (with its name and lore).",
				ChatColor.GRAY + "Nothing is taken from you.");
		button(GROUP_SLOT, Material.OAK_LOG, ChatColor.AQUA + "Add item group",
				ChatColor.GRAY + "Any of a kind, like any log,",
				ChatColor.GRAY + "any planks or any wool.");
		backButton();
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
		if (slot == GROUP_SLOT) {
			new ItemGroupMenu(editor, player, group -> {
				if (items().size() < MAX_ITEMS) {
					Map<String, Object> item = new LinkedHashMap<>();
					item.put("material", "#" + group);
					item.put("amount", 1);
					items().add(item);
				}
			}, this::show).show();
			return;
		}
		List<Map<String, Object>> items = items();
		if (slot >= items.size() || slot >= MAX_ITEMS) {
			return;
		}
		Map<String, Object> item = items.get(slot);
		if (draft().isTemplate() && (click == ClickType.DROP || AmountMenu.isScaling(item.get("amount")) && click != ClickType.SHIFT_RIGHT)) {
			String material = String.valueOf(item.get("material")).toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_]", "");
			new AmountMenu(editor, player, "Item amount", () -> item.get("amount"), v -> item.put("amount", v), material, 1, this::show).show();
			return;
		}
		switch (click) {
		case LEFT -> item.put("amount", amount(item) + 1);
		case SHIFT_LEFT -> item.put("amount", amount(item) + 10);
		case RIGHT -> item.put("amount", Math.max(1, amount(item) - 1));
		case SHIFT_RIGHT -> {
			if (confirmClick(slot)) {
				items.remove(slot);
			}
		}
		default -> { }
		}
		draw();
	}

	@Override
	public void handleBottomClick(HumanEntity who, ItemStack clicked, ClickType click) {
		if (clicked == null || clicked.getType().isAir() || draft() == null) {
			return;
		}
		Map<String, Object> item = new LinkedHashMap<>();
		item.put("material", clicked.getType().name());
		item.put("amount", clicked.getAmount());
		ItemMeta meta = clicked.getItemMeta();
		if (meta != null && meta.hasDisplayName()) {
			item.put("name", uncolor(meta.getDisplayName()));
		}
		if (meta != null && meta.hasLore()) {
			List<String> lore = new ArrayList<>();
			for (String line : meta.getLore()) {
				lore.add(uncolor(line));
			}
			item.put("lore", lore);
		}
		// Same item already listed: add to its amount instead of a second entry.
		for (Map<String, Object> existing : items()) {
			if (Objects.equals(existing.get("material"), item.get("material")) && Objects.equals(existing.get("name"), item.get("name"))
					&& Objects.equals(existing.get("lore"), item.get("lore"))) {
				if (AmountMenu.isScaling(existing.get("amount"))) {
					Chat.send(player, ChatColor.RED + "That item's amount scales; click it to change it.");
					return;
				}
				existing.put("amount", amount(existing) + clicked.getAmount());
				draw();
				return;
			}
		}
		if (items().size() >= MAX_ITEMS) {
			Chat.send(player, ChatColor.RED + "That's the most items one list can have.");
			return;
		}
		items().add(item);
		draw();
	}

	private static final int GROUP_SLOT = 47;

	private static int amount(Map<String, Object> item) {
		return item.get("amount") instanceof Number n ? n.intValue() : 1;
	}

	/** Turns colors back into &-codes, the way quest files write them. */
	private static String uncolor(String text) {
		return text.replace(ChatColor.COLOR_CHAR, '&');
	}
}
