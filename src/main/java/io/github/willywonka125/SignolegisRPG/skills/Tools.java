package io.github.willywonka125.SignolegisRPG.skills;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/** Which tool is which, by name. */
final class Tools {

	private Tools() { }

	static boolean isPickaxe(Material m) { return m.name().endsWith("_PICKAXE"); }
	static boolean isShovel(Material m) { return m.name().endsWith("_SHOVEL"); }
	static boolean isAxe(Material m) { return m.name().endsWith("_AXE"); }
	static boolean isHoe(Material m) { return m.name().endsWith("_HOE"); }
	static boolean isSword(Material m) { return m.name().endsWith("_SWORD"); }
	static boolean isBow(Material m) { return m == Material.BOW || m == Material.CROSSBOW; }
	static boolean isRod(Material m) { return m == Material.FISHING_ROD; }

	static Material type(ItemStack item) {
		return item == null ? Material.AIR : item.getType();
	}

	static boolean isEmpty(ItemStack item) {
		return item == null || item.getType().isAir();
	}
}
