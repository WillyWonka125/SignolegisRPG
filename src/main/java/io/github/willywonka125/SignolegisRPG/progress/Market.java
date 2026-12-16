package io.github.willywonka125.SignolegisRPG.progress;

import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import io.github.willywonka125.SignolegisRPG.Signolegis;

/**
 * The Market page in the main menu. Trading and the auction house already exist in the economy plugin
 * (CrownEconomy); this puts them where players will find them and runs that plugin's own commands.
 */
public final class Market {

	private final Signolegis si;

	public Market(Signolegis instance) {
		si = instance;
	}

	public boolean on() {
		return si.getConfig().getBoolean("features.market", true) && Bukkit.getPluginManager().isPluginEnabled("CrownEconomy");
	}

	public void open(Player player) {
		Panel panel = new Panel(si, player, "Market");
		panel.button(11, Material.GOLD_INGOT, ChatColor.GOLD + "Auction house", List.of(
				ChatColor.GRAY + "Buy what other players are selling.",
				ChatColor.GRAY + "To sell something, hold it and type /ah sell <price>.", "", ChatColor.YELLOW + "Click to open"), () -> {
			player.closeInventory();
			if (!si.getExploitGuards().blocks(player)) {
				player.performCommand("ah");
			}
		});
		panel.button(15, Material.EMERALD, ChatColor.GREEN + "Server shop", List.of(
				ChatColor.GRAY + "Buy and sell everyday items.", "", ChatColor.YELLOW + "Click to open"), () -> {
			player.closeInventory();
			player.performCommand("shop");
		});
		panel.show(28, Material.CHEST, ChatColor.WHITE + "Trade with someone", List.of(
				ChatColor.GRAY + "Stand near them and click their head.",
				ChatColor.GRAY + "Nothing changes hands until you both confirm."));
		int slot = 29;
		for (Player other : Bukkit.getOnlinePlayers()) {
			if (slot > 34) {
				break;
			}
			if (other.equals(player) || !player.canSee(other) || !other.getWorld().equals(player.getWorld())
					|| other.getLocation().distanceSquared(player.getLocation()) > 225) {
				continue;
			}
			String name = other.getName();
			panel.button(slot++, Material.PLAYER_HEAD, ChatColor.AQUA + name, List.of(ChatColor.YELLOW + "Click to ask them to trade"), () -> {
				player.closeInventory();
				if (!si.getExploitGuards().blocks(player)) {
					player.performCommand("trade " + name);
				}
			});
		}
		if (slot == 29) {
			panel.show(31, Material.GRAY_DYE, ChatColor.GRAY + "Nobody is close enough to trade with", List.of());
		}
		panel.open();
	}
}
