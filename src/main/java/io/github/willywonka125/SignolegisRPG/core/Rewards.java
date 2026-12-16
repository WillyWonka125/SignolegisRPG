package io.github.willywonka125.SignolegisRPG.core;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.quests.rewards.MoneyReward;

/**
 * The one place the plugin gives and takes coins, and gives XP and reward items. Every coin change goes
 * through here with a reason, which is what fills the coin log (/sg coins). New features should use this
 * instead of talking to Vault themselves.
 */
public final class Rewards {

	private Rewards() { }

	private static Signolegis plugin() {
		return JavaPlugin.getPlugin(Signolegis.class);
	}

	/**
	 * Pays the player and logs it.
	 * @return Whether the economy accepted it (false with no economy plugin).
	 */
	public static boolean giveCoins(Player player, double amount, String reason) {
		if (amount <= 0) {
			return true;
		}
		Object economy = MoneyReward.economy();
		if (economy == null) {
			return false;
		}
		try {
			if (!MoneyReward.deposit(economy, player, amount)) {
				return false;
			}
		} catch (ReflectiveOperationException ex) {
			plugin().getLogger().warning("Could not pay " + player.getName() + " (" + reason + "): " + ex);
			return false;
		}
		log(player, amount, reason);
		return true;
	}

	/**
	 * Takes coins from the player, only if they have all of them, and logs it.
	 * @return Whether the coins were taken (false with no economy plugin).
	 */
	public static boolean takeCoins(Player player, double amount, String reason) {
		if (amount <= 0) {
			return true;
		}
		Object economy = MoneyReward.economy();
		if (economy == null) {
			return false;
		}
		try {
			if (MoneyReward.balance(economy, player) < amount || !MoneyReward.withdraw(economy, player, amount)) {
				return false;
			}
		} catch (ReflectiveOperationException ex) {
			plugin().getLogger().warning("Could not charge " + player.getName() + " (" + reason + "): " + ex);
			return false;
		}
		log(player, -amount, reason);
		return true;
	}

	private static void log(Player player, double amount, String reason) {
		Signolegis si = plugin();
		PlayerStore store = si.getPlayerStore();
		if (store != null && si.getConfig().getBoolean("features.coin_log", true)) {
			store.logCoins(player.getUniqueId(), player.getName(), amount, reason);
		}
	}

	/** Gives player XP (story boosts apply). */
	public static void giveXp(Player player, long amount) {
		plugin().getLevels().giveXp(player, amount);
	}

	/** Puts an item in the player's inventory, dropping what doesn't fit at their feet for them alone. */
	public static void giveItem(Player player, ItemStack item) {
		for (ItemStack left : player.getInventory().addItem(item).values()) {
			player.getWorld().dropItem(player.getLocation(), left).setOwner(player.getUniqueId());
		}
	}
}
