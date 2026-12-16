package io.github.willywonka125.SignolegisRPG.progress;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.core.PlayerStore;
import io.github.willywonka125.SignolegisRPG.util.Chat;

/**
 * A player's standing with the five factions from the story bible (docs/design/STORY.md), and with each
 * settlement. Ranks give discounts and better contract pay.
 */
public final class Reputation {

	public enum Faction {
		ORDINANCE("The Ordinance", ChatColor.YELLOW, Material.WRITABLE_BOOK, "The Council's clerks, censors and watch.",
				"Earned by discovering waystones.", "Fast travel costs 5% less per rank."),
		LAMPLIT("The Lamplit", ChatColor.GOLD, Material.LANTERN, "Abbeys, hospitals, the devout.",
				"Earned by contracts against zombies and skeletons.", "Curse removal costs 10% less per rank."),
		GUILDS("The Free Guilds", ChatColor.GREEN, Material.EMERALD, "Tradespeople and merchants.",
				"Earned by delivery contracts.", "Meals and baths cost 10% less per rank."),
		DELVERS("The Delvers", ChatColor.RED, Material.SHIELD, "Ruin-divers, smugglers, bandits.",
				"Earned by contracts to defeat mobs.", "Those contracts pay 5% more per rank."),
		MARGINALIA("The Marginalia", ChatColor.DARK_AQUA, Material.INK_SAC, "Copyists who write in the margins.",
				"You'll meet them later in the story.", "Their favors come with later acts.");

		final String label;
		final ChatColor color;
		final Material icon;
		final String who;
		final String earned;
		final String perk;

		Faction(String label, ChatColor color, Material icon, String who, String earned, String perk) {
			this.label = label;
			this.color = color;
			this.icon = icon;
			this.who = who;
			this.earned = earned;
			this.perk = perk;
		}
	}

	static final int[] RANK_AT = { 0, 100, 400, 1000, 2500 };
	static final String[] RANKS = { "Stranger", "Known", "Trusted", "Honored", "Revered" };

	private final Signolegis si;

	public Reputation(Signolegis instance) {
		si = instance;
	}

	public boolean on() {
		return si.getConfig().getBoolean("features.factions", true) && si.getPlayerStore() != null;
	}

	// Parsed from the store's in-memory copy each time: it's small and only touched on clicks and contracts.
	private YamlConfiguration data(UUID id) {
		YamlConfiguration yml = new YamlConfiguration();
		String saved = si.getPlayerStore().get(PlayerStore.REPUTATION, id);
		if (saved != null) {
			try {
				yml.loadFromString(saved);
			} catch (InvalidConfigurationException ex) {
				si.getLogger().severe("Could not read reputation for " + id + ": " + ex.getMessage());
			}
		}
		return yml;
	}

	static int rank(int points) {
		int r = 0;
		while (r + 1 < RANK_AT.length && points >= RANK_AT[r + 1]) {
			r++;
		}
		return r;
	}

	public void add(Player player, Faction faction, int points) {
		add(player, "faction." + faction.name(), faction.label, points);
	}

	/** Standing with one settlement. @param placeKey world and settlement id */
	public void addTown(Player player, String placeKey, String name, int points) {
		add(player, "town." + placeKey, name, points);
	}

	private void add(Player player, String path, String name, int points) {
		if (!on() || points <= 0) {
			return;
		}
		YamlConfiguration d = data(player.getUniqueId());
		int before = d.getInt(path);
		d.set(path, before + points);
		si.getPlayerStore().save(PlayerStore.REPUTATION, player.getUniqueId(), d.saveToString());
		if (rank(before + points) > rank(before)) {
			Chat.ok(player, name + " now considers you " + RANKS[rank(before + points)] + ".");
			player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_CELEBRATE, 0.8f, 1f);
		}
	}

	public int rank(Player player, Faction faction) {
		return on() ? rank(data(player.getUniqueId()).getInt("faction." + faction.name())) : 0;
	}

	public int townRank(Player player, String placeKey) {
		return on() ? rank(data(player.getUniqueId()).getInt("town." + placeKey)) : 0;
	}

	public void open(Player player) {
		Panel panel = new Panel(si, player, "Factions");
		YamlConfiguration d = data(player.getUniqueId());
		int[] slots = { 11, 13, 15, 30, 32 };
		for (Faction f : Faction.values()) {
			int points = d.getInt("faction." + f.name());
			int rank = rank(points);
			List<String> lore = new ArrayList<>();
			lore.add(ChatColor.GRAY + f.who);
			lore.add("");
			lore.add(ChatColor.GRAY + "Rank: " + ChatColor.WHITE + RANKS[rank]);
			lore.add(rank + 1 < RANKS.length ? ChatColor.GRAY + "Standing: " + ChatColor.WHITE + points + ChatColor.GRAY + " / " + RANK_AT[rank + 1]
					: ChatColor.GOLD + "Highest rank");
			lore.add("");
			lore.add(ChatColor.DARK_GRAY + f.earned);
			lore.add(ChatColor.AQUA + f.perk);
			panel.show(slots[f.ordinal()], f.icon, f.color + f.label, lore);
		}
		panel.show(4, Material.BELL, ChatColor.WHITE + "Towns remember you too", List.of(
				ChatColor.GRAY + "Finishing a town's contracts raises your standing there.",
				ChatColor.GRAY + "Each rank makes that town's contracts pay 5% more."));
		panel.open();
	}
}
