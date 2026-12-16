package io.github.willywonka125.SignolegisRPG.skills;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import io.github.willywonka125.SignolegisRPG.Signolegis;

/**
 * The gathering skills: Mining, Woodcutting, Herbalism, Excavation and Fishing. XP comes from the activity;
 * blocks a player placed give no XP (remembered until the server restarts). Passives are rolled on each
 * break; the rare passives unlock at skills.unlock_rare.
 */
public class GatheringSkills implements Listener {

	private final Signolegis si;
	private final Skills skills;
	private Abilities abilities;
	/** Blocks players placed (ores, logs, dirt, crops...), so they can't be farmed for XP. */
	private final Set<String> placed = new HashSet<>();
	/** Players whose block breaks are being done by an ability: these give XP only. */
	private final Set<UUID> chaining = new HashSet<>();
	/** Placed blocks that were just broken: their drops get no skill bonus (set in onBreak, read in onDrops). */
	private final Set<String> noBonus = new HashSet<>();

	/** When each spot last gave planting XP (remembered until the server restarts). */
	private final Map<String, Long> plantedAt = new HashMap<>();

	public GatheringSkills(Signolegis instance, Skills skills) {
		si = instance;
		this.skills = skills;
	}

	public void setAbilities(Abilities abilities) {
		this.abilities = abilities;
	}

	private boolean active(Player p, Skill s) {
		return abilities != null && abilities.isActive(p, s);
	}

	// -- Helpers ------------------------------------

	private static String key(Block b) {
		return b.getWorld().getUID() + ":" + b.getX() + "," + b.getY() + "," + b.getZ();
	}

	private static boolean isOre(Material m) {
		return m.name().endsWith("_ORE") || m == Material.ANCIENT_DEBRIS;
	}

	private static int miningXp(Material m) {
		String n = m.name();
		if (m == Material.ANCIENT_DEBRIS) return 60;
		if (n.endsWith("_ORE")) {
			if (n.contains("DIAMOND") || n.contains("EMERALD")) return 40;
			if (n.contains("GOLD")) return 20;
			if (n.contains("LAPIS")) return 14;
			if (n.contains("IRON")) return 12;
			if (n.contains("REDSTONE") || n.contains("QUARTZ")) return 10;
			if (n.contains("COPPER")) return 8;
			if (n.contains("COAL")) return 6;
			return 10;
		}
		return Tag.BASE_STONE_OVERWORLD.isTagged(m) || Tag.BASE_STONE_NETHER.isTagged(m) ? 1 : 0;
	}

	private static int excavationXp(Material m) {
		if (!Tag.MINEABLE_SHOVEL.isTagged(m)) return 0;
		// Not natural ground: made by snow golems, shovels, hoes or landed falling blocks (those are marked as placed too).
		if (m == Material.SNOW || m == Material.SNOW_BLOCK || m == Material.POWDER_SNOW || m == Material.DIRT_PATH || m == Material.FARMLAND) return 0;
		return m == Material.CLAY || m == Material.GRAVEL || m == Material.SOUL_SAND || m == Material.SOUL_SOIL ? 2 : 1;
	}

	private static boolean isCropBlock(Material m) {
		return Tag.CROPS.isTagged(m) || m == Material.NETHER_WART || m == Material.COCOA || m == Material.SWEET_BERRY_BUSH;
	}

	private static boolean isFullyGrown(BlockData data) {
		return data instanceof Ageable a && a.getAge() >= a.getMaximumAge();
	}

	private static boolean isReplantable(Material m) {
		return Tag.CROPS.isTagged(m) || m == Material.NETHER_WART;
	}

	/** Breaks a block for a player as if they did it (so protection plugins can stop it). */
	private boolean breakBlock(Player p, Block b, ItemStack tool) {
		BlockBreakEvent ev = new BlockBreakEvent(b, p);
		chaining.add(p.getUniqueId());
		try {
			Bukkit.getPluginManager().callEvent(ev);
			if (ev.isCancelled()) {
				return false;
			}
			b.breakNaturally(tool);
			return true;
		} finally {
			chaining.remove(p.getUniqueId());
		}
	}

	/** @return Blocks connected to start (including diagonals) of the given kind, up to max (start first). */
	private List<Block> connected(Block start, java.util.function.Predicate<Material> kind, int max, boolean requireLeaves) {
		return connected(start, kind, max, requireLeaves, null);
	}

	private List<Block> connected(Block start, java.util.function.Predicate<Material> kind, int max, boolean requireLeaves,
			java.util.function.Predicate<Block> also) {
		List<Block> found = new ArrayList<>();
		Set<String> seen = new HashSet<>();
		ArrayDeque<Block> queue = new ArrayDeque<>();
		queue.add(start);
		seen.add(key(start));
		boolean leaves = !requireLeaves;
		while (!queue.isEmpty() && found.size() < max) {
			Block b = queue.poll();
			found.add(b);
			for (int dx = -1; dx <= 1; dx++) {
				for (int dy = -1; dy <= 1; dy++) {
					for (int dz = -1; dz <= 1; dz++) {
						if (dx == 0 && dy == 0 && dz == 0) {
							continue;
						}
						Block n = b.getRelative(dx, dy, dz);
						if (!leaves && Tag.LEAVES.isTagged(n.getType())) {
							leaves = true;
						}
						if (kind.test(n.getType()) && !placed.contains(key(n)) && (also == null || also.test(n)) && seen.add(key(n))) {
							queue.add(n);
						}
					}
				}
			}
		}
		return leaves ? found : new ArrayList<>();
	}

	private void burst(Location loc, Particle particle, int count) {
		loc.getWorld().spawnParticle(particle, loc.clone().add(0.5, 0.5, 0.5), count, 0.4, 0.4, 0.4, 0.05);
	}

	// -- Tracking placed blocks ---------------------

	/** @return Whether a player put this block here (since the server started). */
	public boolean isPlaced(Block b) {
		return placed.contains(key(b));
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onPlace(BlockPlaceEvent e) {
		Material m = e.getBlockPlaced().getType();
		if (miningXp(m) > 0 || excavationXp(m) > 0 || Tag.LOGS.isTagged(m) || m == Material.MELON || m == Material.PUMPKIN
				|| Tag.FLOWERS.isTagged(m)) {
			if (placed.size() > 200_000) {
				placed.clear();
			}
			placed.add(key(e.getBlockPlaced()));
		}
	}

	// A placed block stays placed when a piston moves it.
	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onPistonExtend(org.bukkit.event.block.BlockPistonExtendEvent e) {
		moved(e.getBlocks(), e.getDirection());
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onPistonRetract(org.bukkit.event.block.BlockPistonRetractEvent e) {
		moved(e.getBlocks(), e.getDirection());
	}

	private void moved(java.util.List<Block> blocks, org.bukkit.block.BlockFace direction) {
		java.util.List<Block> mine = blocks.stream().filter(this::isPlaced).toList();
		mine.forEach(b -> placed.remove(key(b)));
		mine.forEach(b -> placed.add(key(b.getRelative(direction))));
	}

	/**
	 * Planting a crop gives a little Herbalism XP. The same spot pays again only after a cooldown, so planting,
	 * breaking and planting again earns nothing.
	 */
	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onPlant(BlockPlaceEvent e) {
		Player p = e.getPlayer();
		if (p.getGameMode() == GameMode.CREATIVE || !isCropBlock(e.getBlockPlaced().getType())) {
			return;
		}
		long xp = si.getConfig().getLong("skills.planting.xp", 1);
		if (xp <= 0) {
			return;
		}
		long now = System.currentTimeMillis();
		long wait = si.getConfig().getLong("skills.planting.cooldown_minutes", 15) * 60_000L;
		String spot = key(e.getBlockPlaced());
		Long last = plantedAt.get(spot);
		if (last != null && now - last < wait) {
			return;
		}
		if (plantedAt.size() > 100_000) {
			plantedAt.values().removeIf(t -> now - t >= wait);
		}
		plantedAt.put(spot, now);
		skills.addXp(p, Skill.HERBALISM, xp);
	}

	/** A falling block (sand, gravel...) that lands is no longer natural ground: no XP or treasure from it. */
	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onLand(org.bukkit.event.entity.EntityChangeBlockEvent e) {
		if (e.getEntity() instanceof org.bukkit.entity.FallingBlock && !e.getTo().isAir() && excavationXp(e.getTo()) > 0) {
			if (placed.size() > 200_000) {
				placed.clear();
			}
			placed.add(key(e.getBlock()));
		}
	}

	// -- Breaking blocks ----------------------------

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onBreak(BlockBreakEvent e) {
		Player p = e.getPlayer();
		if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) {
			return;
		}
		Block b = e.getBlock();
		Material m = b.getType();
		ItemStack tool = p.getInventory().getItemInMainHand();
		Material t = Tools.type(tool);
		boolean chain = chaining.contains(p.getUniqueId());
		boolean wasPlaced = placed.remove(key(b));
		if (wasPlaced) {
			if (noBonus.size() > 1000) {
				noBonus.clear();
			}
			noBonus.add(key(b));
		}

		if (Tools.isPickaxe(t)) {
			int xp = miningXp(m);
			if (xp > 0 && !wasPlaced) {
				skills.addXp(p, Skill.MINING, xp);
				if (!chain && isOre(m) && skills.rareUnlocked(p, Skill.MINING) && skills.roll(skills.perk(p, Skill.MINING, "vein_miner", 0.08))) {
					veinMiner(p, b, m, tool);
				}
			}
		} else if (Tools.isShovel(t)) {
			int xp = excavationXp(m);
			if (xp > 0 && !wasPlaced) {
				skills.addXp(p, Skill.EXCAVATION, xp);
				if (!chain) {
					buriedTreasure(p, b);
				}
			}
		} else if (Tools.isAxe(t)) {
			if (Tag.LOGS.isTagged(m)) {
				if (!wasPlaced) {
					skills.addXp(p, Skill.WOODCUTTING, 3);
					if (!chain) {
						boolean fell = active(p, Skill.WOODCUTTING)
								|| (skills.rareUnlocked(p, Skill.WOODCUTTING) && skills.roll(skills.perk(p, Skill.WOODCUTTING, "tree_feller", 0.08)));
						if (fell) {
							fellTree(p, b, tool);
						}
						replantSapling(p, b, m);
					}
				}
			} else if (Tag.LEAVES.isTagged(m) && !chain) {
				saplingSense(p, b, m);
			}
		}

		// Herbalism: by hand or with any tool.
		if (!chain || isCropBlock(m)) {
			herbalismBreak(p, b, m, wasPlaced, chain);
		}
	}

	/** @return true if the block touches something built (planks, stairs, doors, glass...): not part of a natural tree. */
	private static boolean touchesBuilding(Block b) {
		for (BlockFace f : new BlockFace[] { BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST }) {
			String n = b.getRelative(f).getType().name();
			if (n.contains("PLANKS") || n.contains("STAIRS") || n.contains("SLAB") || n.contains("FENCE") || n.contains("DOOR")
					|| n.contains("BRICK") || n.contains("GLASS") || n.contains("_WALL") || n.contains("STRIPPED_") || n.contains("SIGN")
					|| n.contains("BOOKSHELF") || n.contains("LANTERN") || n.contains("TORCH") || n.contains("CHEST") || n.contains("BARREL")
					|| n.contains("WOOL") || n.contains("CARPET") || n.contains("_BED") || n.contains("LADDER") || n.contains("SCAFFOLD")) {
				return true;
			}
		}
		return false;
	}

	/** @return The wood a log belongs to: "OAK" for OAK_LOG and OAK_WOOD. */
	private static String woodOf(Material m) {
		return m.name().replace("_LOG", "").replace("_WOOD", "").replace("_STEM", "").replace("_HYPHAE", "");
	}

	/** Wears the tool by one per block broken (Unbreaking spares some). @return how many more blocks it can take. */
	private int wear(ItemStack tool, int uses) {
		if (!(tool.getItemMeta() instanceof org.bukkit.inventory.meta.Damageable meta) || tool.getType().getMaxDurability() <= 0) {
			return Integer.MAX_VALUE;
		}
		int unbreaking = tool.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.UNBREAKING);
		int cost = 0;
		for (int i = 0; i < uses; i++) {
			if (skills.random().nextInt(unbreaking + 1) == 0) {
				cost++;
			}
		}
		meta.setDamage(Math.min(tool.getType().getMaxDurability() - 1, meta.getDamage() + cost));
		tool.setItemMeta(meta);
		return tool.getType().getMaxDurability() - 1 - meta.getDamage();
	}

	private boolean canBreak(ItemStack tool) {
		return !(tool.getItemMeta() instanceof org.bukkit.inventory.meta.Damageable meta) || tool.getType().getMaxDurability() <= 0
				|| tool.getType().getMaxDurability() - 1 - meta.getDamage() > 0;
	}

	private void veinMiner(Player p, Block start, Material kind, ItemStack tool) {
		int cap = 5 + skills.getLevel(p, Skill.MINING) / 8;
		List<Block> vein = connected(start, k -> k == kind, cap + 1, false);
		int broken = 0;
		for (Block b : vein) {
			if (b.equals(start)) {
				continue;
			}
			if (!canBreak(tool)) {
				break; // the pickaxe is nearly gone
			}
			if (b.getType() == kind && breakBlock(p, b, tool)) {
				broken++;
				wear(tool, 1);
			}
		}
		if (broken > 0) {
			Skills.actionBar(p, Skill.MINING.color() + "Vein Miner! " + ChatColor.GRAY + "+" + broken + " blocks");
		}
	}

	private void fellTree(Player p, Block start, ItemStack tool) {
		if (touchesBuilding(start)) {
			return; // a log of a building, not a tree
		}
		int cap = 40 + skills.getLevel(p, Skill.WOODCUTTING) * 2;
		String wood = woodOf(start.getType());
		List<Block> tree = connected(start, m -> Tag.LOGS.isTagged(m) && woodOf(m).equals(wood), cap + 1, true, b -> !touchesBuilding(b));
		int felled = 0;
		for (Block b : tree) {
			if (b.equals(start)) {
				continue;
			}
			if (!canBreak(tool)) {
				break; // the axe is nearly gone
			}
			if (Tag.LOGS.isTagged(b.getType()) && breakBlock(p, b, tool)) {
				felled++;
				wear(tool, 1);
			}
		}
		if (felled > 0) {
			Skills.actionBar(p, Skill.WOODCUTTING.color() + "Tree Feller! " + ChatColor.GRAY + felled + " more logs");
		}
	}

	private void replantSapling(Player p, Block log, Material logType) {
		if (!Tag.DIRT.isTagged(log.getRelative(BlockFace.DOWN).getType())) {
			return;
		}
		if (!skills.roll(skills.perk(p, Skill.WOODCUTTING, "replant", 0.5))) {
			return;
		}
		Material sapling = saplingFor(logType);
		if (sapling == null) {
			return;
		}
		Bukkit.getScheduler().runTask(si, () -> {
			if (log.getType().isAir()) {
				log.setType(sapling);
			}
		});
	}

	private static Material saplingFor(Material log) {
		String n = log.name().replace("STRIPPED_", "").replace("_LOG", "").replace("_WOOD", "");
		if (n.equals("MANGROVE")) {
			return Material.MANGROVE_PROPAGULE;
		}
		Material m = Material.matchMaterial(n + "_SAPLING");
		return m != null && Tag.SAPLINGS.isTagged(m) ? m : null;
	}

	private void saplingSense(Player p, Block leaves, Material leafType) {
		if (!skills.roll(skills.perk(p, Skill.WOODCUTTING, "sapling_sense", 0.12))) {
			return;
		}
		String n = leafType.name().replace("_LEAVES", "");
		Material drop = skills.random().nextInt(5) == 0 && (n.equals("OAK") || n.equals("DARK_OAK")) ? Material.APPLE : null;
		if (drop == null) {
			Material sap = n.equals("MANGROVE") ? Material.MANGROVE_PROPAGULE : Material.matchMaterial(n + "_SAPLING");
			if (sap == null) {
				return;
			}
			drop = sap;
		}
		leaves.getWorld().dropItemNaturally(leaves.getLocation().add(0.5, 0.5, 0.5), new ItemStack(drop));
	}

	private void buriedTreasure(Player p, Block b) {
		double chance = skills.perk(p, Skill.EXCAVATION, "buried_treasure", 0.12) + (active(p, Skill.EXCAVATION) ? 0.12 : 0);
		if (!skills.roll(chance)) {
			return;
		}
		int level = skills.getLevel(p, Skill.EXCAVATION);
		boolean jackpot = skills.rareUnlocked(p, Skill.EXCAVATION) && skills.roll(skills.perk(p, Skill.EXCAVATION, "motherlode", 0.15));
		Location at = b.getLocation().add(0.5, 0.5, 0.5);
		int count = jackpot ? 3 + skills.random().nextInt(3) : 1;
		for (int i = 0; i < count; i++) {
			ItemStack item = digLoot(level, jackpot);
			b.getWorld().dropItemNaturally(at, item);
		}
		burst(b.getLocation(), Particle.HAPPY_VILLAGER, 8);
		Skills.actionBar(p, jackpot ? ChatColor.GOLD + "" + ChatColor.BOLD + "Motherlode!" : ChatColor.GOLD + "You found something buried!");
		skills.addXp(p, Skill.EXCAVATION, jackpot ? 25 : 6);
	}

	/** @return 0 = common, 1 = middle, 2 = rare: from skills.loot.<name>.rare / .mid (chances; they rise a little with level). */
	private int lootTier(String name, int level, boolean boost, double defRare, double defMid) {
		double rare = si.getConfig().getDouble("skills.loot." + name + ".rare", defRare) * (1 + level / 100.0) * (boost ? 2 : 1);
		double mid = si.getConfig().getDouble("skills.loot." + name + ".mid", defMid) * (1 + level / 200.0);
		double r = skills.random().nextDouble();
		return r < rare ? 2 : r < rare + mid ? 1 : 0;
	}

	private ItemStack digLoot(int level, boolean jackpot) {
		int tier = lootTier("excavation", level, jackpot, 0.02, 0.25);
		if (tier == 0) {
			Material[] common = { Material.BONE, Material.CLAY_BALL, Material.FLINT, Material.IRON_NUGGET, Material.GOLD_NUGGET, Material.STICK };
			return new ItemStack(common[skills.random().nextInt(common.length)], 1 + skills.random().nextInt(3));
		}
		if (tier == 1) {
			Material[] mid = { Material.GOLD_INGOT, Material.IRON_INGOT, Material.COPPER_INGOT, Material.LAPIS_LAZULI, Material.AMETHYST_SHARD, Material.EMERALD };
			return new ItemStack(mid[skills.random().nextInt(mid.length)], 1 + skills.random().nextInt(2));
		}
		Material[] rare = { Material.DIAMOND, Material.EMERALD, Material.NAME_TAG, Material.GOLDEN_APPLE, Material.ECHO_SHARD };
		return new ItemStack(rare[skills.random().nextInt(rare.length)]);
	}

	private void herbalismBreak(Player p, Block b, Material m, boolean wasPlaced, boolean chain) {
		boolean crop = isCropBlock(m);
		if (crop && isFullyGrown(b.getBlockData())) {
			skills.addXp(p, Skill.HERBALISM, m == Material.NETHER_WART || m == Material.COCOA ? 4 : 3);
			if (chain) {
				return;
			}
			if (isReplantable(m) && skills.roll(skills.perk(p, Skill.HERBALISM, "green_thumb", 0.95))) {
				replant(b, m);
			}
			if (skills.rareUnlocked(p, Skill.HERBALISM) && skills.roll(skills.perk(p, Skill.HERBALISM, "fertile_touch", 0.10))) {
				fertileTouch(p, b);
			}
		} else if ((m == Material.MELON || m == Material.PUMPKIN) && !wasPlaced) {
			skills.addXp(p, Skill.HERBALISM, 4);
		} else if (m == Material.SUGAR_CANE && !chain) {
			skills.addXp(p, Skill.HERBALISM, 1);
		} else if (Tag.FLOWERS.isTagged(m) && !wasPlaced) {
			skills.addXp(p, Skill.HERBALISM, 1);
		}
	}

	private void replant(Block b, Material m) {
		Bukkit.getScheduler().runTask(si, () -> {
			if (b.getType().isAir() && b.getRelative(BlockFace.DOWN).getType() != Material.AIR) {
				b.setType(m);
				if (b.getBlockData() instanceof Ageable a) {
					a.setAge(0);
					b.setBlockData(a);
				}
			}
		});
	}

	private void fertileTouch(Player p, Block center) {
		int grown = 0;
		for (int dx = -3; dx <= 3; dx++) {
			for (int dz = -3; dz <= 3; dz++) {
				Block n = center.getRelative(dx, 0, dz);
				if (isReplantable(n.getType()) && n.getBlockData() instanceof Ageable a && a.getAge() < a.getMaximumAge()) {
					a.setAge(a.getMaximumAge());
					n.setBlockData(a);
					burst(n.getLocation(), Particle.HAPPY_VILLAGER, 4);
					grown++;
				}
			}
		}
		if (grown > 0) {
			Skills.actionBar(p, Skill.HERBALISM.color() + "Fertile Touch! " + ChatColor.GRAY + grown + " crops ripened");
		}
	}

	/** Harvest Sweep: harvests and replants every ripe crop around the player. @return false if there was none. */
	boolean harvestSweep(Player p) {
		int radius = 2 + skills.getLevel(p, Skill.HERBALISM) / 25;
		ItemStack tool = p.getInventory().getItemInMainHand();
		Block origin = p.getLocation().getBlock();
		int count = 0;
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dy = -1; dy <= 1; dy++) {
				for (int dz = -radius; dz <= radius; dz++) {
					Block b = origin.getRelative(dx, dy, dz);
					Material m = b.getType();
					if (isReplantable(m) && isFullyGrown(b.getBlockData())) {
						if (breakBlock(p, b, tool)) {
							if (b.getType().isAir()) {
								b.setType(m);
								if (b.getBlockData() instanceof Ageable a) {
									a.setAge(0);
									b.setBlockData(a);
								}
							}
							count++;
						}
					}
				}
			}
		}
		if (count == 0) {
			Skills.actionBar(p, ChatColor.GRAY + "No ripe crops nearby.");
			return false;
		}
		return true;
	}

	// -- Extra drops --------------------------------

	@EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
	public void onDrops(BlockDropItemEvent e) {
		Player p = e.getPlayer();
		if (p.getGameMode() == GameMode.CREATIVE || chaining.contains(p.getUniqueId())) {
			return;
		}
		if (noBonus.remove(key(e.getBlock()))) {
			return; // a block a player placed: no bonus drops
		}
		Material m = e.getBlockState().getType();
		ItemStack held = p.getInventory().getItemInMainHand();
		Material t = Tools.type(held);
		if (held.containsEnchantment(org.bukkit.enchantments.Enchantment.SILK_TOUCH)) {
			return; // silk-touched blocks drop themselves: doubling them would be a copy trick
		}
		double chance = 0;
		if (Tools.isPickaxe(t) && isOre(m)) {
			chance = skills.perk(p, Skill.MINING, "lucky_strike", 0.40) + (active(p, Skill.MINING) ? 0.25 : 0);
		} else if (Tools.isAxe(t) && Tag.LOGS.isTagged(m)) {
			chance = skills.perk(p, Skill.WOODCUTTING, "heartwood", 0.35);
		} else if (isCropBlock(m) && isFullyGrown(e.getBlockState().getBlockData())) {
			chance = skills.perk(p, Skill.HERBALISM, "double_harvest", 0.50);
		}
		if (!skills.roll(chance)) {
			return;
		}
		Location at = e.getBlock().getLocation().add(0.5, 0.5, 0.5);
		World w = at.getWorld();
		for (Item item : new ArrayList<>(e.getItems())) {
			w.dropItemNaturally(at, item.getItemStack().clone());
		}
		burst(e.getBlock().getLocation(), Particle.HAPPY_VILLAGER, 5);
	}

	// -- Fishing ------------------------------------

	@EventHandler(priority = EventPriority.HIGH)
	public void onFish(PlayerFishEvent e) {
		Player p = e.getPlayer();
		if (e.getState() == PlayerFishEvent.State.FISHING) {
			var hook = e.getHook();
			if (active(p, Skill.FISHING)) {
				hook.setMinWaitTime(Math.max(5, si.getConfig().getInt("skills.ability.frenzy_min_wait_ticks", 60)));
				hook.setMaxWaitTime(Math.max(10, si.getConfig().getInt("skills.ability.frenzy_max_wait_ticks", 140)));
			} else {
				double factor = 1 - skills.perk(p, Skill.FISHING, "master_angler", 0.5);
				hook.setMinWaitTime(Math.max(5, (int) (hook.getMinWaitTime() * factor)));
				hook.setMaxWaitTime(Math.max(10, (int) (hook.getMaxWaitTime() * factor)));
			}
			return;
		}
		if (e.getState() != PlayerFishEvent.State.CAUGHT_FISH || !(e.getCaught() instanceof Item item)) {
			return;
		}
		int level = skills.getLevel(p, Skill.FISHING);
		double chance = skills.perk(p, Skill.FISHING, "treasure_hunter", 0.25) + (active(p, Skill.FISHING) ? 0.20 : 0);
		boolean treasure = skills.roll(chance);
		if (treasure) {
			item.setItemStack(fishLoot(level));
			Skills.actionBar(p, ChatColor.AQUA + "You reeled in treasure!");
		}
		skills.addXp(p, Skill.FISHING, treasure ? 40 : 12);
		if (skills.rareUnlocked(p, Skill.FISHING) && skills.roll(skills.perk(p, Skill.FISHING, "bountiful_haul", 0.08))) {
			for (int i = 0; i < 2; i++) {
				item.getWorld().dropItemNaturally(item.getLocation(), item.getItemStack().clone());
			}
			Skills.actionBar(p, ChatColor.AQUA + "" + ChatColor.BOLD + "Bountiful Haul!");
		}
	}

	private ItemStack fishLoot(int level) {
		int tier = lootTier("fishing", level, false, 0.02, 0.25);
		if (tier == 0) {
			Material[] low = { Material.NAME_TAG, Material.LEAD, Material.GOLD_NUGGET, Material.INK_SAC, Material.BOWL };
			return new ItemStack(low[skills.random().nextInt(low.length)], 1 + skills.random().nextInt(3));
		}
		if (tier == 1) {
			Material[] mid = { Material.SADDLE, Material.NAUTILUS_SHELL, Material.GOLD_INGOT, Material.EMERALD, Material.PRISMARINE_CRYSTALS };
			return new ItemStack(mid[skills.random().nextInt(mid.length)]);
		}
		Material[] high = { Material.DIAMOND, Material.ENCHANTED_GOLDEN_APPLE, Material.HEART_OF_THE_SEA, Material.TRIDENT };
		return new ItemStack(high[skills.random().nextInt(high.length)]);
	}

	// -- Passive speed (Haste) -----------------------

	/** @return Haste level (0 = Haste I, -1 = none) for a passive at this skill level. */
	private static int passiveHaste(int level) {
		return level >= 80 ? 2 : level >= 50 ? 1 : level >= 20 ? 0 : -1;
	}

	/** Once a second: Hardened Hands / Sharp Spade, and Frenzy / Spade Storm. */
	public void tick() {
		for (Player p : Bukkit.getOnlinePlayers()) {
			Material t = Tools.type(p.getInventory().getItemInMainHand());
			int amp = -1;
			if (Tools.isPickaxe(t)) {
				amp = passiveHaste(skills.getLevel(p, Skill.MINING));
				if (active(p, Skill.MINING)) {
					amp = Math.max(amp, abilities.power(p, Skill.MINING) >= 0.5 ? 4 : 3);
				}
			} else if (Tools.isShovel(t)) {
				amp = passiveHaste(skills.getLevel(p, Skill.EXCAVATION));
				if (active(p, Skill.EXCAVATION)) {
					amp = Math.max(amp, abilities.power(p, Skill.EXCAVATION) >= 0.5 ? 5 : 4);
				}
			}
			if (amp >= 0) {
				p.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 50, amp, true, false, false));
			}
		}
	}
}
