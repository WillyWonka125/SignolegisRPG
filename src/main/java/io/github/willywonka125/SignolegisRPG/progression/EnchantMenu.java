package io.github.willywonka125.SignolegisRPG.progression;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.enchantment.PrepareItemEnchantEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.configuration.file.YamlConfiguration;
import java.io.File;
import java.io.IOException;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.quests.rewards.MoneyReward;
import io.github.willywonka125.SignolegisRPG.skills.Skill;
import io.github.willywonka125.SignolegisRPG.skills.Skills;
import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * The enchanting menu, used by enchanting tables and by Enchantress NPCs (all numbers are drafts, config gear_enchanting).
 * <pre>
 * Layout (6 rows): gear slot on the left (put your gear in; it comes back when you close), a 3x5 grid of
 * enchantments that fit it, page arrows, level - / + buttons, the Enchant button (its tooltip shows the cost,
 * what's missing and the failure chance) and Close.
 * </pre>
 * Cost per level: lapis lazuli = the level, coins, Arcane Essence. At a table the enchant can fail (less with the
 * Enchanting skill) and a failure can curse the item. An Enchantress never fails, charges more, sells exclusive
 * Signolegis enchants, and can lift curses.
 */
public class EnchantMenu implements Listener {

	static final int SLOT_ITEM = 19;
	static final int[] GRID = { 12, 13, 14, 15, 16, 21, 22, 23, 24, 25, 30, 31, 32, 33, 34 };
	static final int SLOT_PREV = 46;
	static final int SLOT_PAGE = 47;
	static final int SLOT_NEXT = 48;
	static final int SLOT_MINUS = 39;
	static final int SLOT_LEVEL = 40;
	static final int SLOT_PLUS = 41;
	static final int SLOT_ENCHANT = 28;
	static final int SLOT_UNCURSE = 37;
	static final int SLOT_CLOSE = 53;

	private final Signolegis si;
	private final Random random = new Random();

	/** Gear sitting in an open menu, saved to disk so a crash can't lose it (given back on join). */
	private final Map<UUID, ItemStack> stashed = new HashMap<>();
	private File stashFile;

	public EnchantMenu(Signolegis si) {
		this.si = si; // (the plugin's data folder isn't ready yet, so the saved items load on first use)
	}

	private void loadStash() {
		if (stashFile != null) {
			return;
		}
		stashFile = new File(si.getDataFolder(), "enchant_menu_items.yml");
		YamlConfiguration y = YamlConfiguration.loadConfiguration(stashFile);
		for (String k : y.getKeys(false)) {
			try {
				stashed.put(UUID.fromString(k), ItemStack.deserializeBytes(Base64.getDecoder().decode(y.getString(k, ""))));
			} catch (RuntimeException ex) {
				si.getLogger().warning("Could not read a saved enchant-menu item for " + k + ": " + ex.getMessage());
			}
		}
	}

	private void saveStash() {
		loadStash();
		YamlConfiguration y = new YamlConfiguration();
		stashed.forEach((id, it) -> y.set(id.toString(), Base64.getEncoder().encodeToString(it.serializeAsBytes())));
		try {
			if (stashed.isEmpty()) {
				stashFile.delete();
			} else {
				y.save(stashFile);
			}
		} catch (IOException ex) {
			si.getLogger().warning("Could not save enchant-menu items: " + ex.getMessage());
		}
	}

	/** Keeps the disk copy of the menu's gear in step with the gear slot. */
	private void stash(Player p, ItemStack item) {
		loadStash();
		ItemStack old = stashed.get(p.getUniqueId());
		boolean none = item == null || item.getType().isAir();
		if (none ? old == null : item.equals(old)) {
			return;
		}
		if (none) {
			stashed.remove(p.getUniqueId());
		} else {
			stashed.put(p.getUniqueId(), item.clone());
		}
		saveStash();
	}

	/** Gives back gear that was in a menu when the server stopped or crashed. */
	@EventHandler
	public void onJoin(PlayerJoinEvent e) {
		loadStash();
		Player p = e.getPlayer();
		ItemStack item = stashed.remove(p.getUniqueId());
		if (item == null) {
			return;
		}
		saveStash();
		Bukkit.getScheduler().runTask(si, () -> {
			for (ItemStack left : p.getInventory().addItem(item).values()) {
				p.getWorld().dropItemNaturally(p.getLocation(), left);
			}
			Chat.ok(p, "Your " + Text.pretty(item.getType().name()).toLowerCase() + " was returned from the enchanting menu.");
		});
	}

	// -- Vanilla enchanting would skip the costs here, so Signolegis gear can't use it --

	@EventHandler
	public void onVanillaPrepare(PrepareItemEnchantEvent e) {
		if (Gear.isGear(e.getItem())) {
			e.setCancelled(true);
			Chat.warn(e.getEnchanter(), "Gear is enchanted by right-clicking the table while holding it (or at an Enchantress).");
		}
	}

	@EventHandler
	public void onVanillaEnchant(EnchantItemEvent e) {
		if (Gear.isGear(e.getItem())) {
			e.setCancelled(true);
		}
	}

	/** No enchanted books or merging gear on an anvil (renaming and repairing with materials still work). */
	@EventHandler
	public void onAnvil(PrepareAnvilEvent e) {
		ItemStack first = e.getInventory().getFirstItem();
		ItemStack second = e.getInventory().getSecondItem();
		if (Gear.isGear(first) && second != null && (second.getType() == Material.ENCHANTED_BOOK || Gear.isGear(second))) {
			e.setResult(null);
		}
	}

	/** One enchantment in the grid: a vanilla or a Signolegis one. */
	private record Entry(Enchantment vanilla, CustomEnchant custom) {
		int max() {
			return vanilla != null ? vanilla.getMaxLevel() : custom.maxLevel;
		}

		String name() {
			return vanilla != null ? Text.pretty(vanilla.getKey().getKey()) : custom.label;
		}
	}

	private static class Holder implements InventoryHolder {
		boolean safe; // Enchantress: no failure, exclusive enchants, lifts curses
		int page;
		int selected = -1; // index into entries
		int target;
		final List<Entry> entries = new ArrayList<>();
		Inventory inv;

		@Override
		public Inventory getInventory() {
			return inv;
		}
	}

	// -- Opening --------------------------------------

	@EventHandler(ignoreCancelled = true)
	public void onTable(PlayerInteractEvent e) {
		if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND || e.getClickedBlock() == null
				|| e.getClickedBlock().getType() != Material.ENCHANTING_TABLE || e.getPlayer().isSneaking()
				|| !Gear.isGear(e.getPlayer().getInventory().getItemInMainHand())) {
			return;
		}
		e.setCancelled(true);
		open(e.getPlayer(), false);
	}

	/**
	 * Opens the menu. @param safe true for an Enchantress.
	 * (The gear in the player's hand is moved into the gear slot for convenience.)
	 */
	public void open(Player p, boolean safe) {
		Holder h = new Holder();
		h.safe = safe;
		h.inv = Bukkit.createInventory(h, 54, (safe ? ChatColor.DARK_PURPLE + "Enchantress" : ChatColor.DARK_PURPLE + "Enchanting table"));
		ItemStack hand = p.getInventory().getItemInMainHand();
		if (Gear.isGear(hand)) {
			h.inv.setItem(SLOT_ITEM, hand.clone());
			p.getInventory().setItemInMainHand(null);
		}
		render(p, h);
		p.openInventory(h.inv);
	}

	// -- Costs ----------------------------------------

	private double coinFor(Holder h, Entry en, int level) {
		double c = si.getConfig().getDouble("gear_enchanting.coins_per_level", 50) * level;
		if (en.custom != null) {
			c *= si.getConfig().getDouble("gear_enchanting.custom_cost_multiplier", 2);
		}
		if (h.safe) {
			c *= si.getConfig().getDouble("gear_enchanting.enchantress_multiplier", 2);
		}
		return Math.round(c);
	}

	private int essenceFor(int level) {
		return (int) Math.max(1, Math.ceil(level * si.getConfig().getDouble("gear_enchanting.essence_per_level", 1)));
	}

	private record Cost(int lapis, int essence, double coins) { }

	private Cost cost(Holder h, Entry en, int from, int to) {
		int lapis = 0;
		int essence = 0;
		double coins = 0;
		for (int l = from + 1; l <= to; l++) {
			lapis += l;
			essence += essenceFor(l);
			coins += coinFor(h, en, l);
		}
		return new Cost(lapis, essence, coins);
	}

	private double skillReduction(Player p) {
		Skills sk = si.getSkills();
		return sk == null ? 0 : sk.perk(p, Skill.ENCHANTING, "calm_hands", 0.60);
	}

	private double failChance(Player p, Holder h, Entry en, int target) {
		if (h.safe) {
			return 0;
		}
		double c = si.getConfig().getDouble("gear_enchanting.fail_base", 0.05)
				+ si.getConfig().getDouble("gear_enchanting.fail_per_level", 0.07) * (target - 1);
		if (en.custom != null) {
			c *= 1.5;
		}
		c *= 1 - skillReduction(p);
		return Math.max(0, Math.min(si.getConfig().getDouble("gear_enchanting.fail_max", 0.75), c));
	}

	private int current(Entry en, ItemStack item) {
		return en.vanilla != null ? item.getEnchantmentLevel(en.vanilla) : si.getGear().getCustom(item, en.custom);
	}

	/** @return "You are missing 3 lapis lazuli, 2 arcane essence and 12 ⛃." or null. */
	private String missing(Player p, Cost c) {
		List<String> parts = new ArrayList<>();
		int lapis = 0;
		for (ItemStack it : p.getInventory().getStorageContents()) { // same slots removeItem takes from (not offhand/armour)
			if (it != null && it.getType() == Material.LAPIS_LAZULI && !it.hasItemMeta()) {
				lapis += it.getAmount();
			}
		}
		if (lapis < c.lapis) {
			parts.add((c.lapis - lapis) + " lapis lazuli");
		}
		int ess = si.getGearUpgrades().countEssence(p);
		if (ess < c.essence) {
			parts.add((c.essence - ess) + " arcane essence");
		}
		Object econ = MoneyReward.economy();
		if (econ != null && c.coins > 0) {
			double short_ = c.coins - GearUpgrades.balance(econ, p);
			if (short_ > 0.0001) {
				parts.add(MoneyReward.format(econ, Math.ceil(short_)));
			}
		}
		if (parts.isEmpty()) {
			return null;
		}
		return "You are missing " + String.join(", ", parts.subList(0, Math.max(0, parts.size() - 1)))
				+ (parts.size() > 1 ? " and " : "") + parts.get(parts.size() - 1) + ".";
	}

	private String costText(Cost c) {
		Object econ = MoneyReward.economy();
		return c.lapis + " lapis, " + c.essence + " essence" + (econ != null && c.coins > 0 ? ", " + MoneyReward.format(econ, c.coins) : "");
	}

	// -- Drawing --------------------------------------

	private static ItemStack named(Material m, String name, String... lore) {
		ItemStack it = new ItemStack(m);
		ItemMeta meta = it.getItemMeta();
		meta.setDisplayName(name);
		if (lore.length > 0) {
			meta.setLore(List.of(lore));
		}
		it.setItemMeta(meta);
		return it;
	}

	private void render(Player p, Holder h) {
		Inventory inv = h.inv;
		ItemStack gearItem = inv.getItem(SLOT_ITEM);
		stash(p, gearItem);
		boolean hasGear = Gear.isGear(gearItem);
		// Background: dark glass, purple frame.
		for (int i = 0; i < 54; i++) {
			if (i == SLOT_ITEM) {
				continue;
			}
			boolean frame = i < 9 || i >= 45 || i % 9 == 0 || i % 9 == 8;
			inv.setItem(i, named(frame ? Material.PURPLE_STAINED_GLASS_PANE : Material.BLACK_STAINED_GLASS_PANE, " "));
		}
		inv.setItem(18, named(Material.PAPER, ChatColor.GRAY + "Gear goes here " + ChatColor.WHITE + "→"));
		inv.setItem(SLOT_CLOSE, named(Material.BARRIER, ChatColor.RED + "Close", ChatColor.GRAY + "Your gear is returned."));

		h.entries.clear();
		if (!hasGear) {
			h.selected = -1;
			inv.setItem(22, named(Material.BOOK, ChatColor.GRAY + "Put a weapon, tool or armour piece in the gear slot."));
			return;
		}
		Gear gear = si.getGear();
		Gear.Kind kind = Gear.kindOf(gearItem.getType());
		for (CustomEnchant c : CustomEnchant.values()) {
			if (c.fits(kind) && (!c.exclusive || h.safe)) {
				h.entries.add(new Entry(null, c));
			}
		}
		for (Enchantment en : Registry.ENCHANTMENT) {
			if (!en.getKey().getKey().endsWith("_curse") && en.canEnchantItem(gearItem)) {
				h.entries.add(new Entry(en, null));
			}
		}
		int pages = Math.max(1, (h.entries.size() + GRID.length - 1) / GRID.length);
		h.page = Math.max(0, Math.min(h.page, pages - 1));
		if (h.selected >= h.entries.size()) {
			h.selected = -1;
		}
		for (int i = 0; i < GRID.length; i++) {
			int idx = h.page * GRID.length + i;
			if (idx >= h.entries.size()) {
				break;
			}
			Entry en = h.entries.get(idx);
			int have = current(en, gearItem);
			ItemStack icon = named(en.custom != null ? Material.ENCHANTED_BOOK : Material.BOOK,
					(en.custom != null ? ChatColor.LIGHT_PURPLE : ChatColor.AQUA) + en.name() + ChatColor.GRAY + "  " + have + "/" + en.max(),
					have >= en.max() ? ChatColor.GREEN + "Max level" : ChatColor.DARK_GRAY + "Click to select",
					en.custom != null && en.custom.exclusive ? ChatColor.GOLD + "Enchantress exclusive" : "");
			if (idx == h.selected) {
				ItemMeta m = icon.getItemMeta();
				m.setEnchantmentGlintOverride(true);
				m.setDisplayName(ChatColor.YELLOW + "▶ " + m.getDisplayName());
				icon.setItemMeta(m);
			}
			inv.setItem(GRID[i], icon);
		}
		inv.setItem(SLOT_PREV, named(Material.ARROW, h.page > 0 ? ChatColor.WHITE + "Previous page" : ChatColor.DARK_GRAY + "Previous page"));
		inv.setItem(SLOT_PAGE, named(Material.PAPER, ChatColor.WHITE + "Page " + (h.page + 1) + "/" + pages));
		inv.setItem(SLOT_NEXT, named(Material.ARROW, h.page < pages - 1 ? ChatColor.WHITE + "Next page" : ChatColor.DARK_GRAY + "Next page"));

		if (h.safe && gear.isCursed(gearItem)) {
			Object econ = MoneyReward.economy();
			inv.setItem(SLOT_UNCURSE, named(Material.FIRE_CHARGE, ChatColor.RED + "Lift curse",
					ChatColor.GRAY + "Cost: " + uncurseCost(econ), ChatColor.DARK_GRAY + "Click to lift the curse"));
		}

		if (h.selected < 0) {
			inv.setItem(SLOT_ENCHANT, named(Material.GRAY_DYE, ChatColor.GRAY + "Enchant", ChatColor.DARK_GRAY + "Select an enchantment first."));
			return;
		}
		Entry en = h.entries.get(h.selected);
		int have = current(en, gearItem);
		if (have >= en.max()) {
			inv.setItem(SLOT_ENCHANT, named(Material.GRAY_DYE, ChatColor.GREEN + "Max level"));
			return;
		}
		h.target = Math.max(have + 1, Math.min(en.max(), h.target));
		inv.setItem(SLOT_MINUS, named(Material.RED_STAINED_GLASS_PANE, ChatColor.RED + "− level"));
		inv.setItem(SLOT_LEVEL, named(Material.ENCHANTED_BOOK, ChatColor.WHITE + en.name() + " " + h.target, ChatColor.GRAY + "From level " + have));
		inv.setItem(SLOT_PLUS, named(Material.LIME_STAINED_GLASS_PANE, ChatColor.GREEN + "+ level"));
		Cost c = cost(h, en, have, h.target);
		String miss = missing(p, c);
		List<String> lore = new ArrayList<>();
		lore.add(ChatColor.GRAY + "Cost: " + ChatColor.WHITE + costText(c));
		if (miss != null) {
			lore.add(ChatColor.RED + miss);
		}
		if (!h.safe) {
			lore.add(ChatColor.GRAY + "Failure chance: " + ChatColor.YELLOW + Math.round(failChance(p, h, en, h.target) * 100) + "%"
					+ ChatColor.DARK_GRAY + " (a failure can curse the item)");
		} else {
			lore.add(ChatColor.GREEN + "Can't fail");
		}
		inv.setItem(SLOT_ENCHANT, named(miss == null ? Material.EMERALD_BLOCK : Material.REDSTONE_BLOCK,
				(miss == null ? ChatColor.GREEN : ChatColor.RED) + "Enchant", lore.toArray(new String[0])));
	}

	private String uncurseCost(Object econ) {
		double coins = si.getConfig().getDouble("gear_enchanting.uncurse_coins", 300);
		return si.getConfig().getInt("gear_enchanting.uncurse_essence", 5) + " essence" + (econ != null ? ", " + MoneyReward.format(econ, coins) : "");
	}

	private void refreshLater(Player p, Holder h) {
		Bukkit.getScheduler().runTask(si, () -> {
			if (p.getOpenInventory().getTopInventory().getHolder() == h) {
				render(p, h);
			}
		});
	}

	// -- Clicks ---------------------------------------

	@EventHandler
	public void onClick(InventoryClickEvent e) {
		if (!(e.getView().getTopInventory().getHolder() instanceof Holder h) || !(e.getWhoClicked() instanceof Player p)) {
			return;
		}
		int raw = e.getRawSlot();
		if (raw >= 54) { // the player's own inventory
			if (e.getClick() == ClickType.DOUBLE_CLICK) {
				e.setCancelled(true);
			} else if (e.isShiftClick()) {
				e.setCancelled(true);
				ItemStack cur = e.getCurrentItem();
				if (Gear.isGear(cur) && h.inv.getItem(SLOT_ITEM) == null) {
					h.inv.setItem(SLOT_ITEM, cur.clone());
					e.setCurrentItem(null);
					h.selected = -1;
					render(p, h);
				}
			}
			return;
		}
		if (raw == SLOT_ITEM) {
			ItemStack cursor = e.getCursor();
			boolean plain = e.getClick() == ClickType.LEFT || e.getClick() == ClickType.RIGHT || e.getClick() == ClickType.SHIFT_LEFT;
			if (!plain || cursor != null && !cursor.getType().isAir() && !Gear.isGear(cursor)) {
				e.setCancelled(true);
				return;
			}
			h.selected = -1;
			refreshLater(p, h);
			return;
		}
		e.setCancelled(true);
		for (int i = 0; i < GRID.length; i++) {
			if (raw == GRID[i]) {
				int idx = h.page * GRID.length + i;
				if (idx < h.entries.size()) {
					h.selected = idx;
					h.target = 0; // clamped to current + 1 when drawn
					render(p, h);
				}
				return;
			}
		}
		switch (raw) {
			case SLOT_PREV -> { h.page--; render(p, h); }
			case SLOT_NEXT -> { h.page++; render(p, h); }
			case SLOT_MINUS -> { h.target--; render(p, h); }
			case SLOT_PLUS -> { h.target++; render(p, h); }
			case SLOT_ENCHANT -> enchant(p, h);
			case SLOT_UNCURSE -> uncurse(p, h);
			case SLOT_CLOSE -> p.closeInventory();
			default -> { }
		}
	}

	private void uncurse(Player p, Holder h) {
		ItemStack item = h.inv.getItem(SLOT_ITEM);
		if (!h.safe || !Gear.isGear(item) || !si.getGear().isCursed(item)) {
			return;
		}
		Object econ = MoneyReward.economy();
		Cost c = new Cost(0, si.getConfig().getInt("gear_enchanting.uncurse_essence", 5), si.getConfig().getDouble("gear_enchanting.uncurse_coins", 300));
		String miss = missing(p, c);
		if (miss != null) {
			Chat.error(p, miss);
			return;
		}
		if (econ != null && !GearUpgrades.withdraw(econ, p, c.coins)) {
			Chat.error(p, "The payment didn't go through.");
			return;
		}
		si.getGearUpgrades().takeEssence(p, c.essence);
		si.getGear().setCursed(item, false);
		h.inv.setItem(SLOT_ITEM, item);
		Chat.ok(p, "The curse is lifted.");
		render(p, h);
	}

	private void enchant(Player p, Holder h) {
		ItemStack item = h.inv.getItem(SLOT_ITEM);
		if (h.selected < 0 || h.selected >= h.entries.size() || !Gear.isGear(item)) {
			return;
		}
		Entry en = h.entries.get(h.selected);
		Gear gear = si.getGear();
		int have = current(en, item);
		if (have >= en.max()) {
			return;
		}
		int target = Math.max(have + 1, Math.min(en.max(), h.target));
		if (en.vanilla != null) {
			for (Enchantment other : item.getEnchantments().keySet()) {
				if (!other.equals(en.vanilla) && other.conflictsWith(en.vanilla)) {
					Chat.error(p, en.name() + " conflicts with " + Text.pretty(other.getKey().getKey()) + ".");
					return;
				}
			}
		}
		Cost c = cost(h, en, have, target);
		String miss = missing(p, c);
		if (miss != null) {
			Chat.error(p, miss);
			return;
		}
		Object econ = MoneyReward.economy();
		if (econ != null && c.coins > 0 && !GearUpgrades.withdraw(econ, p, c.coins)) {
			Chat.error(p, "The payment didn't go through.");
			return;
		}
		Skills skills = si.getSkills();
		boolean thrifty = skills != null && skills.roll(skills.perk(p, Skill.ENCHANTING, "thrifty", 0.30));
		if (!thrifty) {
			p.getInventory().removeItem(new ItemStack(Material.LAPIS_LAZULI, c.lapis));
			si.getGearUpgrades().takeEssence(p, c.essence);
		}
		if (random.nextDouble() < failChance(p, h, en, target)) {
			String extra = "";
			if (random.nextDouble() < si.getConfig().getDouble("gear_enchanting.curse_chance_on_fail", 0.25) * (1 - skillReduction(p))
					&& !gear.isCursed(item)) {
				gear.setCursed(item, true);
				extra = ChatColor.DARK_RED + " The item is cursed (-5% stats)!";
			}
			Chat.warn(p, "The enchantment fizzled." + (thrifty ? " (Thrifty Caster saved your materials.)" : "") + extra);
			if (skills != null) {
				skills.addXp(p, Skill.ENCHANTING, 4 * target);
			}
		} else {
			int result = target;
			if (skills != null && skills.rareUnlocked(p, Skill.ENCHANTING) && result < en.max()
					&& skills.roll(skills.perk(p, Skill.ENCHANTING, "arcane_surge", 0.15))) {
				result++;
				Chat.ok(p, "Arcane Surge! One extra level.");
			}
			if (en.vanilla != null) {
				item.addUnsafeEnchantment(en.vanilla, result);
				gear.updateLore(item);
			} else {
				gear.setCustom(item, en.custom, result);
			}
			Chat.ok(p, en.name() + " is now level " + result + (thrifty ? ". Thrifty Caster saved your materials." : "."));
			p.playSound(p.getLocation(), org.bukkit.Sound.BLOCK_ENCHANTMENT_TABLE_USE, 1f, 1f);
			if (skills != null) {
				skills.addXp(p, Skill.ENCHANTING, 10 * target);
			}
		}
		h.inv.setItem(SLOT_ITEM, item);
		render(p, h);
	}

	@EventHandler
	public void onDrag(InventoryDragEvent e) {
		if (e.getView().getTopInventory().getHolder() instanceof Holder && e.getRawSlots().stream().anyMatch(s -> s < 54)) {
			e.setCancelled(true);
		}
	}

	/** Gives the gear back when the menu closes. */
	@EventHandler
	public void onClose(InventoryCloseEvent e) {
		if (!(e.getInventory().getHolder() instanceof Holder h) || !(e.getPlayer() instanceof Player p)) {
			return;
		}
		ItemStack item = h.inv.getItem(SLOT_ITEM);
		stash(p, null);
		if (item == null || item.getType().isAir()) {
			return;
		}
		h.inv.setItem(SLOT_ITEM, null);
		for (ItemStack left : p.getInventory().addItem(item).values()) {
			p.getWorld().dropItemNaturally(p.getLocation(), left);
		}
		si.getGearListener().refreshWarnings(p);
	}
}
