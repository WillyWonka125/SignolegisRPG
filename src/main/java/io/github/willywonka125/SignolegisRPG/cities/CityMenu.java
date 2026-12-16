package io.github.willywonka125.SignolegisRPG.cities;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.cities.Cities.Service;
import io.github.willywonka125.SignolegisRPG.cities.Cities.Waystone;
import io.github.willywonka125.SignolegisRPG.cities.ContractBoard.Contract;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceRef;
import io.github.willywonka125.SignolegisRPG.progression.Levels;
import io.github.willywonka125.SignolegisRPG.quests.rewards.MoneyReward;
import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.util.Menu;
import io.github.willywonka125.SignolegisRPG.util.Text;

/** The fast travel list, a settlement's contract board and a building's services. Same layout as the main menu. */
public final class CityMenu implements Menu {

	private static final int BACK = 45;
	private static final int CLOSE = 49;
	private static final int PREV = 48;
	private static final int NEXT = 50;
	private static final int[] GRID = { 10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25,
			28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43 };

	private final Signolegis si;
	private final Cities cities;
	private final Player player;
	private final Inventory inv;
	private final Map<Integer, Runnable> actions = new HashMap<>();

	private CityMenu(Signolegis si, Cities cities, Player player, String title) {
		this.si = si;
		this.cities = cities;
		this.player = player;
		inv = Bukkit.createInventory(this, 54, title);
		button(BACK, icon(Material.ARROW, ChatColor.WHITE + "Back"), () -> player.performCommand("menu"));
		button(CLOSE, icon(Material.BARRIER, ChatColor.RED + "Close"), player::closeInventory);
	}

	public static void openTravel(Signolegis si, Cities cities, Player player, int page) {
		CityMenu m = new CityMenu(si, cities, player, "Fast travel");
		List<Waystone> all = cities.waystones(player);
		if (all.isEmpty()) {
			m.inv.setItem(22, icon(Material.MAP, ChatColor.GRAY + "No waystones yet",
					ChatColor.GRAY + "Walk into a village, town or city", ChatColor.GRAY + "and it will appear here."));
		}
		int from = page * GRID.length;
		Object economy = MoneyReward.economy();
		for (int i = 0; i < GRID.length && from + i < all.size(); i++) {
			Waystone w = all.get(from + i);
			List<String> lore = new ArrayList<>();
			if (w.world().equals(player.getWorld().getName())) {
				double dx = w.x() - player.getLocation().getX();
				double dz = w.z() - player.getLocation().getZ();
				lore.add(ChatColor.GRAY + Levels.formatFull(Math.round(Math.hypot(dx, dz))) + " blocks " + Cities.direction(dx, dz));
			} else {
				lore.add(ChatColor.GRAY + "In another world");
			}
			lore.add(ChatColor.GRAY + "Cost: " + ChatColor.GOLD + (economy == null ? "free" : MoneyReward.format(economy, cities.fare(player, w))));
			lore.add("");
			lore.add(ChatColor.YELLOW + "Click to travel");
			m.button(GRID[i], icon(Material.ENDER_PEARL, ChatColor.GOLD + w.name(), lore), () -> {
				player.closeInventory();
				cities.travelTo(player, w);
			});
		}
		if (page > 0) {
			m.button(PREV, icon(Material.SPECTRAL_ARROW, ChatColor.WHITE + "Previous page"), () -> openTravel(si, cities, player, page - 1));
		}
		if (from + GRID.length < all.size()) {
			m.button(NEXT, icon(Material.SPECTRAL_ARROW, ChatColor.WHITE + "Next page"), () -> openTravel(si, cities, player, page + 1));
		}
		player.openInventory(m.inv);
	}

	public static void openContracts(Signolegis si, Cities cities, Player player, PlaceRef settlement) {
		CityMenu m = new CityMenu(si, cities, player, "Contracts: " + settlement.name());
		long today = LocalDate.now().toEpochDay();
		Object economy = MoneyReward.economy();
		int[] daily = { 10, 11, 12, 19, 20, 21, 28, 29, 30 };
		int[] weekly = { 15, 24 };
		int d = 0;
		int w = 0;
		for (Contract c : ContractBoard.offered(Cities.placeKey(settlement), today)) {
			int slot = c.weekly() ? weekly[w++] : daily[d++];
			boolean done = cities.isDone(player, c);
			int kills = cities.progress(player, c);
			String what = c.kill()
					? "Defeat " + c.amount() + " " + (c.target().equals("ANY") ? "hostile mobs" : Text.pretty(c.target().toLowerCase(Locale.ROOT)) + "s")
					: "Deliver " + c.amount() + " " + Text.pretty(c.target().toLowerCase(Locale.ROOT));
			List<String> lore = new ArrayList<>();
			lore.add(ChatColor.GRAY + (c.weekly() ? "Weekly contract" : "Daily contract"));
			if (economy != null) {
				lore.add(ChatColor.GRAY + "Pays " + ChatColor.GOLD + MoneyReward.format(economy, cities.coinsFor(player, settlement, c))
						+ ChatColor.GRAY + " and XP");
			}
			lore.add("");
			Material icon;
			if (done) {
				icon = Material.GRAY_DYE;
				lore.add(ChatColor.GREEN + "Done");
			} else if (!c.kill()) {
				icon = Material.CHEST;
				lore.add(ChatColor.YELLOW + "Click to hand in the items");
			} else if (kills < 0) {
				icon = Material.IRON_SWORD;
				lore.add(ChatColor.YELLOW + "Click to take this contract");
			} else if (kills < c.amount()) {
				icon = Material.CLOCK;
				lore.add(ChatColor.AQUA + "In progress: " + kills + " / " + c.amount());
			} else {
				icon = Material.EMERALD;
				lore.add(ChatColor.YELLOW + "Finished. Click to collect your pay");
			}
			ItemStack item = icon(icon, (done ? ChatColor.DARK_GRAY : ChatColor.WHITE) + what, lore);
			if (done) {
				m.inv.setItem(slot, item);
			} else {
				m.button(slot, item, () -> {
					cities.use(player, settlement, c);
					openContracts(si, cities, player, settlement);
				});
			}
		}
		m.inv.setItem(4, icon(Material.WRITABLE_BOOK, ChatColor.GOLD + "Contract board",
				ChatColor.GRAY + "Three new jobs a day. A job waits three days for you.",
				ChatColor.GRAY + "Daily contracts done today: " + cities.dailiesDoneToday(player) + " / " + cities.dailyLimit()));
		player.openInventory(m.inv);
	}

	static void openService(Signolegis si, Cities cities, Player player, PlaceRef building) {
		Service service = cities.service(building);
		if (service == null) {
			return;
		}
		if (service == Service.CONTRACTS) {
			PlaceRef settlement = cities.settlementAt(player);
			if (settlement == null) {
				Chat.error(player, "The contract board is only open in a village, town or city.");
			} else {
				openContracts(si, cities, player, settlement);
			}
			return;
		}
		CityMenu m = new CityMenu(si, cities, player, building.name().isEmpty() ? Text.pretty(building.type()) : building.name());
		switch (service) {
			case TAVERN -> {
				m.button(21, icon(Material.COOKED_BEEF, ChatColor.GOLD + "A meal and a rest",
						ChatColor.GRAY + "Full food, and extra hearts for 10 minutes.", price(cities, player, "tavern", 25)), () -> {
					player.closeInventory();
					cities.rest(player);
				});
				m.button(23, icon(Material.MAP, ChatColor.AQUA + "Ask for rumors",
						ChatColor.GRAY + "The barkeep points you to a place", ChatColor.GRAY + "you haven't been.", ChatColor.GREEN + "Free"), () -> {
					player.closeInventory();
					cities.rumor(player);
				});
			}
			case BATHHOUSE -> m.button(22, icon(Material.WATER_BUCKET, ChatColor.AQUA + "A hot bath",
					ChatColor.GRAY + "Speed and haste for 10 minutes.", price(cities, player, "bathhouse", 40)), () -> {
				player.closeInventory();
				cities.bathe(player);
			});
			case ABBEY -> {
				m.button(21, icon(Material.GLISTERING_MELON_SLICE, ChatColor.GREEN + "Blessing",
						ChatColor.GRAY + "Cures poison and other ailments.", ChatColor.GREEN + "Free"), () -> {
					player.closeInventory();
					cities.cleanse(player);
				});
				m.button(23, icon(Material.FIRE_CHARGE, ChatColor.RED + "Lift a curse",
						ChatColor.GRAY + "Removes the curse from the item in your hand.", price(cities, player, "abbey_curse", 300)), () -> {
					player.closeInventory();
					cities.liftCurse(player);
				});
			}
			default -> { }
		}
		player.openInventory(m.inv);
	}

	private static String price(Cities cities, Player player, String key, double fallback) {
		Object economy = MoneyReward.economy();
		return ChatColor.GRAY + "Cost: " + ChatColor.GOLD + (economy == null ? "free" : MoneyReward.format(economy, cities.price(player, key, fallback)));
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
}
