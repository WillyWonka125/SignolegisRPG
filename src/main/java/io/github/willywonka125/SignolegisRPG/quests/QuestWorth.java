package io.github.willywonka125.SignolegisRPG.quests;

import java.util.List;
import java.util.Map;

import org.bukkit.Material;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.EntityType;

import io.github.willywonka125.SignolegisRPG.combat.MobLevels;

/**
 * How hard parts of a quest are, for its complexity points (which size: auto XP and gear strength follow).
 * Killing and fighting are worth the most; talking, waiting and running errands little. Within a type, the
 * difficulty counts: an ender dragon is worth far more than a skeleton, ten diamonds far more than ten stone.
 */
public final class QuestWorth {

	private QuestWorth() {
	}

	// -- Mobs ---------------------------------------

	/** Mobs that are bosses in vanilla (MobLevels has no kind for them). */
	private static final Map<EntityType, Double> BOSSES = Map.of(EntityType.WITHER, 12.0, EntityType.ENDER_DRAGON, 20.0);

	/** @return How tough a mob is: 1 = a zombie, 0.3 = a sheep, 10 = a warden, 20 = the ender dragon. Null = any mob. */
	public static double mobWeight(EntityType type) {
		if (type == null) {
			return 0.8;
		}
		Double boss = BOSSES.get(type);
		if (boss != null) {
			return boss;
		}
		Double kind = MobLevels.typeStrength(type);
		if (kind != null) {
			return kind;
		}
		Class<?> c = type.getEntityClass();
		return c != null && Enemy.class.isAssignableFrom(c) ? 1.0 : 0.3;
	}

	/** @return Points for killing this many: 0.5 + 0.3 x weight^1.5 each (tough mobs count far more), at most 25. */
	public static double killPoints(EntityType type, int amount) {
		double each = 0.3 * Math.pow(mobWeight(type), 1.5);
		return Math.min(25, 0.5 + each * Math.max(1, amount));
	}

	// -- Items --------------------------------------

	/** Exact values per item (a diamond = 4); checked before the name patterns below. */
	private static final Map<Material, Double> EXACT = Map.ofEntries(
			Map.entry(Material.DRAGON_EGG, 100.0), Map.entry(Material.NETHER_STAR, 50.0), Map.entry(Material.ELYTRA, 50.0),
			Map.entry(Material.ENCHANTED_GOLDEN_APPLE, 30.0), Map.entry(Material.TOTEM_OF_UNDYING, 20.0),
			Map.entry(Material.TRIDENT, 10.0), Map.entry(Material.HEART_OF_THE_SEA, 10.0), Map.entry(Material.NETHERITE_SCRAP, 5.0),
			Map.entry(Material.ANCIENT_DEBRIS, 5.0), Map.entry(Material.SHULKER_SHELL, 5.0), Map.entry(Material.ECHO_SHARD, 4.0),
			Map.entry(Material.GOLDEN_APPLE, 4.0), Map.entry(Material.GHAST_TEAR, 3.0), Map.entry(Material.ENCHANTED_BOOK, 3.0),
			Map.entry(Material.SADDLE, 2.0), Map.entry(Material.NAME_TAG, 2.0), Map.entry(Material.BLAZE_ROD, 1.5),
			Map.entry(Material.ENDER_PEARL, 1.0), Map.entry(Material.BOOK, 0.3), Map.entry(Material.LEATHER, 0.2),
			Map.entry(Material.BREAD, 0.08), Map.entry(Material.PAPER, 0.05));

	/** Name patterns, first match wins: { contains, value }. Blocks of a valuable are worth 9 of it (below). */
	private static final List<Map.Entry<String, Double>> PATTERNS = List.of(
			Map.entry("NETHERITE", 20.0), Map.entry("DIAMOND", 4.0), Map.entry("EMERALD", 2.5), Map.entry("GOLD", 1.2),
			Map.entry("IRON", 0.8), Map.entry("AMETHYST", 0.3), Map.entry("LAPIS", 0.3), Map.entry("REDSTONE", 0.3),
			Map.entry("COPPER", 0.3), Map.entry("QUARTZ", 0.3), Map.entry("COAL", 0.2), Map.entry("COOKED_", 0.1),
			Map.entry("WOOL", 0.08), Map.entry("STRING", 0.1), Map.entry("BONE", 0.1), Map.entry("GUNPOWDER", 0.1),
			Map.entry("SPIDER_EYE", 0.1), Map.entry("ROTTEN_FLESH", 0.05), Map.entry("WHEAT", 0.04), Map.entry("CARROT", 0.04),
			Map.entry("POTATO", 0.04), Map.entry("BEETROOT", 0.04), Map.entry("SEEDS", 0.02), Map.entry("_LOG", 0.05),
			Map.entry("_WOOD", 0.05), Map.entry("PLANKS", 0.02), Map.entry("COBBLESTONE", 0.01), Map.entry("STONE", 0.01),
			Map.entry("DIRT", 0.01), Map.entry("SAND", 0.01), Map.entry("GRAVEL", 0.01), Map.entry("NETHERRACK", 0.01),
			Map.entry("DEEPSLATE", 0.01));

	/** @return Roughly what one of this item is worth: 1 = an iron ingot-ish, 4 = a diamond, 0.01 = cobblestone. */
	public static double itemValue(Material m) {
		Double exact = EXACT.get(m);
		if (exact != null) {
			return exact;
		}
		String n = m.name();
		for (Map.Entry<String, Double> e : PATTERNS) {
			if (n.contains(e.getKey())) {
				double v = e.getValue();
				// DIAMOND_BLOCK = 9 diamonds; not for plain stone-type blocks (STONE_BRICKS, SANDSTONE...).
				return n.endsWith("_BLOCK") && v >= 0.2 && !n.startsWith("RAW_") ? v * 9 : v;
			}
		}
		return 0.1;
	}

	/**
	 * @return Points for gathering or handing over these items: sqrt of their total worth (64 wheat ~1.6,
	 *         16 iron ingots ~3.6, 10 diamonds ~6.3), at most 10. Quest items count nothing (FIND/BOSS already did).
	 */
	public static double itemPoints(List<ItemSpec> items) {
		double worth = 0;
		for (ItemSpec item : items) {
			if (!item.isQuestItem()) {
				worth += item.getAmount() * itemValue(item.getMaterial());
			}
		}
		return Math.min(10, Math.sqrt(worth));
	}

	/** @return Points for items given as plain (material, amount) pairs, e.g. for tests and tools. */
	public static double itemPoints(Map<Material, Integer> items) {
		double worth = 0;
		for (Map.Entry<Material, Integer> e : items.entrySet()) {
			worth += e.getValue() * itemValue(e.getKey());
		}
		return Math.min(10, Math.sqrt(worth));
	}
}
