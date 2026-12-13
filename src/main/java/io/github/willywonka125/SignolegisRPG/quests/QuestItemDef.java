package io.github.willywonka125.SignolegisRPG.quests;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.bukkit.Material;

import io.github.willywonka125.SignolegisRPG.progression.Gear;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * An item that belongs to one quest (quest setting quest_items), e.g. a relic a boss drops:
 * <pre>quest_items:
 *   relic: { material: GOLD_NUGGET, name: "&6Ember Chalice", lore: ["Still warm."], glint: true }</pre>
 * Made by QuestItems, which tags it with the quest and its owner so it can't be faked or traded.
 *
 * @param key The key in quest_items (a-z, 0-9, _).
 * @param name Colored display name.
 * @param lore Colored lore lines (may be empty).
 * @param gear Level and rarity if it was made from gear, else null.
 */
public record QuestItemDef(String key, Material material, String name, List<String> lore, boolean glint, GearData gear) {

	/** @throws IllegalArgumentException if a setting is missing or wrong. */
	public static QuestItemDef parse(String key, Map<?, ?> map, int questLevel) {
		Object mat = map.get("material");
		Material material = mat == null ? null : Material.matchMaterial(mat.toString());
		if (material == null || !material.isItem() || material.isAir()) {
			throw new IllegalArgumentException("quest item '" + key + "' needs a valid material (got '" + mat + "')");
		}
		Object name = map.get("name");
		if (name == null || name.toString().isBlank()) {
			throw new IllegalArgumentException("quest item '" + key + "' needs a name");
		}
		List<String> lore = new ArrayList<>();
		if (map.get("lore") instanceof List<?> list) {
			for (Object line : list) {
				lore.add(Text.color(String.valueOf(line)));
			}
		} else if (map.get("lore") != null) {
			lore.add(Text.color(String.valueOf(map.get("lore"))));
		}
		boolean glint = !(map.get("glint") instanceof Boolean b) || b;
		GearData gear = null;
		if (Gear.kindOf(material) != null) {
			gear = GearData.read(map, lore, questLevel);
			lore.removeIf(Gear::isGeneratedLine);
		}
		return new QuestItemDef(key, material, Text.color(name.toString()), List.copyOf(lore), glint, gear);
	}
}
