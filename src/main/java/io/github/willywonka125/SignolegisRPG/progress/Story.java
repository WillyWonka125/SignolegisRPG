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
import org.bukkit.Sound;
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
import io.github.willywonka125.SignolegisRPG.quests.rewards.MoneyReward;
import io.github.willywonka125.SignolegisRPG.util.Chat;

/**
 * The main questline. Chapters and their steps are in story.yml (a copy in the plugin's folder wins over the
 * one in the jar); the writing comes from docs/design/STORY.md. Each player has their own place in the story.
 */
public final class Story implements Listener {

	enum Type { TALK, DELIVER, FIND, ENTER, KILL, BOSS, PAY, WAIT, LEVEL }

	/**
	 * One step of a chapter.
	 * @param in      building kinds it must be done inside (TALK, DELIVER, FIND), or place names it must be done in
	 *                (ENTER, KILL, BOSS: village, settlement, ruins, dungeon, graveyard...); empty = anywhere
	 * @param targets mob types for KILL and BOSS (empty = any hostile mob), material names for DELIVER
	 * @param amount  mobs, items, coins, seconds or the level, depending on the type
	 */
	record Step(Type type, String text, List<String> in, List<String> targets, int amount, String name, List<String> say) { }

	record Chapter(String id, String title, int level, int coins, List<Step> steps) { }

	private final Signolegis si;
	private final NamespacedKey bossKey;
	private List<Chapter> chapters = List.of();
	/** Each player's story boss, while it's alive. */
	private final Map<UUID, UUID> bosses = new HashMap<>();

	public Story(Signolegis instance) {
		si = instance;
		bossKey = new NamespacedKey(instance, "story_boss");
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
					checkEnter(p);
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
					c.get("level") instanceof Number n ? n.intValue() : 1, c.get("coins") instanceof Number n ? n.intValue() : 0, steps));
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
		Places places = si.getPlaces();
		if (!places.isActive(p.getWorld())) {
			return false;
		}
		for (PlaceRef place : places.placesAt(p.getLocation())) {
			String type = place.type().toLowerCase(Locale.ROOT);
			for (String w : wanted) {
				if (w.equals("settlement") && place.kind() == PlaceKind.SETTLEMENT && !place.ruined()
						|| w.equals("ruins") && place.kind() == PlaceKind.SETTLEMENT && place.ruined()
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
			case TALK, FIND -> {
				if (inBuilding(p, s.in())) {
					advance(p, d);
				} else {
					Chat.error(p, "You need to be inside the right building: " + String.join(", ", s.in()).replace('_', ' ') + ".");
				}
			}
			case DELIVER -> {
				if (!inBuilding(p, s.in())) {
					Chat.error(p, "You need to be inside the right building: " + String.join(", ", s.in()).replace('_', ' ') + ".");
				} else if (!s.targets().isEmpty() && !take(p, s.targets(), s.amount())) {
					Chat.error(p, "You don't have the " + s.amount() + " items yet.");
				} else {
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
		bosses.put(p.getUniqueId(), boss.getUniqueId());
		p.playSound(at, Sound.ENTITY_WITHER_SPAWN, 0.4f, 1.4f);
	}

	private void checkEnter(Player p) {
		YamlConfiguration d = data(p);
		Step s = step(d);
		if (s != null && s.type() == Type.ENTER && inPlace(p, s.in())) {
			advance(p, d);
		}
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
			// Friends can help with the fight; credit goes to the player whose boss it is.
			if (p != null && e.getEntity().getKiller() != null) {
				YamlConfiguration d = data(p);
				Step s = step(d);
				if (s != null && s.type() == Type.BOSS) {
					advance(p, d);
				}
			}
			return;
		}
		Player killer = e.getEntity().getKiller();
		if (killer == null || !(e.getEntity() instanceof Enemy)) {
			return;
		}
		YamlConfiguration d = data(killer);
		Step s = step(d);
		if (s == null || s.type() != Type.KILL || !(s.targets().isEmpty() || s.targets().contains(e.getEntityType().name()))
				|| !inPlace(killer, s.in())) {
			return;
		}
		int count = d.getInt("count") + 1;
		if (count >= s.amount()) {
			advance(killer, d);
		} else {
			d.set("count", count);
			save(killer, d);
		}
	}

	/** A story boss that somehow outlived a restart doesn't belong to anyone. */
	@EventHandler(priority = EventPriority.MONITOR)
	public void onLoad(EntitiesLoadEvent e) {
		for (Entity entity : e.getEntities()) {
			if (entity.getPersistentDataContainer().has(bossKey, PersistentDataType.STRING) && !bosses.containsValue(entity.getUniqueId())) {
				entity.remove();
			}
		}
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent e) {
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
				case TALK -> "Click here once you're inside to talk";
				case FIND -> "Click here once you're inside to search";
				case DELIVER -> "Click here once you're inside to hand over";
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
