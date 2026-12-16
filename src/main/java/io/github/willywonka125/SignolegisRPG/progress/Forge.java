package io.github.willywonka125.SignolegisRPG.progress;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.progression.Gear;
import io.github.willywonka125.SignolegisRPG.progression.GearUpgrades;
import io.github.willywonka125.SignolegisRPG.util.Chat;

/**
 * The Forge: one screen for upgrading and reforging gear, with a preview and the price shown before paying.
 * Opens when a player right-clicks a smithing table or blast furnace while holding gear.
 */
public final class Forge {

	private final Signolegis si;

	public Forge(Signolegis instance) {
		si = instance;
	}

	public boolean on() {
		return si.getConfig().getBoolean("features.forge", true);
	}

	public void open(Player player) {
		int hand = player.getInventory().getHeldItemSlot();
		ItemStack item = player.getInventory().getItem(hand);
		if (!Gear.isGear(item)) {
			Chat.error(player, "Hold the weapon, tool or armor you want to work on.");
			return;
		}
		ItemStack seen = item.clone();
		Gear gear = si.getGear();
		GearUpgrades upgrades = si.getGearUpgrades();
		Panel panel = new Panel(si, player, "The Forge");
		panel.showItem(13, item.clone());

		int level = gear.getLevel(item);
		List<String> upgrade = new ArrayList<>();
		if (level >= gear.cap(item)) {
			upgrade.add(ChatColor.GRAY + "This is as high as this item goes.");
			panel.show(29, Material.GRAY_DYE, ChatColor.DARK_GRAY + "Upgrade", upgrade);
		} else {
			upgrade.add(ChatColor.GRAY + "Price: " + ChatColor.GOLD + upgrades.priceText(item, false));
			upgrade.add("");
			upgrade.add(ChatColor.GRAY + "Afterward:");
			ItemStack after = item.clone();
			gear.setLevel(after, level + 1);
			ItemMeta meta = after.getItemMeta();
			if (meta != null && meta.getLore() != null) {
				upgrade.addAll(meta.getLore());
			}
			upgrade.add("");
			upgrade.add(ChatColor.YELLOW + "Click to upgrade");
			panel.button(29, Material.ANVIL, ChatColor.GREEN + "Upgrade to level " + (level + 1), upgrade,
					() -> work(player, hand, seen, false));
		}

		double chance = upgrades.bumpChance(gear.getRarity(item));
		List<String> reforge = new ArrayList<>();
		reforge.add(ChatColor.GRAY + "Price: " + ChatColor.GOLD + upgrades.priceText(item, true));
		reforge.add("");
		reforge.add(ChatColor.GRAY + "Now: " + gear.getRarity(item).display());
		reforge.add(ChatColor.GRAY + "Gives it new random bonus stats. The rarity never goes down,");
		reforge.add(ChatColor.GRAY + (chance > 0 ? "and there's a " + Math.round(chance * 1000) / 10.0 + "% chance it goes up." : "and it's already the best there is."));
		reforge.add("");
		reforge.add(ChatColor.YELLOW + "Click to reforge");
		panel.button(33, Material.BLAST_FURNACE, ChatColor.LIGHT_PURPLE + "Reforge", reforge, () -> work(player, hand, seen, true));

		panel.show(40, Material.SMITHING_TABLE, ChatColor.WHITE + "Looking for the normal smithing table?",
				List.of(ChatColor.GRAY + "Sneak while you right-click it."));
		panel.open();
	}

	private void work(Player player, int hand, ItemStack seen, boolean reforge) {
		ItemStack item = player.getInventory().getItem(hand);
		if (item == null || !item.equals(seen) || player.getInventory().getHeldItemSlot() != hand) {
			player.closeInventory();
			Chat.error(player, "That item moved. Hold it and open the Forge again.");
			return;
		}
		si.getGearUpgrades().work(player, item, reforge);
		open(player);
	}
}
