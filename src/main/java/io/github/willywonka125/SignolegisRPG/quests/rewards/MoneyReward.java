package io.github.willywonka125.SignolegisRPG.quests.rewards;

import java.lang.reflect.Method;
import java.util.logging.Logger;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;

import io.github.willywonka125.SignolegisRPG.quests.Reward;

/**
 * MONEY: deposit money through Vault (needs Vault and an economy plugin).
 * <pre>{ type: MONEY, amount: 100 }</pre>
 * <p>
 * Vault is used through reflection (looking its classes up by name at runtime) so the plugin
 * builds and runs without Vault; only this reward type needs it.
 */
public class MoneyReward implements Reward {

	private static final String ECONOMY_CLASS = "net.milkbowl.vault.economy.Economy";

	private final double amount;
	private final Logger logger;

	public MoneyReward(ConfigurationSection section, Logger logger) {
		this.logger = logger;
		amount = section.getDouble("amount", 0);
		if (amount <= 0) {
			throw new IllegalArgumentException("'amount' must be more than 0");
		}
		if (Bukkit.getPluginManager().getPlugin("Vault") == null) {
			throw new IllegalArgumentException("Vault is not installed, so MONEY rewards can't be given");
		}
	}

	/** @return Vault's economy (a net.milkbowl.vault.economy.Economy), or null without Vault or an economy plugin. */
	public static Object economy() {
		try {
			RegisteredServiceProvider<?> provider = Bukkit.getServicesManager().getRegistration(Class.forName(ECONOMY_CLASS));
			return provider == null ? null : provider.getProvider();
		} catch (ClassNotFoundException ex) {
			return null;
		}
	}

	/** Pays the player through an {@link #economy()}. @return Whether the economy accepted it. */
	public static boolean deposit(Object economy, Player player, double amount) throws ReflectiveOperationException {
		Method deposit = Class.forName(ECONOMY_CLASS).getMethod("depositPlayer", OfflinePlayer.class, double.class);
		Object response = deposit.invoke(economy, player, amount);
		return response == null || (boolean) response.getClass().getMethod("transactionSuccess").invoke(response);
	}

	/** @return The amount with the economy's currency name, or "N coins" if it can't say. */
	public static String format(Object economy, double amount) {
		try {
			Method format = Class.forName(ECONOMY_CLASS).getMethod("format", double.class);
			String text = (String) format.invoke(economy, amount);
			if (text != null && !text.isBlank()) {
				return text;
			}
		} catch (ReflectiveOperationException ex) {
			// fall back to coins
		}
		return coins(amount);
	}

	private static String coins(double amount) {
		// Whole numbers without ".0"
		return (amount == Math.rint(amount) ? String.valueOf((long) amount) : String.valueOf(amount)) + " coins";
	}

	@Override
	public void give(Player player) {
		try {
			Object economy = economy();
			if (economy == null) {
				logger.warning("MONEY reward for " + player.getName() + " not given: no economy plugin is registered with Vault.");
				return;
			}
			if (!deposit(economy, player, amount)) {
				logger.warning("MONEY reward for " + player.getName() + " not given: the economy refused it.");
			}
		} catch (ReflectiveOperationException ex) {
			logger.warning("MONEY reward for " + player.getName() + " not given: " + ex);
		}
	}

	@Override
	public String getDescription() {
		Object economy = economy();
		return economy != null ? format(economy, amount) : coins(amount);
	}
}
