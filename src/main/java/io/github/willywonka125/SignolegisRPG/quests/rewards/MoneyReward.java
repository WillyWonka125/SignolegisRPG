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

	@Override
	public void give(Player player) {
		try {
			Class<?> economyClass = Class.forName(ECONOMY_CLASS);
			RegisteredServiceProvider<?> provider = Bukkit.getServicesManager().getRegistration(economyClass);
			if (provider == null) {
				logger.warning("MONEY reward for " + player.getName() + " not given: no economy plugin is registered with Vault.");
				return;
			}
			Method deposit = economyClass.getMethod("depositPlayer", OfflinePlayer.class, double.class);
			deposit.invoke(provider.getProvider(), player, amount);
		} catch (ReflectiveOperationException ex) {
			logger.warning("MONEY reward for " + player.getName() + " not given: " + ex);
		}
	}

	@Override
	public String getDescription() {
		// Whole numbers without ".0"
		return (amount == Math.rint(amount) ? String.valueOf((long) amount) : String.valueOf(amount)) + " coins";
	}
}
