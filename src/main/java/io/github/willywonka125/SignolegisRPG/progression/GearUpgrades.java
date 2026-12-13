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
	private final Random random = new Random();

	public GearUpgrades(Signolegis si) {
		this.si = si;
		stoneKey = new NamespacedKey(si, "upgrade_stone");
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

	@EventHandler(ignoreCancelled = true)
	public void onClick(InventoryClickEvent e) {
		ItemStack cursor = e.getCursor();
		ItemStack target = e.getCurrentItem();
		if (!(e.getWhoClicked() instanceof Player player) || !isStone(cursor) || !Gear.isGear(target)) {
			return;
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
		if (random.nextDouble() < si.getConfig().getDouble("gear_upgrades.stone_drop_chance", 0.02)) {
			e.getDrops().add(stone(1));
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
		if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND || e.getClickedBlock() == null
				|| e.getClickedBlock().getType() != Material.SMITHING_TABLE) {
			return;
		}
		Player player = e.getPlayer();
		ItemStack item = player.getInventory().getItemInMainHand();
		if (!Gear.isGear(item)) {
			return; // normal smithing table
		}
		e.setCancelled(true);
		Gear gear = si.getGear();
		int level = gear.getLevel(item);
		int cap = gear.cap(item);
		if (level >= cap) {
			Chat.warn(player, "That item is at its level cap (" + cap + ").");
			return;
		}
		Material mat = costMaterial(item.getType());
		int mats = materialCost(level);
		double coins = coinCost(level, gear.getRarity(item));
		Object econ = MoneyReward.economy();
		String price = mats + " " + mat.name().toLowerCase(Locale.ROOT).replace('_', ' ')
				+ (econ != null ? " and " + MoneyReward.format(econ, coins) : "");
		if (player.isSneaking()) {
			Chat.ok(player, "Upgrading to level " + (level + 1) + " costs " + price + ". Right-click without sneaking to pay.");
			return;
		}
		if (!player.getInventory().containsAtLeast(new ItemStack(mat), mats)) {
			Chat.error(player, "You need " + price + " to upgrade this to level " + (level + 1) + ".");
			return;
		}
		if (econ != null && !withdraw(econ, player, coins)) {
			Chat.error(player, "You need " + price + " to upgrade this to level " + (level + 1) + ".");
			return;
		}
		player.getInventory().removeItem(new ItemStack(mat, mats));
		gear.setLevel(item, level + 1);
		si.getGearListener().refreshWarnings(player);
		Chat.ok(player, "Upgraded to level " + gear.getLevel(item) + " for " + price + ".");
	}

	/** Takes coins through Vault if the player has them. */
	private boolean withdraw(Object econ, Player player, double amount) {
		try {
			Class<?> c = Class.forName("net.milkbowl.vault.economy.Economy");
			Method has = c.getMethod("has", org.bukkit.OfflinePlayer.class, double.class);
			if (!(boolean) has.invoke(econ, player, amount)) {
				return false;
			}
			Object r = c.getMethod("withdrawPlayer", org.bukkit.OfflinePlayer.class, double.class).invoke(econ, player, amount);
			return r == null || (boolean) r.getClass().getMethod("transactionSuccess").invoke(r);
		} catch (ReflectiveOperationException ex) {
			return false;
		}
	}
}
