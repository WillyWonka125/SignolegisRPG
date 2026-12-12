package io.github.willywonka125.SignolegisRPG.combat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Wither;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.progression.Progression;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * Mob levels. Every hostile mob gets a level when it spawns (or when an old one loads):
 * <ul>
 * <li>the zone level where it stands, blended smoothly between zones (past the last zone it keeps rising),
 * Nether distance x8, the End a fixed level;</li>
 * <li>+ its kind's offset (a zombie is weaker than a witch, an evoker stronger still);</li>
 * <li>+ a random spread, sometimes a "veteran" a lot higher, + a bit deep underground;</li>
 * <li>0 or 1 modifier ("Sluggish", "Brutal"...), likelier and stronger further out.</li>
 * </ul>
 * Health and damage grow with the level; the name shows "[12] Brutal Husk". Quest bosses and quest mobs get
 * their level from {@link #apply}.
 */
public class MobLevels implements Listener {

	/** Kind offset (levels) and strength (x XP) per mob type; others 0 and 1. */
	private record Kind(int offset, double strength) { }

	private static final Map<EntityType, Kind> KINDS = Map.ofEntries(
			Map.entry(EntityType.SILVERFISH, new Kind(-5, 0.3)),
			Map.entry(EntityType.ENDERMITE, new Kind(-4, 0.4)),
			Map.entry(EntityType.SLIME, new Kind(-3, 0.5)),
			Map.entry(EntityType.ZOMBIE, new Kind(-2, 1.0)),
			Map.entry(EntityType.ZOMBIE_VILLAGER, new Kind(-2, 1.0)),
			Map.entry(EntityType.HUSK, new Kind(-1, 1.1)),
			Map.entry(EntityType.DROWNED, new Kind(-1, 1.1)),
			Map.entry(EntityType.SPIDER, new Kind(-1, 1.0)),
			Map.entry(EntityType.SKELETON, new Kind(0, 1.1)),
			Map.entry(EntityType.MAGMA_CUBE, new Kind(0, 0.7)),
			Map.entry(EntityType.ZOMBIFIED_PIGLIN, new Kind(0, 1.0)),
			Map.entry(EntityType.STRAY, new Kind(1, 1.2)),
			Map.entry(EntityType.BOGGED, new Kind(1, 1.2)),
			Map.entry(EntityType.CAVE_SPIDER, new Kind(1, 1.1)),
			Map.entry(EntityType.CREEPER, new Kind(1, 1.3)),
			Map.entry(EntityType.PHANTOM, new Kind(1, 1.2)),
			Map.entry(EntityType.VEX, new Kind(2, 0.6)),
			Map.entry(EntityType.PILLAGER, new Kind(2, 1.3)),
			Map.entry(EntityType.ENDERMAN, new Kind(3, 1.6)),
			Map.entry(EntityType.BLAZE, new Kind(3, 1.5)),
			Map.entry(EntityType.GHAST, new Kind(3, 1.6)),
			Map.entry(EntityType.HOGLIN, new Kind(3, 1.6)),
			Map.entry(EntityType.GUARDIAN, new Kind(3, 1.5)),
			Map.entry(EntityType.CREAKING, new Kind(3, 1.5)),
			Map.entry(EntityType.WITCH, new Kind(4, 1.6)),
			Map.entry(EntityType.VINDICATOR, new Kind(4, 1.6)),
			Map.entry(EntityType.ZOGLIN, new Kind(4, 1.7)),
			Map.entry(EntityType.SHULKER, new Kind(4, 1.5)),
			Map.entry(EntityType.BREEZE, new Kind(4, 1.6)),
			Map.entry(EntityType.WITHER_SKELETON, new Kind(5, 1.8)),
			Map.entry(EntityType.EVOKER, new Kind(6, 2.0)),
			Map.entry(EntityType.ILLUSIONER, new Kind(6, 2.0)),
			Map.entry(EntityType.PIGLIN_BRUTE, new Kind(7, 2.2)),
			Map.entry(EntityType.RAVAGER, new Kind(8, 3.0)),
			Map.entry(EntityType.ELDER_GUARDIAN, new Kind(10, 6.0)),
			Map.entry(EntityType.WARDEN, new Kind(20, 10.0)));

	private final Signolegis si;
	private final Progression progression;
	private final NamespacedKey levelKey;
	private final NamespacedKey modKey;
	private final NamespacedKey damageKey;
	private final NamespacedKey defenseKey;
	private final NamespacedKey strengthKey;
	private final Random random = new Random();

	public MobLevels(Signolegis instance, Progression progression) {
		si = instance;
		this.progression = progression;
		levelKey = new NamespacedKey(instance, "mob_level");
		modKey = new NamespacedKey(instance, "mob_modifier");
		damageKey = new NamespacedKey(instance, "mob_damage");
		defenseKey = new NamespacedKey(instance, "mob_defense");
		strengthKey = new NamespacedKey(instance, "mob_strength");
	}

	private FileConfiguration config() {
		return si.getConfig();
	}

	public boolean enabled() {
		return config().getBoolean("combat.enabled", true);
	}

	/** @return true for mobs that get levels: hostile ones, not the Wither, the dragon or NPCs. */
	public static boolean levelled(Entity e) {
		return e instanceof Enemy && !(e instanceof Wither) && !(e instanceof EnderDragon) && !e.hasMetadata("NPC");
	}

	// -- Reading a mob ------------------------------

	/** @return The mob's level, or 0 if it has none. */
	public int levelOf(Entity e) {
		Integer l = e.getPersistentDataContainer().get(levelKey, PersistentDataType.INTEGER);
		return l == null ? 0 : l;
	}

	public MobModifier modifierOf(Entity e) {
		return MobModifier.parse(e.getPersistentDataContainer().get(modKey, PersistentDataType.STRING));
	}

	/** @return What the mob's damage is multiplied by (1 for mobs without a level). */
	public double damageScale(Entity e) {
		Double d = e.getPersistentDataContainer().get(damageKey, PersistentDataType.DOUBLE);
		return d == null ? 1 : d;
	}

	/** @return The mob's Defense stat (0 without a level). */
	public double defenseOf(Entity e) {
		Double d = e.getPersistentDataContainer().get(defenseKey, PersistentDataType.DOUBLE);
		return d == null ? 0 : d;
	}

	/** @return How much XP the mob is worth compared with an ordinary zombie of its level. */
	public double strengthOf(Entity e) {
		Double d = e.getPersistentDataContainer().get(strengthKey, PersistentDataType.DOUBLE);
		return d == null ? 1 : d;
	}

	// -- Rolling a level ----------------------------

	/** @return The zone level at this spot, blended between zones (no randomness, no kind offset). */
	public double baseLevel(Location loc) {
		World w = loc.getWorld();
		if (w != null && w.getEnvironment() == World.Environment.THE_END) {
			return config().getInt("combat.mobs.end_level", 60);
		}
		double scale = w != null && w.getEnvironment() == World.Environment.NETHER ? config().getDouble("combat.mobs.nether_scale", 8) : 1;
		double d = Math.hypot(loc.getX(), loc.getZ()) * scale;
		List<Progression.Zone> zones = progression.zones();
		for (int i = 0; i < zones.size(); i++) {
			Progression.Zone z = zones.get(i);
			boolean last = i == zones.size() - 1;
			if (last || d < zones.get(i + 1).from()) {
				if (last) {
					double per = Math.max(1, config().getDouble("combat.mobs.endless_blocks_per_level", 500));
					return z.questLevel() + Math.max(0, d - z.from()) / per;
				}
				Progression.Zone next = zones.get(i + 1);
				double t = (d - z.from()) / Math.max(1, next.from() - z.from());
				return z.questLevel() + (next.questLevel() - z.questLevel()) * Math.max(0, Math.min(1, t));
			}
		}
		return 1;
	}

	/** @return A level for this kind of mob here: zone level + kind offset + spread (+ veteran, + deep). */
	public int rollLevel(EntityType type, Location loc) {
		double level = baseLevel(loc);
		level += KINDS.getOrDefault(type, new Kind(0, 1)).offset();
		double spread = config().getDouble("combat.mobs.spread", 3);
		level += (random.nextDouble() + random.nextDouble() - 1) * spread * 1.5; // tends to the middle
		if (random.nextDouble() < config().getDouble("combat.mobs.veteran_chance", 0.03)) {
			level += 5 + random.nextInt(4);
		}
		World w = loc.getWorld();
		if (w != null && w.getEnvironment() == World.Environment.NORMAL && loc.getY() < 0) {
			level += config().getDouble("combat.mobs.deep_bonus", 2);
		}
		return Math.max(1, (int) Math.round(level));
	}

	/** @return A random modifier for a mob here, or null (most mobs have none). */
	public MobModifier rollModifier(Location loc) {
		List<Progression.Zone> zones = progression.zones();
		int zone = progression.zoneAt(loc).number();
		World w = loc.getWorld();
		if (w != null && w.getEnvironment() != World.Environment.NORMAL) {
			zone = Math.max(zone, w.getEnvironment() == World.Environment.THE_END ? zones.size() : 3);
		}
		double t = zones.size() <= 1 ? 0 : (zone - 1) / (double) (zones.size() - 1);
		double near = config().getDouble("combat.mobs.modifier_chance_near", 0.15);
		double far = config().getDouble("combat.mobs.modifier_chance_far", 0.5);
		if (random.nextDouble() >= near + (far - near) * t) {
			return null;
		}
		List<MobModifier> allowed = new ArrayList<>();
		int total = 0;
		for (MobModifier m : MobModifier.values()) {
			if (m.minZone <= zone) {
				allowed.add(m);
				total += m.weight;
			}
		}
		int roll = random.nextInt(Math.max(1, total));
		for (MobModifier m : allowed) {
			roll -= m.weight;
			if (roll < 0) {
				return m;
			}
		}
		return null;
	}

	// -- Applying -----------------------------------

	/** Gives a naturally spawned mob a rolled level and maybe a modifier. */
	public void applyNatural(LivingEntity le) {
		boolean despawns = le.getRemoveWhenFarAway();
		apply(le, rollLevel(le.getType(), le.getLocation()), rollModifier(le.getLocation()), 1, 1, true);
		le.setRemoveWhenFarAway(despawns); // a name must not keep it from despawning
	}

	/**
	 * Sets a mob's level and stats.
	 * @param healthMult extra x health (bosses)
	 * @param damageMult extra x damage (bosses)
	 * @param name true = name it "[12] Brutal Husk" (false keeps its name, e.g. a boss's)
	 */
	public void apply(LivingEntity le, int level, MobModifier mod, double healthMult, double damageMult, boolean name) {
		FileConfiguration c = config();
		level = Math.max(1, level);
		double hpScale = (1 + c.getDouble("combat.mobs.health_growth", 0.12) * (level - 1)) * healthMult * (mod != null ? mod.health : 1);
		double dmgScale = (1 + c.getDouble("combat.mobs.damage_growth", 0.10) * (level - 1)) * damageMult * (mod != null ? mod.damage : 1);
		double defense = c.getDouble("combat.mobs.defense_per_level", 1.0) * level * (mod != null ? mod.defense : 1);
		double strength = KINDS.getOrDefault(le.getType(), new Kind(0, 1)).strength() * (mod != null ? mod.strength : 1);

		AttributeInstance hp = le.getAttribute(Attribute.MAX_HEALTH);
		if (hp != null) {
			hp.setBaseValue(Math.min(1_000_000, hp.getDefaultValue() * hpScale));
			le.setHealth(hp.getValue());
		}
		if (mod != null && mod.speed != 1) {
			AttributeInstance sp = le.getAttribute(Attribute.MOVEMENT_SPEED);
			if (sp != null) {
				sp.setBaseValue(sp.getDefaultValue() * mod.speed);
			}
		}
		if (mod == MobModifier.GIANT || mod == MobModifier.ANCIENT) {
			AttributeInstance scale = le.getAttribute(Attribute.SCALE);
			if (scale != null) {
				scale.setBaseValue(mod == MobModifier.GIANT ? 1.35 : 1.15);
			}
		}
		if (mod == MobModifier.REGENERATING) {
			le.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.REGENERATION,
					org.bukkit.potion.PotionEffect.INFINITE_DURATION, level >= 40 ? 1 : 0, false, false));
		}
		PersistentDataContainer pdc = le.getPersistentDataContainer();
		pdc.set(levelKey, PersistentDataType.INTEGER, level);
		if (mod != null) {
			pdc.set(modKey, PersistentDataType.STRING, mod.name());
		} else {
			pdc.remove(modKey);
		}
		pdc.set(damageKey, PersistentDataType.DOUBLE, dmgScale);
		pdc.set(defenseKey, PersistentDataType.DOUBLE, defense);
		pdc.set(strengthKey, PersistentDataType.DOUBLE, strength);
		if (name) {
			le.setCustomName(ChatColor.DARK_GRAY + "[" + ChatColor.WHITE + level + ChatColor.DARK_GRAY + "] "
					+ (mod != null ? ChatColor.GOLD + mod.label() + " " : "") + ChatColor.RED + Text.pretty(le.getType().name()));
			le.setCustomNameVisible(true);
		}
	}

	// -- Events -------------------------------------

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onSpawn(CreatureSpawnEvent e) {
		// Plugin spawns (bosses, quest mobs) set their own level.
		if (!enabled() || e.getSpawnReason() == CreatureSpawnEvent.SpawnReason.CUSTOM || !levelled(e.getEntity())
				|| levelOf(e.getEntity()) > 0) {
			return;
		}
		applyNatural(e.getEntity());
	}

	/** Mobs from before levels existed get one when their chunk loads. */
	@EventHandler
	public void onLoad(EntitiesLoadEvent e) {
		if (!enabled()) {
			return;
		}
		for (Entity en : e.getEntities()) {
			if (en instanceof LivingEntity le && levelled(le) && levelOf(le) == 0 && !le.isCustomNameVisible()) {
				applyNatural(le);
			}
		}
	}
}
