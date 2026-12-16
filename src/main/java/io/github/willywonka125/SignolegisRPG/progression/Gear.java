package io.github.willywonka125.SignolegisRPG.progression;

import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.combat.Stat;
import io.github.willywonka125.SignolegisRPG.combat.StatBlock;

/**
 * Gear levels and gear stats.
 * <ul>
 * <li>Every weapon, tool and armour piece has a level, stored in hidden item data (signolegis:gear_level).
 * Gear without one counts as level 1 (a freshly crafted item).</li>
 * <li>Material caps the level (combat.material_caps): leather/wood 5, stone 10, gold/chainmail 15, iron 30,
 * diamond 60, netherite no cap.</li>
 * <li>Stats come from the kind of item (sword, axe, chestplate...) x (1 + combat.gear_growth x (level - 1)) x the
 * item's quality roll, plus one rolled bonus stat, plus its enchantments (Sharpness, Protection...).</li>
 * <li>Lore shows "Level N" and the stat lines; both are rewritten when the level changes.</li>
 * <li>Gear above its holder's level also gets red warning lines at the end of the lore (see {@link #updateWarning}).</li>
 * </ul>
 */
public class Gear {

	/** Lore lines starting with this are the gear level line. */
	private static final String LORE_PREFIX = ChatColor.DARK_AQUA + "Level ";
	/** Lore lines starting with this are stat lines (an invisible marker, then the text). */
	private static final String STAT_PREFIX = ChatColor.BLUE + "" + ChatColor.RESET;
	/** Lore lines starting with this show Signolegis enchants; with SET_PREFIX, the armour set and its bonuses. */
	private static final String ENCH_PREFIX = ChatColor.LIGHT_PURPLE + "" + ChatColor.RESET;
	private static final String SET_PREFIX = ChatColor.GREEN + "" + ChatColor.RESET;

	/** How the two over-level warning lines start; only removed from items flagged as having a warning. */
	private static final String WARNING_PREFIX = ChatColor.RED + "⚠ Level ";
	private static final String PENALTY_PREFIX = ChatColor.RED + "Stats at ";

	/** What an item is, for its stats. */
	public enum Kind {
		SWORD(true, false), AXE(true, false), MACE(true, false), TRIDENT(true, false), SPEAR(true, false),
		BOW(true, true), CROSSBOW(true, true), TOOL(true, false),
		HELMET(false, false), CHESTPLATE(false, false), LEGGINGS(false, false), BOOTS(false, false);

		public final boolean hand;
		public final boolean ranged;

		Kind(boolean hand, boolean ranged) {
			this.hand = hand;
			this.ranged = ranged;
		}
	}

	private final Signolegis si;
	private final Progression progression;
	private final NamespacedKey key;
	private final NamespacedKey rollKey;
	private final NamespacedKey warningKey;
	private final NamespacedKey rarityKey;
	private final NamespacedKey setKey;
	private final NamespacedKey enchKey;
	private final NamespacedKey curseKey;
	private final Random random = new Random();

	private static Gear active;

	/** @return The running gear system, or null (before startup, in tests). */
	public static Gear active() {
		return active;
	}

	/** @return true for a lore line the gear system writes itself, including the over-level warning. */
	public static boolean isGeneratedLine(String line) {
		return line.startsWith(WARNING_PREFIX) || line.startsWith(PENALTY_PREFIX) || isOwnLine(line);
	}

	public Gear(Signolegis instance, Progression progression) {
		active = this;
		si = instance;
		this.progression = progression;
		key = new NamespacedKey(instance, "gear_level");
		rollKey = new NamespacedKey(instance, "gear_roll");
		warningKey = new NamespacedKey(instance, "gear_warning");
		rarityKey = new NamespacedKey(instance, "gear_rarity");
		setKey = new NamespacedKey(instance, "gear_set");
		enchKey = new NamespacedKey(instance, "gear_enchants");
		curseKey = new NamespacedKey(instance, "gear_curse");
	}

	// -- Kinds and caps -----------------------------

	/** @return The item's kind, or null if it isn't gear. */
	public static Kind kindOf(Material m) {
		if (m == null) {
			return null;
		}
		String n = m.name();
		if (n.endsWith("_SWORD")) return Kind.SWORD;
		if (n.endsWith("_AXE")) return Kind.AXE;
		if (n.endsWith("_SPEAR")) return Kind.SPEAR;
		if (n.endsWith("_PICKAXE") || n.endsWith("_SHOVEL") || n.endsWith("_HOE")) return Kind.TOOL;
		if (n.endsWith("_HELMET") || m == Material.TURTLE_HELMET) return Kind.HELMET;
		if (n.endsWith("_CHESTPLATE")) return Kind.CHESTPLATE;
		if (n.endsWith("_LEGGINGS")) return Kind.LEGGINGS;
		if (n.endsWith("_BOOTS")) return Kind.BOOTS;
		return switch (n) {
			case "MACE" -> Kind.MACE;
			case "TRIDENT" -> Kind.TRIDENT;
			case "BOW" -> Kind.BOW;
			case "CROSSBOW" -> Kind.CROSSBOW;
			default -> null;
		};
	}

	public static boolean isGear(ItemStack item) {
		return item != null && kindOf(item.getType()) != null;
	}

	/** @return The highest level this material can reach (combat.material_caps), or Integer.MAX_VALUE. */
	public int cap(Material m) {
		ConfigurationSection caps = si.getConfig().getConfigurationSection("combat.material_caps");
		if (caps == null) {
			return Integer.MAX_VALUE;
		}
		// "IRON_SWORD" -> "iron"; names without "_" (BOW, MACE...) use the whole name ("bow").
		String prefix = m.name().contains("_") ? m.name().substring(0, m.name().indexOf('_')).toLowerCase(Locale.ROOT) : m.name().toLowerCase(Locale.ROOT);
		if (m == Material.TURTLE_HELMET) {
			prefix = "iron";
		}
		if (caps.contains(prefix)) {
			return Math.max(1, caps.getInt(prefix));
		}
		// Defaults for materials missing from an older config.yml.
		return switch (prefix) {
			case "bow", "crossbow" -> 30;
			case "copper" -> 10;
			case "trident", "mace" -> 60;
			default -> Integer.MAX_VALUE;
		};
	}

	/** @return The highest level this item can reach: its material's cap x its rarity's cap multiplier. */
	public int cap(ItemStack item) {
		int base = cap(item.getType());
		return base == Integer.MAX_VALUE ? base : Math.max(1, (int) Math.round(base * getRarity(item).capMult));
	}

	// -- Rarity -------------------------------------

	/** @return The item's rarity; Common for gear without one. */
	public Rarity getRarity(ItemStack item) {
		String name = item != null && item.hasItemMeta() ? item.getItemMeta().getPersistentDataContainer().get(rarityKey, PersistentDataType.STRING) : null;
		Rarity r = Rarity.parse(name);
		return r == null ? Rarity.COMMON : r;
	}

	/** @return true if the item has a stored rarity. */
	public boolean hasRarity(ItemStack item) {
		return item != null && item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(rarityKey, PersistentDataType.STRING);
	}

	/**
	 * Sets the item's rarity, re-rolls its bonus stats to match, lowers its level if the new cap is lower, and
	 * rewrites its lore.
	 * @return false if the item isn't gear.
	 */
	public boolean setRarity(ItemStack item, Rarity rarity) {
		if (!isGear(item) || rarity == null) {
			return false;
		}
		ItemMeta meta = item.getItemMeta();
		if (meta == null) {
			return false;
		}
		meta.getPersistentDataContainer().set(rarityKey, PersistentDataType.STRING, rarity.name());
		meta.getPersistentDataContainer().set(rollKey, PersistentDataType.STRING, roll(kindOf(item.getType()), rarity));
		item.setItemMeta(meta);
		setLevel(item, getLevel(item));
		return true;
	}

	/** Rolls a rarity for an item that has none yet (luck: see {@link Rarity#pick}). */
	public void rollRarity(ItemStack item, double luck) {
		if (isGear(item) && !hasRarity(item)) {
			setRarity(item, Rarity.pick(luck, random.nextDouble()));
		}
	}

	/**
	 * @return true for a lore line this class wrote: the level line, a stat line, a Signolegis enchant line or a set
	 * line. Judged by the visible text, because the server rewrites invisible colour-code markers in lore
	 * (which made old lines stick around and pile up).
	 */
	private static boolean isOwnLine(String line) {
		if (line.startsWith(LORE_PREFIX)) {
			return true;
		}
		String t = ChatColor.stripColor(line).trim();
		for (Stat st : Stat.values()) {
			if (t.matches("\\+[0-9.,]+%? " + java.util.regex.Pattern.quote(st.label()))) {
				return true;
			}
		}
		for (CustomEnchant ce : CustomEnchant.values()) {
			if (t.matches(java.util.regex.Pattern.quote(ce.label) + " (I|II|III|IV|V)")) {
				return true;
			}
		}
		return t.equals("Cursed (-5% stats)") || t.endsWith(" set (wear 2 or 4)") || t.startsWith("(2) +") || t.startsWith("(4) +");
	}

	// -- Curse ----------------------------------------

	/** A cursed item has its stats cut by 5% (a failed enchant can curse it; an Enchantress lifts it). */
	public boolean isCursed(ItemStack item) {
		return item != null && item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(curseKey, PersistentDataType.BYTE);
	}

	public void setCursed(ItemStack item, boolean cursed) {
		if (!isGear(item)) {
			return;
		}
		ItemMeta meta = item.getItemMeta();
		if (cursed) {
			meta.getPersistentDataContainer().set(curseKey, PersistentDataType.BYTE, (byte) 1);
		} else {
			meta.getPersistentDataContainer().remove(curseKey);
		}
		item.setItemMeta(meta);
		updateLore(item);
	}

	// -- Sets and Signolegis enchants ---------------

	/** @return The item's armour set, or null. */
	public GearSet getSet(ItemStack item) {
		String name = item != null && item.hasItemMeta() ? item.getItemMeta().getPersistentDataContainer().get(setKey, PersistentDataType.STRING) : null;
		return name == null ? null : GearSet.parse(name);
	}

	/** Sets (or with null, removes) the item's armour set. @return false if it isn't armour. */
	public boolean setSet(ItemStack item, GearSet set) {
		Kind k = item == null ? null : kindOf(item.getType());
		if (k == null || k.hand) {
			return false;
		}
		ItemMeta meta = item.getItemMeta();
		if (set == null) {
			meta.getPersistentDataContainer().remove(setKey);
		} else {
			meta.getPersistentDataContainer().set(setKey, PersistentDataType.STRING, set.name());
		}
		item.setItemMeta(meta);
		updateLore(item);
		return true;
	}

	/** Odds for the random enchants on quest gear (config gear_random_enchants, DRAFT). */
	public record EnchantOdds(int startLevel, int fullLevel, int max, double chance, int level2From, int level3From) {

		/**
		 * @return Which enchants an item of this kind gets for a quest of this level, with their levels. Nothing at or
		 *         below startLevel; each of the max tries succeeds more often the nearer the quest is to fullLevel.
		 *         The Enchantress-only ones are never picked.
		 */
		Map<CustomEnchant, Integer> roll(Kind kind, int questLevel, Random random) {
			Map<CustomEnchant, Integer> out = new LinkedHashMap<>();
			if (kind == null || questLevel <= startLevel) {
				return out;
			}
			double strength = Math.min(1, (questLevel - startLevel) / (double) Math.max(1, fullLevel - startLevel));
			List<CustomEnchant> fitting = new ArrayList<>();
			for (CustomEnchant e : CustomEnchant.values()) {
				if (!e.exclusive && e.fits(kind)) {
					fitting.add(e);
				}
			}
			int top = questLevel >= level3From ? 3 : questLevel >= level2From ? 2 : 1;
			for (int i = 0; i < max && !fitting.isEmpty(); i++) {
				if (random.nextDouble() < chance * strength) {
					CustomEnchant e = fitting.remove(random.nextInt(fitting.size()));
					// The lower of two rolls, so the top level stays uncommon.
					out.put(e, Math.min(e.maxLevel, 1 + Math.min(random.nextInt(top), random.nextInt(top))));
				}
			}
			return out;
		}
	}

	/** Rolls random Signolegis enchants onto quest gear (see EnchantOdds). */
	public void addRandomEnchants(ItemStack item, int questLevel, Random random) {
		if (!isGear(item)) {
			return;
		}
		var c = si.getConfig();
		EnchantOdds odds = new EnchantOdds(c.getInt("gear_random_enchants.start_level"), c.getInt("gear_random_enchants.full_level"),
				c.getInt("gear_random_enchants.max_enchants"), c.getDouble("gear_random_enchants.chance"),
				c.getInt("gear_random_enchants.level_2_from"), c.getInt("gear_random_enchants.level_3_from"));
		odds.roll(kindOf(item.getType()), questLevel, random).forEach((e, level) -> setCustom(item, e, level));
	}

	/** @return The item's level of a Signolegis enchant (0 if none). */
	public int getCustom(ItemStack item, CustomEnchant e) {
		String raw = item != null && item.hasItemMeta() ? item.getItemMeta().getPersistentDataContainer().get(enchKey, PersistentDataType.STRING) : null;
		if (raw != null) {
			for (String part : raw.split(";")) {
				if (part.startsWith(e.key() + "=")) {
					try {
						return Integer.parseInt(part.substring(e.key().length() + 1));
					} catch (NumberFormatException ignored) {
						return 0;
					}
				}
			}
		}
		return 0;
	}

	/** Sets a Signolegis enchant's level (0 removes it) and rewrites the lore. @return false if it can't go on this item. */
	public boolean setCustom(ItemStack item, CustomEnchant e, int level) {
		if (!isGear(item) || !e.fits(kindOf(item.getType()))) {
			return false;
		}
		StringBuilder sb = new StringBuilder();
		for (CustomEnchant c : CustomEnchant.values()) {
			int l = c == e ? Math.min(level, e.maxLevel) : getCustom(item, c);
			if (l > 0) {
				sb.append(sb.length() > 0 ? ";" : "").append(c.key()).append('=').append(l);
			}
		}
		ItemMeta meta = item.getItemMeta();
		if (sb.length() == 0) {
			meta.getPersistentDataContainer().remove(enchKey);
		} else {
			meta.getPersistentDataContainer().set(enchKey, PersistentDataType.STRING, sb.toString());
		}
		item.setItemMeta(meta);
		updateLore(item);
		return true;
	}

	// -- Level --------------------------------------

	/** @return The item's gear level: its stored level, 1 for gear without one, 0 for anything else. */
	public int getLevel(ItemStack item) {
		if (!isGear(item)) {
			return 0;
		}
		Integer level = item.hasItemMeta() ? item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.INTEGER) : null;
		return level == null ? 1 : level;
	}

	/** @return true if the item has a stored level (it was set up: crafted, rewarded, picked up...). */
	public boolean isSetUp(ItemStack item) {
		return item != null && item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.INTEGER);
	}

	/**
	 * Sets the item's gear level (capped by its material), rolls its stats if it has none yet, and rewrites its lore.
	 * @return The level actually set, or 0 if the item isn't gear.
	 */
	public int setLevel(ItemStack item, int level) {
		if (!isGear(item)) {
			return 0;
		}
		ItemMeta meta = item.getItemMeta();
		if (meta == null) {
			return 0;
		}
		int set = Math.max(1, Math.min(level, cap(item)));
		meta.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, set);
		if (!meta.getPersistentDataContainer().has(rollKey, PersistentDataType.STRING)) {
			meta.getPersistentDataContainer().set(rollKey, PersistentDataType.STRING, roll(kindOf(item.getType()), getRarity(item)));
		}
		item.setItemMeta(meta);
		updateLore(item);
		return set;
	}

	/** @return A random weapon or armour piece that can actually reach this level, with rarity and enchants rolled. */
	public ItemStack loot(int level, double luck, Random random) {
		String tier = level <= cap(Material.IRON_SWORD) ? "IRON" : level <= cap(Material.DIAMOND_SWORD) ? "DIAMOND" : "NETHERITE";
		String[] kinds = { "SWORD", "HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS" };
		int pick = random.nextInt(kinds.length + (tier.equals("IRON") ? 1 : 0));
		ItemStack item = new ItemStack(pick == kinds.length ? Material.BOW : Material.valueOf(tier + "_" + kinds[pick]));
		rollRarity(item, luck); // before the level: rarity changes how high the level can go
		setLevel(item, level);
		addRandomEnchants(item, level, random);
		updateLore(item);
		return item;
	}

	/** Gives gear that was never set up level 1 and its rolls (crafting, pickup). @return true if it changed. */
	public boolean setUp(ItemStack item) {
		if (!isGear(item) || isSetUp(item)) {
			return false;
		}
		rollRarity(item, 0);
		return setLevel(item, 1) > 0;
	}

	/** Removes the level, rolls and stat lore (the item goes back to a plain level 1 item). */
	public void clear(ItemStack item) {
		if (item == null || !item.hasItemMeta()) {
			return;
		}
		ItemMeta meta = item.getItemMeta();
		meta.getPersistentDataContainer().remove(key);
		meta.getPersistentDataContainer().remove(rollKey);
		meta.getPersistentDataContainer().remove(rarityKey);
		meta.getPersistentDataContainer().remove(setKey);
		meta.getPersistentDataContainer().remove(enchKey);
		meta.getPersistentDataContainer().remove(curseKey);
		List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
		if (meta.getPersistentDataContainer().has(warningKey, PersistentDataType.BYTE)) {
			lore = withWarning(lore, List.of());
			meta.getPersistentDataContainer().remove(warningKey);
		}
		lore.removeIf(line -> isOwnLine(line));
		meta.setLore(lore.isEmpty() ? null : lore);
		item.setItemMeta(meta);
	}

	/** @return How well this item works for a player of that level, 0-1. */
	public double effectiveness(ItemStack item, int playerLevel) {
		int level = getLevel(item);
		return level <= 0 ? 1.0 : progression.gearEffectiveness(level, playerLevel);
	}

	// -- Stats --------------------------------------

	/** The stats of a level 1 item of this kind (before quality). */
	private static StatBlock base(Kind k) {
		StatBlock b = new StatBlock();
		switch (k) {
			case SWORD -> b.set(Stat.ATTACK, 6).set(Stat.CRIT_CHANCE, 0.03);
			case AXE -> b.set(Stat.ATTACK, 8);
			case MACE -> b.set(Stat.ATTACK, 7);
			case TRIDENT, SPEAR -> b.set(Stat.ATTACK, 7);
			case BOW -> b.set(Stat.ATTACK, 6);
			case CROSSBOW -> b.set(Stat.ATTACK, 7).set(Stat.CRIT_CHANCE, 0.02);
			case TOOL -> b.set(Stat.ATTACK, 2);
			case HELMET -> b.set(Stat.DEFENSE, 3);
			case CHESTPLATE -> b.set(Stat.DEFENSE, 6);
			case LEGGINGS -> b.set(Stat.DEFENSE, 5);
			case BOOTS -> b.set(Stat.DEFENSE, 3);
		}
		return b;
	}

	/** Random parts of an item, rolled once: "quality=1.03;crit_chance=0.04;speed=0.03" (quality 0.9-1.15 and the rarity's bonus stats). */
	private String roll(Kind k, Rarity rarity) {
		StringBuilder sb = new StringBuilder(String.format(Locale.ROOT, "quality=%.3f", 0.9 + random.nextDouble() * 0.25));
		List<Stat> pool = new ArrayList<>(List.of(Stat.CRIT_CHANCE, Stat.CRIT_DAMAGE));
		pool.add(k.hand ? Stat.LIFESTEAL : Stat.DODGE);
		if (!k.hand) {
			pool.add(Stat.SPEED);
			pool.add(Stat.HEALTH);
		}
		for (int n = 0; n < rarity.bonus && !pool.isEmpty(); n++) {
			Stat bonus = pool.remove(random.nextInt(pool.size()));
			double amount = switch (bonus) {
				case CRIT_CHANCE -> k.hand ? 0.02 + random.nextDouble() * 0.04 : 0.01 + random.nextDouble() * 0.02;
				case CRIT_DAMAGE -> k.hand ? 0.10 + random.nextDouble() * 0.20 : 0.05 + random.nextDouble() * 0.10;
				case SPEED -> 0.02 + random.nextDouble() * 0.04;
				case LIFESTEAL, DODGE -> 0.01 + random.nextDouble() * 0.02;
				default -> 4 + random.nextDouble() * 6;
			};
			sb.append(String.format(Locale.ROOT, ";%s=%.3f", bonus.name().toLowerCase(Locale.ROOT), amount));
		}
		return sb.toString();
	}

	private String rawRoll(ItemStack item) {
		return item.hasItemMeta() ? item.getItemMeta().getPersistentDataContainer().get(rollKey, PersistentDataType.STRING) : null;
	}

	/** @return The item's quality (0.9-1.15), 1 for items without rolls. */
	private double quality(ItemStack item) {
		String raw = rawRoll(item);
		if (raw != null) {
			for (String part : raw.split(";")) {
				if (part.startsWith("quality=")) {
					try {
						return Double.parseDouble(part.substring(8));
					} catch (NumberFormatException ignored) {
						// fall through
					}
				}
			}
		}
		return 1.0;
	}

	/**
	 * @return The item's stats at full effectiveness: base x level growth x quality, its bonus roll, and its
	 * enchantments turned into stats. Empty for non-gear.
	 */
	public StatBlock stats(ItemStack item) {
		StatBlock out = new StatBlock();
		Kind k = item == null ? null : kindOf(item.getType());
		if (k == null) {
			return out;
		}
		double growth = 1 + si.getConfig().getDouble("combat.gear_growth", 0.10) * (getLevel(item) - 1);
		out.add(base(k), growth * quality(item) * getRarity(item).statMult);
		out.add(StatBlock.parse(rawRoll(item)), 1);
		for (CustomEnchant ce : CustomEnchant.values()) {
			int cl = getCustom(item, ce);
			if (cl > 0) {
				out.add(ce.stat, ce.perLevel * cl);
			}
		}
		if (isCursed(item)) {
			out.asMap().replaceAll((st, v) -> v * 0.95);
		}
		// Enchantments as stats.
		Map<Enchantment, Integer> ench = item.getEnchantments();
		ench.forEach((e, lvl) -> {
			String name = e.getKey().getKey();
			switch (name) {
				case "sharpness" -> out.set(Stat.ATTACK, out.get(Stat.ATTACK) * (1 + 0.06 * lvl));
				case "power" -> out.set(Stat.ATTACK, out.get(Stat.ATTACK) * (1 + 0.08 * lvl));
				case "impaling", "density", "breach", "piercing", "quick_charge" ->
						out.set(Stat.ATTACK, out.get(Stat.ATTACK) * (1 + 0.04 * lvl));
				case "sweeping_edge" -> out.add(Stat.CRIT_DAMAGE, 0.05 * lvl);
				case "protection" -> out.set(Stat.DEFENSE, out.get(Stat.DEFENSE) * (1 + 0.08 * lvl));
				case "fire_protection", "blast_protection", "projectile_protection", "feather_falling" ->
						out.set(Stat.DEFENSE, out.get(Stat.DEFENSE) * (1 + 0.04 * lvl));
				case "soul_speed", "swift_sneak", "depth_strider" -> out.add(Stat.SPEED, 0.02 * lvl);
				default -> { }
			}
		});
		return out;
	}

	/** @return Extra damage multiplier from Smite / Bane of Arthropods against this kind of target. */
	public static double slayerBonus(ItemStack weapon, boolean undead, boolean arthropod) {
		if (weapon == null) {
			return 1;
		}
		double b = 1;
		for (Map.Entry<Enchantment, Integer> e : weapon.getEnchantments().entrySet()) {
			String name = e.getKey().getKey().getKey();
			if (undead && name.equals("smite") || arthropod && name.equals("bane_of_arthropods")) {
				b += 0.12 * e.getValue();
			}
		}
		return b;
	}

	// -- Lore ---------------------------------------

	/** Rewrites the "Level N" and stat lines (at the top of the lore). */
	public void updateLore(ItemStack item) {
		if (!isGear(item)) {
			return;
		}
		ItemMeta meta = item.getItemMeta();
		if (meta == null) {
			return;
		}
		List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
		lore.removeIf(line -> isOwnLine(line));
		List<String> top = new ArrayList<>();
		int level = getLevel(item);
		int cap = cap(item);
		top.add(LORE_PREFIX + level + (cap == Integer.MAX_VALUE ? "" : ChatColor.DARK_GRAY + " / " + cap) + ChatColor.DARK_GRAY + " \u00b7 " + getRarity(item).display());
		for (Map.Entry<Stat, Double> e : stats(item).asMap().entrySet()) {
			if (e.getValue() != 0) {
				top.add(STAT_PREFIX + ChatColor.GRAY + "+" + e.getKey().format(e.getValue()) + " " + e.getKey().color() + e.getKey().label());
			}
		}
		for (CustomEnchant ce : CustomEnchant.values()) {
			int cl = getCustom(item, ce);
			if (cl > 0) {
				top.add(ENCH_PREFIX + ce.display(cl));
			}
		}
		if (isCursed(item)) {
			top.add(ChatColor.DARK_RED + "Cursed (-5% stats)");
		}
		GearSet set = getSet(item);
		if (set != null) {
			top.add(SET_PREFIX + set.color + set.label + " set " + ChatColor.DARK_GRAY + "(wear 2 or 4)");
			top.add(SET_PREFIX + ChatColor.GRAY + " (2) " + GearSet.describe(set.two));
			top.add(SET_PREFIX + ChatColor.GRAY + " (4) " + GearSet.describe(set.four));
		}
		top.addAll(lore);
		meta.setLore(top);
		item.setItemMeta(meta);
	}

	// -- Over-level warning -------------------------

	/** @return The warning lines for gear above the player's level, or none if it works fully. */
	static List<String> warningLines(int gearLevel, int playerLevel, double effectiveness) {
		if (gearLevel <= playerLevel || effectiveness >= 1) {
			return List.of();
		}
		// Rounded down, so weakened gear never reads as 100%.
		int percent = (int) Math.floor(effectiveness * 100 + 1e-6);
		return List.of(WARNING_PREFIX + gearLevel + " gear: you're level " + playerLevel,
				PENALTY_PREFIX + percent + "% (\u2212" + (100 - percent) + "%)");
	}

	/** @return The lore with any old warning lines replaced by these, at the end. */
	static List<String> withWarning(List<String> lore, List<String> warning) {
		List<String> out = new ArrayList<>(lore);
		out.removeIf(line -> line.startsWith(WARNING_PREFIX) || line.startsWith(PENALTY_PREFIX));
		out.addAll(warning);
		return out;
	}

	/**
	 * Adds, updates or removes the item's warning lines for a holder of this level. Other lore is left alone.
	 * @return true if the item changed.
	 */
	public boolean updateWarning(ItemStack item, int playerLevel) {
		if (!isGear(item) || !item.hasItemMeta()) {
			return false;
		}
		ItemMeta meta = item.getItemMeta();
		boolean flagged = meta.getPersistentDataContainer().has(warningKey, PersistentDataType.BYTE);
		List<String> warning = warningLines(getLevel(item), playerLevel, effectiveness(item, playerLevel));
		if (!flagged && warning.isEmpty()) {
			return false;
		}
		List<String> old = meta.hasLore() ? meta.getLore() : List.of();
		List<String> lore = withWarning(old, warning);
		if (lore.equals(old) && flagged == !warning.isEmpty()) {
			return false;
		}
		if (warning.isEmpty()) {
			meta.getPersistentDataContainer().remove(warningKey);
		} else {
			meta.getPersistentDataContainer().set(warningKey, PersistentDataType.BYTE, (byte) 1);
		}
		meta.setLore(lore.isEmpty() ? null : lore);
		item.setItemMeta(meta);
		return true;
	}
}
