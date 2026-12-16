package io.github.willywonka125.SignolegisRPG.progress;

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
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.persistence.PersistentDataType;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.core.Rewards;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceKind;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceRef;
import io.github.willywonka125.SignolegisRPG.integration.places.Places;
import io.github.willywonka125.SignolegisRPG.quests.rewards.MoneyReward;
import io.github.willywonka125.SignolegisRPG.util.Chat;

/**
 * World events at generated places: a siege of a town, a warlord in a ruin, or an eruption at a volcano. Each
 * is announced ahead of time, plays out in waves with a boss at the end, and pays everyone who helped.
 */
public final class Events implements Listener, CommandExecutor {

	enum Kind {
		SIEGE("Siege of %s", List.of(EntityType.ZOMBIE, EntityType.SKELETON, EntityType.PILLAGER), EntityType.VINDICATOR, "The Siege Captain"),
		WARLORD("Warlord at %s", List.of(EntityType.HUSK, EntityType.STRAY, EntityType.SPIDER), EntityType.WITHER_SKELETON, "The Warlord"),
		ERUPTION("Eruption at %s", List.of(EntityType.BLAZE, EntityType.HUSK, EntityType.SKELETON), EntityType.WITHER_SKELETON, "The Cinder King");

		final String title;
		final List<EntityType> mobs;
		final EntityType boss;
		final String bossName;

		Kind(String title, List<EntityType> mobs, EntityType boss, String bossName) {
			this.title = title;
			this.mobs = mobs;
			this.boss = boss;
			this.bossName = bossName;
		}
	}

	static final int WAVES = 3;

	private static final class Running {
		Kind kind;
		String title;
		World world;
		int x, z;
		long startsAt, endsAt;
		int wave = 0;
		/** Monsters of the current wave that still have to die. */
		int remaining = 0;
		final List<UUID> alive = new ArrayList<>();
		final Map<UUID, Double> damage = new HashMap<>();
		BossBar bar;
	}

	private final Signolegis si;
	private final NamespacedKey key;
	private final Random random = new Random();
	private Running current = null;
	private long nextAt = 0;

	public Events(Signolegis instance) {
		si = instance;
		key = new NamespacedKey(instance, "world_event");
	}

	private boolean on() {
		return si.getConfig().getBoolean("features.world_events", true);
	}

	public void start() {
		nextAt = System.currentTimeMillis() + interval();
		Bukkit.getScheduler().runTaskTimer(si, this::tick, 40L, 40L);
	}

	public void stop() {
		if (current != null) {
			end();
		}
	}

	private long interval() {
		return Math.max(10, si.getConfig().getInt("events.every_minutes", 90)) * 60_000L;
	}

	/** @return What each helper is paid: nothing for a token hit, otherwise the full amount. */
	static int payout(int helpers, int full, int pot) {
		return helpers <= 0 ? 0 : Math.min(full, pot / helpers);
	}

	/** A player counts as having helped if they did at least a twentieth of the fighting. */
	static boolean helped(double damage, double total) {
		return damage > 0 && damage >= total * 0.05;
	}

	/** Sets up an event at a generated place near this player. @return false if there is nowhere suitable. */
	private boolean schedule(Player near, long warningMs) {
		Places places = si.getPlaces();
		if (!places.isActive(near.getWorld())) {
			return false;
		}
		int px = near.getLocation().getBlockX();
		int pz = near.getLocation().getBlockZ();
		int radius = si.getConfig().getInt("events.radius", 1500);
		List<Running> options = new ArrayList<>();
		for (PlaceRef p : places.near(near.getWorld(), PlaceKind.SETTLEMENT, px, pz, radius)) {
			if (places.isSurveyed(p)) { // a planned town may never have been built
				options.add(at(p.ruined() ? Kind.WARLORD : Kind.SIEGE, p, near.getWorld()));
			} else {
				places.survey(p);
			}
		}
		for (PlaceRef p : places.near(near.getWorld(), PlaceKind.VOLCANO, px, pz, radius)) {
			options.add(at(Kind.ERUPTION, p, near.getWorld()));
		}
		if (options.isEmpty()) {
			return false;
		}
		Running e = options.get(random.nextInt(options.size()));
		long now = System.currentTimeMillis();
		e.startsAt = now + warningMs;
		e.endsAt = e.startsAt + 25 * 60_000L;
		e.bar = Bukkit.createBossBar(e.title, BarColor.RED, BarStyle.SOLID);
		current = e;
		String when = warningMs >= 60_000 ? "in " + warningMs / 60_000 + " minutes" : "now";
		Bukkit.broadcastMessage(ChatColor.GOLD + e.title + ChatColor.YELLOW + " starts " + when + ", at x " + e.x + ", z " + e.z + ". Everyone who helps gets paid.");
		return true;
	}

	private static Running at(Kind kind, PlaceRef place, World world) {
		Running e = new Running();
		e.kind = kind;
		e.title = String.format(kind.title, place.name() == null || place.name().isBlank() ? "a nearby place" : place.name());
		e.world = world;
		e.x = place.x();
		e.z = place.z();
		return e;
	}

	private List<Player> nearby(Running e) {
		List<Player> out = new ArrayList<>();
		for (Player p : e.world.getPlayers()) {
			if (!p.isDead() && (p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE)
					&& Math.hypot(p.getLocation().getX() - e.x, p.getLocation().getZ() - e.z) < 96) {
				out.add(p);
			}
		}
		return out;
	}

	private void tick() {
		long now = System.currentTimeMillis();
		Running e = current;
		if (e == null) {
			if (on() && now >= nextAt) {
				List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
				online.removeIf(p -> !si.getPlaces().isActive(p.getWorld()));
				if (online.size() < si.getConfig().getInt("events.min_players", 1)
						|| !schedule(online.get(random.nextInt(online.size())), 600_000)) {
					nextAt = now + 300_000; // nobody around, or nowhere to hold it: look again shortly
				}
			}
			return;
		}
		if (now < e.startsAt) {
			return;
		}
		if (now > e.endsAt || !on()) {
			Bukkit.broadcastMessage(ChatColor.GRAY + e.title + " is over. Nobody finished it in time.");
			end();
			return;
		}
		List<Player> here = nearby(e);
		e.bar.removeAll();
		here.forEach(e.bar::addPlayer);
		if (here.isEmpty()) {
			return;
		}
		if (e.remaining <= 0) {
			if (e.wave > WAVES) {
				finish(e);
				return;
			}
			e.wave++;
			e.remaining = e.wave > WAVES ? 1 : 6 + 2 * e.wave + 2 * (here.size() - 1);
			here.forEach(p -> p.playSound(p.getLocation(), Sound.EVENT_RAID_HORN, 40f, 1f));
		}
		e.bar.setTitle(e.title + (e.wave > WAVES ? ": " + e.kind.bossName : ": wave " + e.wave + " of " + WAVES + ", " + e.remaining + " left"));
		// Monsters that unloaded or despawned are replaced; only kills count down the wave.
		e.alive.removeIf(id -> {
			Entity mob = Bukkit.getEntity(id);
			return mob == null || !mob.isValid();
		});
		int want = Math.min(e.remaining, 12);
		while (e.alive.size() < want) {
			LivingEntity mob = spawn(e);
			if (mob == null) {
				break;
			}
			e.alive.add(mob.getUniqueId());
		}
	}

	private LivingEntity spawn(Running e) {
		double angle = random.nextDouble() * Math.PI * 2;
		double distance = 16 + random.nextDouble() * 16;
		int x = e.x + (int) (Math.cos(angle) * distance);
		int z = e.z + (int) (Math.sin(angle) * distance);
		if (!e.world.isChunkLoaded(x >> 4, z >> 4)) {
			return null;
		}
		Location at = new Location(e.world, x + 0.5, e.world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES) + 1, z + 0.5);
		boolean boss = e.wave > WAVES;
		Entity spawned = e.world.spawnEntity(at, boss ? e.kind.boss : e.kind.mobs.get(random.nextInt(e.kind.mobs.size())));
		if (!(spawned instanceof LivingEntity le) || !spawned.isValid()) {
			return null;
		}
		le.setPersistent(false);
		le.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
		int level = (int) Math.round(si.getMobLevels().baseLevel(at));
		if (boss) {
			si.getMobLevels().apply(le, level + 6, null, 10, 1.3, false);
			le.setCustomName(ChatColor.DARK_RED + e.kind.bossName);
			le.setCustomNameVisible(true);
			si.getElites().give(le);
		} else {
			si.getMobLevels().apply(le, level + e.wave, null, 1, 1, true);
		}
		return le;
	}

	private void finish(Running e) {
		double total = e.damage.values().stream().mapToDouble(Double::doubleValue).sum();
		List<Player> winners = new ArrayList<>();
		for (Map.Entry<UUID, Double> entry : e.damage.entrySet()) {
			Player p = Bukkit.getPlayer(entry.getKey());
			if (p != null && helped(entry.getValue(), total)) {
				winners.add(p);
			}
		}
		int helpers = winners.size();
		int pay = payout(helpers, si.getConfig().getInt("events.coins", 500), si.getConfig().getInt("events.pot", 1500));
		for (Player p : winners) {
			if (MoneyReward.economy() != null) {
				Rewards.giveCoins(p, pay, "World event");
			}
			Rewards.giveXp(p, Math.max(1, si.getProgression().xpToNext(si.getLevels().getLevel(p)) / 3));
			Chat.ok(p, "Thanks for helping. You earned " + pay + " coins and some XP.");
		}
		Bukkit.broadcastMessage(ChatColor.GREEN + e.title + " was won by " + helpers + (helpers == 1 ? " player." : " players."));
		end();
	}

	private void end() {
		Running e = current;
		current = null;
		nextAt = System.currentTimeMillis() + interval();
		e.bar.removeAll();
		for (UUID id : e.alive) {
			Entity mob = Bukkit.getEntity(id);
			if (mob != null) {
				mob.remove();
			}
		}
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onDamage(EntityDamageByEntityEvent event) {
		Running e = current;
		if (e == null || !e.alive.contains(event.getEntity().getUniqueId())) {
			return;
		}
		Entity source = event.getDamager();
		if (source instanceof Projectile shot && shot.getShooter() instanceof Entity shooter) {
			source = shooter;
		}
		if (source instanceof Player p && event.getEntity() instanceof LivingEntity victim) {
			// Capped at the health it had left, so overkill doesn't inflate anyone's share.
			e.damage.merge(p.getUniqueId(), Math.min(event.getFinalDamage(), victim.getHealth()), Double::sum);
		}
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onDeath(EntityDeathEvent event) {
		Running e = current;
		if (e != null && e.alive.remove(event.getEntity().getUniqueId()) && event.getEntity().getKiller() != null) {
			e.remaining--;
		}
	}

	/** Event monsters left over from a crash don't belong to anything. */
	@EventHandler
	public void onLoad(EntitiesLoadEvent event) {
		for (Entity entity : event.getEntities()) {
			if (entity.getPersistentDataContainer().has(key, PersistentDataType.BYTE)
					&& (current == null || !current.alive.contains(entity.getUniqueId()))) {
				entity.remove();
			}
		}
	}

	@Override
	public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
		String sub = args.length == 0 ? "" : args[0].toLowerCase();
		boolean admin = sender.hasPermission("signolegis.admin");
		if (sub.equals("start") && admin && sender instanceof Player player) {
			if (current != null) {
				Chat.error(player, "There's already an event. /event stop ends it.");
			} else if (!schedule(player, 0)) {
				Chat.error(player, "There's no generated town, ruin or volcano close enough to hold one.");
			}
		} else if (sub.equals("stop") && admin) {
			if (current == null) {
				Chat.error(sender, "There's no event running.");
			} else {
				end();
				Chat.ok(sender, "Event stopped.");
			}
		} else {
			Chat.send(sender, status());
		}
		return true;
	}

	/** @return One line about the current event, or that there isn't one. */
	public String status() {
		Running e = current;
		if (e == null) {
			return ChatColor.GRAY + "No world event right now. They're announced in chat 10 minutes ahead.";
		}
		long minutes = (e.startsAt - System.currentTimeMillis() + 59_999) / 60_000;
		return ChatColor.GOLD + e.title + ChatColor.YELLOW + (minutes > 0 ? " starts in " + minutes + (minutes == 1 ? " minute" : " minutes") : " is happening now")
				+ ", at x " + e.x + ", z " + e.z + ".";
	}
}
