package io.github.willywonka125.SignolegisRPG.progress;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.persistence.PersistentDataType;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.core.PlayerStore;
import io.github.willywonka125.SignolegisRPG.core.Rewards;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceKind;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceRef;
import io.github.willywonka125.SignolegisRPG.integration.places.Places;
import io.github.willywonka125.SignolegisRPG.quests.rewards.MoneyReward;
import io.github.willywonka125.SignolegisRPG.util.Chat;

/**
 * Bounties: a named elite monster hiding at a generated ruin or countryside site. Players pick one up inside
 * a generated prison, guardhouse or similar building, go find the monster, and are paid when it dies.
 */
public final class Bounties implements Listener, CommandExecutor {

	static final List<String> OFFICES = List.of("prison", "courthouse", "guardhouse", "barracks", "keep", "town_hall");

	private static final String[] FIRST = { "Red", "Old", "Quiet", "One-Eyed", "Long", "Crooked", "Pale", "Lucky" };
	private static final String[] LAST = { "Tam", "Bess", "Harker", "Moll", "Wick", "Jory", "Agnes", "Crane" };
	private static final EntityType[] KINDS = { EntityType.ZOMBIE, EntityType.SKELETON, EntityType.HUSK, EntityType.STRAY, EntityType.SPIDER };

	private final Signolegis si;
	private final NamespacedKey key;
	private final Random random = new Random();
	/** Each player's bounty monster, while it's in the world. */
	private final Map<UUID, UUID> targets = new HashMap<>();
	/** When each player's bounty monster last appeared, so one that keeps dying by itself isn't a farm. */
	private final Map<UUID, Long> lastSpawn = new HashMap<>();

	public Bounties(Signolegis instance) {
		si = instance;
		key = new NamespacedKey(instance, "bounty");
	}

	public boolean on() {
		return si.getConfig().getBoolean("features.bounties", true) && si.getPlayerStore() != null;
	}

	public void start() {
		Bukkit.getScheduler().runTaskTimer(si, () -> {
			if (on()) {
				for (Player p : Bukkit.getOnlinePlayers()) {
					tick(p);
				}
			}
		}, 40L, 40L);
	}

	public void stop() {
		for (UUID player : List.copyOf(targets.keySet())) {
			remove(player);
		}
	}

	private void remove(UUID player) {
		UUID id = targets.remove(player);
		Entity e = id == null ? null : Bukkit.getEntity(id);
		if (e != null) {
			e.remove();
		}
	}

	private YamlConfiguration data(Player p) {
		YamlConfiguration yml = new YamlConfiguration();
		String saved = si.getPlayerStore().get(PlayerStore.BOUNTIES, p.getUniqueId());
		if (saved != null) {
			try {
				yml.loadFromString(saved);
			} catch (InvalidConfigurationException ex) {
				si.getLogger().severe("Could not read bounties for " + p.getName() + ": " + ex.getMessage());
			}
		}
		return yml;
	}

	private void save(Player p, YamlConfiguration d) {
		si.getPlayerStore().save(PlayerStore.BOUNTIES, p.getUniqueId(), d.saveToString());
	}

	/** @return What a bounty on a monster of this level pays. */
	static int reward(int level) {
		return 200 + 8 * Math.max(1, level);
	}

	private int left(YamlConfiguration d) {
		int cap = si.getConfig().getInt("bounties.per_day", 3);
		return LocalDate.now().toString().equals(d.getString("day")) ? Math.max(0, cap - d.getInt("done")) : cap;
	}

	private void take(Player p) {
		YamlConfiguration d = data(p);
		if (d.contains("target.name")) {
			Chat.error(p, "You already have a bounty. Finish it, or give it up first.");
			return;
		}
		if (left(d) <= 0) {
			Chat.error(p, "That's all the bounties for today. Come back tomorrow.");
			return;
		}
		Places places = si.getPlaces();
		if (!places.isActive(p.getWorld())
				|| !places.buildingAt(p.getLocation()).map(b -> OFFICES.contains(b.type().toLowerCase())).orElse(false)) {
			Chat.error(p, "Bounties are handed out inside a prison, courthouse, guardhouse, barracks, keep or town hall.");
			return;
		}
		int x = p.getLocation().getBlockX();
		int z = p.getLocation().getBlockZ();
		List<PlaceRef> spots = new ArrayList<>();
		for (PlaceRef place : places.near(p.getWorld(), PlaceKind.SETTLEMENT, x, z, 2500)) {
			if (place.ruined() && places.isSurveyed(place)) {
				spots.add(place);
			}
		}
		spots.addAll(places.near(p.getWorld(), PlaceKind.SITE, x, z, 1500));
		if (spots.isEmpty()) {
			Chat.error(p, "There's nobody worth chasing around here. Try another town.");
			return;
		}
		PlaceRef spot = spots.get(random.nextInt(spots.size()));
		String name = FIRST[random.nextInt(FIRST.length)] + " " + LAST[random.nextInt(LAST.length)];
		d.set("target.name", name);
		d.set("target.world", p.getWorld().getName());
		d.set("target.x", spot.x());
		d.set("target.z", spot.z());
		d.set("target.place", spot.name() == null || spot.name().isBlank() ? spot.type().replace('_', ' ') : spot.name());
		d.set("target.kind", KINDS[random.nextInt(KINDS.length)].name());
		save(p, d);
		Chat.ok(p, name + " was last seen at " + d.getString("target.place") + ", around x " + spot.x() + ", z " + spot.z() + ".");
	}

	private void tick(Player p) {
		if (p.isDead() || (p.getGameMode() != GameMode.SURVIVAL && p.getGameMode() != GameMode.ADVENTURE)) {
			return;
		}
		UUID id = targets.get(p.getUniqueId());
		Entity existing = id == null ? null : Bukkit.getEntity(id);
		if (existing != null && existing.isValid()) {
			return;
		}
		YamlConfiguration d = data(p);
		if (!d.contains("target.name") || !p.getWorld().getName().equals(d.getString("target.world"))) {
			return;
		}
		int x = d.getInt("target.x");
		int z = d.getInt("target.z");
		if (Math.hypot(p.getLocation().getX() - x, p.getLocation().getZ() - z) > 40) {
			return;
		}
		long now = System.currentTimeMillis();
		if (now - lastSpawn.getOrDefault(p.getUniqueId(), 0L) < 120_000) {
			return;
		}
		lastSpawn.put(p.getUniqueId(), now);
		World w = p.getWorld();
		Location at = new Location(w, x + 0.5, w.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES) + 1, z + 0.5);
		Entity spawned = w.spawnEntity(at, EntityType.valueOf(d.getString("target.kind", "ZOMBIE")));
		if (!(spawned instanceof LivingEntity le) || !spawned.isValid()) {
			return;
		}
		le.setPersistent(false);
		le.getPersistentDataContainer().set(key, PersistentDataType.STRING, p.getUniqueId().toString());
		int level = (int) Math.round(si.getMobLevels().baseLevel(at)) + 5;
		si.getMobLevels().apply(le, level, null, 5, 1.2, false);
		le.setCustomName(ChatColor.LIGHT_PURPLE + d.getString("target.name") + ChatColor.GRAY + " [" + level + "]");
		le.setCustomNameVisible(true);
		si.getElites().give(le);
		if (le instanceof Mob mob) {
			mob.setTarget(p);
		}
		targets.put(p.getUniqueId(), le.getUniqueId());
		Chat.ok(p, "There they are: " + d.getString("target.name") + ".");
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onDeath(EntityDeathEvent e) {
		String owner = e.getEntity().getPersistentDataContainer().get(key, PersistentDataType.STRING);
		if (owner == null) {
			return;
		}
		UUID id = UUID.fromString(owner);
		targets.remove(id);
		Player p = Bukkit.getPlayer(id);
		Player killer = e.getEntity().getKiller();
		if (killer == null) {
			e.getDrops().clear();
			e.setDroppedExp(0);
		}
		if (p == null || killer == null || !si.getParties().group(p).contains(killer)) {
			return;
		}
		YamlConfiguration d = data(p);
		if (!d.contains("target.name")) {
			return;
		}
		String name = d.getString("target.name");
		d.set("target", null);
		String today = LocalDate.now().toString();
		d.set("done", today.equals(d.getString("day")) ? d.getInt("done") + 1 : 1);
		d.set("day", today);
		save(p, d);
		int coins = reward(si.getMobLevels().levelOf(e.getEntity()));
		if (MoneyReward.economy() != null) {
			Rewards.giveCoins(p, coins, "Bounty");
		}
		Chat.ok(p, "Bounty paid: " + coins + " coins for " + name + ".");
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent e) {
		remove(e.getPlayer().getUniqueId());
	}

	@EventHandler
	public void onLoad(EntitiesLoadEvent e) {
		for (Entity entity : e.getEntities()) {
			if (entity.getPersistentDataContainer().has(key, PersistentDataType.STRING) && !targets.containsValue(entity.getUniqueId())) {
				entity.remove();
			}
		}
	}

	@Override
	public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
		if (!(sender instanceof Player player)) {
			Chat.error(sender, "Only players can use this command.");
		} else if (!on()) {
			Chat.error(player, "Bounties are turned off on this server.");
		} else {
			open(player);
		}
		return true;
	}

	public void open(Player player) {
		Panel panel = new Panel(si, player, "Bounties and events");
		YamlConfiguration d = data(player);
		if (d.contains("target.name")) {
			panel.show(20, Material.FILLED_MAP, ChatColor.LIGHT_PURPLE + d.getString("target.name"), List.of(
					ChatColor.GRAY + "Last seen at " + d.getString("target.place"),
					ChatColor.GRAY + "Around x " + d.getInt("target.x") + ", z " + d.getInt("target.z"),
					ChatColor.GRAY + "They'll show up when you get close."));
			panel.button(29, Material.BARRIER, ChatColor.RED + "Give up this bounty", List.of(), () -> {
				YamlConfiguration fresh = data(player);
				fresh.set("target", null);
				save(player, fresh);
				remove(player.getUniqueId());
				open(player);
			});
		} else {
			panel.button(20, Material.PAPER, ChatColor.YELLOW + "Take a bounty", List.of(
					ChatColor.GRAY + "Stand inside a prison, courthouse, guardhouse,",
					ChatColor.GRAY + "barracks, keep or town hall, then click.",
					ChatColor.GRAY + "Left today: " + ChatColor.WHITE + left(d)), () -> {
				player.closeInventory();
				take(player);
			});
		}
		String status = si.getEvents().status();
		List<String> lines = new ArrayList<>();
		for (String line : Story.wrap(ChatColor.stripColor(status), 40)) {
			lines.add(ChatColor.GRAY + line);
		}
		panel.show(24, Material.GOAT_HORN, ChatColor.GOLD + "World events", lines);
		panel.open();
	}
}
