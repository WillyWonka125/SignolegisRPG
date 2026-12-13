package io.github.willywonka125.SignolegisRPG.visual;

import java.util.function.Predicate;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import io.github.willywonka125.SignolegisRPG.Signolegis;

/**
 * While a player holds Arcane Essence in either hand, enchanting glyphs and portal motes swirl in toward them.
 * Only the holder is sent the particles, so nobody else sees it. Settings: {@code visual.essence_swirl}.
 */
public class EssenceSwirl implements Runnable {

	private final Signolegis si;
	private final Predicate<ItemStack> isEssence;
	private double angle;

	public EssenceSwirl(Signolegis si, Predicate<ItemStack> isEssence) {
		this.si = si;
		this.isEssence = isEssence;
	}

	public void start() {
		Bukkit.getScheduler().runTaskTimer(si, this, 20L, Math.max(1, si.getConfig().getInt("visual.essence_swirl.interval_ticks", 3)));
	}

	@Override
	public void run() {
		if (!si.getConfig().getBoolean("visual.essence_swirl.enabled", true)) {
			return;
		}
		int arms = Math.max(1, Math.min(8, si.getConfig().getInt("visual.essence_swirl.amount", 2)));
		angle += 0.45; // each burst starts a bit further round, which makes the swirl
		for (Player p : Bukkit.getOnlinePlayers()) {
			if (p.isDead() || p.getGameMode() == GameMode.SPECTATOR) {
				continue;
			}
			if (!isEssence.test(p.getInventory().getItemInMainHand()) && !isEssence.test(p.getInventory().getItemInOffHand())) {
				continue;
			}
			// Just below the eyes, so the particles arrive under the crosshair instead of covering it.
			Location target = p.getEyeLocation().subtract(0, 0.4, 0);
			for (int i = 0; i < arms; i++) {
				double a = angle + i * Math.PI * 2 / arms;
				double x = Math.cos(a) * 1.8;
				double z = Math.sin(a) * 1.8;
				double y = Math.sin(a * 0.7) * 0.6;
				// With a count of 0, these two particles start at target + (x, y, z) and fly in to the target.
				p.spawnParticle(Particle.ENCHANT, target, 0, x, y, z, 1.0);
				p.spawnParticle(Particle.PORTAL, target, 0, -z, y, x, 1.0);
			}
		}
	}
}
