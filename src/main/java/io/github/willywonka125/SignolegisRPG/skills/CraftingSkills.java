package io.github.willywonka125.SignolegisRPG.skills;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.inventory.ItemStack;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.progression.Gear;
import io.github.willywonka125.SignolegisRPG.util.Chat;

/**
 * Smithing (metal, stone, gold, diamond, netherite gear), Woodworking (bows, crossbows, wooden gear) and Tailoring
 * (leather gear). Crafting gear gives skill XP, and a new item's starting gear level (and sometimes its rarity)
 * depends on the matching skill:
 * <ul>
 * <li>Fine Craft: starts at level 1 + 0.3 x skill level (capped by the item's material and rarity).</li>
 * <li>Frugal Smith: chance a smithing-table upgrade costs no materials (see GearUpgrades).</li>
 * <li>Masterwork (rare): chance the item rolls its rarity with extra luck.</li>
 * </ul>
 * All numbers are drafts.
 */
public class CraftingSkills implements Listener {

	private final Signolegis si;
	private final Skills skills;

	public CraftingSkills(Signolegis si, Skills skills) {
		this.si = si;
		this.skills = skills;
	}

	/** @return The crafting skill that covers this material, or null for non-gear. */
	public static Skill skillFor(Material m) {
		if (Gear.kindOf(m) == null) {
			return null;
		}
		String n = m.name();
		if (n.startsWith("LEATHER_")) return Skill.TAILORING;
		if (n.startsWith("WOODEN_") || n.equals("BOW") || n.equals("CROSSBOW")) return Skill.WOODWORKING;
		return Skill.SMITHING;
	}

	/** @return The gear level a new item starts at for this skill level, 1 to cap. */
	public static int startLevel(int skillLevel, int cap) {
		return Math.max(1, Math.min(cap, 1 + (int) (skillLevel * 0.3)));
	}

	/** Rolls a new item's rarity and starting level once, when the player takes it (not in the preview). */
	@EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
	public void onRoll(CraftItemEvent e) {
		ItemStack result = e.getCurrentItem();
		if (result == null || !Gear.isGear(result) || si.getGear().isSetUp(result) || !(e.getWhoClicked() instanceof Player p)) {
			return;
		}
		if (e.isShiftClick()) {
			// Shift-click would make a whole batch of identical items.
			e.setCancelled(true);
			Chat.warn(p, "Craft gear one piece at a time (no shift-click), so each one gets its own rarity.");
			return;
		}
		Skill skill = skillFor(result.getType());
		int level = skills.getLevel(p, skill);
		Gear gear = si.getGear();
		boolean lucky = skills.rareUnlocked(p, skill) && skills.roll(skills.perk(p, skill, "masterwork", 0.25));
		gear.rollRarity(result, lucky ? 0.6 : 0);
		gear.setLevel(result, startLevel(level, gear.cap(result)));
		e.setCurrentItem(result);
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onCraft(CraftItemEvent e) {
		ItemStack current = e.getCurrentItem();
		if (current == null || !Gear.isGear(current) || !(e.getWhoClicked() instanceof Player p)) {
			return;
		}
		Skill skill = skillFor(current.getType());
		skills.addXp(p, skill, 8 + 2 * si.getGear().getLevel(current));
	}
}
