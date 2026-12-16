package io.github.willywonka125.SignolegisRPG.progress;

import java.io.File;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.GameMode;
import org.bukkit.Sound;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Villager;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.Vector;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.core.PlayerStore;
import io.github.willywonka125.SignolegisRPG.core.Rewards;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceKind;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceRef;
import io.github.willywonka125.SignolegisRPG.integration.places.Places;
import io.github.willywonka125.SignolegisRPG.progression.Rarity;
import io.github.willywonka125.SignolegisRPG.quests.rewards.MoneyReward;
import io.github.willywonka125.SignolegisRPG.util.Chat;

/**
 * The main questline. Chapters and their steps are in story.yml (a copy in the plugin's folder wins over the
 * one in the jar); the writing comes from docs/design/STORY.md. Each player has their own place in the story.
 */
public final class Story implements Listener, org.bukkit.command.CommandExecutor {

	enum Type { ARRIVE, TALK, DELIVER, FIND, ENTER, KILL, BOSS, PAY, WAIT, LEVEL }

	/**
	 * One step of a chapter.
	 * @param in      building kinds it must be done inside (TALK, DELIVER, FIND), or place names it must be done in
	 *                (ENTER, KILL, BOSS: village, settlement, ruins, dungeon, graveyard...); empty = anywhere
	 * @param targets mob types for KILL and BOSS (empty = any hostile mob), material names for DELIVER
	 * @param amount  mobs, items, coins, seconds or the level, depending on the type
	 */
	record Step(Type type, String text, List<String> in, List<String> targets, int amount, String name, List<String> say) { }

	record Chapter(String id, String title, int level, int coins, int gear, String rarity, List<Step> steps) { }

	private static final List<String> WREN = List.of("wren");

	private final Signolegis si;
	private final NamespacedKey bossKey;
	private final NamespacedKey wrenKey;
	private final NamespacedKey strokeKey;
	private final NamespacedKey maudKey;
	/** The innkeeper each player is being asked to talk to, while they're inside. Only that player can see them. */
	private final Map<UUID, UUID> mauds = new HashMap<>();
	/** The "show me the way" bar, for players who turned it on. */
	private final Map<UUID, BossBar> guides = new HashMap<>();
	/** Each player's Wren, while they're around. Only that player can see them. */
	private final Map<UUID, UUID> wrens = new HashMap<>();
	/** Seconds each player has been online towards Wren's arrival; written to the database now and then. */
	private final Map<UUID, Integer> online = new HashMap<>();
	private List<Chapter> chapters = List.of();
	/** Each player's story boss, while it's alive. */
	private final Map<UUID, UUID> bosses = new HashMap<>();

	public Story(Signolegis instance) {
		si = instance;
		bossKey = new NamespacedKey(instance, "story_boss");
		wrenKey = new NamespacedKey(instance, "story_wren");
		strokeKey = new NamespacedKey(instance, "story_stroke");
		maudKey = new NamespacedKey(instance, "story_maud");
	}

	@Override
	public boolean onCommand(org.bukkit.command.CommandSender sender, org.bukkit.command.Command cmd, String label, String[] args) {
		if (!(sender instanceof Player p)) {
			Chat.error(sender, "Only players can use this command.");
		} else if (!on()) {
			Chat.error(p, "The story is turned off on this server.");
		} else if (!revealed(p)) {
			Chat.send(p, ChatColor.GRAY + "Nothing yet. Go and live your life.");
		} else {
			open(p);
		}
		return true;
	}

	public boolean on() {
		return si.getConfig().getBoolean("features.story", true) && si.getPlayerStore() != null && !chapters.isEmpty();
	}

	public int chapterCount() {
		return chapters.size();
	}

	public void start() {
		try {
			File own = new File(si.getDataFolder(), "story.yml");
			YamlConfiguration yml = new YamlConfiguration();
			if (own.exists()) {
				yml.load(own);
			} else {
				try (Reader r = new InputStreamReader(si.getResource("story.yml"), StandardCharsets.UTF_8)) {
					yml.load(r);
				}
			}
			chapters = parse(yml);
		} catch (Exception ex) {
			si.getLogger().severe("story.yml could not be loaded, so the story is off: " + ex);
		}
		Bukkit.getScheduler().runTaskTimer(si, () -> {
			if (on()) {
				for (Player p : Bukkit.getOnlinePlayers()) {
					tick(p);
				}
			}
		}, 60L, 40L);
	}

	/** Removes living story bosses (plugin shutdown). */
	public void stop() {
		for (UUID id : bosses.values()) {
			Entity e = Bukkit.getEntity(id);
			if (e != null) {
				e.remove();
			}
		}
		bosses.clear();
		for (UUID id : List.copyOf(wrens.keySet())) {
			removeWren(id);
		}
		for (UUID id : List.copyOf(mauds.keySet())) {
			removeMaud(id);
		}
		guides.values().forEach(BossBar::removeAll);
		guides.clear();
		for (Player p : Bukkit.getOnlinePlayers()) {
			saveOnline(p);
		}
	}

	/** @return Whether the story has shown itself to this player yet. Before Wren arrives there is no story. */
	public boolean revealed(Player p) {
		if (!on()) {
			return false;
		}
		YamlConfiguration d = data(p);
		Step s = step(d);
		return d.getInt("chapter") > 0 || s != null && s.type() != Type.ARRIVE;
	}

	private void saveOnline(Player p) {
		Integer seconds = online.get(p.getUniqueId());
		if (seconds == null) {
			return;
		}
		YamlConfiguration d = data(p);
		Step s = step(d);
		if (s != null && s.type() == Type.ARRIVE) {
			d.set("count", seconds);
			save(p, d);
		}
	}

	/** Every two seconds, for each player online. */
	private void tick(Player p) {
		if (p.getGameMode() == GameMode.SPECTATOR || p.isDead()) {
			return;
		}
		YamlConfiguration d = data(p);
		if (!d.getBoolean("started") && d.getInt("chapter") == 0 && chapters.get(0).steps().get(0).type() == Type.ARRIVE) {
			d.set("started", true);
			d.set("step", 0);
			save(p, d);
		}
		Step s = step(d);
		UUID id = p.getUniqueId();
		if (s == null || !s.in().equals(WREN)) {
			removeWren(id);
		}
		if (s == null || !isMaudStep(s) || !inBuilding(p, s.in())) {
			removeMaud(id);
		} else if (maud(p) == null) {
			spawnMaud(p);
		}
		if (s == null) {
			stopGuide(id);
			return;
		}
		if (guides.containsKey(id)) {
			updateGuide(p, s);
		}
		if (s.type() == Type.ARRIVE) {
			int seconds = online.getOrDefault(id, d.getInt("count")) + 2;
			if (seconds >= si.getConfig().getInt("story.wren_after_seconds", 1020)) {
				online.remove(id);
				advance(p, d);
				spawnWren(p);
			} else {
				online.put(id, seconds);
				if (seconds % 30 < 2) {
					saveOnline(p);
				}
			}
		} else if (s.type() == Type.ENTER && inPlace(p, s.in())) {
			advance(p, d);
		} else if (s.in().equals(WREN) && wren(p) == null && !p.isGliding() && !p.isFlying() && !p.isInsideVehicle()) {
			spawnWren(p);
		}
	}

	// -- Maud ---------------------------------------

	private static boolean isMaudStep(Step s) {
		return s.type() == Type.TALK && s.name().equals("Maud");
	}

	private Entity maud(Player p) {
		UUID id = mauds.get(p.getUniqueId());
		Entity e = id == null ? null : Bukkit.getEntity(id);
		return e != null && e.isValid() && e.getWorld().equals(p.getWorld()) && e.getLocation().distanceSquared(p.getLocation()) < 400 ? e : null;
	}

	private void removeMaud(UUID player) {
		UUID id = mauds.remove(player);
		Entity e = id == null ? null : Bukkit.getEntity(id);
		if (e != null) {
			e.remove();
		}
	}

	private void spawnMaud(Player p) {
		removeMaud(p.getUniqueId());
		Villager m = p.getWorld().spawn(p.getLocation(), Villager.class, v -> {
			v.setVisibleByDefault(false);
			v.setCustomName(ChatColor.GOLD + "Maud");
			v.setCustomNameVisible(true);
			v.setAI(false);
			v.setInvulnerable(true);
			v.setSilent(true);
			v.setCollidable(false);
			v.setPersistent(false);
			v.getPersistentDataContainer().set(maudKey, PersistentDataType.STRING, p.getUniqueId().toString());
		});
		if (m.isValid()) {
			p.showEntity(si, m);
			mauds.put(p.getUniqueId(), m.getUniqueId());
			Chat.send(p, ChatColor.GRAY + "Maud is here. Right-click her to talk.");
		}
	}

	@EventHandler(priority = EventPriority.LOW)
	public void onTalkToMaud(PlayerInteractEntityEvent e) {
		if (!e.getRightClicked().getPersistentDataContainer().has(maudKey, PersistentDataType.STRING)) {
			return;
		}
		e.setCancelled(true);
		Player p = e.getPlayer();
		if (e.getHand() != EquipmentSlot.HAND || !e.getRightClicked().getUniqueId().equals(mauds.get(p.getUniqueId())) || !on()) {
			return;
		}
		Step s = step(data(p));
		if (s != null && isMaudStep(s)) {
			act(p);
		}
	}

	// -- Show me the way ----------------------------

	private void stopGuide(UUID id) {
		BossBar bar = guides.remove(id);
		if (bar != null) {
			bar.removeAll();
		}
	}

	private void updateGuide(Player p, Step s) {
		BossBar bar = guides.get(p.getUniqueId());
		bar.setTitle(directions(p, s));
	}

	private void toggleGuide(Player p, Step s) {
		UUID id = p.getUniqueId();
		if (guides.containsKey(id)) {
			stopGuide(id);
			return;
		}
		BossBar bar = Bukkit.createBossBar(directions(p, s), BarColor.YELLOW, BarStyle.SOLID);
		bar.addPlayer(p);
		guides.put(id, bar);
	}

	/** Words in a step's "in" list that name a whole place, not a building. */
	private record Target(String name, int x, int z) { }

	private final Map<UUID, Target> targets = new HashMap<>();
	private final Map<UUID, Long> targetAt = new HashMap<>();

	private String directions(Player p, Step s) {
		if (s.in().isEmpty()) {
			return "You can do this anywhere.";
		}
		if (s.in().equals(WREN)) {
			return "Wren will come to you.";
		}
		if (inPlace(p, s.in())) {
			return "You're in the right place.";
		}
		UUID id = p.getUniqueId();
		long now = System.currentTimeMillis();
		if (now - targetAt.getOrDefault(id, 0L) > 15_000) {
			targetAt.put(id, now);
			targets.put(id, nearest(p, s.in()));
		}
		Target t = targets.get(id);
		if (t == null) {
			return "Nothing like that nearby yet. Keep exploring, then check again.";
		}
		double dx = t.x() - p.getLocation().getX();
		double dz = t.z() - p.getLocation().getZ();
		return t.name() + ": " + Math.round(Math.hypot(dx, dz) / 10) * 10 + " blocks " + compass(dx, dz) + " (x " + t.x() + ", z " + t.z() + ")";
	}

	/** @return The compass direction of an offset, where north is -z and east is +x. */
	static String compass(double dx, double dz) {
		String[] points = { "north", "northeast", "east", "southeast", "south", "southwest", "west", "northwest" };
		int i = (int) Math.round(Math.toDegrees(Math.atan2(dx, -dz)) / 45);
		return points[Math.floorMod(i, 8)];
	}

	private Target nearest(Player p, List<String> wanted) {
		Places places = si.getPlaces();
		if (!places.isActive(p.getWorld())) {
			return null;
		}
		int px = p.getLocation().getBlockX();
		int pz = p.getLocation().getBlockZ();
		List<Target> found = new ArrayList<>();
		for (PlaceRef place : places.near(p.getWorld(), PlaceKind.SETTLEMENT, px, pz, 3000)) {
			String type = place.type().toLowerCase(Locale.ROOT);
			if (!places.isSurveyed(place)) {
				continue;
			}
			if (wanted.contains("settlement") && !place.ruined() || wanted.contains("ruins") && place.ruined() || wanted.contains(type)) {
				found.add(new Target(place.name(), place.x(), place.z()));
			} else if (!place.ruined()) {
				for (var b : places.buildingsOf(p.getWorld(), place.id())) {
					if (wanted.contains(b.kind())) {
						String what = b.name() == null || b.name().isEmpty() ? b.kind().replace('_', ' ') : b.name();
						found.add(new Target(what + " in " + place.name(), b.x(), b.z()));
					}
				}
			}
		}
		for (PlaceRef place : places.near(p.getWorld(), PlaceKind.SITE, px, pz, 3000)) {
			String type = place.type().toLowerCase(Locale.ROOT);
			if (wanted.contains(type) || wanted.contains("ruins") && type.equals("ruin")) {
				found.add(new Target(place.name() == null || place.name().isBlank() ? type.replace('_', ' ') : place.name(), place.x(), place.z()));
			}
		}
		if (wanted.contains("dungeon")) {
			for (PlaceRef place : places.near(p.getWorld(), PlaceKind.DUNGEON, px, pz, 3000)) {
				found.add(new Target(place.name(), place.x(), place.z()));
			}
		}
		Target best = null;
		for (Target t : found) {
			if (best == null || Math.hypot(t.x() - px, t.z() - pz) < Math.hypot(best.x() - px, best.z() - pz)) {
				best = t;
			}
		}
		return best;
	}

	// -- Wren ---------------------------------------

	private Entity wren(Player p) {
		UUID id = wrens.get(p.getUniqueId());
		Entity e = id == null ? null : Bukkit.getEntity(id);
		return e != null && e.isValid() && e.getWorld().equals(p.getWorld()) ? e : null;
	}

	private void removeWren(UUID player) {
		UUID id = wrens.remove(player);
		Entity e = id == null ? null : Bukkit.getEntity(id);
		if (e != null) {
			e.remove();
		}
	}

	/** Puts Wren a short walk from the player and has them walk up. */
	private void spawnWren(Player p) {
		removeWren(p.getUniqueId());
		Vector away = p.getLocation().getDirection().setY(0);
		if (away.lengthSquared() < 0.01) {
			away = new Vector(1, 0, 0);
		}
		Location at = p.getLocation().add(away.normalize().multiply(7));
		int ground = p.getWorld().getHighestBlockYAt(at) + 1;
		// Underground or under a roof the surface is the wrong place, so appear beside the player.
		at = Math.abs(ground - p.getLocation().getY()) <= 4 ? new Location(p.getWorld(), at.getX(), ground, at.getZ()) : p.getLocation();
		Villager w = p.getWorld().spawn(at, Villager.class, v -> {
			v.setVisibleByDefault(false);
			v.setCustomName(ChatColor.AQUA + "Wren");
			v.setCustomNameVisible(true);
			v.setAI(false);
			v.setInvulnerable(true);
			v.setSilent(true);
			v.setCollidable(false);
			v.setPersistent(false);
			v.getPersistentDataContainer().set(wrenKey, PersistentDataType.STRING, p.getUniqueId().toString());
		});
		if (!w.isValid()) {
			return;
		}
		p.showEntity(si, w);
		wrens.put(p.getUniqueId(), w.getUniqueId());
		Bukkit.getScheduler().runTaskTimer(si, task -> {
			if (!w.isValid() || !p.isOnline() || !w.getWorld().equals(p.getWorld())) {
				task.cancel();
				return;
			}
			Location from = w.getLocation();
			Vector to = p.getLocation().toVector().subtract(from.toVector());
			double distance = to.length();
			if (distance > 24) {
				removeWren(p.getUniqueId());
				task.cancel();
				return;
			}
			Location next = from.clone();
			if (distance > 2.5) {
				next.add(to.clone().normalize().multiply(0.14));
			}
			if (to.lengthSquared() > 0.01) {
				next.setDirection(to);
			}
			w.teleport(next);
		}, 2L, 2L);
	}

	private boolean isWren(Entity e) {
		return e.getPersistentDataContainer().has(wrenKey, PersistentDataType.STRING);
	}

	@EventHandler(priority = EventPriority.LOW)
	public void onTalkToWren(PlayerInteractEntityEvent e) {
		if (!isWren(e.getRightClicked())) {
			return;
		}
		e.setCancelled(true);
		Player p = e.getPlayer();
		if (e.getHand() != EquipmentSlot.HAND || !e.getRightClicked().getUniqueId().equals(wrens.get(p.getUniqueId())) || !on()) {
			return;
		}
		Step s = step(data(p));
		if (s != null && s.in().equals(WREN)) {
			act(p);
		}
	}

	// -- Wren's stroke: one stone block, one hit ----

	private boolean stroked(ItemStack item) {
		return item != null && item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(strokeKey, PersistentDataType.BYTE);
	}

	private void giveStroke(Player p) {
		for (ItemStack it : p.getInventory().getStorageContents()) {
			if (it != null && it.getType().name().endsWith("_PICKAXE")) {
				mark(it);
				return;
			}
		}
		ItemStack pick = new ItemStack(Material.WOODEN_PICKAXE);
		mark(pick);
		Rewards.giveItem(p, pick);
	}

	private void mark(ItemStack item) {
		ItemMeta meta = item.getItemMeta();
		meta.getPersistentDataContainer().set(strokeKey, PersistentDataType.BYTE, (byte) 1);
		item.setItemMeta(meta);
	}

	private static boolean plainStone(Material m) {
		return switch (m) {
			case STONE, COBBLESTONE, DEEPSLATE, COBBLED_DEEPSLATE, ANDESITE, DIORITE, GRANITE, TUFF -> true;
			default -> false;
		};
	}

	@EventHandler(ignoreCancelled = true)
	public void onStrokeHit(BlockDamageEvent e) {
		if (stroked(e.getItemInHand()) && plainStone(e.getBlock().getType())) {
			e.setInstaBreak(true);
		}
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onStrokeSpent(BlockBreakEvent e) {
		ItemStack tool = e.getPlayer().getInventory().getItemInMainHand();
		if (stroked(tool) && plainStone(e.getBlock().getType())) {
			ItemMeta meta = tool.getItemMeta();
			meta.getPersistentDataContainer().remove(strokeKey);
			tool.setItemMeta(meta);
			e.getPlayer().playSound(e.getPlayer().getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 0.7f);
		}
	}

	private boolean atTarget(Player p, Step s) {
		if (!s.in().equals(WREN)) {
			return inBuilding(p, s.in());
		}
		Entity w = wren(p);
		return w != null && w.getLocation().distance(p.getLocation()) < 8;
	}

	private void notThere(Player p, Step s) {
		if (s.in().equals(WREN)) {
			if (wren(p) == null) {
				spawnWren(p);
			}
			Chat.error(p, "Wren is on their way over. Right-click them when they reach you.");
		} else {
			Chat.error(p, "You need to be inside the right building: " + String.join(", ", s.in()).replace('_', ' ') + ".");
		}
	}

	/** @throws IllegalArgumentException if a chapter or step is written wrong */
	static List<Chapter> parse(YamlConfiguration yml) {
		List<Chapter> out = new ArrayList<>();
		for (Map<?, ?> c : yml.getMapList("chapters")) {
			List<Step> steps = new ArrayList<>();
			for (Object o : (List<?>) c.get("steps")) {
				Map<?, ?> s = (Map<?, ?>) o;
				Type type = Type.valueOf(String.valueOf(s.get("type")));
				Object text = s.get("text");
				if (text == null) {
					throw new IllegalArgumentException(c.get("id") + ": a " + type + " step has no text");
				}
				List<String> targets = strings(s.get("targets"));
				if (type == Type.BOSS) {
					if (targets.isEmpty()) {
						throw new IllegalArgumentException(c.get("id") + ": a BOSS step needs a mob under targets");
					}
					EntityType.valueOf(targets.get(0));
				}
				steps.add(new Step(type, text.toString(), strings(s.get("in")), targets,
						s.get("amount") instanceof Number n ? n.intValue() : 1,
						s.get("name") == null ? "" : s.get("name").toString(), strings(s.get("say"))));
			}
			if (steps.isEmpty()) {
				throw new IllegalArgumentException(c.get("id") + " has no steps");
			}
			out.add(new Chapter(String.valueOf(c.get("id")), String.valueOf(c.get("title")),
					c.get("level") instanceof Number n ? n.intValue() : 1, c.get("coins") instanceof Number n ? n.intValue() : 0,
					c.get("gear") instanceof Number n ? n.intValue() : 0,
					c.get("rarity") == null ? "UNCOMMON" : c.get("rarity").toString(), steps));
		}
		return out;
	}

	private static List<String> strings(Object o) {
		if (!(o instanceof List<?> list)) {
			return List.of();
		}
		return list.stream().map(String::valueOf).toList();
	}

	private YamlConfiguration data(Player p) {
		YamlConfiguration yml = new YamlConfiguration();
		String saved = si.getPlayerStore().get(PlayerStore.STORY, p.getUniqueId());
		if (saved != null) {
			try {
				yml.loadFromString(saved);
			} catch (InvalidConfigurationException ex) {
				si.getLogger().severe("Could not read story progress for " + p.getName() + ": " + ex.getMessage());
			}
		}
		return yml;
	}

	private void save(Player p, YamlConfiguration d) {
		si.getPlayerStore().save(PlayerStore.STORY, p.getUniqueId(), d.saveToString());
	}

	private Chapter chapter(YamlConfiguration d) {
		int i = d.getInt("chapter");
		return i < chapters.size() ? chapters.get(i) : null;
	}

	private Step step(YamlConfiguration d) {
		Chapter c = chapter(d);
		if (c == null || !d.getBoolean("started")) {
			return null;
		}
		return c.steps().get(Math.min(d.getInt("step"), c.steps().size() - 1));
	}

	// -- Where the player is ------------------------

	/** @return Whether the player is in one of these places (or the list is empty). */
	private boolean inPlace(Player p, List<String> wanted) {
		if (wanted.isEmpty()) {
			return true;
		}
		if (wanted.contains("dungeon") && si.getDungeons() != null && si.getDungeons().inRun(p)) {
			return true; // a private run of a dungeon is still a dungeon
		}
		Places places = si.getPlaces();
		if (!places.isActive(p.getWorld())) {
			return false;
		}
		for (PlaceRef place : places.placesAt(p.getLocation())) {
			String type = place.type().toLowerCase(Locale.ROOT);
			for (String w : wanted) {
				if (w.equals("settlement") && place.kind() == PlaceKind.SETTLEMENT && !place.ruined()
						|| w.equals("ruins") && place.kind() == PlaceKind.SETTLEMENT && place.ruined()
						|| w.equals("ruins") && place.kind() == PlaceKind.SITE && type.equals("ruin")
						|| w.equals("dungeon") && place.kind() == PlaceKind.DUNGEON
						|| w.equals(type)) {
					return true;
				}
			}
		}
		return inBuilding(p, wanted);
	}

	private boolean inBuilding(Player p, List<String> kinds) {
		if (kinds.isEmpty()) {
			return true;
		}
		Places places = si.getPlaces();
		if (!places.isActive(p.getWorld())) {
			return false;
		}
		return places.buildingAt(p.getLocation()).map(b -> kinds.contains(b.type().toLowerCase(Locale.ROOT))).orElse(false);
	}

	// -- Moving through the story -------------------

	private void advance(Player p, YamlConfiguration d) {
		Chapter c = chapter(d);
		Step done = step(d);
		for (String line : done.say()) {
			Chat.send(p, ChatColor.GRAY + "" + ChatColor.ITALIC + line);
		}
		int next = d.getInt("step") + 1;
		targetAt.remove(p.getUniqueId());
		d.set("count", null);
		d.set("since", System.currentTimeMillis());
		if (next < c.steps().size()) {
			d.set("step", next);
			save(p, d);
			Chat.ok(p, "Story: " + c.steps().get(next).text());
			p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1f);
			return;
		}
		d.set("chapter", d.getInt("chapter") + 1);
		d.set("step", 0);
		d.set("started", false);
		save(p, d);
		p.sendTitle(ChatColor.GOLD + c.title(), ChatColor.GRAY + "Chapter complete", 10, 70, 20);
		p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1f);
		if (MoneyReward.economy() != null) {
			Rewards.giveCoins(p, c.coins(), "Story");
		}
		Rewards.giveXp(p, Math.max(1, si.getProgression().xpToNext(si.getLevels().getLevel(p)) / 2));
		if (c.gear() > 0) {
			ItemStack gift = si.getGear().loot(c.gear(), 0.3, new java.util.Random());
			si.getGear().setRarity(gift, Rarity.parse(c.rarity()) == null ? Rarity.UNCOMMON : Rarity.parse(c.rarity()));
			si.getGear().setLevel(gift, c.gear());
			Rewards.giveItem(p, gift);
			si.getReputation().add(p, Reputation.Faction.MARGINALIA, 150);
		}
		stopGuide(p.getUniqueId());
		Chapter following = chapter(d);
		if (following == null) {
			Chat.send(p, ChatColor.GRAY + "That's all of the story that's been written so far.");
		} else if (si.getLevels().getLevel(p) < following.level()) {
			Chat.ok(p, "Next: " + following.title() + ". It opens at level " + following.level() + ".");
		} else {
			Chat.ok(p, "Next: " + following.title() + ". Open your Dicta, or type /story, when you want to begin.");
		}
	}

	/** The player pressed the button on the Story page. */
	private void act(Player p) {
		YamlConfiguration d = data(p);
		Chapter c = chapter(d);
		if (c == null) {
			return;
		}
		int level = si.getLevels().getLevel(p);
		if (!d.getBoolean("started")) {
			if (level < c.level()) {
				Chat.error(p, "This chapter opens at level " + c.level() + ".");
				return;
			}
			d.set("started", true);
			d.set("step", 0);
			d.set("count", null);
			d.set("since", System.currentTimeMillis());
			save(p, d);
			Chat.ok(p, c.title() + ". " + c.steps().get(0).text());
			return;
		}
		Step s = step(d);
		switch (s.type()) {
			case ARRIVE -> { }
			case TALK, FIND -> {
				if (atTarget(p, s)) {
					advance(p, d);
				} else {
					notThere(p, s);
				}
			}
			case DELIVER -> {
				if (!atTarget(p, s)) {
					notThere(p, s);
				} else if (!s.targets().isEmpty() && !take(p, s.targets(), s.amount())) {
					Chat.error(p, "You don't have the " + s.amount() + " items yet.");
				} else {
					if (s.name().equals("stroke")) {
						giveStroke(p);
					}
					advance(p, d);
				}
			}
			case PAY -> {
				if (MoneyReward.economy() == null || Rewards.takeCoins(p, s.amount(), "Story")) {
					advance(p, d);
				} else {
					Chat.error(p, "You need " + MoneyReward.format(MoneyReward.economy(), s.amount()) + ".");
				}
			}
			case WAIT -> {
				long left = s.amount() - (System.currentTimeMillis() - d.getLong("since")) / 1000;
				if (left <= 0) {
					advance(p, d);
				} else {
					Chat.send(p, ChatColor.GRAY + "Still processing. " + left + " seconds to go.");
				}
			}
			case LEVEL -> {
				if (level >= s.amount()) {
					advance(p, d);
				} else {
					Chat.error(p, "You're level " + level + ". This needs level " + s.amount() + ".");
				}
			}
			case BOSS -> summon(p, s);
			case KILL, ENTER -> Chat.send(p, ChatColor.GRAY + s.text());
		}
	}

	private static boolean take(Player p, List<String> materials, int amount) {
		ItemStack[] slots = p.getInventory().getStorageContents();
		int have = 0;
		for (ItemStack it : slots) {
			if (it != null && materials.contains(it.getType().name()) && !it.hasItemMeta()) {
				have += it.getAmount();
			}
		}
		if (have < amount) {
			return false;
		}
		int left = amount;
		for (ItemStack it : slots) {
			if (left > 0 && it != null && materials.contains(it.getType().name()) && !it.hasItemMeta()) {
				int n = Math.min(left, it.getAmount());
				it.setAmount(it.getAmount() - n);
				left -= n;
			}
		}
		p.getInventory().setStorageContents(slots);
		return true;
	}

	private void summon(Player p, Step s) {
		if (!inPlace(p, s.in())) {
			Chat.error(p, "Not here. " + s.text());
			return;
		}
		UUID old = bosses.get(p.getUniqueId());
		Entity existing = old == null ? null : Bukkit.getEntity(old);
		if (existing != null && !existing.isDead()) {
			Chat.error(p, "They're already here.");
			return;
		}
		Location at = p.getLocation();
		Entity spawned = at.getWorld().spawnEntity(at, EntityType.valueOf(s.targets().get(0)));
		if (!(spawned instanceof LivingEntity boss) || !spawned.isValid()) {
			Chat.error(p, "Nothing came. Is the difficulty on peaceful, or are mobs blocked here?");
			return;
		}
		boss.setCustomName(ChatColor.DARK_RED + s.name());
		boss.setCustomNameVisible(true);
		boss.setPersistent(false);
		boss.getPersistentDataContainer().set(bossKey, PersistentDataType.STRING, p.getUniqueId().toString());
		AttributeInstance hp = boss.getAttribute(Attribute.MAX_HEALTH);
		if (hp != null) {
			hp.setBaseValue(s.amount());
			boss.setHealth(s.amount());
		}
		if (boss instanceof Mob mob) {
			mob.setTarget(p);
		}
		si.getElites().give(boss);
		bosses.put(p.getUniqueId(), boss.getUniqueId());
		p.playSound(at, Sound.ENTITY_WITHER_SPAWN, 0.4f, 1.4f);
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onKill(EntityDeathEvent e) {
		if (!on()) {
			return;
		}
		String owner = e.getEntity().getPersistentDataContainer().get(bossKey, PersistentDataType.STRING);
		if (owner != null) {
			Player p = Bukkit.getPlayer(UUID.fromString(owner));
			bosses.remove(UUID.fromString(owner));
			// Credit goes to the player whose boss it is, and to party members who are there and on the same step.
			if (p != null && e.getEntity().getKiller() != null) {
				YamlConfiguration d = data(p);
				Step s = step(d);
				if (s != null && s.type() == Type.BOSS) {
					for (Player friend : si.getParties().sharers(p, e.getEntity().getLocation())) {
						YamlConfiguration theirs = data(friend);
						if (!friend.equals(p) && s.equals(step(theirs))) {
							advance(friend, theirs);
						}
					}
					advance(p, d);
				}
			}
			return;
		}
		Player killer = e.getEntity().getKiller();
		if (killer == null || !(e.getEntity() instanceof Enemy)) {
			return;
		}
		for (Player player : si.getParties().sharers(killer, e.getEntity().getLocation())) {
			creditKill(player, e.getEntityType());
		}
	}

	private void creditKill(Player player, EntityType killed) {
		YamlConfiguration d = data(player);
		Step s = step(d);
		if (s == null || s.type() != Type.KILL || !(s.targets().isEmpty() || s.targets().contains(killed.name()))
				|| !inPlace(player, s.in())) {
			return;
		}
		int count = d.getInt("count") + 1;
		if (count >= s.amount()) {
			advance(player, d);
		} else {
			d.set("count", count);
			save(player, d);
		}
	}

	/** A story boss that somehow outlived a restart doesn't belong to anyone. */
	@EventHandler(priority = EventPriority.MONITOR)
	public void onLoad(EntitiesLoadEvent e) {
		for (Entity entity : e.getEntities()) {
			if (entity.getPersistentDataContainer().has(bossKey, PersistentDataType.STRING) && !bosses.containsValue(entity.getUniqueId())
					|| isWren(entity) && !wrens.containsValue(entity.getUniqueId())
					|| entity.getPersistentDataContainer().has(maudKey, PersistentDataType.STRING) && !mauds.containsValue(entity.getUniqueId())) {
				entity.remove();
			}
		}
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent e) {
		saveOnline(e.getPlayer());
		online.remove(e.getPlayer().getUniqueId());
		removeWren(e.getPlayer().getUniqueId());
		removeMaud(e.getPlayer().getUniqueId());
		stopGuide(e.getPlayer().getUniqueId());
		targets.remove(e.getPlayer().getUniqueId());
		targetAt.remove(e.getPlayer().getUniqueId());
		UUID id = bosses.remove(e.getPlayer().getUniqueId());
		Entity boss = id == null ? null : Bukkit.getEntity(id);
		if (boss != null) {
			boss.remove();
		}
	}

	// -- The page -----------------------------------

	public void open(Player p) {
		Panel panel = new Panel(si, p, "The story");
		YamlConfiguration d = data(p);
		int current = d.getInt("chapter");
		int[] slots = { 10, 12, 14, 16, 19, 21, 23, 25 };
		for (int i = 0; i < chapters.size() && i < slots.length; i++) {
			Chapter c = chapters.get(i);
			if (i < current) {
				panel.show(slots[i], Material.WRITTEN_BOOK, ChatColor.GREEN + c.title(), List.of(ChatColor.GREEN + "Finished"));
			} else if (i == current) {
				panel.show(slots[i], Material.WRITABLE_BOOK, ChatColor.GOLD + c.title(), List.of(ChatColor.YELLOW + "You are here"));
			} else {
				panel.show(slots[i], Material.BOOK, ChatColor.DARK_GRAY + c.title(), List.of(ChatColor.GRAY + "Finish the chapter before it first."));
			}
		}
		Chapter c = chapter(d);
		if (c == null) {
			panel.show(31, Material.CANDLE, ChatColor.GRAY + "To be continued", List.of(ChatColor.GRAY + "You've played everything that has been built so far."));
		} else if (!d.getBoolean("started")) {
			boolean open = si.getLevels().getLevel(p) >= c.level();
			panel.button(31, open ? Material.LIME_CANDLE : Material.GRAY_CANDLE, ChatColor.GOLD + c.title(),
					List.of(open ? ChatColor.YELLOW + "Click to begin" : ChatColor.RED + "Opens at level " + c.level()), () -> {
				act(p);
				open(p);
			});
		} else {
			Step s = step(d);
			List<String> lore = new ArrayList<>();
			for (String line : wrap(s.text(), 42)) {
				lore.add(ChatColor.WHITE + line);
			}
			if (s.type() == Type.KILL) {
				lore.add(ChatColor.AQUA + "" + d.getInt("count") + " / " + s.amount());
			}
			lore.add("");
			lore.add(ChatColor.YELLOW + switch (s.type()) {
				case ARRIVE -> "";
				case TALK -> s.in().equals(WREN) ? "Right-click Wren, or click here next to them" : "Click here once you're inside to talk";
				case FIND -> "Click here once you're inside to search";
				case DELIVER -> s.in().equals(WREN) ? "Right-click Wren with the items on you" : "Click here once you're inside to hand over";
				case PAY -> "Click to pay";
				case WAIT -> "Click to see if it's ready";
				case LEVEL -> "Click when you've reached the level";
				case BOSS -> "Click once you're there to start the fight";
				case ENTER -> "This ticks off by itself when you get there";
				case KILL -> "This counts by itself as you fight";
			});
			panel.button(31, Material.COMPASS, ChatColor.GOLD + "What to do now", lore, () -> {
				p.closeInventory();
				act(p);
			});
			if (!s.in().isEmpty() && !s.in().equals(WREN)) {
				boolean showing = guides.containsKey(p.getUniqueId());
				List<String> where = new ArrayList<>();
				for (String line : wrap(directions(p, s), 42)) {
					where.add(ChatColor.GRAY + line);
				}
				where.add("");
				where.add(ChatColor.YELLOW + (showing ? "Click to hide the directions" : "Click to keep this at the top of your screen"));
				panel.button(40, Material.SPYGLASS, ChatColor.AQUA + (showing ? "Hide directions" : "Show me the way"), where, () -> {
					p.closeInventory();
					toggleGuide(p, s);
				});
			}
		}
		panel.open();
	}

	static List<String> wrap(String text, int width) {
		List<String> out = new ArrayList<>();
		StringBuilder line = new StringBuilder();
		for (String word : text.split(" ")) {
			if (line.length() > 0 && line.length() + word.length() + 1 > width) {
				out.add(line.toString());
				line.setLength(0);
			}
			line.append(line.length() > 0 ? " " : "").append(word);
		}
		if (line.length() > 0) {
			out.add(line.toString());
		}
		return out;
	}
}
