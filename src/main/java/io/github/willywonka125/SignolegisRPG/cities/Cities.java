package io.github.willywonka125.SignolegisRPG.cities;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.cities.ContractBoard.Contract;
import io.github.willywonka125.SignolegisRPG.core.PlayerStore;
import io.github.willywonka125.SignolegisRPG.core.Rewards;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceEnterEvent;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceKind;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceRef;
import io.github.willywonka125.SignolegisRPG.integration.places.Places;
import io.github.willywonka125.SignolegisRPG.progression.Levels;
import io.github.willywonka125.SignolegisRPG.quests.rewards.MoneyReward;
import io.github.willywonka125.SignolegisRPG.progress.Reputation.Faction;
import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.util.Text;

import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.TextComponent;

/**
 * What there is to do in a generated settlement: building services, waystones (fast travel between
 * settlements the player has been to) and the contract board. The menus are in {@link CityMenu}.
 */
public final class Cities implements Listener, CommandExecutor {

	/** What a building can do for a player. Which buildings offer what is in config.yml, cities.services. */
	public enum Service { TAVERN, BATHHOUSE, ABBEY, CONTRACTS }

	/** A settlement the player has been to, and the spot they can travel back to. */
	public record Waystone(String key, String name, String world, double x, double y, double z) { }

	private static final String SPAWN_REASON_KEY = "contract_no_credit";

	private final Signolegis si;
	private final Map<UUID, YamlConfiguration> travel = new HashMap<>();
	private final Map<UUID, YamlConfiguration> contracts = new HashMap<>();
	/** The service building each player was last seen in, to greet them once per visit. */
	private final Map<UUID, Long> inBuilding = new HashMap<>();
	private final Map<UUID, Long> lastHurt = new HashMap<>();
	private final Map<UUID, Integer> warmups = new HashMap<>();
	private final org.bukkit.NamespacedKey noCredit;

	public Cities(Signolegis instance) {
		si = instance;
		noCredit = new org.bukkit.NamespacedKey(instance, SPAWN_REASON_KEY);
	}

	public void start() {
		Bukkit.getScheduler().runTaskTimer(si, () -> {
			if (!on("building_services")) {
				return;
			}
			for (Player p : Bukkit.getOnlinePlayers()) {
				greet(p);
			}
		}, 40L, 30L);
	}

	private PlayerStore store() {
		return si.getPlayerStore();
	}

	/** @return Whether this part is switched on. All of them keep player data, so they also need the database. */
	public boolean on(String feature) {
		return si.getConfig().getBoolean("features." + feature, true) && store() != null;
	}

	private YamlConfiguration data(Map<UUID, YamlConfiguration> cache, String section, UUID id) {
		return cache.computeIfAbsent(id, k -> {
			YamlConfiguration yml = new YamlConfiguration();
			String saved = store().get(section, k);
			if (saved != null) {
				try {
					yml.loadFromString(saved);
				} catch (InvalidConfigurationException ex) {
					si.getLogger().severe("Could not read " + section + " data for " + k + ": " + ex.getMessage());
				}
			}
			return yml;
		});
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent e) {
		UUID id = e.getPlayer().getUniqueId();
		travel.remove(id);
		contracts.remove(id);
		inBuilding.remove(id);
		lastHurt.remove(id);
		cancelWarmup(id);
	}

	// -- Where the player is ------------------------

	/** @return The living settlement the player is standing in, or null. */
	public PlaceRef settlementAt(Player player) {
		Places places = si.getPlaces();
		if (!places.isActive(player.getWorld())) {
			return null;
		}
		for (PlaceRef place : places.placesAt(player.getLocation())) {
			if (place.kind() == PlaceKind.SETTLEMENT && !place.ruined() && places.isSurveyed(place)) {
				return place;
			}
		}
		return null;
	}

	/** @return The building the player is inside, if it offers a service, or null. */
	public PlaceRef serviceBuildingAt(Player player) {
		Places places = si.getPlaces();
		if (!places.isActive(player.getWorld())) {
			return null;
		}
		PlaceRef building = places.buildingAt(player.getLocation()).orElse(null);
		return building != null && service(building) != null ? building : null;
	}

	/** @return What this kind of building offers, or null. */
	public Service service(PlaceRef building) {
		String name = si.getConfig().getString("cities.services." + building.type().toLowerCase(Locale.ROOT));
		if (name == null) {
			return null;
		}
		try {
			Service s = Service.valueOf(name.toUpperCase(Locale.ROOT));
			return s == Service.CONTRACTS && !on("contracts") ? null : s;
		} catch (IllegalArgumentException ex) {
			return null;
		}
	}

	private void greet(Player player) {
		// Looking up a building can read saved data from disk, so first make sure there could be one here.
		Places places = si.getPlaces();
		if (!places.isActive(player.getWorld()) || places.placesAt(player.getLocation()).stream()
				.noneMatch(p -> p.kind() == PlaceKind.SETTLEMENT || p.kind() == PlaceKind.SITE)) {
			inBuilding.remove(player.getUniqueId());
			return;
		}
		PlaceRef building = serviceBuildingAt(player);
		if (building == null) {
			inBuilding.remove(player.getUniqueId());
			return;
		}
		Long before = inBuilding.put(player.getUniqueId(), building.id());
		if (before != null && before == building.id()) {
			return;
		}
		String name = building.name().isEmpty() ? Text.pretty(building.type()) : building.name();
		TextComponent open = new TextComponent("[See what's on offer]");
		open.setColor(net.md_5.bungee.api.ChatColor.YELLOW);
		open.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/services"));
		TextComponent line = new TextComponent(net.md_5.bungee.api.chat.TextComponent.fromLegacyText(
				ChatColor.GOLD + name + ChatColor.GRAY + "  "));
		line.addExtra(open);
		player.spigot().sendMessage(line);
	}

	@Override
	public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
		if (!(sender instanceof Player player)) {
			Chat.error(sender, "Only players can use this command.");
			return true;
		}
		if (!on("building_services")) {
			Chat.error(player, "Building services are turned off on this server.");
			return true;
		}
		PlaceRef building = serviceBuildingAt(player);
		if (building == null) {
			Chat.error(player, "Step inside a tavern, bathhouse, church or guildhall first.");
			return true;
		}
		CityMenu.openService(si, this, player, building);
		return true;
	}

	// -- Services -----------------------------------

	/** What a service costs this player, after their faction discount. */
	double price(Player player, String service, double fallback) {
		Faction faction = service.equals("abbey_curse") ? Faction.LAMPLIT : Faction.GUILDS;
		double full = si.getConfig().getDouble("cities.prices." + service, fallback);
		return Math.round(full * (1 - 0.10 * si.getReputation().rank(player, faction)));
	}

	/** Charges for a service. With no economy plugin, services are free. @return false if they can't pay. */
	private boolean charge(Player player, double price, String reason) {
		if (MoneyReward.economy() == null || Rewards.takeCoins(player, price, reason)) {
			return true;
		}
		Chat.error(player, "That costs " + MoneyReward.format(MoneyReward.economy(), price) + ", and you don't have enough.");
		return false;
	}

	void rest(Player player) {
		if (!charge(player, price(player, "tavern", 25), "Tavern")) {
			return;
		}
		int ticks = 20 * 60 * 10;
		player.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, ticks, 1));
		player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 20 * 30, 0));
		player.setFoodLevel(20);
		player.setSaturation(10f);
		player.playSound(player.getLocation(), Sound.ENTITY_GENERIC_DRINK, 1f, 1f);
		Chat.ok(player, "A hot meal and a good chair. You feel well rested.");
	}

	void rumor(Player player) {
		Location at = player.getLocation();
		YamlConfiguration known = data(travel, PlayerStore.TRAVEL, player.getUniqueId());
		PlaceRef best = null;
		for (PlaceRef p : si.getPlaces().near(player.getWorld(), PlaceKind.SETTLEMENT, at.getBlockX(), at.getBlockZ(), 4000)) {
			if (p.ruined() || known.contains(waystoneKey(p)) || !si.getPlaces().isSurveyed(p)) {
				continue;
			}
			if (best == null || p.distance(at.getX(), at.getZ()) < best.distance(at.getX(), at.getZ())) {
				best = p;
			}
		}
		if (best == null) {
			Chat.send(player, ChatColor.GRAY + "\"Can't think of anywhere you haven't been. Ask me again further out.\"");
			return;
		}
		Chat.send(player, ChatColor.GRAY + "\"Ever been to " + ChatColor.GOLD + best.name() + ChatColor.GRAY + "? About "
				+ Levels.formatFull(Math.round(best.distance(at.getX(), at.getZ()) / 50) * 50) + " blocks "
				+ direction(best.x() - at.getX(), best.z() - at.getZ()) + " of here.\"");
	}

	/** @return The compass direction of an offset, in words. North is negative z. */
	static String direction(double dx, double dz) {
		String[] names = { "north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west" };
		int i = (int) Math.round(Math.toDegrees(Math.atan2(dx, -dz)) / 45.0);
		return names[Math.floorMod(i, 8)];
	}

	void bathe(Player player) {
		if (!charge(player, price(player, "bathhouse", 40), "Bathhouse")) {
			return;
		}
		int ticks = 20 * 60 * 10;
		player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, ticks, 0));
		player.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, ticks, 0));
		player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_SPLASH, 0.8f, 1.2f);
		Chat.ok(player, "You feel light on your feet. Speed and haste for 10 minutes.");
	}

	void liftCurse(Player player) {
		ItemStack held = player.getInventory().getItemInMainHand();
		if (held.getType().isAir() || !si.getGear().isCursed(held)) {
			Chat.error(player, "Hold the cursed item in your hand first.");
			return;
		}
		if (!charge(player, price(player, "abbey_curse", 300), "Curse removal")) {
			return;
		}
		si.getGear().setCursed(held, false);
		si.getGearListener().refreshWarnings(player);
		player.playSound(player.getLocation(), Sound.BLOCK_BELL_USE, 1f, 1f);
		Chat.ok(player, "The curse is lifted.");
	}

	void cleanse(Player player) {
		for (PotionEffectType bad : List.of(PotionEffectType.POISON, PotionEffectType.WITHER, PotionEffectType.WEAKNESS,
				PotionEffectType.SLOWNESS, PotionEffectType.MINING_FATIGUE, PotionEffectType.HUNGER,
				PotionEffectType.BLINDNESS, PotionEffectType.DARKNESS, PotionEffectType.NAUSEA)) {
			player.removePotionEffect(bad);
		}
		player.setFireTicks(0);
		player.playSound(player.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.6f, 1.4f);
		Chat.ok(player, "You have been blessed. Poison and other ailments are gone.");
	}

	// -- Waystones ----------------------------------

	private static String waystoneKey(PlaceRef place) {
		return place.world().replace('.', '_') + ":" + place.id();
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onEnter(PlaceEnterEvent e) {
		PlaceRef place = e.getPlace();
		Player player = e.getPlayer();
		if (!on("fast_travel") || place.kind() != PlaceKind.SETTLEMENT || place.ruined() || !si.getPlaces().isSurveyed(place)) {
			return;
		}
		// Only from solid footing: the spot they discover it from is the spot they'll arrive at.
		if (player.isFlying() || player.isGliding() || player.isInsideVehicle()
				|| !player.getLocation().subtract(0, 0.2, 0).getBlock().getType().isSolid()) {
			return;
		}
		YamlConfiguration known = data(travel, PlayerStore.TRAVEL, player.getUniqueId());
		String key = waystoneKey(place);
		if (known.contains(key)) {
			return;
		}
		Location at = player.getLocation();
		known.set(key + ".name", place.name());
		known.set(key + ".world", place.world());
		known.set(key + ".x", at.getX());
		known.set(key + ".y", at.getY());
		known.set(key + ".z", at.getZ());
		store().save(PlayerStore.TRAVEL, player.getUniqueId(), known.saveToString());
		si.getReputation().add(player, Faction.ORDINANCE, 50);
		player.sendTitle(ChatColor.GOLD + place.name(), ChatColor.GRAY + "Waystone discovered", 10, 50, 15);
		player.playSound(at, Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.6f, 1f);
		Chat.ok(player, "You can now fast travel to " + place.name() + " from your Dicta.");
	}

	/** @return The settlements the player can travel to: this world first, nearest first. */
	public List<Waystone> waystones(Player player) {
		YamlConfiguration known = data(travel, PlayerStore.TRAVEL, player.getUniqueId());
		List<Waystone> out = new ArrayList<>();
		for (String key : known.getKeys(false)) {
			ConfigurationSection s = known.getConfigurationSection(key);
			if (s != null) {
				out.add(new Waystone(key, s.getString("name", "?"), s.getString("world", ""), s.getDouble("x"), s.getDouble("y"), s.getDouble("z")));
			}
		}
		Location at = player.getLocation();
		out.sort(Comparator.comparing((Waystone w) -> !w.world().equals(player.getWorld().getName()))
				.thenComparingDouble(w -> Math.hypot(w.x() - at.getX(), w.z() - at.getZ())));
		return out;
	}

	double fare(Player player, Waystone to) {
		ConfigurationSection c = si.getConfig();
		if (!to.world().equals(player.getWorld().getName())) {
			return c.getDouble("cities.travel.other_world", 250);
		}
		double full = fare(Math.hypot(to.x() - player.getLocation().getX(), to.z() - player.getLocation().getZ()),
				c.getDouble("cities.travel.base", 20), c.getDouble("cities.travel.per_1000_blocks", 10), c.getDouble("cities.travel.max", 500));
		return Math.round(full * (1 - 0.05 * si.getReputation().rank(player, Faction.ORDINANCE)));
	}

	static double fare(double blocks, double base, double per1000, double max) {
		return Math.min(max, Math.round(base + per1000 * blocks / 1000));
	}

	void travelTo(Player player, Waystone to) {
		UUID id = player.getUniqueId();
		if (warmups.containsKey(id)) {
			Chat.error(player, "You're already getting ready to travel.");
			return;
		}
		if (System.currentTimeMillis() - lastHurt.getOrDefault(id, 0L) < 10_000) {
			Chat.error(player, "You can't travel right after being hurt. Give it a few seconds.");
			return;
		}
		if (Bukkit.getWorld(to.world()) == null) {
			Chat.error(player, "That world isn't loaded right now.");
			return;
		}
		Location start = player.getLocation();
		Chat.send(player, ChatColor.GRAY + "Travelling to " + ChatColor.GOLD + to.name() + ChatColor.GRAY + ". Stand still for 3 seconds...");
		int[] seconds = { 0 };
		int task = Bukkit.getScheduler().scheduleSyncRepeatingTask(si, () -> {
			if (!player.isOnline() || player.isDead()) {
				cancelWarmup(id);
				return;
			}
			if (player.getWorld() != start.getWorld() || player.getLocation().distanceSquared(start) > 1) {
				cancelWarmup(id);
				Chat.send(player, ChatColor.YELLOW + "You moved, so the trip is off. Nothing was charged.");
				return;
			}
			if (++seconds[0] < 3) {
				return;
			}
			cancelWarmup(id);
			World world = Bukkit.getWorld(to.world());
			if (world == null || !charge(player, fare(player, to), "Fast travel")) {
				return;
			}
			player.teleport(new Location(world, to.x(), to.y(), to.z(), start.getYaw(), start.getPitch()));
			player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.7f, 1f);
		}, 20L, 20L);
		warmups.put(id, task);
	}

	private void cancelWarmup(UUID id) {
		Integer task = warmups.remove(id);
		if (task != null) {
			Bukkit.getScheduler().cancelTask(task);
		}
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onHurt(EntityDamageEvent e) {
		if (e.getEntity() instanceof Player p && e.getFinalDamage() > 0) {
			UUID id = p.getUniqueId();
			lastHurt.put(id, System.currentTimeMillis());
			if (warmups.containsKey(id)) {
				cancelWarmup(id);
				Chat.send(p, ChatColor.YELLOW + "You were hurt, so the trip is off. Nothing was charged.");
			}
		}
	}

	// -- Contracts ----------------------------------

	static String placeKey(PlaceRef settlement) {
		return settlement.world().replace('.', '_').replace('|', '_') + ":" + settlement.id();
	}

	private static long today() {
		return LocalDate.now().toEpochDay();
	}

	/** The player's contract data: done.&lt;id&gt; = day finished, taken.&lt;id&gt; = kills so far. */
	private YamlConfiguration contractData(Player player) {
		return data(contracts, PlayerStore.CONTRACTS, player.getUniqueId());
	}

	boolean isDone(Player player, Contract c) {
		return contractData(player).contains("done." + c.id());
	}

	/** @return Kills so far on a taken contract, or -1 if it isn't taken. */
	int progress(Player player, Contract c) {
		return contractData(player).getInt("taken." + c.id() + ".kills", -1);
	}

	int coinsFor(Player player, PlaceRef settlement, Contract c) {
		// A far-off town doesn't pay a new player endgame money.
		int zone = Math.min(si.getProgression().zoneAt(settlement.x(), settlement.z()).questLevel(), si.getLevels().getLevel(player) + 10);
		int base = ContractBoard.coins(c, zone,
				si.getConfig().getDouble("cities.contracts.coins_base", 60), si.getConfig().getDouble("cities.contracts.coins_per_level", 3));
		int ranks = si.getReputation().townRank(player, placeKey(settlement)) + (c.kill() ? si.getReputation().rank(player, Faction.DELVERS) : 0);
		return (int) Math.round(base * (1 + 0.05 * ranks));
	}

	int dailyLimit() {
		return si.getConfig().getInt("cities.contracts.daily_limit", 9);
	}

	int dailiesDoneToday(Player player) {
		ConfigurationSection done = contractData(player).getConfigurationSection("done");
		int n = 0;
		if (done != null) {
			for (Map.Entry<String, Object> e : done.getValues(false).entrySet()) {
				if (e.getKey().contains("|d") && e.getValue() instanceof Number day && day.longValue() == today()) {
					n++;
				}
			}
		}
		return n;
	}

	int weekliesDone(Player player) {
		ConfigurationSection done = contractData(player).getConfigurationSection("done");
		String week = "|w" + Math.floorDiv(today() + 3, 7) + "|";
		int n = 0;
		if (done != null) {
			for (String id : done.getKeys(false)) {
				if (id.contains(week)) {
					n++;
				}
			}
		}
		return n;
	}

	/** A player clicked a contract on a settlement's board: take it, or hand it in. */
	void use(Player player, PlaceRef settlement, Contract c) {
		PlaceRef here = settlementAt(player);
		if (here == null || here.id() != settlement.id()) {
			Chat.error(player, "You need to be in " + settlement.name() + " for that.");
			return;
		}
		if (isDone(player, c)) {
			Chat.error(player, "You've already finished that one.");
			return;
		}
		if (!ContractBoard.offered(placeKey(settlement), today()).contains(c)) {
			Chat.error(player, "That contract has expired.");
			return;
		}
		if (!c.weekly() && dailiesDoneToday(player) >= dailyLimit()) {
			Chat.error(player, "You've done " + dailyLimit() + " daily contracts today. Come back tomorrow.");
			return;
		}
		int weeklyLimit = si.getConfig().getInt("cities.contracts.weekly_limit", 4);
		if (c.weekly() && weekliesDone(player) >= weeklyLimit) {
			Chat.error(player, "You've done " + weeklyLimit + " weekly contracts this week. More open up on Monday.");
			return;
		}
		YamlConfiguration d = contractData(player);
		if (c.kill()) {
			int kills = progress(player, c);
			if (kills < 0) {
				prune(d);
				ConfigurationSection open = d.getConfigurationSection("taken");
				int max = si.getConfig().getInt("cities.contracts.open_limit", 12);
				if (open != null && open.getKeys(false).size() >= max) {
					Chat.error(player, "You already have " + max + " contracts on the go. Hand some in first.");
					return;
				}
				d.set("taken." + c.id() + ".kills", 0);
				d.set("taken." + c.id() + ".day", today());
				save(player);
				Chat.ok(player, "Contract taken. Come back here when it's done.");
				return;
			}
			if (kills < c.amount()) {
				Chat.error(player, "Not finished yet: " + kills + " of " + c.amount() + ".");
				return;
			}
		} else {
			Material material = Material.matchMaterial(c.target());
			if (material == null || !takePlain(player, material, c.amount())) {
				Chat.error(player, "You need " + c.amount() + " " + Text.pretty(c.target().toLowerCase(Locale.ROOT)) + " in your inventory.");
				return;
			}
		}
		d.set("taken." + c.id(), null);
		d.set("done." + c.id(), today());
		prune(d);
		save(player);
		int coins = coinsFor(player, settlement, c);
		int standing = c.weekly() ? 160 : 40;
		si.getReputation().addTown(player, placeKey(settlement), settlement.name(), standing);
		si.getReputation().add(player, c.kill() ? Faction.DELVERS : Faction.GUILDS, standing);
		if (c.target().equals("ZOMBIE") || c.target().equals("SKELETON")) {
			si.getReputation().add(player, Faction.LAMPLIT, standing);
		}
		int level = si.getLevels().getLevel(player);
		long xp = Math.max(1, Math.round(si.getProgression().xpToNext(level) * (c.weekly() ? 0.25 : 0.06)));
		boolean paid = MoneyReward.economy() != null && Rewards.giveCoins(player, coins, "Contract");
		Rewards.giveXp(player, xp);
		player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.2f);
		Chat.ok(player, "Contract complete!" + (paid ? " +" + MoneyReward.format(MoneyReward.economy(), coins) : "") + "  +" + Levels.format(xp) + " XP");
	}

	/** Takes this many of a material, counting only ordinary items (no names, enchantments or tags). All or nothing. */
	private static boolean takePlain(Player player, Material material, int amount) {
		ItemStack[] slots = player.getInventory().getStorageContents();
		int have = 0;
		for (ItemStack it : slots) {
			if (it != null && it.getType() == material && !it.hasItemMeta()) {
				have += it.getAmount();
			}
		}
		if (have < amount) {
			return false;
		}
		int left = amount;
		for (ItemStack it : slots) {
			if (left > 0 && it != null && it.getType() == material && !it.hasItemMeta()) {
				int take = Math.min(left, it.getAmount());
				it.setAmount(it.getAmount() - take);
				left -= take;
			}
		}
		player.getInventory().setStorageContents(slots);
		return true;
	}

	/** Forgets contracts that can't be handed in any more. */
	private static void prune(YamlConfiguration d) {
		long oldest = today() - 8;
		ConfigurationSection done = d.getConfigurationSection("done");
		if (done != null) {
			for (String id : done.getKeys(false)) {
				if (done.getLong(id) < oldest) {
					done.set(id, null);
				}
			}
		}
		ConfigurationSection taken = d.getConfigurationSection("taken");
		if (taken != null) {
			for (String id : taken.getKeys(false)) {
				int bar = id.indexOf('|');
				if (taken.getLong(id + ".day") < oldest
						|| bar < 0 || ContractBoard.offered(id.substring(0, bar), today()).stream().noneMatch(o -> o.id().equals(id))) {
					taken.set(id, null);
				}
			}
		}
	}

	private void save(Player player) {
		store().save(PlayerStore.CONTRACTS, player.getUniqueId(), contractData(player).saveToString());
	}

	/** Mobs from spawners, eggs and the like don't count towards contracts. */
	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onSpawn(CreatureSpawnEvent e) {
		switch (e.getSpawnReason().name()) {
		case "SPAWNER", "TRIAL_SPAWNER", "SPAWNER_EGG", "SPAWN_ITEM_USE", "DISPENSE_EGG", "COMMAND", "SLIME_SPLIT" ->
			e.getEntity().getPersistentDataContainer().set(noCredit, PersistentDataType.BYTE, (byte) 1);
		default -> { }
		}
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onKill(EntityDeathEvent e) {
		Player killer = e.getEntity().getKiller();
		if (killer == null || !(e.getEntity() instanceof Enemy) || !on("contracts")
				|| e.getEntity().getPersistentDataContainer().has(noCredit, PersistentDataType.BYTE)) {
			return;
		}
		for (Player player : si.getParties().sharers(killer, e.getEntity().getLocation())) {
			creditKill(player, e);
		}
	}

	private void creditKill(Player killer, EntityDeathEvent e) {
		YamlConfiguration d = contractData(killer);
		ConfigurationSection taken = d.getConfigurationSection("taken");
		if (taken == null) {
			return;
		}
		boolean changed = false;
		for (String id : taken.getKeys(false)) {
			int bar = id.indexOf('|');
			if (bar < 0) {
				continue;
			}
			for (Contract c : ContractBoard.offered(id.substring(0, bar), today())) {
				if (!c.id().equals(id) || !c.kill() || !(c.target().equals("ANY") || c.target().equals(e.getEntityType().name()))) {
					continue;
				}
				int kills = taken.getInt(id + ".kills");
				if (kills < c.amount()) {
					taken.set(id + ".kills", kills + 1);
					changed = true;
					if (kills + 1 == c.amount()) {
						Chat.ok(killer, "Contract ready to hand in. Head back to the town that gave it to you.");
					}
					break;
				}
			}
			if (changed) {
				break; // one kill counts for one contract
			}
		}
		if (changed) {
			save(killer);
		}
	}
}
