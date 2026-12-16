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

	/** @return The mob type's strength (x XP; 1 = a zombie), or null for types without a kind (animals, bosses). */
	public static Double typeStrength(EntityType type) {
		Kind k = KINDS.get(type);
		return k == null ? null : k.strength();
	}

	private final Signolegis si;
	private final Progression progression;
	private final NamespacedKey levelKey;
	private final NamespacedKey modKey;
	private final NamespacedKey damageKey;
	private final NamespacedKey defenseKey;
	private final NamespacedKey strengthKey;
	private final NamespacedKey tagKey;
	private final NamespacedKey versionKey;
	private final NamespacedKey labelKey;
	/** Bumped when apply() changes in a way old mobs should be re-rolled for. */
	private static final int VERSION = 3; // 3: label on a text display (hidden by blocks), not the custom name
	private final Map<EntityType, double[]> vanillaStats = new java.util.EnumMap<>(EntityType.class);
	private final Random random = new Random();
	/** Label displays that exist (so cleanup doesn't have to search every entity). */
	private final java.util.Set<java.util.UUID> labels = new java.util.HashSet<>();
	private final NamespacedKey xpFactorKey;

	public MobLevels(Signolegis instance, Progression progression) {
		si = instance;
		this.progression = progression;
		levelKey = new NamespacedKey(instance, "mob_level");
		modKey = new NamespacedKey(instance, "mob_modifier");
		damageKey = new NamespacedKey(instance, "mob_damage");
		defenseKey = new NamespacedKey(instance, "mob_defense");
		strengthKey = new NamespacedKey(instance, "mob_strength");
		tagKey = new NamespacedKey(instance, "mob_tag");
		versionKey = new NamespacedKey(instance, "mob_version");
		labelKey = new NamespacedKey(instance, "mob_label");
		xpFactorKey = new NamespacedKey(instance, "mob_xp_factor");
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

	/** @return What the mob's XP is multiplied by: 1, or less for mobs from spawners and spawn eggs. */
	public double xpFactor(Entity e) {
		Double d = e.getPersistentDataContainer().get(xpFactorKey, PersistentDataType.DOUBLE);
		return d == null ? 1 : d;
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

		// From the mob type's own vanilla values (not the attribute's generic default, which is 0.7 speed / 20 health
		// for every mob), so applying twice gives the same result.
		double[] vanilla = vanilla(le);
		AttributeInstance hp = le.getAttribute(Attribute.MAX_HEALTH);
		if (hp != null) {
			hp.setBaseValue(Math.min(1_000_000, vanilla[0] * hpScale));
			le.setHealth(hp.getValue());
		}
		AttributeInstance sp = le.getAttribute(Attribute.MOVEMENT_SPEED);
		if (sp != null && vanilla[1] > 0) {
			sp.setBaseValue(vanilla[1] * (mod != null ? mod.speed : 1));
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
		pdc.set(versionKey, PersistentDataType.INTEGER, VERSION);
		if (name) {
			pdc.set(tagKey, PersistentDataType.STRING, ChatColor.DARK_GRAY + "[" + ChatColor.WHITE + level + ChatColor.DARK_GRAY + "] "
					+ (mod != null ? ChatColor.GOLD + mod.label() + " " : "") + ChatColor.RED + Text.pretty(le.getType().name()));
			// Next tick: during a spawn event the mob isn't in the world yet, so nothing can ride it.
			org.bukkit.Bukkit.getScheduler().runTask(si, () -> updateName(le));
		}
	}

	/** Puts text in front of the name shown above a mob that {@link #apply} has named. */
	public void prefixName(LivingEntity le, String prefix) {
		PersistentDataContainer pdc = le.getPersistentDataContainer();
		String tag = pdc.get(tagKey, PersistentDataType.STRING);
		if (tag != null) {
			pdc.set(tagKey, PersistentDataType.STRING, prefix + tag);
		}
	}

	/** @return {max health, movement speed} a fresh mob of this type has (cached per type). */
	private double[] vanilla(LivingEntity le) {
		return vanillaStats.computeIfAbsent(le.getType(), type -> {
			double[] out = { 20, 0 };
			try {
				Entity fresh = le.getWorld().createEntity(le.getLocation(), type.getEntityClass());
				if (fresh instanceof LivingEntity f) {
					AttributeInstance hp = f.getAttribute(Attribute.MAX_HEALTH);
					AttributeInstance sp = f.getAttribute(Attribute.MOVEMENT_SPEED);
					out[0] = hp != null ? hp.getBaseValue() : 20;
					out[1] = sp != null ? sp.getBaseValue() : 0;
				}
			} catch (RuntimeException ex) {
				si.getLogger().warning("Couldn't read vanilla stats of " + type + ": " + ex);
			}
			return out;
		});
	}

	// -- Name and health bar ------------------------

	/**
	 * Shows "[12] Brutal Husk ▮▮▮▮▮▮▮▮▮▮" (with the mob's current health) above the mob. Only for mobs named by
	 * {@link #apply}. The label is a text display riding the mob, not its custom name: name tags are drawn through
	 * walls (so mobs in caves would show), text displays are hidden by blocks.
	 */
	public void updateName(LivingEntity le) {
		String tag = le.getPersistentDataContainer().get(tagKey, PersistentDataType.STRING);
		if (tag == null || le.isDead() || !le.isValid()) {
			return;
		}
		String text = tag;
		if (config().getBoolean("combat.mobs.health_bar", true)) {
			AttributeInstance hp = le.getAttribute(Attribute.MAX_HEALTH);
			double max = hp != null ? hp.getValue() : Math.max(1, le.getHealth());
			double f = Math.max(0, Math.min(1, le.getHealth() / max));
			int segments = 10;
			int filled = (int) Math.ceil(f * segments);
			ChatColor color = f > 0.5 ? ChatColor.GREEN : f > 0.25 ? ChatColor.YELLOW : ChatColor.RED;
			text = tag + " " + color + "▮".repeat(filled) + ChatColor.DARK_GRAY + "▮".repeat(segments - filled);
		}
		org.bukkit.entity.TextDisplay label = labelOf(le);
		if (label == null) {
			label = le.getWorld().spawn(le.getLocation(), org.bukkit.entity.TextDisplay.class, d -> {
				d.setPersistent(false); // made again when the mob's chunk loads
				d.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
				d.setSeeThrough(false);
				d.setShadowed(true);
				d.setViewRange(0.5f); // ~32 blocks
				d.setBrightness(new org.bukkit.entity.Display.Brightness(15, 15)); // readable in dark caves
				d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(0, 0.35f, 0),
						new org.joml.Quaternionf(), new org.joml.Vector3f(1, 1, 1), new org.joml.Quaternionf()));
				d.getPersistentDataContainer().set(labelKey, PersistentDataType.BYTE, (byte) 1);
			});
			labels.add(label.getUniqueId());
			le.addPassenger(label);
		}
		label.setText(text);
		// Old versions used the custom name, which shows through walls.
		if (le.isCustomNameVisible() && le.getCustomName() != null && le.getCustomName().startsWith(ChatColor.DARK_GRAY + "[")) {
			le.setCustomNameVisible(false);
			le.setCustomName(null);
		}
	}

	private org.bukkit.entity.TextDisplay labelOf(LivingEntity le) {
		for (Entity p : le.getPassengers()) {
			if (p instanceof org.bukkit.entity.TextDisplay d && isLabel(d)) {
				return d;
			}
		}
		return null;
	}

	/** Teleports a mob that may carry a label (Spigot won't teleport an entity with passengers). */
	public void teleport(LivingEntity le, Location to) {
		org.bukkit.entity.TextDisplay label = labelOf(le);
		if (label != null) {
			le.removePassenger(label);
			label.remove(); // the dismount would remove it anyway; a new one is made below
		}
		le.teleport(to);
		updateName(le);
	}

	private boolean isLabel(Entity e) {
		return e.getPersistentDataContainer().has(labelKey, PersistentDataType.BYTE);
	}

	/**
	 * Death messages name the mob as its label does: "Steve was slain by [5] Sluggish Zombie" (the label isn't the
	 * mob's custom name, so vanilla would just say "Zombie").
	 */
	@EventHandler(priority = EventPriority.HIGH)
	public void onPlayerDeath(org.bukkit.event.entity.PlayerDeathEvent e) {
		String message = e.getDeathMessage();
		if (message == null || !(e.getEntity().getLastDamageCause() instanceof org.bukkit.event.entity.EntityDamageByEntityEvent hit)) {
			return;
		}
		Entity killer = hit.getDamager() instanceof org.bukkit.entity.Projectile pr && pr.getShooter() instanceof Entity s ? s : hit.getDamager();
		String tag = killer.getPersistentDataContainer().get(tagKey, PersistentDataType.STRING);
		if (tag == null || killer.getCustomName() != null) {
			return;
		}
		String plain = killer.getName(); // e.g. "Zombie"
		int at = message.indexOf(plain, Math.min(message.length(), e.getEntity().getName().length())); // after the victim's name, before any weapon name
		if (at >= 0) {
			e.setDeathMessage(message.substring(0, at) + tag + ChatColor.RESET + message.substring(at + plain.length()));
		}
	}

	/** Labels whose mob is gone (despawned, died, dismounted) are removed. */
	@EventHandler
	public void onDismount(org.bukkit.event.entity.EntityDismountEvent e) {
		if (isLabel(e.getEntity())) {
			Entity label = e.getEntity();
			org.bukkit.Bukkit.getScheduler().runTask(si, () -> {
				if (label.isValid() && label.getVehicle() == null) {
					label.remove();
				}
			});
		}
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onMobDeath(org.bukkit.event.entity.EntityDeathEvent e) {
		for (Entity p : e.getEntity().getPassengers()) {
			if (isLabel(p)) {
				p.remove();
			}
		}
	}

	/** Every 10 s: removes stray labels (their mob vanished without a dismount). */
	public void start() {
		org.bukkit.Bukkit.getScheduler().runTaskTimer(si, () -> {
			labels.removeIf(id -> {
				Entity d = org.bukkit.Bukkit.getEntity(id);
				if (d == null) {
					return true; // gone (unloaded or removed)
				}
				if (d.getVehicle() == null || d.getVehicle().isDead()) {
					d.remove();
					return true;
				}
				return false;
			});
		}, 200L, 200L);
	}

	/** Removes every label (plugin disable; they'd be orphaned). */
	public void stop() {
		for (java.util.UUID id : new java.util.ArrayList<>(labels)) {
			Entity d = org.bukkit.Bukkit.getEntity(id);
			if (d != null) {
				d.remove();
			}
		}
		labels.clear();
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onHurt(org.bukkit.event.entity.EntityDamageEvent e) {
		if (e.getEntity() instanceof LivingEntity le && le.getPersistentDataContainer().has(tagKey, PersistentDataType.STRING)) {
			org.bukkit.Bukkit.getScheduler().runTask(si, () -> updateName(le)); // health changes after the event
		}
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onHeal(org.bukkit.event.entity.EntityRegainHealthEvent e) {
		if (e.getEntity() instanceof LivingEntity le && le.getPersistentDataContainer().has(tagKey, PersistentDataType.STRING)) {
			org.bukkit.Bukkit.getScheduler().runTask(si, () -> updateName(le));
		}
	}

	// -- Events -------------------------------------

	/** Thins out natural hostile spawns by zone (combat.mobs.spawn_rate). Overworld only. */
	@EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
	public void onSpawnRate(CreatureSpawnEvent e) {
		CreatureSpawnEvent.SpawnReason reason = e.getSpawnReason();
		if (reason != CreatureSpawnEvent.SpawnReason.NATURAL && reason != CreatureSpawnEvent.SpawnReason.PATROL
				&& reason != CreatureSpawnEvent.SpawnReason.REINFORCEMENTS) {
			return;
		}
		if (!enabled() || !levelled(e.getEntity())
				|| e.getLocation().getWorld().getEnvironment() != World.Environment.NORMAL) {
			return;
		}
		int zone = progression.zoneAt(e.getLocation()).number();
		double keep = config().getDouble("combat.mobs.spawn_rate." + zone, 1.0);
		if (keep < 1.0 && random.nextDouble() >= keep) {
			e.setCancelled(true);
		}
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onSpawn(CreatureSpawnEvent e) {
		// Plugin spawns (bosses, quest mobs) set their own level.
		if (!enabled() || e.getSpawnReason() == CreatureSpawnEvent.SpawnReason.CUSTOM || !levelled(e.getEntity())
				|| levelOf(e.getEntity()) > 0) {
			return;
		}
		applyNatural(e.getEntity());
		switch (e.getSpawnReason().name()) {
		case "SPAWNER", "SPAWNER_EGG", "DISPENSE_EGG", "TRIAL_SPAWNER", "TRAP" ->
			e.getEntity().getPersistentDataContainer().set(xpFactorKey, PersistentDataType.DOUBLE,
					Math.max(0, config().getDouble("combat.mobs.spawner_xp_factor", 0.25)));
		default -> { }
		}
	}

	/** Mobs from before levels existed get one when their chunk loads. */
	@EventHandler
	public void onLoad(EntitiesLoadEvent e) {
		if (!enabled()) {
			return;
		}
		for (Entity en : e.getEntities()) {
			if (!(en instanceof LivingEntity le) || !levelled(le)) {
				continue;
			}
			if (levelOf(le) == 0 && !le.isCustomNameVisible()) {
				applyNatural(le);
			} else if (levelOf(le) > 0 && !le.getPersistentDataContainer().has(versionKey, PersistentDataType.INTEGER)
					&& le.getCustomName() != null && le.getCustomName().startsWith(ChatColor.DARK_GRAY + "[")) {
				applyNatural(le); // levelled by an older version (wrong speed/health): roll again
			} else {
				org.bukkit.Bukkit.getScheduler().runTask(si, () -> updateName(le)); // labels aren't saved: put it back (and moves version 2 names to a label)
			}
		}
	}
}
