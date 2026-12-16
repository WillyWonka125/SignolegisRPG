package io.github.willywonka125.SignolegisRPG.progress;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataType;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.combat.Stat;
import io.github.willywonka125.SignolegisRPG.combat.StatBlock;
import io.github.willywonka125.SignolegisRPG.core.PlayerStore;
import io.github.willywonka125.SignolegisRPG.progression.Levels;
import io.github.willywonka125.SignolegisRPG.util.Chat;

/**
 * Collections (lifetime counts of things gathered) and the bestiary (lifetime kills). Every entry has five
 * tiers. Collection tiers add Health, bestiary tiers add Attack.
 */
public final class Collections implements Listener {

	static final int[] GATHER_TIERS = { 50, 250, 1000, 5000, 20000 };
	static final int[] KILL_TIERS = { 25, 100, 500, 2000, 5000 };

	/** One line in a collection: what counts towards it (block, caught item or entity type names). */
	record Entry(String key, String label, Material icon, boolean mob, Set<String> counts, String lore) { }

	private static Entry gather(String key, String label, Material icon, String... names) {
		return new Entry(key, label, icon, false, Set.of(names), null);
	}

	private static Entry mob(String key, String label, Material icon, String lore, String... names) {
		return new Entry(key, label, icon, true, Set.of(names), lore);
	}

	static final List<Entry> ENTRIES = List.of(
			gather("coal", "Coal", Material.COAL, "COAL_ORE", "DEEPSLATE_COAL_ORE"),
			gather("copper", "Copper", Material.COPPER_INGOT, "COPPER_ORE", "DEEPSLATE_COPPER_ORE"),
			gather("iron", "Iron", Material.IRON_INGOT, "IRON_ORE", "DEEPSLATE_IRON_ORE"),
			gather("gold", "Gold", Material.GOLD_INGOT, "GOLD_ORE", "DEEPSLATE_GOLD_ORE", "NETHER_GOLD_ORE"),
			gather("redstone", "Redstone", Material.REDSTONE, "REDSTONE_ORE", "DEEPSLATE_REDSTONE_ORE"),
			gather("lapis", "Lapis", Material.LAPIS_LAZULI, "LAPIS_ORE", "DEEPSLATE_LAPIS_ORE"),
			gather("diamond", "Diamonds", Material.DIAMOND, "DIAMOND_ORE", "DEEPSLATE_DIAMOND_ORE"),
			gather("logs", "Timber", Material.OAK_LOG, "OAK_LOG", "SPRUCE_LOG", "BIRCH_LOG", "JUNGLE_LOG", "ACACIA_LOG",
					"DARK_OAK_LOG", "MANGROVE_LOG", "CHERRY_LOG", "PALE_OAK_LOG"),
			gather("wheat", "Wheat", Material.WHEAT, "WHEAT"),
			gather("carrots", "Carrots", Material.CARROT, "CARROTS"),
			gather("potatoes", "Potatoes", Material.POTATO, "POTATOES"),
			gather("fish", "Fish", Material.COD, "COD", "SALMON", "TROPICAL_FISH", "PUFFERFISH"),
			mob("zombies", "Zombies", Material.ROTTEN_FLESH, "Someone tried to write a man well again, and got one line wrong.", "ZOMBIE", "HUSK", "DROWNED", "ZOMBIE_VILLAGER"),
			mob("skeletons", "Skeletons", Material.BONE, null, "SKELETON", "STRAY", "BOGGED"),
			mob("spiders", "Spiders", Material.STRING, null, "SPIDER", "CAVE_SPIDER"),
			mob("creepers", "Creepers", Material.GUNPOWDER, null, "CREEPER"),
			mob("endermen", "Endermen", Material.ENDER_PEARL, null, "ENDERMAN"),
			mob("witches", "Witches", Material.GLASS_BOTTLE, null, "WITCH"),
			mob("slimes", "Slimes", Material.SLIME_BALL, null, "SLIME", "MAGMA_CUBE"),
			mob("blazes", "Blazes", Material.BLAZE_ROD, null, "BLAZE"),
			mob("illagers", "Illagers", Material.CROSSBOW, null, "PILLAGER", "VINDICATOR", "EVOKER"));

	private final Signolegis si;
	private final Predicate<Block> placedByPlayer;
	private final NamespacedKey noCredit;
	private final Map<UUID, YamlConfiguration> players = new HashMap<>();
	private final Set<UUID> dirty = new HashSet<>();
	/** The block a player is breaking right now, if it counts (decided before other plugins touch it). */
	private final Map<UUID, Entry> breaking = new HashMap<>();

	public Collections(Signolegis instance, Predicate<Block> placedByPlayer) {
		si = instance;
		this.placedByPlayer = placedByPlayer;
		noCredit = new NamespacedKey(instance, "collection_no_credit");
	}

	public void start() {
		Bukkit.getScheduler().runTaskTimer(si, this::saveDirty, 600L, 600L);
	}

	public boolean on() {
		return si.getConfig().getBoolean("features.collections", true) && si.getPlayerStore() != null;
	}

	private YamlConfiguration data(UUID id) {
		return players.computeIfAbsent(id, k -> {
			YamlConfiguration yml = new YamlConfiguration();
			String saved = si.getPlayerStore().get(PlayerStore.COLLECTIONS, k);
			if (saved != null) {
				try {
					yml.loadFromString(saved);
				} catch (InvalidConfigurationException ex) {
					si.getLogger().severe("Could not read collections for " + k + ": " + ex.getMessage());
				}
			}
			return yml;
		});
	}

	/** Writes changed counts to the database. Also called on shutdown. */
	public void saveDirty() {
		PlayerStore store = si.getPlayerStore();
		if (store == null) {
			return;
		}
		for (UUID id : dirty) {
			YamlConfiguration yml = players.get(id);
			if (yml != null) {
				store.save(PlayerStore.COLLECTIONS, id, yml.saveToString());
			}
		}
		dirty.clear();
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent e) {
		saveDirty();
		players.remove(e.getPlayer().getUniqueId());
		breaking.remove(e.getPlayer().getUniqueId());
	}

	/** @return The tier the player has reached in one collection or bestiary entry. */
	int tierOf(Player player, String key) {
		if (!on()) {
			return 0;
		}
		for (Entry e : ENTRIES) {
			if (e.key().equals(key)) {
				return tier(data(player.getUniqueId()).getInt(key), e.mob() ? KILL_TIERS : GATHER_TIERS);
			}
		}
		return 0;
	}

	static int tier(int count, int[] tiers) {
		int t = 0;
		while (t < tiers.length && count >= tiers[t]) {
			t++;
		}
		return t;
	}

	private static Entry find(boolean mob, String name) {
		for (Entry e : ENTRIES) {
			if (e.mob() == mob && e.counts().contains(name)) {
				return e;
			}
		}
		return null;
	}

	private void add(Player player, Entry entry) {
		YamlConfiguration d = data(player.getUniqueId());
		int count = d.getInt(entry.key()) + 1;
		d.set(entry.key(), count);
		dirty.add(player.getUniqueId());
		int[] tiers = entry.mob() ? KILL_TIERS : GATHER_TIERS;
		int tier = tier(count, tiers);
		if (tier > tier(count - 1, tiers)) {
			player.sendTitle(ChatColor.AQUA + entry.label() + " " + roman(tier),
					ChatColor.GRAY + (entry.mob() ? "Bestiary tier reached" : "Collection tier reached"), 10, 50, 15);
			player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.6f, 1.2f);
			if (tier == 1 && entry.lore() != null) {
				Chat.send(player, ChatColor.GRAY + "" + ChatColor.ITALIC + entry.lore());
			}
		}
	}

	private static String roman(int tier) {
		return List.of("", "I", "II", "III", "IV", "V").get(tier);
	}

	/** Adds what the player's tiers are worth to their stats. */
	public void addBonus(Player player, StatBlock stats) {
		if (!on()) {
			return;
		}
		YamlConfiguration d = data(player.getUniqueId());
		int gathered = 0;
		int killed = 0;
		for (Entry e : ENTRIES) {
			if (e.mob()) {
				killed += tier(d.getInt(e.key()), KILL_TIERS);
			} else {
				gathered += tier(d.getInt(e.key()), GATHER_TIERS);
			}
		}
		stats.set(Stat.HEALTH, stats.get(Stat.HEALTH) + gathered * si.getConfig().getDouble("collections.health_per_tier", 0.5));
		stats.set(Stat.ATTACK, stats.get(Stat.ATTACK) + killed * si.getConfig().getDouble("collections.attack_per_tier", 0.2));
	}

	@EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
	public void onBreakStart(BlockBreakEvent e) {
		Player p = e.getPlayer();
		breaking.remove(p.getUniqueId());
		if (!on() || p.getGameMode() == GameMode.CREATIVE) {
			return;
		}
		Block b = e.getBlock();
		Entry entry = find(false, b.getType().name());
		if (entry == null || placedByPlayer.test(b)) {
			return;
		}
		if (b.getBlockData() instanceof Ageable crop && crop.getAge() < crop.getMaximumAge()) {
			return;
		}
		// An ore taken with Silk Touch can be put down and mined again, so it counts when it's mined properly.
		if (b.getType().name().endsWith("_ORE") && p.getInventory().getItemInMainHand().containsEnchantment(Enchantment.SILK_TOUCH)) {
			return;
		}
		breaking.put(p.getUniqueId(), entry);
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onBreakEnd(BlockBreakEvent e) {
		Entry entry = breaking.remove(e.getPlayer().getUniqueId());
		if (entry != null && !e.isCancelled()) {
			add(e.getPlayer(), entry);
		}
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onFish(PlayerFishEvent e) {
		if (on() && e.getState() == PlayerFishEvent.State.CAUGHT_FISH && e.getCaught() instanceof Item item) {
			Entry entry = find(false, item.getItemStack().getType().name());
			if (entry != null) {
				add(e.getPlayer(), entry);
			}
		}
	}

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
		if (killer == null || !on() || e.getEntity().getPersistentDataContainer().has(noCredit, PersistentDataType.BYTE)) {
			return;
		}
		Entry entry = find(true, e.getEntityType().name());
		if (entry != null) {
			add(killer, entry);
		}
	}

	public void open(Player player, boolean bestiary) {
		Panel panel = new Panel(si, player, bestiary ? "Bestiary" : "Collections");
		int[] slots = { 10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25 };
		YamlConfiguration d = data(player.getUniqueId());
		int i = 0;
		for (Entry e : ENTRIES) {
			if (e.mob() != bestiary || i >= slots.length) {
				continue;
			}
			int count = d.getInt(e.key());
			int[] tiers = e.mob() ? KILL_TIERS : GATHER_TIERS;
			int tier = tier(count, tiers);
			List<String> lore = new ArrayList<>();
			lore.add(ChatColor.GRAY + (bestiary ? "Defeated: " : "Collected: ") + ChatColor.WHITE + Levels.formatFull(count));
			lore.add(tier < tiers.length ? ChatColor.GRAY + "Next tier at " + ChatColor.AQUA + Levels.formatFull(tiers[tier]) : ChatColor.GOLD + "All tiers done");
			if (e.lore() != null && tier > 0) {
				lore.add("");
				lore.add(ChatColor.DARK_GRAY + "" + ChatColor.ITALIC + e.lore());
			}
			panel.show(slots[i++], e.icon(), ChatColor.AQUA + e.label() + (tier > 0 ? " " + roman(tier) : ""), lore);
		}
		panel.show(4, Material.NETHER_STAR, ChatColor.GOLD + "What tiers give you", List.of(
				ChatColor.GRAY + "Each collection tier: " + ChatColor.RED + "+" + si.getConfig().getDouble("collections.health_per_tier", 0.5) + " Health",
				ChatColor.GRAY + "Each bestiary tier: " + ChatColor.GOLD + "+" + si.getConfig().getDouble("collections.attack_per_tier", 0.2) + " Attack",
				ChatColor.DARK_GRAY + "Blocks you placed and mobs from spawners don't count."));
		panel.button(40, bestiary ? Material.CHEST : Material.ZOMBIE_HEAD,
				ChatColor.YELLOW + (bestiary ? "See your collections" : "See your bestiary"), List.of(), () -> open(player, !bestiary));
		panel.open();
	}
}
