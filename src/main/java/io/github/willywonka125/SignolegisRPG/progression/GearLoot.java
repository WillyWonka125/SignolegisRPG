package io.github.willywonka125.SignolegisRPG.progression;

import java.util.Random;

import org.bukkit.Location;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.ItemStack;

import io.github.willywonka125.SignolegisRPG.Signolegis;

/**
 * Gear found in loot-table chests (town forges, dungeons, ruins, vanilla structures) becomes Signolegis gear
 * when the loot is generated: it gets a rarity and a level from the zone it is in (60% to 100% of the zone's
 * level, drafts in config gear_loot). Items that are already set up are left alone.
 */
public class GearLoot implements Listener {

	private final Signolegis si;
	private final Random random = new Random();

	public GearLoot(Signolegis si) {
		this.si = si;
	}

	@EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
	public void onLoot(LootGenerateEvent e) {
		if (!si.getConfig().getBoolean("gear_loot.enabled", true)) {
			return;
		}
		Location at = e.getLootContext().getLocation();
		double zoneLevel = si.getMobLevels().baseLevel(at);
		double luck = si.getConfig().getDouble("gear_loot.luck", 0.15);
		double min = si.getConfig().getDouble("gear_loot.min_fraction", 0.6);
		Gear gear = si.getGear();
		for (ItemStack item : e.getLoot()) {
			if (!Gear.isGear(item) || gear.isSetUp(item)) {
				continue;
			}
			gear.rollRarity(item, luck);
			int level = (int) Math.max(1, Math.round(zoneLevel * (min + random.nextDouble() * (1 - min))));
			gear.setLevel(item, level);
		}
	}
}
