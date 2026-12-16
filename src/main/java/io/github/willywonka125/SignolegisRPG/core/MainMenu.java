package io.github.willywonka125.SignolegisRPG.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Allay;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.cities.Cities;
import io.github.willywonka125.SignolegisRPG.cities.CityMenu;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceRef;
import io.github.willywonka125.SignolegisRPG.combat.Stat;
import io.github.willywonka125.SignolegisRPG.combat.StatBlock;
import io.github.willywonka125.SignolegisRPG.progression.GearSet;
import io.github.willywonka125.SignolegisRPG.progression.Levels;
import io.github.willywonka125.SignolegisRPG.progression.Progression;
import io.github.willywonka125.SignolegisRPG.progression.Rarity;
import io.github.willywonka125.SignolegisRPG.quests.QuestLogMenu;
import io.github.willywonka125.SignolegisRPG.quests.progress.PlayerQuestData;
import io.github.willywonka125.SignolegisRPG.skills.Skill;
import io.github.willywonka125.SignolegisRPG.skills.Skills;
import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.util.Menu;

/**
 * The main menu: the player's Dicta, locked in the hotbar (or /menu) that opens every player-facing system.
 * All pages share one layout: back bottom-left, close bottom-center.
 */
public final class MainMenu implements Listener, CommandExecutor {

	private static final int SIZE = 54;
	private static final int BACK = 45;
	private static final int CLOSE = 49;

	enum Page {
		MAIN("Dicta"), STATS("Your stats"), SKILLS("Your skills"), CODEX("Codex"),
		ZONES("Codex: Zones"), RARITIES("Codex: Rarities"), SETS("Codex: Armor sets"), SETTINGS("Settings");

		final String title;

		Page(String title) {
			this.title = title;
		}
	}

	private final Signolegis si;
	/** Marks the compass item. */
	private final NamespacedKey itemKey;
	/** Set on a player who turned the compass off in Settings. */
	private final NamespacedKey hiddenKey;

	public MainMenu(Signolegis instance) {
		si = instance;
		itemKey = new NamespacedKey(instance, "main_menu");
		hiddenKey = new NamespacedKey(instance, "main_menu_hidden");
	}

	private boolean on() {
		return si.getConfig().getBoolean("features.main_menu", true);
	}

	public void open(Player player, Page page) {
		player.openInventory(new View(player, page).getInventory());
	}

	@Override
	public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
		if (!(sender instanceof Player player)) {
			Chat.error(sender, "Only players can use this command.");
		} else if (!on()) {
			Chat.error(player, "Your Dicta is turned off on this server.");
		} else {
			open(player, Page.MAIN);
		}
		return true;
	}

	// -- The compass --------------------------------

	private boolean isCompass(ItemStack item) {
		if (item == null || (item.getType() != Material.BOOK && item.getType() != Material.COMPASS) || !item.hasItemMeta()) {
			return false;
		}
		return item.getItemMeta().getPersistentDataContainer().has(itemKey, PersistentDataType.BYTE);
	}

	private ItemStack compass() {
		ItemStack item = icon(Material.BOOK, ChatColor.GOLD + "" + ChatColor.BOLD + "Dicta",
				ChatColor.GRAY + "Quests, stats, skills, the Codex and settings.", "", ChatColor.YELLOW + "Click to open");
		ItemMeta meta = item.getItemMeta();
		meta.getPersistentDataContainer().set(itemKey, PersistentDataType.BYTE, (byte) 1);
		item.setItemMeta(meta);
		return item;
	}

	/** Gives the compass if the player should have it and doesn't, or takes it if they shouldn't. */
	private void sync(Player player) {
		if (!player.isOnline() || player.isDead()) {
			return;
		}
		PlayerInventory inv = player.getInventory();
		boolean want = on() && !player.getPersistentDataContainer().has(hiddenKey, PersistentDataType.BYTE);
		boolean has = false;
		ItemStack[] contents = inv.getContents();
		for (int i = 0; i < contents.length; i++) {
			if (isCompass(contents[i])) {
				if (contents[i].getType() == Material.BOOK) {
					ItemMeta named = compass().getItemMeta(); // picks up a changed name on books handed out earlier
					contents[i].setItemMeta(named);
					inv.setItem(i, contents[i]);
				}
				// A compass is the old version of this item: it goes, and the Dicta takes its place.
				if (want && !has && contents[i].getType() == Material.BOOK) {
					has = true;
				} else {
					inv.setItem(i, null);
				}
			}
		}
		if (!want) {
			return;
		}
		// The Dicta lives in the far-right hotbar slot. Whatever is in the way trades places with it.
		ItemStack last = inv.getItem(8);
		if (has) {
			for (int i = 0; i < contents.length && !isCompass(last); i++) {
				if (isCompass(inv.getItem(i))) {
					ItemStack book = inv.getItem(i);
					inv.setItem(i, last);
					inv.setItem(8, book);
					break;
				}
			}
			return;
		}
		if (last != null && last.getType() != Material.AIR && inv.firstEmpty() >= 0) {
			inv.setItem(inv.firstEmpty(), last);
			inv.setItem(8, compass());
			return;
		}
		// Slot 9 is free, or the inventory is full: take any free hotbar slot. With none, /menu still works.
		for (int slot = 8; slot >= 0; slot--) {
			ItemStack there = inv.getItem(slot);
			if (there == null || there.getType() == Material.AIR) {
				inv.setItem(slot, compass());
				return;
			}
		}
	}

	/**
	 * For a player who just asked for the Dicta back: it goes in the far-right slot even if their inventory is
	 * full, and whatever was there lands at their feet, where only they can pick it up.
	 */
	private void makeRoom(Player player) {
		PlayerInventory inv = player.getInventory();
		ItemStack last = inv.getItem(8);
		if (isCompass(last) || !on() || player.isDead()) {
			return;
		}
		inv.setItem(8, compass());
		if (last != null && last.getType() != Material.AIR) {
			for (ItemStack left : inv.addItem(last).values()) {
				player.getWorld().dropItem(player.getLocation(), left).setOwner(player.getUniqueId());
				Chat.send(player, ChatColor.YELLOW + "Your inventory is full, so the item from your last hotbar slot is on the ground next to you.");
			}
		}
	}

	@EventHandler
	public void onJoin(PlayerJoinEvent e) {
		Player player = e.getPlayer();
		Bukkit.getScheduler().runTaskLater(si, () -> sync(player), 10L);
	}

	@EventHandler
	public void onRespawn(PlayerRespawnEvent e) {
		Player player = e.getPlayer();
		Bukkit.getScheduler().runTaskLater(si, () -> sync(player), 2L);
	}

	@EventHandler(priority = EventPriority.LOW)
	public void onUse(PlayerInteractEvent e) {
		if (e.getAction() == Action.PHYSICAL || !isCompass(e.getItem())) {
			return;
		}
		e.setCancelled(true);
		boolean right = e.getAction() == Action.RIGHT_CLICK_AIR || e.getAction() == Action.RIGHT_CLICK_BLOCK;
		if (right && on()) {
			open(e.getPlayer(), Page.MAIN);
		}
	}

	@EventHandler(priority = EventPriority.LOW)
	public void onUseOnEntity(PlayerInteractEntityEvent e) {
		if ((e.getRightClicked() instanceof ItemFrame || e.getRightClicked() instanceof Allay)
				&& isCompass(e.getPlayer().getInventory().getItem(e.getHand()))) {
			e.setCancelled(true);
		}
	}

	@EventHandler(priority = EventPriority.LOW)
	public void onArmorStand(PlayerArmorStandManipulateEvent e) {
		if (isCompass(e.getPlayerItem())) {
			e.setCancelled(true);
		}
	}

	@EventHandler(priority = EventPriority.LOW)
	public void onDrop(PlayerDropItemEvent e) {
		if (isCompass(e.getItemDrop().getItemStack())) {
			e.setCancelled(true);
		}
	}

	@EventHandler(priority = EventPriority.LOW)
	public void onSwap(PlayerSwapHandItemsEvent e) {
		if (isCompass(e.getMainHandItem()) || isCompass(e.getOffHandItem())) {
			e.setCancelled(true);
		}
	}

	@EventHandler
	public void onDeath(PlayerDeathEvent e) {
		e.getDrops().removeIf(this::isCompass);
	}

	@EventHandler(priority = EventPriority.LOW)
	public void onClick(InventoryClickEvent e) {
		if (!(e.getWhoClicked() instanceof Player player)) {
			return;
		}
		PlayerInventory inv = player.getInventory();
		boolean swapped = (e.getClick() == ClickType.NUMBER_KEY && e.getHotbarButton() >= 0 && isCompass(inv.getItem(e.getHotbarButton())))
				|| (e.getClick() == ClickType.SWAP_OFFHAND && isCompass(inv.getItemInOffHand()));
		boolean clicked = isCompass(e.getCurrentItem());
		if (!clicked && !swapped && !isCompass(e.getCursor())) {
			return;
		}
		e.setCancelled(true);
		if (clicked && !swapped && on() && !(e.getView().getTopInventory().getHolder() instanceof Menu)) {
			Bukkit.getScheduler().runTask(si, () -> open(player, Page.MAIN));
		}
	}

	@EventHandler(priority = EventPriority.LOW)
	public void onDrag(InventoryDragEvent e) {
		if (isCompass(e.getOldCursor())) {
			e.setCancelled(true);
		}
	}

	// -- The pages ----------------------------------

	private static ItemStack icon(Material material, String name, String... lore) {
		return icon(material, name, List.of(lore));
	}

	private static ItemStack icon(Material material, String name, List<String> lore) {
		ItemStack item = new ItemStack(material);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(name);
		meta.setLore(lore);
		meta.addItemFlags(ItemFlag.values());
		item.setItemMeta(meta);
		return item;
	}

	private static Material skillIcon(Skill skill) {
		return switch (skill) {
			case MINING -> Material.IRON_PICKAXE;
			case WOODCUTTING -> Material.OAK_LOG;
			case HERBALISM -> Material.WHEAT;
			case EXCAVATION -> Material.IRON_SHOVEL;
			case FISHING -> Material.FISHING_ROD;
			case SWORDS -> Material.IRON_SWORD;
			case AXES -> Material.IRON_AXE;
			case ARCHERY -> Material.BOW;
			case UNARMED -> Material.RABBIT_FOOT;
			case ACROBATICS -> Material.FEATHER;
			case SMITHING -> Material.ANVIL;
			case WOODWORKING -> Material.CRAFTING_TABLE;
			case TAILORING -> Material.LEATHER_CHESTPLATE;
			case ENCHANTING -> Material.ENCHANTING_TABLE;
		};
	}

	/** One open page of the menu. */
	private final class View implements Menu {

		private final Player player;
		private final Page page;
		private final Inventory inv;
		private final Map<Integer, Runnable> actions = new HashMap<>();

		View(Player player, Page page) {
			this.player = player;
			this.page = page;
			inv = Bukkit.createInventory(this, SIZE, page.title);
			build();
		}

		@Override
		public Inventory getInventory() {
			return inv;
		}

		@Override
		public void handleClick(HumanEntity who, int slot, ClickType click) {
			Runnable action = actions.get(slot);
			if (action == null) {
				return;
			}
			player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.4f, 1f);
			// Next tick: changing the open inventory from inside its own click event isn't safe.
			Bukkit.getScheduler().runTask(si, () -> {
				if (player.isOnline() && player.getOpenInventory().getTopInventory().equals(inv)) {
					action.run();
				}
			});
		}

		private void button(int slot, ItemStack item, Runnable action) {
			inv.setItem(slot, item);
			actions.put(slot, action);
		}

		private void link(int slot, ItemStack item, Page to) {
			button(slot, item, () -> open(player, to));
		}

		private void build() {
			switch (page) {
				case MAIN -> main();
				case STATS -> stats();
				case SKILLS -> skills();
				case CODEX -> codex();
				case ZONES -> zones();
				case RARITIES -> rarities();
				case SETS -> sets();
				case SETTINGS -> settings();
			}
			if (page != Page.MAIN) {
				boolean inCodex = page == Page.ZONES || page == Page.RARITIES || page == Page.SETS;
				link(BACK, icon(Material.ARROW, ChatColor.WHITE + "Back"), inCodex ? Page.CODEX : Page.MAIN);
			}
			button(CLOSE, icon(Material.BARRIER, ChatColor.RED + "Close"), player::closeInventory);
		}

		private void main() {
			Levels levels = si.getLevels();
			int level = levels.getLevel(player);
			link(13, icon(Material.EXPERIENCE_BOTTLE, ChatColor.GOLD + player.getName() + ChatColor.GRAY + "  Level " + level,
					ChatColor.GRAY + "To level " + (level + 1) + ": " + ChatColor.AQUA + Levels.format(levels.xpToNextLevel(player)) + " XP",
					ChatColor.GRAY + "You are in " + si.getProgression().zoneAt(player.getLocation()).label(),
					"", ChatColor.YELLOW + "Click for your stats"), Page.STATS);
			int active = si.getQuestManager().getData(player).getActive().size();
			button(20, icon(Material.WRITABLE_BOOK, ChatColor.YELLOW + "Quests",
					ChatColor.GRAY + (active == 0 ? "No active quests. Look for a ! above a townsperson." : active + " active"),
					"", ChatColor.YELLOW + "Click to open your quest log"),
					() -> player.openInventory(new QuestLogMenu(si, player).getInventory()));
			link(22, icon(Material.IRON_SWORD, ChatColor.GREEN + "Skills",
					ChatColor.GRAY + "Your 14 skills and their abilities.", "", ChatColor.YELLOW + "Click to open"), Page.SKILLS);
			link(24, icon(Material.BOOK, ChatColor.AQUA + "Codex",
					ChatColor.GRAY + "Zones, rarities, armor sets and how things work.", "", ChatColor.YELLOW + "Click to open"), Page.CODEX);
			Cities cities = si.getCities();
			if (cities.on("fast_travel")) {
				button(29, icon(Material.ENDER_PEARL, ChatColor.GOLD + "Fast travel",
						ChatColor.GRAY + "Go back to any village, town or city you've been to.", "", ChatColor.YELLOW + "Click to open"),
						() -> CityMenu.openTravel(si, cities, player, 0));
			} else {
				inv.setItem(29, locked(Material.ENDER_PEARL, "Fast travel", "Turned off on this server."));
			}
			PlaceRef town = cities.on("contracts") ? cities.settlementAt(player) : null;
			if (town != null) {
				button(38, icon(Material.EMERALD, ChatColor.GREEN + "Contracts",
						ChatColor.GRAY + "Daily and weekly jobs in " + town.name() + ".", "", ChatColor.YELLOW + "Click to open"),
						() -> CityMenu.openContracts(si, cities, player, town));
			} else {
				inv.setItem(38, locked(Material.EMERALD, "Contracts", "Walk into a village, town or city to see its jobs."));
			}
			PlaceRef building = cities.on("building_services") ? cities.serviceBuildingAt(player) : null;
			if (building != null) {
				button(42, icon(Material.BELL, ChatColor.GOLD + "This building",
						ChatColor.GRAY + "See what's on offer here.", "", ChatColor.YELLOW + "Click to open"),
						() -> player.performCommand("services"));
			} else {
				inv.setItem(42, locked(Material.BELL, "Building services", "Step inside a tavern, bathhouse, church or guildhall."));
			}
			if (si.getCollections().on()) {
				button(31, icon(Material.CHEST, ChatColor.AQUA + "Collections and bestiary",
						ChatColor.GRAY + "What you've gathered and defeated, and what it's earned you.", "", ChatColor.YELLOW + "Click to open"),
						() -> si.getCollections().open(player, false));
			} else {
				inv.setItem(31, locked(Material.CHEST, "Collections", "Turned off on this server."));
			}
			if (si.getStory().on() && !si.getStory().revealed(player)) {
				inv.setItem(11, locked(Material.PAPER, "Obligations", "For the recording of one's obligations. These pages are blank."));
			} else if (si.getStory().on()) {
				button(11, icon(Material.CANDLE, ChatColor.GOLD + "The story",
						ChatColor.GRAY + "The main questline.", "", ChatColor.YELLOW + "Click to open"),
						() -> si.getStory().open(player));
			} else {
				inv.setItem(11, locked(Material.CANDLE, "The story", "Turned off on this server."));
			}
			if (si.getReputation().on()) {
				button(15, icon(Material.SHIELD, ChatColor.RED + "Factions",
						ChatColor.GRAY + "Who likes you, and what that gets you.", "", ChatColor.YELLOW + "Click to open"),
						() -> si.getReputation().open(player));
			} else {
				inv.setItem(15, locked(Material.SHIELD, "Factions", "Turned off on this server."));
			}
			if (si.getParties().on()) {
				button(33, icon(Material.PLAYER_HEAD, ChatColor.GREEN + "Party",
						ChatColor.GRAY + "Team up with up to three other players.", "", ChatColor.YELLOW + "Click to open"),
						() -> si.getParties().open(player));
			} else {
				inv.setItem(33, locked(Material.PLAYER_HEAD, "Party", "Turned off on this server."));
			}
			if (si.getDungeons().on()) {
				inv.setItem(39, icon(Material.DEEPSLATE_BRICKS, ChatColor.DARK_RED + "Dungeons",
						ChatColor.GRAY + "Find a dungeon on your map and walk in", ChatColor.GRAY + "to start a run of it."));
			} else {
				inv.setItem(39, locked(Material.DEEPSLATE_BRICKS, "Dungeons", "Turned off on this server."));
			}
			if (si.getAccessories().on()) {
				button(21, icon(Material.BUNDLE, ChatColor.GOLD + "Accessories",
						ChatColor.GRAY + "Small permanent bonuses you find and earn.", "", ChatColor.YELLOW + "Click to open"),
						() -> si.getAccessories().open(player));
			} else {
				inv.setItem(21, locked(Material.BUNDLE, "Accessories", "Turned off on this server."));
			}
			if (si.getPerks().on()) {
				button(23, icon(Material.EXPERIENCE_BOTTLE, ChatColor.GREEN + "Skill perks",
						ChatColor.GRAY + "Pick a perk at levels 25, 50, 75 and 100.", "", ChatColor.YELLOW + "Click to open"),
						() -> si.getPerks().open(player));
			} else {
				inv.setItem(23, locked(Material.EXPERIENCE_BOTTLE, "Skill perks", "Turned off on this server."));
			}
			if (si.getMarket().on()) {
				button(30, icon(Material.GOLD_INGOT, ChatColor.GOLD + "Market",
						ChatColor.GRAY + "Auction house, shop and trading.", "", ChatColor.YELLOW + "Click to open"),
						() -> si.getMarket().open(player));
			} else {
				inv.setItem(30, locked(Material.GOLD_INGOT, "Market", "Not available on this server."));
			}
			if (si.getBounties().on()) {
				button(32, icon(Material.GOAT_HORN, ChatColor.LIGHT_PURPLE + "Bounties and events",
						ChatColor.GRAY + "Hunt a wanted monster, or see what's happening.", "", ChatColor.YELLOW + "Click to open"),
						() -> si.getBounties().open(player));
			} else {
				inv.setItem(32, locked(Material.GOAT_HORN, "Bounties and events", "Turned off on this server."));
			}
			if (si.getBossKeys().on()) {
				button(41, icon(Material.TRIAL_KEY, ChatColor.GOLD + "Boss keys",
						ChatColor.GRAY + "Buy a key and pick a fight.", "", ChatColor.YELLOW + "Click to open"),
						() -> si.getBossKeys().open(player));
			} else {
				inv.setItem(41, locked(Material.TRIAL_KEY, "Boss keys", "Turned off on this server."));
			}
			link(40, icon(Material.COMPARATOR, ChatColor.WHITE + "Settings",
					ChatColor.GRAY + "Quest display, waypoints, messages, your Dicta.", "", ChatColor.YELLOW + "Click to open"), Page.SETTINGS);
		}

		private ItemStack locked(Material material, String name, String how) {
			return icon(material, ChatColor.DARK_GRAY + name, ChatColor.RED + "Not available yet", ChatColor.GRAY + how);
		}

		private void stats() {
			StatBlock melee = si.getPlayerStats().total(player, false);
			StatBlock ranged = si.getPlayerStats().total(player, true);
			Material[] icons = { Material.APPLE, Material.IRON_SWORD, Material.SHIELD, Material.GOLD_NUGGET,
					Material.GOLD_INGOT, Material.SUGAR, Material.REDSTONE, Material.FEATHER };
			int[] slots = { 10, 12, 14, 16, 28, 30, 32, 34 };
			for (Stat stat : Stat.values()) {
				List<String> lore = new ArrayList<>();
				if (stat == Stat.ATTACK) {
					lore.add(ChatColor.GRAY + "With a bow: " + ChatColor.WHITE + stat.format(ranged.get(stat)));
				} else if (stat == Stat.DEFENSE) {
					double taken = 100 / (100 + Math.max(0, melee.get(stat)));
					lore.add(ChatColor.GRAY + "You take " + Math.round(taken * 100) + "% damage");
				}
				inv.setItem(slots[stat.ordinal()], icon(icons[stat.ordinal()],
						stat.color() + stat.label() + ": " + ChatColor.WHITE + stat.format(melee.get(stat)), lore));
			}
		}

		private void skills() {
			Skills skills = si.getSkills();
			int[] slots = { 10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 28, 29, 30, 31 };
			for (Skill skill : Skill.values()) {
				int level = skills.getLevel(player, skill);
				List<String> lore = new ArrayList<>();
				lore.add(level >= skills.maxLevel() ? ChatColor.GOLD + "Maxed"
						: ChatColor.GRAY + "XP: " + ChatColor.WHITE + Levels.format(skills.getXp(player, skill))
								+ ChatColor.GRAY + " / " + Levels.format(skills.xpToNext(level)));
				if (!skill.crafting()) {
					lore.add(ChatColor.GRAY + "Ability: " + ChatColor.WHITE + skill.abilityName()
							+ (skills.activeUnlocked(player, skill) ? "" : ChatColor.RED + " (unlocks at level " + skills.activeUnlock() + ")"));
					lore.add(ChatColor.DARK_GRAY + skill.trigger());
				}
				lore.add(skills.rareUnlocked(player, skill) ? ChatColor.LIGHT_PURPLE + "Rare perk unlocked"
						: ChatColor.DARK_GRAY + "Rare perk unlocks at level " + skills.rareUnlock());
				lore.add("");
				lore.add(ChatColor.YELLOW + "Click for full details in chat");
				button(slots[skill.ordinal()], icon(skillIcon(skill), skill.color() + skill.label() + ChatColor.GRAY + "  Level " + level, lore),
						() -> {
							player.closeInventory();
							player.performCommand("skills " + skill.key());
						});
			}
		}

		private void codex() {
			link(11, icon(Material.FILLED_MAP, ChatColor.AQUA + "Zones", ChatColor.GRAY + "Farther out is more dangerous."), Page.ZONES);
			link(13, icon(Material.AMETHYST_SHARD, ChatColor.LIGHT_PURPLE + "Gear rarities", ChatColor.GRAY + "The eight tiers of gear."), Page.RARITIES);
			link(15, icon(Material.DIAMOND_CHESTPLATE, ChatColor.GREEN + "Armor sets", ChatColor.GRAY + "Bonuses for wearing matching pieces."), Page.SETS);
			inv.setItem(28, icon(Material.WRITABLE_BOOK, ChatColor.YELLOW + "How quests work",
					ChatColor.GRAY + "Talk to townspeople with a ! above them.", ChatColor.GRAY + "Your quest log shows what to do next.",
					ChatColor.GRAY + "The bar above your hotbar points the way."));
			inv.setItem(30, icon(Material.SMITHING_TABLE, ChatColor.GOLD + "How upgrading works",
					ChatColor.GRAY + "Hold your gear and right-click a smithing table.", ChatColor.GRAY + "The Forge opens and shows the price before you pay.",
					ChatColor.GRAY + "Sneak to use the normal block.",
					ChatColor.GRAY + "Upgrade Stones from mobs give a free level:", ChatColor.GRAY + "click one onto the gear."));
			inv.setItem(32, icon(Material.BLAST_FURNACE, ChatColor.GOLD + "How reforging works",
					ChatColor.GRAY + "Hold your gear and right-click a blast furnace.", ChatColor.GRAY + "The Forge opens and shows the price before you pay.",
					ChatColor.GRAY + "Sneak to use the normal block."));
			inv.setItem(34, icon(Material.ENCHANTING_TABLE, ChatColor.DARK_PURPLE + "How enchanting works",
					ChatColor.GRAY + "Use an enchanting table with lapis", ChatColor.GRAY + "and Arcane Essence.",
					ChatColor.GRAY + "An enchant can fail, and a failure", ChatColor.GRAY + "can curse the item."));
		}

		private void zones() {
			int slot = 10;
			Progression.Zone here = si.getProgression().zoneAt(player.getLocation());
			for (Progression.Zone zone : si.getProgression().zones()) {
				if (slot > 34) {
					break;
				}
				List<String> lore = new ArrayList<>();
				lore.add(ChatColor.GRAY + "Starts " + Levels.formatFull(Math.round(zone.from())) + " blocks from 0, 0");
				lore.add(ChatColor.GRAY + "Quests around level " + ChatColor.WHITE + zone.questLevel());
				if (zone.number() == here.number()) {
					lore.add(ChatColor.GREEN + "You are here");
				}
				inv.setItem(slot, icon(zone.number() == here.number() ? Material.FILLED_MAP : Material.MAP, ChatColor.AQUA + zone.label(), lore));
				slot = slot % 9 == 7 ? slot + 3 : slot + 1;
			}
		}

		private void rarities() {
			Material[] icons = { Material.GRAY_DYE, Material.WHITE_DYE, Material.LIME_DYE, Material.BLUE_DYE,
					Material.PURPLE_DYE, Material.ORANGE_DYE, Material.MAGENTA_DYE, Material.RED_DYE };
			int[] slots = { 10, 12, 14, 16, 28, 30, 32, 34 };
			for (Rarity r : Rarity.values()) {
				inv.setItem(slots[r.ordinal()], icon(icons[r.ordinal()], r.display(),
						ChatColor.GRAY + "Stats: " + ChatColor.WHITE + "x" + r.statMult,
						ChatColor.GRAY + "Level cap: " + ChatColor.WHITE + "x" + r.capMult,
						ChatColor.GRAY + "Bonus stats: " + ChatColor.WHITE + r.bonus));
			}
		}

		private void sets() {
			int[] slots = { 11, 13, 15, 29, 31, 33 };
			GearSet[] all = GearSet.values();
			for (int i = 0; i < all.length && i < slots.length; i++) {
				GearSet set = all[i];
				inv.setItem(slots[i], icon(Material.IRON_CHESTPLATE, set.color + set.label,
						ChatColor.GRAY + "2 pieces: " + ChatColor.WHITE + GearSet.describe(set.two),
						ChatColor.GRAY + "4 pieces, extra: " + ChatColor.WHITE + GearSet.describe(set.four)));
			}
		}

		private void settings() {
			PlayerQuestData data = si.getQuestManager().getData(player);
			toggle(19, Material.OAK_SIGN, "Quest display", "The quest tracker on your screen.", data.isHudEnabled(), "quests hud");
			toggle(21, Material.RECOVERY_COMPASS, "Quest waypoints", "Quest markers on your locator bar.", data.isWaypointsEnabled(), "quests waypoints");
			toggle(23, Material.BELL, "Quest messages", "\"New quest available\" messages.", data.isNotifyEnabled(), "quests notify");
			boolean shown = !player.getPersistentDataContainer().has(hiddenKey, PersistentDataType.BYTE);
			button(25, state(Material.BOOK, "Dicta in hotbar", "Your Dicta opens this menu. /menu always works.", shown), () -> {
				if (shown) {
					player.getPersistentDataContainer().set(hiddenKey, PersistentDataType.BYTE, (byte) 1);
				} else {
					player.getPersistentDataContainer().remove(hiddenKey);
				}
				sync(player);
				if (shown == false) {
					makeRoom(player);
				}
				open(player, Page.SETTINGS);
			});
		}

		private ItemStack state(Material material, String name, String what, boolean isOn) {
			return icon(material, ChatColor.WHITE + name + ": " + (isOn ? ChatColor.GREEN + "On" : ChatColor.RED + "Off"),
					ChatColor.GRAY + what, "", ChatColor.YELLOW + "Click to turn " + (isOn ? "off" : "on"));
		}

		private void toggle(int slot, Material material, String name, String what, boolean isOn, String command) {
			button(slot, state(material, name, what, isOn), () -> {
				player.performCommand(command);
				open(player, Page.SETTINGS);
			});
		}
	}
}
