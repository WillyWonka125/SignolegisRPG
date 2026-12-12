package io.github.willywonka125.SignolegisRPG.quests.rewards;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Registry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.quests.Reward;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * GEAR: a generated weapon, armour piece or tool, made fresh for each player.
 * <pre>{ type: GEAR, slot: weapon }      # weapon, armor, tool or any (default any)
 * { type: GEAR, slot: armor, name: "&6Warden's Mantle" }</pre>
 * Its gear level is the quest's level. Material by quest level: one whose cap reaches it (stone/chainmail up to
 * 10-15, iron to 30, diamond to 60, then netherite).
 * How many enchantments it gets (1-4) and how strong they are grow with the quest's complexity and level.
 * Optional: name (else generated, e.g. "Emberforged Sword of the Deep"), material (a fixed item instead of slot).
 */
public class GearReward implements Reward {

	public static final List<String> SLOTS = List.of("weapon", "armor", "tool", "any");

	private static final String[] ADJECTIVES = { "Emberforged", "Stormbound", "Gravewrought", "Oathsworn", "Duskwoven",
			"Ironheart", "Frostbitten", "Sunlit", "Ashen", "Runed", "Wardens'", "Old King's", "Hollow", "Wildgrown", "Starfallen",
			"Bloodied", "Silvered", "Deepdelved", "Thornbound", "Ancestral" };
	private static final String[] SUFFIXES = { "of the Deep", "of Embers", "of the Watch", "of Quiet Graves", "of the Long Road",
			"of the First Harvest", "of Ashford", "of Stone and Root", "of the Lost Crew", "of Mercy", "of the Old Roads",
			"of Thunder", "of the Hearth", "of the Barrow", "of Unbroken Oaths" };
	private static final String[] WEAPONS = { "SWORD", "AXE", "BOW", "CROSSBOW", "MACE", "TRIDENT" };
	private static final String[] ARMOR = { "HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS" };
	private static final String[] TOOLS = { "PICKAXE", "AXE", "SHOVEL" };

	private final Signolegis si;
	private final String slot;
	private final Material material; // null = by slot
	private final String name;       // colored, or null = generated
	private final int questLevel;
	private final double complexity;
	private final Random random = new Random();

	public GearReward(ConfigurationSection section) {
		si = JavaPlugin.getPlugin(Signolegis.class);
		slot = section.getString("slot", "any").toLowerCase(Locale.ROOT);
		if (!SLOTS.contains(slot)) {
			throw new IllegalArgumentException("'slot' must be one of " + SLOTS + ", not '" + section.getString("slot") + "'");
		}
		String mat = section.getString("material");
		if (mat != null) {
			material = Material.matchMaterial(mat);
			if (material == null || !material.isItem() || material.isAir()) {
				throw new IllegalArgumentException("unknown material '" + mat + "'");
			}
		} else {
			material = null;
		}
		name = section.isString("name") ? Text.color(section.getString("name")) : null;
		questLevel = Math.max(1, section.getInt("quest_level", 1));
		complexity = section.getDouble("quest_complexity", 0);
	}

	/** iron / diamond / netherite by quest level; bows, crossbows, maces and tridents have no tiers. */
	private Material pickMaterial() {
		if (material != null) {
			return material;
		}
		String[] pool = switch (slot) {
			case "weapon" -> WEAPONS;
			case "armor" -> ARMOR;
			case "tool" -> TOOLS;
			default -> random.nextInt(3) == 0 ? TOOLS : random.nextBoolean() ? WEAPONS : ARMOR;
		};
		String piece = pool[random.nextInt(pool.length)];
		if (piece.equals("BOW") || piece.equals("CROSSBOW") || piece.equals("MACE") || piece.equals("TRIDENT")) {
			return Material.valueOf(piece);
		}
		// A material that can reach the quest's level (see combat.material_caps).
		String tier = questLevel > 60 ? "NETHERITE" : questLevel > 30 ? "DIAMOND" : questLevel > 15 ? "IRON" : questLevel > 10 ? "CHAINMAIL" : "STONE";
		if (tier.equals("CHAINMAIL") && !piece.matches("HELMET|CHESTPLATE|LEGGINGS|BOOTS")) {
			tier = "GOLDEN";
		} else if (tier.equals("STONE") && piece.matches("HELMET|CHESTPLATE|LEGGINGS|BOOTS")) {
			tier = "CHAINMAIL";
		}
		Material m = Material.matchMaterial(tier + "_" + piece);
		return m != null ? m : Material.IRON_SWORD;
	}

	/** @return 0-1: how close to max the enchantment levels are. */
	private double strength() {
		return Math.min(1, 0.25 + complexity / 30.0 + questLevel / 150.0);
	}

	private int enchantCount() {
		return (int) Math.max(1, Math.min(4, 1 + Math.floor(complexity / 6.0)));
	}

	public ItemStack create() {
		Material m = pickMaterial();
		ItemStack item = new ItemStack(m);
		// Enchantments that fit, no curses or mending, no conflicts.
		List<Enchantment> options = new ArrayList<>();
		for (Enchantment ench : Registry.ENCHANTMENT) {
			String k = ench.getKey().getKey();
			if (!k.startsWith("curse") && !k.equals("mending") && ench.canEnchantItem(item)) {
				options.add(ench);
			}
		}
		ItemMeta meta = item.getItemMeta();
		List<Enchantment> chosen = new ArrayList<>();
		int want = enchantCount();
		while (chosen.size() < want && !options.isEmpty()) {
			Enchantment pick = options.remove(random.nextInt(options.size()));
			if (chosen.stream().anyMatch(c -> c.conflictsWith(pick))) {
				continue;
			}
			chosen.add(pick);
			int lvl = (int) Math.max(1, Math.round(pick.getMaxLevel() * strength() + (random.nextDouble() - 0.5)));
			meta.addEnchant(pick, Math.min(pick.getMaxLevel(), lvl), true);
		}
		String piece = Text.pretty(m.name().substring(m.name().lastIndexOf('_') + 1));
		meta.setDisplayName(name != null ? name
				: ChatColor.GOLD + ADJECTIVES[random.nextInt(ADJECTIVES.length)] + " " + piece
						+ (random.nextBoolean() ? " " + SUFFIXES[random.nextInt(SUFFIXES.length)] : ""));
		item.setItemMeta(meta);
		si.getGear().setLevel(item, questLevel);
		return item;
	}

	@Override
	public void give(Player player) {
		ItemStack item = create();
		for (ItemStack left : player.getInventory().addItem(item).values()) {
			Item dropped = player.getWorld().dropItem(player.getLocation(), left);
			dropped.setOwner(player.getUniqueId());
		}
		Chat.send(player, ChatColor.GOLD + "You received " + item.getItemMeta().getDisplayName() + ChatColor.GOLD + ".");
	}

	@Override
	public String getDescription() {
		String what = material != null ? Text.pretty(material.name()) : switch (slot) {
			case "weapon" -> "weapon";
			case "armor" -> "armour piece";
			case "tool" -> "tool";
			default -> "gear";
		};
		return "Level " + questLevel + " " + what + " (" + enchantCount() + " enchantment" + (enchantCount() > 1 ? "s" : "") + ")";
	}
}
