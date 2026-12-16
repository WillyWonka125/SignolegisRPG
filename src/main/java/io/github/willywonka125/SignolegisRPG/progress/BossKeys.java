package io.github.willywonka125.SignolegisRPG.progress;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.core.Rewards;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceKind;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceRef;
import io.github.willywonka125.SignolegisRPG.integration.places.Places;
import io.github.willywonka125.SignolegisRPG.quests.rewards.MoneyReward;
import io.github.willywonka125.SignolegisRPG.util.Chat;

/**
 * Boss keys: bought with coins and used inside a generated ruin or dungeon to call up a boss. Beating it gives
 * gear to the player who used the key and to party members who are there. The coins are the cost.
 */
public final class BossKeys implements Listener {

	record Key(String id, String name, int price, int level, double luck, EntityType boss, String bossName) { }

	static final List<Key> ALL = List.of(
			new Key("iron", "Iron Boss Key", 750, 20, 0.5, EntityType.HUSK, "The Bailiff"),
			new Key("gold", "Gold Boss Key", 2500, 50, 0.9, EntityType.WITHER_SKELETON, "The Assessor"),
			new Key("black", "Black Boss Key", 6000, 85, 1.4, EntityType.WITHER_SKELETON, "The Executor"));

	private record Fight(UUID owner, Key key, long endsAt) { }

	private final Signolegis si;
	private final NamespacedKey itemKey;
	private final NamespacedKey bossKey;
	private final Random random = new Random();
	private final Map<UUID, Fight> fights = new HashMap<>();

	public BossKeys(Signolegis instance) {
		si = instance;
		itemKey = new NamespacedKey(instance, "boss_key");
		bossKey = new NamespacedKey(instance, "key_boss");
	}

	public boolean on() {
		return si.getConfig().getBoolean("features.boss_keys", true);
	}

	public void start() {
		Bukkit.getScheduler().runTaskTimer(si, () -> {
			long now = System.currentTimeMillis();
			fights.entrySet().removeIf(entry -> {
				Entity boss = Bukkit.getEntity(entry.getKey());
				if (boss != null && boss.isValid() && now < entry.getValue().endsAt()) {
					return false;
				}
				Fight fight = entry.getValue();
				if (boss != null) {
					boss.remove();
				}
				Player owner = Bukkit.getPlayer(fight.owner());
				if (now < fight.endsAt()) {
					giveBack(fight); // it vanished without being beaten, and there was still time
				} else {
					clearOwed(fight.owner());
					if (owner != null) {
						Chat.send(owner, ChatColor.GRAY + "Time ran out, and " + fight.key().bossName() + " is gone.");
					}
				}
				return true;
			});
		}, 100L, 100L);
	}

	public void stop() {
		for (UUID id : fights.keySet()) {
			Entity boss = Bukkit.getEntity(id);
			if (boss != null) {
				boss.remove();
			}
		}
		fights.clear();
	}

	// A fight in progress is written down, so the key comes back if the server stops or the boss vanishes.

	private File owedFile() {
		return new File(si.getDataFolder(), "boss_keys_owed.yml");
	}

	private void setOwed(UUID player, String keyId) {
		YamlConfiguration yml = YamlConfiguration.loadConfiguration(owedFile());
		yml.set(player.toString(), keyId);
		try {
			yml.save(owedFile());
		} catch (IOException ex) {
			si.getLogger().warning("Could not save boss_keys_owed.yml: " + ex);
		}
	}

	private void clearOwed(UUID player) {
		setOwed(player, null);
	}

	private void giveBack(Fight fight) {
		Player owner = Bukkit.getPlayer(fight.owner());
		if (owner == null || owner.isDead()) {
			return; // still written down: they get it when they next join
		}
		clearOwed(fight.owner());
		Rewards.giveItem(owner, item(fight.key()));
		Chat.ok(owner, fight.key().bossName() + " got away before the fight was over, so you have your key back.");
	}

	@EventHandler
	public void onJoin(PlayerJoinEvent e) {
		Player p = e.getPlayer();
		Bukkit.getScheduler().runTaskLater(si, () -> {
			if (!p.isOnline() || fights.values().stream().anyMatch(f -> f.owner().equals(p.getUniqueId()))) {
				return;
			}
			String id = YamlConfiguration.loadConfiguration(owedFile()).getString(p.getUniqueId().toString());
			for (Key key : ALL) {
				if (key.id().equals(id)) {
					clearOwed(p.getUniqueId());
					Rewards.giveItem(p, item(key));
					Chat.ok(p, "Your boss fight was cut short, so you have your " + key.name() + " back.");
				}
			}
		}, 40L);
	}

	private ItemStack item(Key key) {
		ItemStack item = new ItemStack(Material.TRIAL_KEY);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(ChatColor.GOLD + key.name());
		meta.setLore(List.of(ChatColor.GRAY + "Right-click inside a ruin or a dungeon", ChatColor.GRAY + "to call up " + key.bossName() + ".",
				"", ChatColor.GRAY + "Made for level " + key.level() + " and up. Bring friends."));
		meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, key.id());
		item.setItemMeta(meta);
		return item;
	}

	private Key keyOf(ItemStack item) {
		if (item == null || !item.hasItemMeta()) {
			return null;
		}
		String id = item.getItemMeta().getPersistentDataContainer().get(itemKey, PersistentDataType.STRING);
		for (Key key : ALL) {
			if (key.id().equals(id)) {
				return key;
			}
		}
		return null;
	}

	private boolean rightPlace(Player p) {
		Places places = si.getPlaces();
		if (p.getWorld().getName().equals(Dungeons.WORLD) || !places.isActive(p.getWorld())) {
			return false;
		}
		for (PlaceRef place : places.placesAt(p.getLocation())) {
			if (place.kind() == PlaceKind.DUNGEON || (place.kind() == PlaceKind.SETTLEMENT && place.ruined())
					|| (place.kind() == PlaceKind.SITE && place.type().equalsIgnoreCase("ruin"))) {
				return true;
			}
		}
		return false;
	}

	@EventHandler(priority = EventPriority.LOW)
	public void onUse(PlayerInteractEvent e) {
		if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) {
			return;
		}
		Key key = keyOf(e.getItem());
		if (key == null) {
			return;
		}
		e.setCancelled(true); // it must not open a vault
		Player p = e.getPlayer();
		if (e.getHand() != EquipmentSlot.HAND) {
			return;
		}
		if (!on()) {
			Chat.error(p, "Boss keys are turned off on this server.");
			return;
		}
		if (!rightPlace(p)) {
			Chat.error(p, "This only works inside a ruin or a dungeon.");
			return;
		}
		if (fights.values().stream().anyMatch(f -> f.owner().equals(p.getUniqueId()))) {
			Chat.error(p, "You already called a boss. Finish that fight first.");
			return;
		}
		Location at = p.getLocation();
		Entity spawned = p.getWorld().spawnEntity(at, key.boss());
		if (!(spawned instanceof LivingEntity le) || !spawned.isValid()) {
			Chat.error(p, "Nothing came, so you keep the key. Monsters may be blocked here.");
			return;
		}
		ItemStack held = p.getInventory().getItemInMainHand();
		held.setAmount(held.getAmount() - 1);
		le.setPersistent(false);
		le.getPersistentDataContainer().set(bossKey, PersistentDataType.STRING, key.id());
		si.getMobLevels().apply(le, key.level() + 5, null, 12, 1.3, false);
		le.setCustomName(ChatColor.DARK_RED + key.bossName());
		le.setCustomNameVisible(true);
		si.getElites().give(le);
		if (le instanceof Mob mob) {
			mob.setTarget(p);
		}
		fights.put(le.getUniqueId(), new Fight(p.getUniqueId(), key, System.currentTimeMillis() + 10 * 60_000L));
		setOwed(p.getUniqueId(), key.id());
		p.playSound(at, Sound.ENTITY_WITHER_SPAWN, 0.6f, 1.2f);
		Chat.ok(p, key.bossName() + " is here. You have ten minutes.");
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onDeath(EntityDeathEvent e) {
		Fight fight = fights.remove(e.getEntity().getUniqueId());
		if (fight == null) {
			return;
		}
		e.getDrops().clear();
		if (e.getEntity().getKiller() == null) {
			giveBack(fight); // lava, a fall: nobody beat it
			return;
		}
		clearOwed(fight.owner());
		Player owner = Bukkit.getPlayer(fight.owner());
		if (owner == null) {
			return;
		}
		for (Player p : si.getParties().sharers(owner, e.getEntity().getLocation())) {
			Rewards.giveItem(p, si.getGear().loot(fight.key().level(), fight.key().luck(), random));
			Chat.ok(p, fight.key().bossName() + " is down. Your gear is in your inventory.");
		}
	}

	@EventHandler
	public void onLoad(EntitiesLoadEvent e) {
		for (Entity entity : e.getEntities()) {
			if (entity.getPersistentDataContainer().has(bossKey, PersistentDataType.STRING) && !fights.containsKey(entity.getUniqueId())) {
				entity.remove();
			}
		}
	}

	public void open(Player player) {
		Panel panel = new Panel(si, player, "Boss keys");
		panel.show(4, Material.TRIAL_KEY, ChatColor.GOLD + "How boss keys work", List.of(
				ChatColor.GRAY + "Buy a key, take it into a ruin or a dungeon, and right-click.",
				ChatColor.GRAY + "Beat the boss and you get a piece of gear.",
				ChatColor.GRAY + "Party members who are with you get their own."));
		int[] slots = { 20, 22, 24 };
		for (int i = 0; i < ALL.size(); i++) {
			Key key = ALL.get(i);
			int price = si.getConfig().getInt("boss_keys.prices." + key.id(), key.price());
			List<String> lore = new ArrayList<>();
			lore.add(ChatColor.GRAY + "Calls up " + key.bossName());
			lore.add(ChatColor.GRAY + "Made for level " + key.level() + " and up");
			lore.add(ChatColor.GRAY + "Price: " + ChatColor.GOLD + price + " coins");
			lore.add("");
			lore.add(ChatColor.YELLOW + "Click to buy");
			panel.button(slots[i], Material.TRIAL_KEY, ChatColor.GOLD + key.name(), lore, () -> confirm(player, key, price));
		}
		panel.open();
	}

	private void confirm(Player player, Key key, int price) {
		Panel panel = new Panel(si, player, "Buy a boss key?");
		panel.show(13, Material.TRIAL_KEY, ChatColor.GOLD + key.name(), List.of(
				ChatColor.GRAY + "Calls up " + key.bossName(),
				ChatColor.GRAY + "Price: " + ChatColor.GOLD + price + " coins"));
		panel.button(29, Material.LIME_CONCRETE, ChatColor.GREEN + "Buy for " + price + " coins", List.of(), () -> {
			player.closeInventory();
			if (MoneyReward.economy() == null || !Rewards.takeCoins(player, price, "Boss key")) {
				Chat.error(player, "You need " + price + " coins for that key.");
				return;
			}
			Rewards.giveItem(player, item(key));
			Chat.ok(player, "You bought the " + key.name() + ".");
		});
		panel.button(33, Material.RED_CONCRETE, ChatColor.RED + "Cancel", List.of(), () -> open(player));
		panel.open();
	}
}
