package io.github.willywonka125.SignolegisRPG.progression;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.skills.CraftingSkills;
import io.github.willywonka125.SignolegisRPG.skills.Skill;
import io.github.willywonka125.SignolegisRPG.skills.Skills;
import io.github.willywonka125.SignolegisRPG.quests.rewards.MoneyReward;
import io.github.willywonka125.SignolegisRPG.util.Chat;

/**
 * Two ways to raise an item's gear level (all numbers are drafts, in config under gear_upgrades):
 * <ul>
 * <li>Upgrade stones: drop from hostile mobs; put one on gear in your inventory (click the gear while holding the stone) for +1 level.</li>
 * <li>Smithing table: hold gear and right-click a smithing table to upgrade it for materials and coins
 * (sneak + right-click shows the price). Cost rises with level and rarity.</li>
 * </ul>
 */
public class GearUpgrades implements Listener {

	private final Signolegis si;
	private final NamespacedKey stoneKey;
	private final NamespacedKey essenceKey;
	private final NamespacedKey noDropsKey;
	private final Random random = new Random();

	public GearUpgrades(Signolegis si) {
		this.si = si;
		stoneKey = new NamespacedKey(si, "upgrade_stone");
		essenceKey = new NamespacedKey(si, "arcane_essence");
		noDropsKey = new NamespacedKey(si, "no_gear_drops");
	}

	/** Mobs from spawners, eggs, commands or other plugins are tagged so they don't drop stones or essence. */
	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onSpawn(org.bukkit.event.entity.CreatureSpawnEvent e) {
		if (List.of("SPAWNER", "TRIAL_SPAWNER", "SPAWNER_EGG", "SPAWN_ITEM_USE", "CUSTOM", "DISPENSE_EGG", "COMMAND", "SLIME_SPLIT")
				.contains(e.getSpawnReason().name())) {
			e.getEntity().getPersistentDataContainer().set(noDropsKey, PersistentDataType.BYTE, (byte) 1);
		}
	}

	// -- Stones -------------------------------------

	public ItemStack stone(int amount) {
		ItemStack item = new ItemStack(Material.AMETHYST_SHARD, amount);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(ChatColor.LIGHT_PURPLE + "Upgrade Stone");
		meta.setLore(List.of(ChatColor.GRAY + "Click gear in your inventory with this", ChatColor.GRAY + "to raise its level by 1."));
		meta.getPersistentDataContainer().set(stoneKey, PersistentDataType.BYTE, (byte) 1);
		item.setItemMeta(meta);
		return item;
	}

	public boolean isStone(ItemStack item) {
		return item != null && item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(stoneKey, PersistentDataType.BYTE);
	}

	// -- Arcane Essence (paid for enchanting) -------

	public ItemStack essence(int amount) {
		ItemStack item = new ItemStack(Material.PRISMARINE_CRYSTALS, amount);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(gradient("Arcane Essence", 0xB05CFF, 0x4C6FFF));
		meta.getPersistentDataContainer().set(essenceKey, PersistentDataType.BYTE, (byte) 1);
		item.setItemMeta(meta);
		return item;
	}

	/** A static per-letter colour gradient (hex colours), bold-free. Spaces are left uncoloured. */
	static String gradient(String text, int from, int to) {
		StringBuilder sb = new StringBuilder();
		int n = Math.max(1, text.length() - 1);
		for (int i = 0; i < text.length(); i++) {
			double t = (double) i / n;
			int r = (int) Math.round(((from >> 16) & 0xFF) * (1 - t) + ((to >> 16) & 0xFF) * t);
			int g = (int) Math.round(((from >> 8) & 0xFF) * (1 - t) + ((to >> 8) & 0xFF) * t);
			int b = (int) Math.round((from & 0xFF) * (1 - t) + (to & 0xFF) * t);
			sb.append(net.md_5.bungee.api.ChatColor.of(new java.awt.Color(r, g, b))).append(text.charAt(i));
		}
		return sb.toString();
	}

	public boolean isEssence(ItemStack item) {
		return item != null && item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(essenceKey, PersistentDataType.BYTE);
	}

	/** @return How much Arcane Essence the player carries. */
	public int countEssence(Player p) {
		int n = 0;
		for (ItemStack it : p.getInventory().getContents()) {
			if (isEssence(it)) {
				n += it.getAmount();
			}
		}
		return n;
	}

	/** Takes this much Arcane Essence (call only after countEssence says it is there). */
	public void takeEssence(Player p, int amount) {
		ItemStack[] contents = p.getInventory().getContents();
		for (int i = 0; i < contents.length && amount > 0; i++) {
			ItemStack it = contents[i];
			if (isEssence(it)) {
				int take = Math.min(amount, it.getAmount());
				it.setAmount(it.getAmount() - take);
				p.getInventory().setItem(i, it.getAmount() > 0 ? it : null);
				amount -= take;
			}
		}
	}

	@EventHandler(ignoreCancelled = true)
	public void onClick(InventoryClickEvent e) {
		ItemStack cursor = e.getCursor();
		ItemStack target = e.getCurrentItem();
		if (!(e.getWhoClicked() instanceof Player player) || !isStone(cursor) || !Gear.isGear(target)) {
			return;
		}
		if (e.getClickedInventory() != player.getInventory()) {
			return; // only gear in your own inventory (not menu icons or chests)
		}
		e.setCancelled(true);
		Gear gear = si.getGear();
		if (gear.getLevel(target) >= gear.cap(target)) {
			Chat.warn(player, "That item is at its level cap (" + gear.cap(target) + ").");
			return;
		}
		gear.setLevel(target, gear.getLevel(target) + 1);
		cursor.setAmount(cursor.getAmount() - 1);
		e.getView().setCursor(cursor.getAmount() > 0 ? cursor : null);
		si.getGearListener().refreshWarnings(player);
		Chat.ok(player, "Upgraded to level " + gear.getLevel(target) + ".");
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onMobDeath(EntityDeathEvent e) {
		if (e.getEntity().getKiller() == null || !(e.getEntity() instanceof Monster)) {
			return;
		}
		// No drops from spawner, egg or plugin-spawned mobs (farms, quest mobs); weak mobs drop less.
		if (e.getEntity().getPersistentDataContainer().has(noDropsKey, PersistentDataType.BYTE)) {
			return;
		}
		int mobLevel = Math.max(1, si.getMobLevels().levelOf(e.getEntity()));
		int playerLevel = Math.max(1, si.getLevels().getLevel(e.getEntity().getKiller()));
		double scale = Math.min(1.5, (double) mobLevel / playerLevel);
		if (random.nextDouble() < si.getConfig().getDouble("gear_upgrades.stone_drop_chance", 0.02) * scale) {
			e.getDrops().add(stone(1));
		}
		if (random.nextDouble() < si.getConfig().getDouble("gear_upgrades.essence_drop_chance", 0.05) * scale) {
			e.getDrops().add(essence(1));
		}
	}

	// -- Smithing table -----------------------------

	/** The material an upgrade is paid in, from the item's material (iron, diamond...). */
	static Material costMaterial(Material m) {
		String n = m.name();
		if (n.startsWith("NETHERITE_")) return Material.NETHERITE_INGOT;
		if (n.startsWith("DIAMOND_")) return Material.DIAMOND;
		if (n.startsWith("GOLDEN_")) return Material.GOLD_INGOT;
		if (n.startsWith("STONE_")) return Material.COBBLESTONE;
		if (n.startsWith("COPPER_")) return Material.COPPER_INGOT;
		if (n.startsWith("LEATHER_")) return Material.LEATHER;
		if (n.startsWith("WOODEN_") || n.equals("BOW") || n.equals("CROSSBOW")) return Material.OAK_PLANKS;
		return Material.IRON_INGOT;
	}

	/** @return Materials needed to go from this level to the next. */
	int materialCost(int level) {
		return 1 + (int) (level * si.getConfig().getDouble("gear_upgrades.materials_per_level", 0.2));
	}

	/** @return Coins needed to go from this level to the next, scaled up by rarity. */
	double coinCost(int level, Rarity rarity) {
		return Math.round(level * si.getConfig().getDouble("gear_upgrades.coins_per_level", 20) * (1 + 0.25 * rarity.ordinal()));
	}

	@EventHandler(ignoreCancelled = true)
	public void onSmithingTable(PlayerInteractEvent e) {
		if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND || e.getClickedBlock() == null) {
			return;
		}
		Material block = e.getClickedBlock().getType();
		boolean reforge = block == Material.BLAST_FURNACE;
		if (block != Material.SMITHING_TABLE && !reforge) {
			return;
		}
		Player player = e.getPlayer();
		ItemStack item = player.getInventory().getItemInMainHand();
		if (!Gear.isGear(item)) {
			return; // normal smithing table / blast furnace
		}
		if (si.getForge().on()) {
			if (!player.isSneaking()) {
				e.setCancelled(true);
				si.getForge().open(player);
			}
			return; // sneaking opens the normal block
		}
		e.setCancelled(true);
		if (player.isSneaking()) {
			Chat.ok(player, (reforge ? "Reforging this costs " : "Upgrading this costs ") + priceText(item, reforge)
					+ ". Right-click without sneaking to pay.");
			return;
		}
		work(player, item, reforge);
	}

	private double coinPrice(ItemStack item, boolean reforge) {
		Gear gear = si.getGear();
		Rarity rarity = gear.getRarity(item);
		double coins = coinCost(gear.getLevel(item), rarity);
		if (reforge) {
			// At least a minimum that climbs with rarity, so low-level gear can't be reforged for free until it is Godlike.
			double min = si.getConfig().getDouble("gear_upgrades.reforge_min_coins", 100) * (1 + 0.5 * rarity.ordinal());
			coins = Math.round(Math.max(coins * 1.5, min));
		}
		return coins;
	}

	private int materialPrice(ItemStack item, boolean reforge) {
		return (reforge ? 2 : 1) * materialCost(si.getGear().getLevel(item));
	}

	/** @return What upgrading or reforging this item costs, e.g. "3 iron ingot and 120 coins". */
	public String priceText(ItemStack item, boolean reforge) {
		Object econ = MoneyReward.economy();
		return materialPrice(item, reforge) + " " + costMaterial(item.getType()).name().toLowerCase(Locale.ROOT).replace('_', ' ')
				+ (econ != null ? " and " + MoneyReward.format(econ, coinPrice(item, reforge)) : "");
	}

	/** Upgrades or reforges the item, if the player can pay for it. */
	public void work(Player player, ItemStack item, boolean reforge) {
		Gear gear = si.getGear();
		int level = gear.getLevel(item);
		int cap = gear.cap(item);
		Rarity rarity = gear.getRarity(item);
		if (!reforge && level >= cap) {
			Chat.warn(player, "That item is at its level cap (" + cap + ").");
			return;
		}
		Skill skill = CraftingSkills.skillFor(item.getType());
		Material mat = costMaterial(item.getType());
		int mats = materialPrice(item, reforge);
		double coins = coinPrice(item, reforge);
		Object econ = MoneyReward.economy();
		String price = priceText(item, reforge);
		String missing = missing(player, mat, mats, econ, coins);
		if (missing != null) {
			Chat.error(player, missing);
			return;
		}
		if (econ != null && !withdraw(player, coins, reforge ? "Reforge" : "Gear upgrade")) {
			Chat.error(player, "The payment didn't go through.");
			return;
		}
		Skills skills = si.getSkills();
		boolean frugal = !reforge && skills != null && skill != null && skills.roll(skills.perk(player, skill, "frugal", 0.30));
		if (!frugal) {
			player.getInventory().removeItem(new ItemStack(mat, mats));
		}
		if (reforge) {
			Rarity next = Rarity.values()[Math.min(Rarity.values().length - 1, rarity.ordinal() + 1)];
			boolean bump = next != rarity && random.nextDouble() < bumpChance(rarity);
			gear.setRarity(item, bump ? next : rarity);
			si.getGearListener().refreshWarnings(player);
			Chat.ok(player, "Reforged! " + (bump ? "It is now " + gear.getRarity(item).display() + ChatColor.GREEN + "." : "Its bonus stats were rerolled."));
		} else {
			gear.setLevel(item, level + 1);
			si.getGearListener().refreshWarnings(player);
			Chat.ok(player, "Upgraded to level " + gear.getLevel(item) + (frugal ? ", and your Frugal Smith saved the materials!" : " for " + price + "."));
		}
		if (skills != null && skill != null) {
			skills.addXp(player, skill, 5 + level);
		}
	}

	/** @return The chance a reforge raises rarity: halves for each tier above Epic, none for Godlike. */
	public double bumpChance(Rarity r) {
		if (r == Rarity.values()[Rarity.values().length - 1]) {
			return 0;
		}
		return si.getConfig().getDouble("gear_upgrades.reforge_bump_chance", 0.05) * Math.pow(0.5, Math.max(0, r.ordinal() - Rarity.EPIC.ordinal()));
	}

	/**
	 * @return "You are missing 3 iron ingot and 12 ⛃" listing only what is short, or null if the player has it all.
	 * econ may be null (no coin cost).
	 */
	public static String missing(Player player, Material mat, int mats, Object econ, double coins) {
		List<String> parts = new java.util.ArrayList<>();
		int have = 0;
		for (ItemStack it : player.getInventory().getStorageContents()) { // same slots removeItem takes from (not offhand/armour)
			if (it != null && it.getType() == mat && !it.hasItemMeta()) {
				have += it.getAmount();
			}
		}
		if (have < mats) {
			parts.add((mats - have) + " " + mat.name().toLowerCase(Locale.ROOT).replace('_', ' '));
		}
		if (econ != null) {
			double short_ = coins - balance(econ, player);
			if (short_ > 0.0001) {
				parts.add(MoneyReward.format(econ, Math.ceil(short_)));
			}
		}
		return parts.isEmpty() ? null : "You are missing " + String.join(" and ", parts) + ".";
	}

	/** @return The player's Vault balance (0 if it can't be read). */
	public static double balance(Object econ, Player player) {
		try {
			Class<?> c = Class.forName("net.milkbowl.vault.economy.Economy");
			return ((Number) c.getMethod("getBalance", org.bukkit.OfflinePlayer.class).invoke(econ, player)).doubleValue();
		} catch (ReflectiveOperationException ex) {
			return 0;
		}
	}

	/** Takes coins through Vault if the player has them, logged under this reason. */
	public static boolean withdraw(Player player, double amount, String reason) {
		return io.github.willywonka125.SignolegisRPG.core.Rewards.takeCoins(player, amount, reason);
	}
}
