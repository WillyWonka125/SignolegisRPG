package io.github.willywonka125.SignolegisRPG.quests.mobs;

import java.util.Random;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.AbstractSkeleton;
import org.bukkit.entity.Ageable;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Piglin;
import org.bukkit.entity.PiglinBrute;
import org.bukkit.entity.Pillager;
import org.bukkit.entity.Vindicator;
import org.bukkit.entity.WitherSkeleton;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;

/** Helpers shared by everything that spawns quest mobs (bosses, minions, KILL encounters). */
public final class QuestMobs {

	private QuestMobs() {
	}

	/**
	 * Gets a mob spawned with spawnEntity(..., false) ready: adult, armed (mobs spawned that way come with
	 * empty hands), not saved with the world, can't pick up items. The weapon it's given never drops.
	 */
	public static void prepare(LivingEntity le) {
		le.setRemoveWhenFarAway(false);
		le.setPersistent(false);
		le.setCanPickupItems(false);
		if (le instanceof Ageable a) {
			a.setAdult();
		}
		EntityEquipment eq = le.getEquipment();
		if (eq == null) {
			return;
		}
		Material weapon = null;
		if (le instanceof WitherSkeleton) {
			weapon = Material.STONE_SWORD;
		} else if (le instanceof AbstractSkeleton) {
			weapon = Material.BOW;
		} else if (le instanceof Zombie) {
			weapon = Material.IRON_SWORD;
		} else if (le instanceof Pillager) {
			weapon = Material.CROSSBOW;
		} else if (le instanceof Vindicator) {
			weapon = Material.IRON_AXE;
		} else if (le instanceof Piglin || le instanceof PiglinBrute) {
			weapon = Material.GOLDEN_SWORD;
		}
		if (weapon != null) {
			eq.setItemInMainHand(new ItemStack(weapon));
			eq.setItemInMainHandDropChance(0f);
		}
	}

	/** @return true if a mob can stand at this block: two blocks of air (no liquid) on solid ground. */
	public static boolean standable(Block feet) {
		Block below = feet.getRelative(0, -1, 0);
		Block head = feet.getRelative(0, 1, 0);
		return below.getType().isSolid() && !below.isLiquid()
				&& feet.isPassable() && !feet.isLiquid()
				&& head.isPassable() && !head.isLiquid()
				&& below.getType() != Material.MAGMA_BLOCK && below.getType() != Material.CACTUS
				&& feet.getType() != Material.FIRE && feet.getType() != Material.SOUL_FIRE
				&& feet.getType() != Material.SWEET_BERRY_BUSH && feet.getType() != Material.POWDER_SNOW;
	}

	/**
	 * Picks a safe spot for a mob near a center, in a loaded chunk.
	 * @param center Middle of the area.
	 * @param minR Closest to the center (blocks).
	 * @param maxR Farthest from the center (blocks).
	 * @param avoid Keep at least avoidR blocks from here (e.g. the player), or null.
	 * @param avoidR See avoid.
	 * @param surface true to use the highest block at each column; false to search near center's height (caves).
	 * @return A spot (block center), or null if none was found.
	 */
	public static Location safeSpot(Location center, double minR, double maxR, Location avoid, double avoidR,
			boolean surface, Random random) {
		World w = center.getWorld();
		for (int attempt = 0; attempt < 16; attempt++) {
			double angle = random.nextDouble() * Math.PI * 2;
			double r = minR + random.nextDouble() * Math.max(0, maxR - minR);
			int bx = (int) Math.floor(center.getX() + Math.cos(angle) * r);
			int bz = (int) Math.floor(center.getZ() + Math.sin(angle) * r);
			if (!w.isChunkLoaded(bx >> 4, bz >> 4)) {
				continue;
			}
			Block feet = null;
			if (surface) {
				Block b = w.getBlockAt(bx, w.getHighestBlockYAt(bx, bz) + 1, bz);
				feet = standable(b) ? b : null;
			} else {
				int cy = center.getBlockY();
				for (int dy = 0; dy <= 4 && feet == null; dy++) {
					for (int sign : new int[] { 1, -1 }) {
						int y = cy + dy * sign;
						if (y <= w.getMinHeight() || y >= w.getMaxHeight() - 1) {
							continue;
						}
						Block b = w.getBlockAt(bx, y, bz);
						if (standable(b)) {
							feet = b;
							break;
						}
					}
				}
			}
			if (feet == null) {
				continue;
			}
			Location at = feet.getLocation().add(0.5, 0, 0.5);
			if (avoid != null && avoid.getWorld() == w && at.distanceSquared(avoid) < avoidR * avoidR) {
				continue;
			}
			return at;
		}
		return null;
	}
}
