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
import io.github.willywonka125.SignolegisRPG.progression.Gear;
import io.github.willywonka125.SignolegisRPG.quests.GearData;
import io.github.willywonka125.SignolegisRPG.quests.QuestMenuItems;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * Edits an item list (COLLECT, DELIVER, ITEMS reward). Click an item in your own inventory to add it
 * (material, amount, and its name/lore if it has them); nothing is taken from you.
 * On objectives, F switches an item between "exact" (that name and lore) and "any" of its type; "any" moves
 * name/lore to exact_name/exact_lore, which nothing else reads, so they can be switched back.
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
			String questKey = item.get("quest_item") == null ? null : String.valueOf(item.get("quest_item"));
			Material material = io.github.willywonka125.SignolegisRPG.quests.ItemSpec.previewMaterial(
					questKey == null ? String.valueOf(item.get("material")) : String.valueOf(questItem(questKey, "material")));
			int amount = amount(item);
			List<String> lore = new ArrayList<>();
			boolean scaling = AmountMenu.isScaling(item.get("amount"));
			lore.add(ChatColor.WHITE + (draft().isTemplate() && randomAmount() ? "Amount: 1 up to " : "Amount: ") + (scaling ? AmountMenu.describe(draft(), String.valueOf(item.get("amount"))) : String.valueOf(amount)));
			if (item.get("name") != null) {
				lore.add(ChatColor.GRAY + "Must be named: " + ChatColor.RESET + Text.color(String.valueOf(item.get("name"))));
			}
			if (item.get("lore") instanceof List<?> l && !l.isEmpty()) {
				lore.add(ChatColor.GRAY + "Must have its lore (" + l.size() + " line(s))");
			}
			if (questKey != null) {
				lore.add(ChatColor.GOLD + "Quest item" + ChatColor.DARK_GRAY + " (" + questKey + ")");
			} else if (isObjective()) {
				String type = io.github.willywonka125.SignolegisRPG.quests.ItemSpec.labelFor(String.valueOf(item.get("material")));
				if (isExact(item)) {
					lore.add(ChatColor.AQUA + "Accepts: that exact item");
					lore.add(ChatColor.DARK_GRAY + "Press F: accept any " + type);
				} else {
					lore.add(ChatColor.GREEN + "Accepts: any " + type);
					if (hasStash(item)) {
						lore.add(ChatColor.DARK_GRAY + "(any level, enchants, name or lore)");
						lore.add(ChatColor.DARK_GRAY + "Press F: only that exact item");
					}
				}
			}
			if (isGearItem(item)) {
				lore.add(ChatColor.GRAY + GearData.describe(item));
				if (draft().isTemplate() && !isObjective()) {
					lore.add(ChatColor.DARK_GRAY + "Press 1: level and rarity");
				}
			}
			if (material == null || !material.isItem()) {
				lore.add(ChatColor.RED + (questKey != null ? "This quest has no quest item '" + questKey + "' any more."
						: "Unknown material: " + item.get("material")));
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
			Object questName = questKey == null ? null : questItem(questKey, "name");
			String name = ChatColor.YELLOW + (questKey == null
					? io.github.willywonka125.SignolegisRPG.quests.ItemSpec.labelFor(String.valueOf(item.get("material")))
					: Text.color(String.valueOf(questName == null ? questKey : questName)));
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
		if (isObjective()) {
			button(QUEST_ITEM_SLOT, Material.NAME_TAG, ChatColor.GOLD + "Add quest item",
					ChatColor.GRAY + "One of this quest's own items, such",
					ChatColor.GRAY + "as a Find spot's or a boss's drop.");
		}
		if (draft().isTemplate()) {
			drawPool(items.size());
			if (isObjective()) {
				boolean random = randomAmount();
				button(RANDOM_SLOT, random ? Material.LIME_DYE : Material.GRAY_DYE, ChatColor.LIGHT_PURPLE + "Random amount",
						ChatColor.WHITE + (random ? "Yes: 1 up to each item's amount" : "No: exactly each item's amount"),
						ChatColor.GRAY + "Applies to every item here; rolled", ChatColor.GRAY + "when the quest is made.",
						ChatColor.DARK_GRAY + "Click to switch");
			}
		}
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
		if (slot == RANDOM_SLOT && draft().isTemplate() && isObjective()) {
			if (randomAmount()) {
				entry.values.remove("random_amount");
			} else {
				entry.values.put("random_amount", true);
			}
			draw();
			return;
		}
		if (slot == POOL_SLOT && draft().isTemplate()) {
			int most = Math.max(0, items().size() - 1); // picking all of them is the same as no pool
			int pick = Math.min(pick(), most) + (click.isRightClick() ? -1 : 1);
			pick = pick > most ? 0 : pick < 0 ? most : pick;
			if (pick == 0) {
				entry.values.remove("pick");
			} else {
				entry.values.put("pick", pick);
				ref(); // so text can name what gets picked
			}
			draw();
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
		if (slot == QUEST_ITEM_SLOT && isObjective()) {
			new QuestItemPickMenu(editor, player, this::addQuestItem, this::show).show();
			return;
		}
		List<Map<String, Object>> items = items();
		if (slot >= items.size() || slot >= MAX_ITEMS) {
			return;
		}
		Map<String, Object> item = items.get(slot);
		if (click == ClickType.SWAP_OFFHAND) {
			if (isObjective() && item.get("quest_item") == null) {
				toggleExact(item);
			}
			player.updateInventory(); // F can leave a ghost item in the off hand
			draw();
			return;
		}
		if (click == ClickType.NUMBER_KEY) {
			player.updateInventory();
			if (draft().isTemplate() && !isObjective() && isGearItem(item)) {
				new GearMenu(editor, player, item::get, (k, v) -> {
					if (v == null) {
						item.remove(k);
					} else {
						item.put(k, v);
					}
				}, this::show).show();
			}
			return;
		}
		if (draft().isTemplate() && (click == ClickType.DROP || AmountMenu.isScaling(item.get("amount")) && click != ClickType.SHIFT_RIGHT)) {
			Object what = item.get("quest_item") != null ? item.get("quest_item") : item.get("material");
			String material = String.valueOf(what).toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_]", "");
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
		List<String> saved = meta != null && meta.hasLore() ? meta.getLore() : null;
		// Rewards in templates follow the quest's level unless changed.
		boolean follow = draft().isTemplate() && !isObjective();
		Gear gear = Gear.active();
		if (gear != null && Gear.isGear(clicked)) {
			saved = GearData.ownLore(saved); // level, stats and warnings are written again on the item
			if (gear.isSetUp(clicked)) {
				item.put("gear_level", gear.getLevel(clicked));
				item.put("rarity", gear.getRarity(clicked).name().toLowerCase(java.util.Locale.ROOT));
			}
			if (follow) {
				item.put("gear_match", 0);
				item.put("gear_enchants", true);
			}
		}
		if (saved != null) {
			List<String> lore = new ArrayList<>();
			for (String line : saved) {
				lore.add(uncolor(line));
			}
			item.put("lore", lore);
		}
		// Same item already listed: add to its amount instead of a second entry.
		for (Map<String, Object> existing : items()) {
			if (Objects.equals(existing.get("material"), item.get("material"))
					&& Objects.equals(existing.getOrDefault("name", existing.get("exact_name")), item.get("name"))
					&& Objects.equals(existing.getOrDefault("lore", existing.get("exact_lore")), item.get("lore"))
					&& Objects.equals(existing.getOrDefault("gear_level", existing.get("exact_gear_level")), item.get("gear_level"))
					&& Objects.equals(existing.getOrDefault("rarity", existing.get("exact_rarity")), item.get("rarity"))) {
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

	private Object questItem(String key, String field) {
		return draft().raw().get("quest_items." + key + "." + field);
	}

	private void addQuestItem(String key) {
		for (Map<String, Object> existing : items()) {
			if (key.equals(existing.get("quest_item"))) {
				if (!AmountMenu.isScaling(existing.get("amount"))) {
					existing.put("amount", amount(existing) + 1);
				}
				return;
			}
		}
		if (items().size() < MAX_ITEMS) {
			Map<String, Object> item = new LinkedHashMap<>();
			item.put("quest_item", key);
			item.put("amount", 1);
			items().add(item);
		}
	}

	private static boolean isGearItem(Map<String, Object> item) {
		return item.get("gear_level") != null || item.get("gear_match") != null;
	}

	private static boolean isExact(Map<String, Object> item) {
		return item.get("name") != null || item.get("lore") != null || item.get("gear_level") != null;
	}

	private static boolean hasStash(Map<String, Object> item) {
		return item.get("exact_name") != null || item.get("exact_lore") != null || item.get("exact_gear_level") != null;
	}

	private void toggleExact(Map<String, Object> item) {
		if (isExact(item)) {
			move(item, "name", "exact_name");
			move(item, "lore", "exact_lore");
			move(item, "gear_level", "exact_gear_level");
			move(item, "rarity", "exact_rarity");
		} else if (hasStash(item)) {
			move(item, "exact_name", "name");
			move(item, "exact_lore", "lore");
			move(item, "exact_gear_level", "gear_level");
			move(item, "exact_rarity", "rarity");
		} else {
			Chat.send(player, ChatColor.GRAY + "That item has no name or lore, so any one of its type already counts.");
		}
	}

	private static void move(Map<String, Object> item, String from, String to) {
		Object value = item.remove(from);
		if (value != null) {
			item.put(to, value);
		}
	}

	private static final int GROUP_SLOT = 47, QUEST_ITEM_SLOT = 48, POOL_SLOT = 51, RANDOM_SLOT = 53;

	private boolean isObjective() {
		return draft().rewards.stream().noneMatch(r -> r == entry);
	}

	private boolean randomAmount() {
		return Boolean.TRUE.equals(entry.values.get("random_amount"));
	}

	private int pick() {
		return entry.values.get("pick") instanceof Number n ? n.intValue() : 0;
	}

	/** Templates: give/ask for all the items, or a random few of them. */
	private void drawPool(int count) {
		int pick = count > 1 ? Math.min(pick(), count - 1) : 0;
		boolean reward = draft().rewards.stream().anyMatch(r -> r == entry);
		List<String> lore = new ArrayList<>();
		lore.add(ChatColor.WHITE + (pick == 0 ? "All of them" : pick + " at random, out of " + count));
		if (count < 2) {
			lore.add(ChatColor.GRAY + "Add at least two items to pick from.");
		} else {
			lore.add(ChatColor.GRAY + "Chosen when the quest is made.");
			lore.add(ChatColor.DARK_GRAY + "Left-click more, right-click fewer");
		}
		String ref = ref();
		if (ref != null) {
			lore.add("");
			lore.add(ChatColor.GRAY + "To name them in dialogue:");
			lore.add(ChatColor.WHITE + "{item." + ref + "}" + ChatColor.GRAY + " e.g. wheat");
			lore.add(ChatColor.WHITE + "{items." + ref + "}" + ChatColor.GRAY + " e.g. 5 wheat");
		}
		button(POOL_SLOT, pick == 0 ? Material.CHEST : Material.ENDER_CHEST,
				ChatColor.LIGHT_PURPLE + (reward ? "Items given" : "Items asked for"), lore);
	}

	/**
	 * @return What text calls this list: the objective's id, or the reward's ref (made when it first needs one).
	 *         Null for a reward that has no pool.
	 */
	private String ref() {
		QuestDraft d = draft();
		for (QuestDraft.StageDraft stage : d.stages) {
			for (Map.Entry<String, QuestDraft.Entry> e : stage.objectives.entrySet()) {
				if (e.getValue() == entry) {
					return e.getKey();
				}
			}
		}
		if (entry.values.get("ref") != null) {
			return String.valueOf(entry.values.get("ref"));
		}
		if (!entry.values.containsKey("pick")) {
			return null;
		}
		for (int n = 1; ; n++) {
			String ref = "reward_" + n;
			if (d.rewards.stream().noneMatch(r -> ref.equals(r.values.get("ref")))) {
				entry.values.put("ref", ref);
				return ref;
			}
		}
	}

	private static int amount(Map<String, Object> item) {
		return item.get("amount") instanceof Number n ? n.intValue() : 1;
	}

	/** Turns colors back into &-codes, the way quest files write them. */
	private static String uncolor(String text) {
		return text.replace(ChatColor.COLOR_CHAR, '&');
	}
}
