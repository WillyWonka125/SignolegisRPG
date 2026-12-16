package io.github.willywonka125.SignolegisRPG.progress;

import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Difficulty;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.core.PlayerStore;
import io.github.willywonka125.SignolegisRPG.core.Rewards;
import io.github.willywonka125.SignolegisRPG.progression.Gear;
import io.github.willywonka125.SignolegisRPG.quests.rewards.MoneyReward;
import io.github.willywonka125.SignolegisRPG.util.Chat;

/**
 * Instanced dungeons. Each run gets its own copy of the dungeon in a slot of one shared void world. There is
 * one dungeon so far, the Underroad: three rooms of monsters and a boss, in three difficulty tiers.
 */
public final class Dungeons implements Listener, CommandExecutor {

	static final String WORLD = "signolegis_dungeons";
	static final int SLOTS = 6;
	static final int SLOT_SPACING = 1024;
	static final int FLOOR = 64;
	static final int HEIGHT = 8;
	/** Length of each room along x, walls included: entrance, three fights, boss. */
	static final int[] ROOM_LENGTH = { 11, 19, 19, 19, 25 };
	static final int HALF_WIDTH = 9;

	record Tier(String key, String label, int level, int mobLevel, int fee, int coins, double luck) { }

	static final List<Tier> TIERS = List.of(
			new Tier("1", "Tier I", 15, 18, 100, 300, 0.2),
			new Tier("2", "Tier II", 35, 40, 300, 800, 0.5),
			new Tier("3", "Tier III", 60, 68, 700, 1800, 0.9));

	private record Spawn(EntityType type, int count) { }

	/** What waits in each room (index 0 is the entrance). The first mob in the last room is the boss. */
	private static final List<List<Spawn>> ROOMS = List.of(
			List.of(),
			List.of(new Spawn(EntityType.ZOMBIE, 6)),
			List.of(new Spawn(EntityType.SKELETON, 5)),
			List.of(new Spawn(EntityType.SPIDER, 3), new Spawn(EntityType.HUSK, 4)),
			List.of(new Spawn(EntityType.WITHER_SKELETON, 1), new Spawn(EntityType.SKELETON, 2)));

	private static final class Run {
		int slot;
		Tier tier;
		final List<UUID> members = new ArrayList<>();
		final List<UUID> mobs = new ArrayList<>();
		int room = 1;
		boolean spawned = false;
		int deaths = 0;
		long started;
		/** Set when the boss is down: the time everyone is sent home. */
		long closesAt = 0;
	}

	private final Signolegis si;
	private final NamespacedKey returnKey;
	private final Run[] runs = new Run[SLOTS];
	private final Random random = new Random();

	public Dungeons(Signolegis instance) {
		si = instance;
		returnKey = new NamespacedKey(instance, "dungeon_return");
	}

	public boolean on() {
		return si.getConfig().getBoolean("features.dungeons", true) && si.getPlayerStore() != null;
	}

	public void start() {
		Bukkit.getScheduler().runTaskTimer(si, this::tick, 20L, 20L);
	}

	/** Sends everyone home (plugin shutdown). */
	public void stop() {
		for (Run run : runs) {
			if (run != null) {
				end(run);
			}
		}
	}

	private World world() {
		World w = Bukkit.getWorld(WORLD);
		if (w == null) {
			w = new WorldCreator(WORLD).generator(new ChunkGenerator() { }).generateStructures(false).createWorld();
		}
		if (w != null && w.getDifficulty() == Difficulty.PEACEFUL) {
			w.setDifficulty(Difficulty.NORMAL);
		}
		return w;
	}

	private Run runOf(UUID player) {
		for (Run run : runs) {
			if (run != null && run.members.contains(player)) {
				return run;
			}
		}
		return null;
	}

	// -- Geometry -----------------------------------

	/** @return The x offset where a room starts, from the slot's origin. */
	static int roomStart(int room) {
		int x = 0;
		for (int i = 0; i < room; i++) {
			x += ROOM_LENGTH[i];
		}
		return x;
	}

	private static int originX(int slot) {
		return slot * SLOT_SPACING;
	}

	private static Location entrance(World w, int slot) {
		return new Location(w, originX(slot) + 3.5, FLOOR + 1, 0.5, -90, 0);
	}

	private void build(World w, int slot) {
		int x0 = originX(slot);
		for (int room = 0; room < ROOM_LENGTH.length; room++) {
			int start = x0 + roomStart(room);
			int end = start + ROOM_LENGTH[room] - 1;
			for (int x = start; x <= end; x++) {
				for (int z = -HALF_WIDTH; z <= HALF_WIDTH; z++) {
					for (int y = FLOOR; y <= FLOOR + HEIGHT; y++) {
						boolean wall = x == start || x == end || z == -HALF_WIDTH || z == HALF_WIDTH;
						Material m;
						if (y == FLOOR) {
							m = Material.DEEPSLATE_TILES;
						} else if (y == FLOOR + HEIGHT) {
							m = (x - start) % 5 == 2 && Math.floorMod(z, 5) == 2 ? Material.SHROOMLIGHT : Material.DEEPSLATE_BRICKS;
						} else if (wall) {
							m = (x + z) % 7 == 0 ? Material.CRACKED_DEEPSLATE_BRICKS : Material.DEEPSLATE_BRICKS;
						} else {
							m = Material.AIR;
						}
						w.getBlockAt(x, y, z).setType(m, false);
					}
				}
			}
		}
		for (int room = 1; room < ROOM_LENGTH.length; room++) {
			door(w, slot, room, Material.IRON_BLOCK);
		}
		// The first door is open: nothing has to be cleared to leave the entrance.
		door(w, slot, 1, Material.AIR);
	}

	/** Fills the doorway into this room (both walls between it and the room before). */
	private static void door(World w, int slot, int room, Material material) {
		int x = originX(slot) + roomStart(room);
		for (int dx = -1; dx <= 0; dx++) {
			for (int z = -1; z <= 1; z++) {
				for (int y = FLOOR + 1; y <= FLOOR + 3; y++) {
					w.getBlockAt(x + dx, y, z).setType(material, false);
				}
			}
		}
	}

	private void tickets(World w, int slot, boolean hold) {
		int x0 = originX(slot);
		for (int cx = x0 >> 4; cx <= (x0 + roomStart(ROOM_LENGTH.length)) >> 4; cx++) {
			for (int cz = -HALF_WIDTH >> 4; cz <= HALF_WIDTH >> 4; cz++) {
				if (hold) {
					w.addPluginChunkTicket(cx, cz, si);
				} else {
					w.removePluginChunkTicket(cx, cz, si);
				}
			}
		}
	}

	// -- Running ------------------------------------

	private void enter(Player leader, Tier tier) {
		if (!on()) {
			Chat.error(leader, "Dungeons are turned off on this server.");
			return;
		}
		if (!si.getParties().isLeaderOrAlone(leader)) {
			Chat.error(leader, "Your party leader has to start the run.");
			return;
		}
		List<Player> group = si.getParties().group(leader);
		boolean economy = MoneyReward.economy() != null;
		for (Player p : group) {
			String problem = null;
			if (runOf(p.getUniqueId()) != null) {
				problem = " is already in a dungeon.";
			} else if (p.isDead()) {
				problem = " needs to respawn first.";
			} else if (si.getLevels().getLevel(p) < tier.level()) {
				problem = " needs to be level " + tier.level() + ".";
			} else if (economy && !canPay(p, tier.fee())) {
				problem = " doesn't have the " + tier.fee() + " coins to get in.";
			}
			if (problem != null) {
				Chat.error(leader, p.getName() + problem);
				return;
			}
		}
		int slot = Arrays.asList(runs).indexOf(null);
		if (slot < 0) {
			Chat.error(leader, "Every dungeon is taken right now. Try again in a few minutes.");
			return;
		}
		World w = world();
		if (w == null) {
			Chat.error(leader, "The dungeon couldn't be opened. Tell an admin to check the server log.");
			return;
		}
		tickets(w, slot, true);
		build(w, slot);
		clearEntities(w, slot);
		Run run = new Run();
		run.slot = slot;
		run.tier = tier;
		run.started = System.currentTimeMillis();
		runs[slot] = run;
		for (Player p : group) {
			if (economy && !Rewards.takeCoins(p, tier.fee(), "Dungeon entry")) {
				continue;
			}
			p.closeInventory();
			p.leaveVehicle();
			Location from = p.getLocation();
			p.getPersistentDataContainer().set(returnKey, PersistentDataType.STRING, String.join(";", from.getWorld().getName(),
					String.valueOf(from.getX()), String.valueOf(from.getY()), String.valueOf(from.getZ())));
			run.members.add(p.getUniqueId());
			if (!p.teleport(entrance(w, slot))) {
				run.members.remove(p.getUniqueId());
				p.getPersistentDataContainer().remove(returnKey);
				if (economy) {
					Rewards.giveCoins(p, tier.fee(), "Dungeon entry refund");
				}
				Chat.error(p, "Something stopped you from being moved into the dungeon. You weren't charged.");
				continue;
			}
			p.sendTitle(ChatColor.DARK_RED + "The Underroad", ChatColor.GRAY + tier.label(), 10, 60, 20);
			Chat.ok(p, "Clear each room to open the next door. Your party has " + lives() + " deaths to spare. /dungeon leave gets you out.");
		}
		if (run.members.isEmpty()) {
			end(run);
		}
	}

	private static boolean canPay(Player p, int coins) {
		try {
			return MoneyReward.balance(MoneyReward.economy(), p) >= coins;
		} catch (ReflectiveOperationException ex) {
			return false;
		}
	}

	private int lives() {
		return si.getConfig().getInt("dungeons.deaths_allowed", 3);
	}

	private void tick() {
		long now = System.currentTimeMillis();
		for (Run run : runs) {
			if (run == null) {
				continue;
			}
			World w = Bukkit.getWorld(WORLD);
			if (run.members.isEmpty() || w == null) {
				end(run);
				continue;
			}
			if (run.closesAt > 0) {
				if (now >= run.closesAt) {
					end(run);
				}
				continue;
			}
			if (now - run.started > si.getConfig().getInt("dungeons.time_limit_minutes", 30) * 60_000L) {
				tell(run, ChatColor.RED + "Time ran out, and the run is over.");
				end(run);
				continue;
			}
			if (!run.spawned) {
				int start = originX(run.slot) + roomStart(run.room);
				for (UUID id : run.members) {
					Player p = Bukkit.getPlayer(id);
					if (p != null && !p.isDead() && p.getWorld().equals(w) && p.getLocation().getX() >= start + 2) {
						spawnRoom(w, run);
						break;
					}
				}
				continue;
			}
			run.mobs.removeIf(id -> {
				Entity e = Bukkit.getEntity(id);
				return e == null || e.isDead();
			});
			if (!run.mobs.isEmpty()) {
				continue;
			}
			if (run.room == ROOM_LENGTH.length - 1) {
				complete(run);
			} else {
				run.room++;
				run.spawned = false;
				door(w, run.slot, run.room, Material.AIR);
				tell(run, ChatColor.GREEN + (run.room == ROOM_LENGTH.length - 1 ? "The last door is open. The boss is through there." : "Room clear. The next door is open."));
			}
		}
	}

	private void spawnRoom(World w, Run run) {
		run.spawned = true;
		int start = originX(run.slot) + roomStart(run.room);
		int length = ROOM_LENGTH[run.room];
		boolean bossRoom = run.room == ROOM_LENGTH.length - 1;
		int size = run.members.size();
		boolean first = true;
		for (Spawn spawn : ROOMS.get(run.room)) {
			boolean boss = bossRoom && first;
			int count = boss ? 1 : spawn.count() + 2 * (size - 1);
			for (int i = 0; i < count; i++) {
				Location at = new Location(w, start + length / 2.0 + random.nextDouble() * (length / 2.0 - 2), FLOOR + 1,
						random.nextDouble() * (HALF_WIDTH * 2 - 6) - (HALF_WIDTH - 3));
				Entity e = w.spawnEntity(at, spawn.type());
				if (!(e instanceof LivingEntity le) || !e.isValid()) {
					continue;
				}
				le.setRemoveWhenFarAway(false);
				le.setPersistent(false);
				if (boss) {
					si.getMobLevels().apply(le, run.tier.mobLevel() + 4, null, 6 + 3 * (size - 1), 1.3, false);
					le.setCustomName(ChatColor.DARK_RED + "The Gatewright");
					le.setCustomNameVisible(true);
				} else {
					si.getMobLevels().apply(le, run.tier.mobLevel(), null, 1, 1, true);
				}
				if (le instanceof Mob mob) {
					Player target = Bukkit.getPlayer(run.members.get(random.nextInt(size)));
					if (target != null && target.getWorld().equals(w)) {
						mob.setTarget(target);
					}
				}
				run.mobs.add(e.getUniqueId());
			}
			first = false;
		}
	}

	private void complete(Run run) {
		long seconds = (System.currentTimeMillis() - run.started) / 1000;
		run.closesAt = System.currentTimeMillis() + 20_000;
		String time = String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
		for (UUID id : run.members) {
			Player p = Bukkit.getPlayer(id);
			if (p != null) {
				reward(p, run.tier, seconds);
				p.sendTitle(ChatColor.GOLD + "Dungeon clear", ChatColor.GRAY + time + ", " + run.deaths + (run.deaths == 1 ? " death" : " deaths"), 10, 80, 20);
				p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1f);
				Chat.ok(p, "You'll be sent back in 20 seconds.");
			}
		}
	}

	private YamlConfiguration data(Player p) {
		YamlConfiguration yml = new YamlConfiguration();
		String saved = si.getPlayerStore().get(PlayerStore.DUNGEONS, p.getUniqueId());
		if (saved != null) {
			try {
				yml.loadFromString(saved);
			} catch (InvalidConfigurationException ex) {
				si.getLogger().severe("Could not read dungeon records for " + p.getName() + ": " + ex.getMessage());
			}
		}
		return yml;
	}

	/** @return The coins for a clear: double on the first of the week, a quarter after the day's full-pay runs. */
	static int payout(int base, boolean firstThisWeek, int clearsToday, int fullPayPerDay) {
		if (firstThisWeek) {
			return base * 2;
		}
		return clearsToday < fullPayPerDay ? base : base / 4;
	}

	private void reward(Player p, Tier tier, long seconds) {
		YamlConfiguration d = data(p);
		LocalDate today = LocalDate.now();
		String week = today.get(IsoFields.WEEK_BASED_YEAR) + "-" + today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
		String path = "tier" + tier.key();
		boolean first = !week.equals(d.getString(path + ".week"));
		if (!today.toString().equals(d.getString("day"))) {
			d.set("day", today.toString());
			d.set("clears_today", 0);
		}
		int clears = d.getInt("clears_today");
		int coins = payout(tier.coins(), first, clears, si.getConfig().getInt("dungeons.full_pay_clears_per_day", 5));
		d.set("clears_today", clears + 1);
		d.set(path + ".week", week);
		long best = d.getLong(path + ".best");
		if (best == 0 || seconds < best) {
			d.set(path + ".best", seconds);
		}
		si.getPlayerStore().save(PlayerStore.DUNGEONS, p.getUniqueId(), d.saveToString());
		if (MoneyReward.economy() != null) {
			Rewards.giveCoins(p, coins, "Dungeon");
		}
		Rewards.giveXp(p, Math.max(1, si.getProgression().xpToNext(si.getLevels().getLevel(p)) / 3));
		Material[] loot = { Material.IRON_SWORD, Material.BOW, Material.IRON_HELMET, Material.IRON_CHESTPLATE,
				Material.IRON_LEGGINGS, Material.IRON_BOOTS, Material.DIAMOND_SWORD, Material.DIAMOND_PICKAXE };
		ItemStack item = new ItemStack(loot[random.nextInt(loot.length)]);
		Gear gear = si.getGear();
		gear.setLevel(item, tier.level());
		gear.rollRarity(item, tier.luck() + (first ? 0.3 : 0));
		gear.addRandomEnchants(item, tier.level(), random);
		gear.updateLore(item);
		Rewards.giveItem(p, item);
		if (first) {
			Chat.ok(p, "First " + tier.label() + " clear this week: double coins and better odds on your gear.");
		}
	}

	private void tell(Run run, String message) {
		for (UUID id : run.members) {
			Player p = Bukkit.getPlayer(id);
			if (p != null) {
				Chat.send(p, message);
			}
		}
	}

	private void end(Run run) {
		runs[run.slot] = null;
		for (UUID id : List.copyOf(run.members)) {
			Player p = Bukkit.getPlayer(id);
			if (p != null && !p.isDead()) {
				sendHome(p);
			}
		}
		run.members.clear();
		World w = Bukkit.getWorld(WORLD);
		if (w != null) {
			clearEntities(w, run.slot);
			tickets(w, run.slot, false);
		}
	}

	private static void clearEntities(World w, int slot) {
		int from = originX(slot) - 16;
		int to = originX(slot) + SLOT_SPACING - 32;
		for (Entity e : w.getEntities()) {
			double x = e.getLocation().getX();
			if (x >= from && x < to && !(e instanceof Player) && (e instanceof LivingEntity || e instanceof Item)) {
				e.remove();
			}
		}
	}

	private Location home(Player p) {
		String saved = p.getPersistentDataContainer().get(returnKey, PersistentDataType.STRING);
		if (saved != null) {
			String[] parts = saved.split(";");
			World w = parts.length == 4 ? Bukkit.getWorld(parts[0]) : null;
			if (w != null) {
				return new Location(w, Double.parseDouble(parts[1]), Double.parseDouble(parts[2]), Double.parseDouble(parts[3]));
			}
		}
		return Bukkit.getWorlds().get(0).getSpawnLocation();
	}

	private void sendHome(Player p) {
		Location to = home(p);
		if (p.teleport(to)) {
			p.getPersistentDataContainer().remove(returnKey);
			p.setFallDistance(0);
		}
	}

	// -- Events -------------------------------------

	private static boolean inWorld(World w) {
		return w != null && w.getName().equals(WORLD);
	}

	@EventHandler(priority = EventPriority.HIGH)
	public void onDeath(PlayerDeathEvent e) {
		Player p = e.getEntity();
		Run run = runOf(p.getUniqueId());
		if (run == null || !inWorld(p.getWorld())) {
			return;
		}
		e.setKeepInventory(true);
		e.getDrops().clear();
		e.setKeepLevel(true);
		e.setDroppedExp(0);
		if (run.closesAt == 0 && ++run.deaths > lives()) {
			tell(run, ChatColor.RED + "Your party fell too many times, and the run is over.");
			Bukkit.getScheduler().runTask(si, () -> {
				if (runs[run.slot] == run) {
					end(run);
				}
			});
		} else if (run.closesAt == 0) {
			int left = lives() - run.deaths;
			tell(run, ChatColor.YELLOW + p.getName() + " went down. " + (left == 1 ? "1 death" : left + " deaths") + " to spare.");
		}
	}

	@EventHandler(priority = EventPriority.HIGHEST)
	public void onRespawn(PlayerRespawnEvent e) {
		Player p = e.getPlayer();
		Run run = runOf(p.getUniqueId());
		World w = Bukkit.getWorld(WORLD);
		if (run != null && w != null && run.deaths <= lives()) {
			e.setRespawnLocation(entrance(w, run.slot));
		} else if (p.getPersistentDataContainer().has(returnKey, PersistentDataType.STRING)) {
			if (run != null) {
				run.members.remove(p.getUniqueId());
			}
			e.setRespawnLocation(home(p));
			p.getPersistentDataContainer().remove(returnKey);
		}
	}

	@EventHandler
	public void onJoin(PlayerJoinEvent e) {
		Player p = e.getPlayer();
		if (p.getPersistentDataContainer().has(returnKey, PersistentDataType.STRING) && runOf(p.getUniqueId()) == null) {
			Bukkit.getScheduler().runTaskLater(si, () -> {
				if (p.isOnline() && !p.isDead()) {
					sendHome(p);
				}
			}, 5L);
		}
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent e) {
		Run run = runOf(e.getPlayer().getUniqueId());
		if (run != null) {
			run.members.remove(e.getPlayer().getUniqueId());
		}
	}

	@EventHandler
	public void onWorldChange(PlayerChangedWorldEvent e) {
		Run run = runOf(e.getPlayer().getUniqueId());
		if (run != null && !inWorld(e.getPlayer().getWorld())) {
			run.members.remove(e.getPlayer().getUniqueId());
		}
	}

	@EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
	public void onTeleport(PlayerTeleportEvent e) {
		Player p = e.getPlayer();
		if (e.getTo() == null || !inWorld(e.getTo().getWorld()) || p.isOp()) {
			return;
		}
		Run run = runOf(p.getUniqueId());
		if (run == null) {
			e.setCancelled(true);
			Chat.error(p, "You can't teleport into someone else's dungeon run.");
		} else if (e.getCause() == TeleportCause.ENDER_PEARL || e.getCause().name().contains("CHORUS") || e.getCause().name().equals("CONSUMABLE_EFFECT")) {
			e.setCancelled(true);
		}
	}

	private static boolean protect(Player p) {
		return inWorld(p.getWorld()) && !(p.isOp() && p.getGameMode() == org.bukkit.GameMode.CREATIVE);
	}

	@EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
	public void onBreak(BlockBreakEvent e) {
		e.setCancelled(protect(e.getPlayer()));
	}

	@EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
	public void onPlace(BlockPlaceEvent e) {
		e.setCancelled(protect(e.getPlayer()));
	}

	@EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
	public void onBucket(PlayerBucketEmptyEvent e) {
		e.setCancelled(protect(e.getPlayer()));
	}

	@EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
	public void onBucketFill(PlayerBucketFillEvent e) {
		e.setCancelled(protect(e.getPlayer()));
	}

	@EventHandler(ignoreCancelled = true)
	public void onExplode(EntityExplodeEvent e) {
		if (inWorld(e.getEntity().getWorld())) {
			e.blockList().clear();
		}
	}

	@EventHandler(ignoreCancelled = true)
	public void onChangeBlock(EntityChangeBlockEvent e) {
		if (inWorld(e.getBlock().getWorld())) {
			e.setCancelled(true);
		}
	}

	@EventHandler(ignoreCancelled = true)
	public void onSpawn(CreatureSpawnEvent e) {
		String reason = e.getSpawnReason().name();
		if (inWorld(e.getLocation().getWorld()) && (reason.equals("NATURAL") || reason.equals("PATROL") || reason.equals("REINFORCEMENTS"))) {
			e.setCancelled(true);
		}
	}

	// -- Command and menu ---------------------------

	@Override
	public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
		String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
		if (sub.equals("selftest") && sender.hasPermission("signolegis.admin")) {
			selftest(sender);
		} else if (!(sender instanceof Player player)) {
			Chat.error(sender, "Only players can use this command.");
		} else if (!on()) {
			Chat.error(player, "Dungeons are turned off on this server.");
		} else if (sub.equals("leave")) {
			Run run = runOf(player.getUniqueId());
			if (run == null) {
				Chat.error(player, "You're not in a dungeon run.");
			} else {
				run.members.remove(player.getUniqueId());
				sendHome(player);
				Chat.ok(player, "You left the dungeon.");
			}
		} else {
			open(player);
		}
		return true;
	}

	/** Builds a dungeon in a free slot, spawns its boss room and cleans up, to prove it works on this server. */
	private void selftest(CommandSender sender) {
		int slot = Arrays.asList(runs).lastIndexOf(null);
		if (slot < 0) {
			Chat.error(sender, "Every slot is in use. Try again later.");
			return;
		}
		World w = world();
		if (w == null) {
			Chat.error(sender, "FAIL  The dungeon world could not be created.");
			return;
		}
		tickets(w, slot, true);
		build(w, slot);
		int bx = originX(slot) + roomStart(2);
		boolean shut = w.getBlockAt(bx, FLOOR + 1, 0).getType() == Material.IRON_BLOCK;
		door(w, slot, 2, Material.AIR);
		boolean opened = w.getBlockAt(bx, FLOOR + 1, 0).getType() == Material.AIR;
		Chat.send(sender, (shut && opened ? "PASS" : "FAIL") + "  Dungeon builds, and its doors shut and open");
		// A moment later, as in a real run: new chunks can't hold monsters in the tick they're made.
		Bukkit.getScheduler().runTaskLater(si, () -> selftestMobs(sender, w, slot), 60L);
	}

	private void selftestMobs(CommandSender sender, World w, int slot) {
		Run run = new Run();
		run.slot = slot;
		run.tier = TIERS.get(0);
		run.members.add(new UUID(0, 0));
		run.room = ROOM_LENGTH.length - 1;
		spawnRoom(w, run);
		Chat.send(sender, (run.mobs.size() == 3 ? "PASS" : "FAIL") + "  Boss room spawns its monsters (" + run.mobs.size() + " of 3)");
		for (UUID id : run.mobs) {
			Entity e = Bukkit.getEntity(id);
			if (e != null) {
				e.remove();
			}
		}
		clearEntities(w, slot);
		tickets(w, slot, false);
	}

	public void open(Player player) {
		Panel panel = new Panel(si, player, "Dungeons");
		YamlConfiguration d = data(player);
		int level = si.getLevels().getLevel(player);
		panel.show(4, Material.DEEPSLATE_BRICKS, ChatColor.DARK_RED + "The Underroad", List.of(
				ChatColor.GRAY + "Three rooms of monsters and a boss. Alone or with a party.",
				ChatColor.GRAY + "Everyone gets their own coins and gear.",
				ChatColor.GRAY + "You keep your items if you die in here."));
		int[] slots = { 20, 22, 24 };
		Material[] icons = { Material.IRON_SWORD, Material.DIAMOND_SWORD, Material.NETHERITE_SWORD };
		for (int i = 0; i < TIERS.size(); i++) {
			Tier tier = TIERS.get(i);
			List<String> lore = new ArrayList<>();
			lore.add(level >= tier.level() ? ChatColor.GRAY + "Needs level " + tier.level() : ChatColor.RED + "Needs level " + tier.level());
			lore.add(ChatColor.GRAY + "Entry: " + ChatColor.GOLD + tier.fee() + " coins each");
			lore.add(ChatColor.GRAY + "Clear: " + ChatColor.GOLD + tier.coins() + " coins, gear and XP");
			lore.add(ChatColor.GRAY + "Double coins on your first clear each week");
			long best = d.getLong("tier" + tier.key() + ".best");
			if (best > 0) {
				lore.add(ChatColor.GRAY + "Your best time: " + ChatColor.WHITE + String.format(Locale.ROOT, "%d:%02d", best / 60, best % 60));
			}
			lore.add("");
			lore.add(ChatColor.YELLOW + "Click to start");
			panel.button(slots[i], icons[i], ChatColor.RED + tier.label(), lore, () -> {
				player.closeInventory();
				enter(player, tier);
			});
		}
		panel.open();
	}
}
