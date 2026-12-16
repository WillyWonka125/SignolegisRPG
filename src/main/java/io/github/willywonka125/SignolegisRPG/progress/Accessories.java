package io.github.willywonka125.SignolegisRPG.progress;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.combat.Stat;
import io.github.willywonka125.SignolegisRPG.combat.StatBlock;
import io.github.willywonka125.SignolegisRPG.core.PlayerStore;
import io.github.willywonka125.SignolegisRPG.util.Chat;

/**
 * Accessories: small permanent items kept in a bag in the menu, earned from collections, exploring, elite
 * monsters and dungeons. Only the ones a player is wearing count, and they can wear a few at a time.
 */
public final class Accessories implements Listener {

	enum Source { COLLECTION, WAYSTONES, ELITE, DUNGEON }

	/**
	 * @param need for COLLECTION the tier needed, for WAYSTONES the number discovered, for DUNGEON the lowest tier
	 * @param collection which collection, for COLLECTION
	 * @param chance drop chance, for ELITE and DUNGEON
	 */
	record Accessory(String id, String name, Material icon, Stat stat, double amount, Source source,
			String collection, int need, double chance, String how) { }

	static final List<Accessory> ALL = List.of(
			new Accessory("miners_token", "Miner's Token", Material.IRON_NUGGET, Stat.DEFENSE, 10, Source.COLLECTION, "iron", 3, 0, "Reach Iron III in your collections."),
			new Accessory("woodcutters_knot", "Woodcutter's Knot", Material.OAK_BUTTON, Stat.HEALTH, 2, Source.COLLECTION, "logs", 3, 0, "Reach Timber III in your collections."),
			new Accessory("rot_ward", "Rot Ward", Material.ROTTEN_FLESH, Stat.HEALTH, 3, Source.COLLECTION, "zombies", 3, 0, "Reach Zombies III in your bestiary."),
			new Accessory("bone_charm", "Bone Charm", Material.BONE, Stat.CRIT_DAMAGE, 0.10, Source.COLLECTION, "skeletons", 3, 0, "Reach Skeletons III in your bestiary."),
			new Accessory("milestone", "Milestone Chip", Material.FLINT, Stat.SPEED, 0.04, Source.WAYSTONES, null, 10, 0, "Discover 10 waystones."),
			new Accessory("cartographers_pin", "Cartographer's Pin", Material.GOLD_NUGGET, Stat.DODGE, 0.03, Source.WAYSTONES, null, 25, 0, "Discover 25 waystones."),
			new Accessory("broken_clasp", "Broken Clasp", Material.TRIPWIRE_HOOK, Stat.LIFESTEAL, 0.03, Source.ELITE, null, 0, 0.04, "A rare drop from elite monsters."),
			new Accessory("key_ring", "Turnkey's Ring", Material.IRON_CHAIN, Stat.ATTACK, 3, Source.DUNGEON, null, 1, 0.25, "Can drop when you clear any dungeon run."),
			new Accessory("deep_lantern", "Deep Lantern", Material.SOUL_LANTERN, Stat.CRIT_CHANCE, 0.06, Source.DUNGEON, null, 3, 0.15, "Can drop when you clear a Tier III run or higher."),
			new Accessory("council_seal", "Council Seal", Material.GOLD_INGOT, Stat.ATTACK, 6, Source.DUNGEON, null, 5, 0.10, "Can drop when you clear a Tier V run."));

	private final Signolegis si;
	private final Random random = new Random();
	/** What each player is wearing. Stats are worked out on every hit, so this can't be read from text each time. */
	private final Map<UUID, List<String>> worn = new HashMap<>();

	public Accessories(Signolegis instance) {
		si = instance;
	}

	public boolean on() {
		return si.getConfig().getBoolean("features.accessories", true) && si.getPlayerStore() != null;
	}

	/** @return How many accessories a player of this level can wear at once. */
	static int slots(int level) {
		return level >= 75 ? 5 : level >= 40 ? 4 : 3;
	}

	private YamlConfiguration data(UUID id) {
		YamlConfiguration yml = new YamlConfiguration();
		String saved = si.getPlayerStore().get(PlayerStore.ACCESSORIES, id);
		if (saved != null) {
			try {
				yml.loadFromString(saved);
			} catch (InvalidConfigurationException ex) {
				si.getLogger().severe("Could not read accessories for " + id + ": " + ex.getMessage());
			}
		}
		return yml;
	}

	private void save(UUID id, YamlConfiguration d) {
		si.getPlayerStore().save(PlayerStore.ACCESSORIES, id, d.saveToString());
	}

	private List<String> worn(UUID id) {
		return worn.computeIfAbsent(id, k -> List.copyOf(data(k).getStringList("worn")));
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent e) {
		worn.remove(e.getPlayer().getUniqueId());
	}

	public void addBonus(Player player, StatBlock stats) {
		if (!on()) {
			return;
		}
		List<String> ids = worn(player.getUniqueId());
		for (Accessory a : ALL) {
			if (ids.contains(a.id())) {
				stats.add(a.stat(), a.amount());
			}
		}
	}

	/**
	 * Rolls for the accessories that drop from this source and that the player doesn't have yet.
	 * @param tier the dungeon run's tier, for DUNGEON
	 */
	void roll(Player player, Source source, int tier) {
		if (!on()) {
			return;
		}
		YamlConfiguration d = data(player.getUniqueId());
		List<String> found = new ArrayList<>(d.getStringList("found"));
		for (Accessory a : ALL) {
			if (a.source() == source && !found.contains(a.id()) && tier >= a.need() && random.nextDouble() < a.chance()) {
				found.add(a.id());
				d.set("found", found);
				save(player.getUniqueId(), d);
				Chat.ok(player, "You found an accessory: " + a.name() + ". Put it on from Accessories in your Dicta.");
				player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1.4f);
			}
		}
	}

	private boolean owns(Player player, Accessory a, YamlConfiguration d, int waystones) {
		return switch (a.source()) {
			case COLLECTION -> si.getCollections().tierOf(player, a.collection()) >= a.need();
			case WAYSTONES -> waystones >= a.need();
			case ELITE, DUNGEON -> d.getStringList("found").contains(a.id());
		};
	}

	private int waystones(Player player) {
		String saved = si.getPlayerStore().get(PlayerStore.TRAVEL, player.getUniqueId());
		if (saved == null) {
			return 0;
		}
		YamlConfiguration yml = new YamlConfiguration();
		try {
			yml.loadFromString(saved);
		} catch (InvalidConfigurationException ex) {
			return 0;
		}
		return (int) yml.getKeys(true).stream().filter(k -> k.endsWith(".z")).count();
	}

	public void open(Player player) {
		Panel panel = new Panel(si, player, "Accessories");
		UUID id = player.getUniqueId();
		YamlConfiguration d = data(id);
		int waystones = waystones(player);
		int max = slots(si.getLevels().getLevel(player));
		List<String> on = worn(id);
		panel.show(4, Material.BUNDLE, ChatColor.GOLD + "Wearing " + on.size() + " of " + max, List.of(
				ChatColor.GRAY + "Click one you own to put it on or take it off.",
				ChatColor.GRAY + "You get a fourth slot at level 40 and a fifth at 75."));
		int[] slots = { 11, 12, 13, 14, 15, 20, 21, 22, 23, 24 };
		for (int i = 0; i < ALL.size(); i++) {
			Accessory a = ALL.get(i);
			String bonus = a.stat().color() + "+" + a.stat().format(a.amount()) + " " + a.stat().label();
			if (!owns(player, a, d, waystones)) {
				panel.show(slots[i], Material.GRAY_DYE, ChatColor.DARK_GRAY + a.name(), List.of(bonus, ChatColor.GRAY + a.how()));
				continue;
			}
			boolean wearing = on.contains(a.id());
			panel.button(slots[i], a.icon(), (wearing ? ChatColor.GREEN : ChatColor.WHITE) + a.name(),
					List.of(bonus, "", ChatColor.YELLOW + (wearing ? "Wearing it. Click to take it off" : "Click to put it on")), () -> {
				List<String> next = new ArrayList<>(worn(id));
				if (!next.remove(a.id())) {
					if (next.size() >= max) {
						Chat.error(player, "You're already wearing " + max + ". Take one off first.");
						return;
					}
					next.add(a.id());
				}
				YamlConfiguration fresh = data(id);
				fresh.set("worn", next);
				save(id, fresh);
				worn.put(id, List.copyOf(next));
				si.getPlayerStats().apply(player);
				open(player);
			});
		}
		panel.open();
	}
}
