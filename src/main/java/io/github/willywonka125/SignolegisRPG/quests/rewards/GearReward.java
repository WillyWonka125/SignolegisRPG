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
 * { type: GEAR, slot: tool, name: "&6Grandad's Hoe" }</pre>
 * Its gear level is the quest's level. Material by quest level: one whose cap reaches it (stone/chainmail up to
 * 10-15, iron to 30, diamond to 60, then netherite).
 * <p>
 * <b>What it is</b> suits the quest giver's job (generated quests know it; others can set job:): a farmer hands out
 * hoes and shovels, a guard swords and armour (see {@link GearThemes}).
 * <p>
 * <b>Boss quests</b> always give it, and it's always good: 1-4 enchantments (more and stronger for bigger quests)
 * and a grand name. <b>Other quests</b> roll config.yml gear_rewards.chance to give anything, then the job's
 * gear_rewards.good_chance for good gear; otherwise it's plain: at most one weak enchantment and a modest name.
 * <p>
 * Optional: name (always used), material (a fixed item instead of slot), job.
 */
public class GearReward implements Reward {

	public static final List<String> SLOTS = List.of("weapon", "armor", "tool", "any");

	private final Signolegis si;
	private final String slot;
	private final Material material; // null = by slot
	private final String name;       // colored, or null = generated
	private final int questLevel;
	private final double complexity;
	private final String job;        // giver job, or null
	private final boolean boss;      // the quest has a BOSS objective
	private final GearThemes theme;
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
		String j = section.getString("job", section.getString("giver_job"));
		job = j == null || j.isBlank() ? null : j.toLowerCase(Locale.ROOT);
		boss = section.getBoolean("quest_boss", false);
		theme = GearThemes.of(job);
	}

	// -- Rolls --------------------------------------

	/** @return 0-1: chance a quest without a boss gives anything (config gear_rewards.chance). */
	private double chance() {
		return clamp(si.getConfig().getDouble("gear_rewards.chance", 0.35));
	}

	/** @return 0-1: chance gear from a quest without a boss is good (config gear_rewards.good_chance.<job>). */
	private double goodChance() {
		ConfigurationSection c = si.getConfig().getConfigurationSection("gear_rewards.good_chance");
		if (c == null) {
			return 0.05;
		}
		return clamp(job != null && c.isSet(job) ? c.getDouble(job) : c.getDouble("default", 0.05));
	}

	private static double clamp(double d) {
		return Math.max(0, Math.min(1, d));
	}

	// -- The item -----------------------------------

	/** By the giver's job and the slot; iron / diamond / netherite by level; untiered items as they are. */
	private Material pickMaterial(int questLevel) {
		if (material != null) {
			return material;
		}
		List<String> pool = theme.pieces(slot);
		String piece = pool.get(random.nextInt(pool.size()));
		if (piece.equals("BOW") || piece.equals("CROSSBOW") || piece.equals("MACE") || piece.equals("TRIDENT")) {
			return Material.valueOf(piece);
		}
		// A material that can reach the quest's level (see combat.material_caps).
		boolean armorPiece = piece.matches("HELMET|CHESTPLATE|LEGGINGS|BOOTS");
		String tier = questLevel > 60 ? "NETHERITE" : questLevel > 30 ? "DIAMOND" : questLevel > 15 ? "IRON" : questLevel > 10 ? "CHAINMAIL" : "STONE";
		if (tier.equals("CHAINMAIL") && !armorPiece) {
			tier = "GOLDEN";
		} else if (tier.equals("STONE") && armorPiece) {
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

	/**
	 * @param good Enchanted and grandly named; else at most one level-1 enchantment and a modest name.
	 * @param level Gear level (and material tier).
	 */
	public ItemStack create(boolean good, int level) {
		Material m = pickMaterial(level);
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
		int want = good ? enchantCount() : random.nextInt(3) == 0 ? 1 : 0;
		while (chosen.size() < want && !options.isEmpty()) {
			Enchantment pick = options.remove(random.nextInt(options.size()));
			if (chosen.stream().anyMatch(c -> c.conflictsWith(pick))) {
				continue;
			}
			chosen.add(pick);
			int lvl = good ? (int) Math.max(1, Math.round(pick.getMaxLevel() * strength() + (random.nextDouble() - 0.5))) : 1;
			meta.addEnchant(pick, Math.min(pick.getMaxLevel(), lvl), true);
		}
		meta.setDisplayName(name != null ? name : generatedName(m, good));
		item.setItemMeta(meta);
		si.getGear().rollRarity(item, good ? strength() : 0);
		if (random.nextDouble() < (good ? 0.25 : 0.05)) {
			io.github.willywonka125.SignolegisRPG.progression.GearSet[] sets = io.github.willywonka125.SignolegisRPG.progression.GearSet.values();
			si.getGear().setSet(item, sets[random.nextInt(sets.length)]); // armour only; ignored for weapons
		}
		si.getGear().setLevel(item, level);
		return item;
	}

	/** e.g. "Muddy Iron Hoe" (plain) or "Harvest-Blessed Hoe of Good Soil" (good). */
	private String generatedName(Material m, boolean good) {
		String full = Text.pretty(m.name()); // "Iron Hoe"
		String piece = Text.pretty(m.name().substring(m.name().lastIndexOf('_') + 1)); // "Hoe"
		if (!good) {
			List<String> words = random.nextInt(3) == 0 ? GearThemes.PLAIN_COMMON : theme.plain();
			return ChatColor.WHITE + pick(words) + " " + full;
		}
		return ChatColor.GOLD + pick(theme.good()) + " " + piece + (random.nextBoolean() ? " " + pick(theme.suffixes()) : "");
	}

	private String pick(List<String> l) {
		return l.get(random.nextInt(l.size()));
	}

	// -- Reward -------------------------------------

	@Override
	public void give(Player player) {
		boolean good = boss;
		if (!boss) {
			if (random.nextDouble() >= chance()) {
				Chat.send(player, ChatColor.GRAY + "No gear this time. Maybe next time they'll have something lying around.");
				return;
			}
			good = random.nextDouble() < goodChance();
		}
		// The quest's level or the player's, whichever is lower: no level-85 hoes for level-20 players.
		ItemStack item = create(good, Math.max(1, Math.min(questLevel, si.getLevels().getLevel(player))));
		for (ItemStack left : player.getInventory().addItem(item).values()) {
			Item dropped = player.getWorld().dropItem(player.getLocation(), left);
			dropped.setOwner(player.getUniqueId());
		}
		si.getGearListener().refreshWarnings(player);
		Chat.send(player, ChatColor.GOLD + "You received " + item.getItemMeta().getDisplayName() + ChatColor.GOLD + "."
				+ (good && !boss ? ChatColor.YELLOW + " Huh. That's actually nice." : ""));
	}

	@Override
	public String getDescription() {
		String what = material != null ? Text.pretty(material.name()).toLowerCase(Locale.ROOT) : switch (slot) {
			case "weapon" -> "weapon";
			case "armor" -> "piece of armour";
			case "tool" -> "tool";
			default -> "piece of gear";
		};
		if (boss) {
			return "A fine " + what + ", well earned";
		}
		return "Maybe: something from " + GearThemes.stash(job) + " (" + Math.round(chance() * 100) + "% chance)";
	}

	/** It says what was given (or that nothing was) itself. */
	@Override
	public String getReceivedDescription(Player player) {
		return null;
	}
}
