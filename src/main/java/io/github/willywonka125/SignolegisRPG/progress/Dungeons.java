package io.github.willywonka125.SignolegisRPG.progress;

import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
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
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.core.PlayerStore;
import io.github.willywonka125.SignolegisRPG.core.Rewards;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceEnterEvent;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceKind;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceRef;
import io.github.willywonka125.SignolegisRPG.integration.places.Places;
import io.github.willywonka125.SignolegisRPG.progression.Gear;
import io.github.willywonka125.SignolegisRPG.quests.rewards.MoneyReward;
import io.github.willywonka125.SignolegisRPG.util.Chat;

/**
 * Instanced dungeons. Walking into a dungeon from the world generator offers a private run: three rooms of
 * monsters and a boss, shuffled, in that dungeon's theme and at its tier. Each run is built in its own slot of
 * one shared void world and wiped afterwards. The dungeon on the map is never touched.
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

	/** One per difficulty the world generator gives its dungeons (1 to 5). */
	static final List<Tier> TIERS = List.of(
			new Tier("1", "Tier I", 15, 18, 100, 300, 0.2),
			new Tier("2", "Tier II", 30, 33, 250, 650, 0.4),
			new Tier("3", "Tier III", 45, 50, 450, 1150, 0.6),
			new Tier("4", "Tier IV", 60, 68, 700, 1800, 0.9),
			new Tier("5", "Tier V", 80, 92, 1100, 2800, 1.2));

	static Tier tierFor(int dungeonTier) {
		return TIERS.get(Math.max(1, Math.min(TIERS.size(), dungeonTier)) - 1);
	}

	private record Spawn(EntityType type, int count) { }

	private record Boss(String name, EntityType type, Spawn helpers) { }

	/** How a theme looks and what lives in it. A run picks three of the encounters and one of the bosses. */
	private record Theme(Material floor, Material wall, Material cracked, Material pillar,
			List<List<Spawn>> encounters, List<Boss> bosses) { }

	private static final Map<String, Theme> THEMES = Map.of(
			"CRYPT", new Theme(Material.COBBLESTONE, Material.STONE_BRICKS, Material.MOSSY_STONE_BRICKS, Material.BONE_BLOCK,
					List.of(List.of(new Spawn(EntityType.ZOMBIE, 6)),
							List.of(new Spawn(EntityType.SKELETON, 5)),
							List.of(new Spawn(EntityType.ZOMBIE, 3), new Spawn(EntityType.SKELETON, 3)),
							List.of(new Spawn(EntityType.HUSK, 4), new Spawn(EntityType.SPIDER, 3)),
							List.of(new Spawn(EntityType.STRAY, 4), new Spawn(EntityType.ZOMBIE, 2))),
					List.of(new Boss("The Sexton", EntityType.HUSK, new Spawn(EntityType.ZOMBIE, 2)),
							new Boss("The Bone Clerk", EntityType.WITHER_SKELETON, new Spawn(EntityType.SKELETON, 2)))),
			"DEEP", new Theme(Material.DEEPSLATE_TILES, Material.DEEPSLATE_BRICKS, Material.CRACKED_DEEPSLATE_BRICKS, Material.POLISHED_DEEPSLATE,
					List.of(List.of(new Spawn(EntityType.CAVE_SPIDER, 5)),
							List.of(new Spawn(EntityType.BOGGED, 5)),
							List.of(new Spawn(EntityType.SKELETON, 3), new Spawn(EntityType.SPIDER, 3)),
							List.of(new Spawn(EntityType.ZOMBIE, 4), new Spawn(EntityType.CAVE_SPIDER, 3)),
							List.of(new Spawn(EntityType.SILVERFISH, 6), new Spawn(EntityType.BOGGED, 2))),
					List.of(new Boss("The Gatewright", EntityType.WITHER_SKELETON, new Spawn(EntityType.SKELETON, 2)),
							new Boss("The Collier", EntityType.HUSK, new Spawn(EntityType.CAVE_SPIDER, 3)))));

	/** How many ways a fight room can be furnished. */
	static final int INTERIORS = 4;

	private static final class Run {
		int slot;
		Tier tier;
		String name;
		/** What waits in each room; the entrance is empty. */
		List<List<Spawn>> rooms;
		Boss boss;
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
	/** The dungeon on the map each player last walked into, and where they were standing when they did. */
	private final Map<UUID, Visit> visits = new HashMap<>();
	/** When each player was last offered a run at a dungeon, so the menu doesn't keep popping up. */
	private final Map<String, Long> offered = new HashMap<>();

	private record Visit(long dungeon, Location entrance) { }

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

	/** A new set of rooms for this theme: three different encounters, then one of its bosses. */
	private void shuffle(Run run, Theme theme) {
		List<List<Spawn>> pool = new ArrayList<>(theme.encounters());
		Collections.shuffle(pool, random);
		run.boss = theme.bosses().get(random.nextInt(theme.bosses().size()));
		run.rooms = new ArrayList<>();
		run.rooms.add(List.of());
		run.rooms.addAll(pool.subList(0, ROOM_LENGTH.length - 2));
		run.rooms.add(List.of(new Spawn(run.boss.type(), 1), run.boss.helpers()));
	}

	private void build(World w, int slot, Theme theme) {
		int x0 = originX(slot);
		List<Integer> interiors = new ArrayList<>();
		for (int i = 0; i < INTERIORS; i++) {
			interiors.add(i);
		}
		Collections.shuffle(interiors, random);
		for (int room = 0; room < ROOM_LENGTH.length; room++) {
			int start = x0 + roomStart(room);
			int end = start + ROOM_LENGTH[room] - 1;
			boolean fight = room > 0 && room < ROOM_LENGTH.length - 1;
			int interior = fight ? interiors.get(room - 1) : -1;
			for (int x = start; x <= end; x++) {
				for (int z = -HALF_WIDTH; z <= HALF_WIDTH; z++) {
					for (int y = FLOOR; y <= FLOOR + HEIGHT; y++) {
						boolean wall = x == start || x == end || z == -HALF_WIDTH || z == HALF_WIDTH;
						Material m;
						if (y == FLOOR) {
							m = theme.floor();
						} else if (y == FLOOR + HEIGHT) {
							m = (x - start) % 5 == 2 && Math.floorMod(z, 5) == 2 ? Material.SHROOMLIGHT : theme.wall();
						} else if (wall) {
							m = random.nextInt(6) == 0 ? theme.cracked() : theme.wall();
						} else {
							m = furniture(interior, x - start, z, y - FLOOR, theme);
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

	/**
	 * What stands at a spot inside a fight room. The middle aisle (z -2 to 2) and the space by the doors are
	 * always clear.
	 * @param dx blocks from the room's first wall
	 * @param dy blocks above the floor
	 */
	static Material furniture(int interior, int dx, int z, int dy, Theme theme) {
		if (interior < 0 || dx < 4 || dx > 14 || Math.abs(z) <= 2) {
			return Material.AIR;
		}
		int az = Math.abs(z);
		boolean solid = switch (interior) {
			case 0 -> az == 5 && dx % 4 == 1; // a row of columns down each side
			case 1 -> (dx == 6 || dx == 12) && az >= 4 && az <= 6 && dy <= 2; // low walls to hide behind
			case 2 -> (dx == 8 || dx == 9) && (az == 4 || az == 5); // two thick pillars
			default -> az == 7 && dx % 2 == 0 && dy <= 3; // alcoves along the walls
		};
		return solid ? theme.pillar() : Material.AIR;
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

	/** @return The generated dungeon the player is standing in, or null. */
	private PlaceRef dungeonAt(Player p) {
		Places places = si.getPlaces();
		if (inWorld(p.getWorld()) || !places.isActive(p.getWorld())) {
			return null;
		}
		for (PlaceRef place : places.placesAt(p.getLocation())) {
			if (place.kind() == PlaceKind.DUNGEON) {
				return place;
			}
		}
		return null;
	}

	@EventHandler
	public void onPlaceEnter(PlaceEnterEvent e) {
		PlaceRef place = e.getPlace();
		Player p = e.getPlayer();
		if (place.kind() != PlaceKind.DUNGEON || !on() || inWorld(p.getWorld()) || runOf(p.getUniqueId()) != null) {
			return;
		}
		visits.put(p.getUniqueId(), new Visit(place.id(), p.getLocation()));
		String key = p.getUniqueId() + "|" + place.id();
		long now = System.currentTimeMillis();
		Long last = offered.get(key);
		if (last != null && now - last < 600_000) {
			return;
		}
		offered.put(key, now);
		// Next tick: the event can fire in the middle of a move.
		Bukkit.getScheduler().runTask(si, () -> {
			if (p.isOnline() && !p.isDead() && p.getOpenInventory().getTopInventory().getType() == InventoryType.CRAFTING) {
				open(p, place);
				Chat.ok(p, "You can start a private run of this dungeon. Close the menu to explore it instead, and type /dungeon if you change your mind.");
			}
		});
	}

	private void enter(Player leader, long dungeonId) {
		if (!on()) {
			Chat.error(leader, "Dungeons are turned off on this server.");
			return;
		}
		PlaceRef dungeon = dungeonAt(leader);
		if (dungeon == null || dungeon.id() != dungeonId) {
			Chat.error(leader, "You need to be inside the dungeon to start its run.");
			return;
		}
		if (!si.getParties().isLeaderOrAlone(leader)) {
			Chat.error(leader, "Your party leader has to start the run.");
			return;
		}
		Tier tier = tierFor(dungeon.tier());
		List<Player> group = si.getParties().group(leader);
		double range = si.getConfig().getDouble("parties.share_range", 48);
		boolean economy = MoneyReward.economy() != null;
		for (Player p : group) {
			String problem = null;
			if (runOf(p.getUniqueId()) != null) {
				problem = " is already in a dungeon.";
			} else if (p.isDead()) {
				problem = " needs to respawn first.";
			} else if (!p.getWorld().equals(leader.getWorld()) || p.getLocation().distanceSquared(leader.getLocation()) > range * range) {
				problem = " needs to come to the dungeon first.";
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
			Chat.error(leader, "Every dungeon run is taken right now. Try again in a few minutes.");
			return;
		}
		World w = world();
		if (w == null) {
			Chat.error(leader, "The dungeon couldn't be opened. Tell an admin to check the server log.");
			return;
		}
		Theme theme = THEMES.getOrDefault(dungeon.type().toUpperCase(Locale.ROOT), THEMES.get("CRYPT"));
		tickets(w, slot, true);
		build(w, slot, theme);
		clearEntities(w, slot);
		Run run = new Run();
		run.slot = slot;
		run.tier = tier;
		run.name = dungeon.name();
		shuffle(run, theme);
		run.started = System.currentTimeMillis();
		runs[slot] = run;
		for (Player p : group) {
			if (economy && !Rewards.takeCoins(p, tier.fee(), "Dungeon entry")) {
				continue;
			}
			p.closeInventory();
			p.leaveVehicle();
			// Back out where they walked in, if we saw them do it.
			Visit visit = visits.get(p.getUniqueId());
			Location from = visit != null && visit.dungeon() == dungeon.id() && visit.entrance().getWorld().equals(p.getWorld())
					? visit.entrance() : p.getLocation();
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
			p.sendTitle(ChatColor.DARK_RED + run.name, ChatColor.GRAY + tier.label(), 10, 60, 20);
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
		for (Spawn spawn : run.rooms.get(run.room)) {
			boolean boss = bossRoom && first;
			int count = boss ? 1 : spawn.count() + 2 * (size - 1);
			for (int i = 0; i < count; i++) {
				// Down the middle aisle, which no furniture ever blocks.
				Location at = new Location(w, start + length / 2.0 + random.nextDouble() * (length / 2.0 - 2), FLOOR + 1,
						random.nextDouble() * 4 - 2);
				Entity e = w.spawnEntity(at, spawn.type());
				if (!(e instanceof LivingEntity le) || !e.isValid()) {
					continue;
				}
				le.setRemoveWhenFarAway(false);
				le.setPersistent(false);
				if (boss) {
					si.getMobLevels().apply(le, run.tier.mobLevel() + 4, null, 6 + 3 * (size - 1), 1.3, false);
					le.setCustomName(ChatColor.DARK_RED + run.boss.name());
					le.setCustomNameVisible(true);
					si.getElites().give(le);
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
				si.getAccessories().roll(p, Accessories.Source.DUNGEON, Integer.parseInt(run.tier.key()));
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
			PlaceRef dungeon = dungeonAt(player);
			if (dungeon == null) {
				Chat.error(player, "Find a dungeon on your map and walk in. That's where runs start.");
			} else {
				open(player, dungeon);
			}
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
		boolean ok = true;
		for (Theme theme : THEMES.values()) {
			build(w, slot, theme);
			int bx = originX(slot) + roomStart(2);
			ok &= w.getBlockAt(bx, FLOOR + 1, 0).getType() == Material.IRON_BLOCK
					&& w.getBlockAt(originX(slot) + 5, FLOOR, 0).getType() == theme.floor();
			door(w, slot, 2, Material.AIR);
			ok &= w.getBlockAt(bx, FLOOR + 1, 0).getType() == Material.AIR;
		}
		Chat.send(sender, (ok ? "PASS" : "FAIL") + "  Both dungeon themes build, and their doors shut and open");
		// A moment later, as in a real run: new chunks can't hold monsters in the tick they're made.
		Bukkit.getScheduler().runTaskLater(si, () -> selftestMobs(sender, w, slot), 60L);
	}

	private void selftestMobs(CommandSender sender, World w, int slot) {
		Run run = new Run();
		run.slot = slot;
		run.tier = TIERS.get(0);
		run.members.add(new UUID(0, 0));
		int spawned = 0;
		int expected = 0;
		for (Theme theme : THEMES.values()) {
			shuffle(run, theme);
			for (run.room = 1; run.room < ROOM_LENGTH.length; run.room++) {
				List<Spawn> room = run.rooms.get(run.room);
				boolean bossRoom = run.room == ROOM_LENGTH.length - 1;
				for (int i = 0; i < room.size(); i++) {
					expected += bossRoom && i == 0 ? 1 : room.get(i).count();
				}
				spawnRoom(w, run);
				spawned += run.mobs.size();
				for (UUID id : run.mobs) {
					Entity e = Bukkit.getEntity(id);
					if (e != null) {
						e.remove();
					}
				}
				run.mobs.clear();
			}
		}
		Chat.send(sender, (spawned == expected && spawned > 0 ? "PASS" : "FAIL") + "  Rooms and bosses spawn their monsters (" + spawned + " of " + expected + ")");
		clearEntities(w, slot);
		tickets(w, slot, false);
	}

	private void open(Player player, PlaceRef dungeon) {
		Panel panel = new Panel(si, player, "Dungeon run");
		Tier tier = tierFor(dungeon.tier());
		YamlConfiguration d = data(player);
		List<String> lore = new ArrayList<>();
		lore.add(ChatColor.GRAY + tier.label());
		lore.add((si.getLevels().getLevel(player) >= tier.level() ? ChatColor.GRAY : ChatColor.RED) + "Needs level " + tier.level());
		lore.add(ChatColor.GRAY + "Entry: " + ChatColor.GOLD + tier.fee() + " coins each");
		lore.add(ChatColor.GRAY + "Clear: " + ChatColor.GOLD + tier.coins() + " coins, gear and XP");
		lore.add(ChatColor.GRAY + "Double coins on your first " + tier.label() + " clear each week");
		long best = d.getLong("tier" + tier.key() + ".best");
		if (best > 0) {
			lore.add(ChatColor.GRAY + "Your best " + tier.label() + " time: " + ChatColor.WHITE + String.format(Locale.ROOT, "%d:%02d", best / 60, best % 60));
		}
		lore.add("");
		lore.add(ChatColor.YELLOW + "Click to start");
		panel.show(4, Material.DEEPSLATE_BRICKS, ChatColor.DARK_RED + dungeon.name(), List.of(
				ChatColor.GRAY + "Three rooms of monsters and a boss, in your own copy.",
				ChatColor.GRAY + "Alone or with a party. Everyone gets their own rewards.",
				ChatColor.GRAY + "You keep your items if you die in there."));
		panel.button(22, Material.IRON_SWORD, ChatColor.RED + "Start the run", lore, () -> {
			player.closeInventory();
			enter(player, dungeon.id());
		});
		panel.open();
	}
}
