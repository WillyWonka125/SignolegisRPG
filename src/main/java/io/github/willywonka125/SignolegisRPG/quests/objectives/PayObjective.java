package io.github.willywonka125.SignolegisRPG.quests.objectives;

import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;

import io.github.willywonka125.SignolegisRPG.quests.Npcs;
import io.github.willywonka125.SignolegisRPG.quests.Objective;
import io.github.willywonka125.SignolegisRPG.quests.rewards.MoneyReward;

/**
 * PAY: right-click a Citizens NPC and pay them money (through Vault) on the PayScreen.
 * <pre>{ type: PAY, npc: 12, amount: 100 }</pre>
 * Optional: description; min_amount (templates only: each quest asks a random amount from this up to amount).
 */
public class PayObjective implements Objective {

	private final int npc;
	private final double amount;
	private final String description; // null = generated with the current NPC name

	public PayObjective(ConfigurationSection section) {
		if (!section.isInt("npc") || section.getInt("npc") < 0) {
			throw new IllegalArgumentException("'npc' must be a Citizens NPC id");
		}
		npc = section.getInt("npc");
		amount = section.getDouble("amount", 0);
		if (amount <= 0) {
			throw new IllegalArgumentException("'amount' must be more than 0");
		}
		if (Bukkit.getServer() != null && Bukkit.getPluginManager().getPlugin("Vault") == null) {
			throw new IllegalArgumentException("Vault is not installed, so PAY objectives can't work");
		}
		description = section.getString("description");
	}

	public int getNpcId() {
		return npc;
	}

	public double getAmount() {
		return amount;
	}

	@Override
	public int getRequired() {
		return 1;
	}

	@Override
	public String getDescription() {
		return description != null ? description
				: "Pay " + MoneyReward.format(MoneyReward.economy(), amount) + " to " + Npcs.name(npc);
	}

	@Override
	public double complexity() {
		return 0.25;
	}
}
