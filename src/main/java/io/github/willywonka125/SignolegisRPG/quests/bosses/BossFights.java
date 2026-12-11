package io.github.willywonka125.SignolegisRPG.quests.bosses;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.AbstractSkeleton;
import org.bukkit.entity.Ageable;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.WitherSkeleton;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityCombustByBlockEvent;
import org.bukkit.event.entity.EntityCombustByEntityEvent;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.progression.Levels;
import io.github.willywonka125.SignolegisRPG.quests.Objective;
import io.github.willywonka125.SignolegisRPG.quests.Quest;
import io.github.willywonka125.SignolegisRPG.quests.QuestManager;
import io.github.willywonka125.SignolegisRPG.quests.Stage;
import io.github.willywonka125.SignolegisRPG.quests.objectives.BossObjective;
import io.github.willywonka125.SignolegisRPG.quests.progress.ActiveQuest;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * Runs BOSS objectives. A boss appears when its quest holder comes within the objective's radius of the spot.
 * <ul>
 * <li>One boss per holder and objective. Anyone can help; the boss's XP is split by damage dealt, and only the
 * holder gets the drop and the progress.</li>
 * <li>Health and damage are x the objective's settings x (1 + bosses.level_scale x (quest level - 1)).</li>
 * <li>Minion waves at 66% and 33% health; below 33% it uses abilities more often.</li>
 * <li>The fight resets (boss and minions vanish) if the holder dies, logs out, or stays outside the arena for
 * bosses.arena_timeout seconds. The holder can come back and try again.</li>
 * </ul>
 * Bosses and minions aren't saved with the world; any left over (crash) are removed when their chunk loads.
 */
public class BossFights implements Listener {

	private static final long TICK = 10; // server ticks between updates
	private static final int MAX_MINIONS = 8;

	private final Signolegis si;
	private final NamespacedKey bossKey;
	private final NamespacedKey minionKey;
	private final Random random = new Random();
	/** Fights by "holder uuid|objective key". */
	private final Map<String, Fight> fights = new LinkedHashMap<>();
	/** Fight keys that just failed or ended -> when they may start again (ms). */
	private final Map<String, Long> cooldowns = new HashMap<>();
	private BukkitTask task;
	private boolean abilityDamage; // true while an ability hurts players, so the damage isn't scaled twice

	private static final class Fight {
		final String key;
		final UUID holder;
		final BossObjective obj;
		final Location spot;
		final double scale;
		LivingEntity boss;
		final List<LivingEntity> minions = new ArrayList<>();
		final Map<UUID, Double> damage = new LinkedHashMap<>();
		BossBar bar;
		long outsideSince = -1;
		int phase = 0;
		long nextAbility;

		Fight(String key, UUID holder, BossObjective obj, Location spot, double scale) {
			this.key = key;
			this.holder = holder;
			this.obj = obj;
			this.spot = spot;
			this.scale = scale;
		}
	}

	public BossFights(Signolegis instance) {
		si = instance;
		bossKey = new NamespacedKey(instance, "boss");
		minionKey = new NamespacedKey(instance, "boss_minion");
	}

	public void start() {
		task = Bukkit.getScheduler().runTaskTimer(si, this::tick, 40L, TICK);
	}

	/** Removes every boss and minion (plugin disable). */
	public void stop() {
		if (task != null) {
			task.cancel();
		}
		for (Fight f : new ArrayList<>(fights.values())) {
			clear(f);
		}
		fights.clear();
	}

	private int arenaTimeout() {
		return Math.max(5, si.getConfig().getInt("bosses.arena_timeout", 30));
	}

	private double levelScale(int level) {
		return 1 + Math.max(0, si.getConfig().getDouble("bosses.level_scale", 0.05)) * (level - 1);
	}

	/** @return Number of bosses being fought right now (for /sg info-style commands). */
	public int count() {
		return fights.size();
	}

	// -- Main loop ----------------------------------

	private void tick() {
		long now = System.currentTimeMillis();
		cooldowns.values().removeIf(t -> t < now);
		// Start fights for holders who walked up to their boss's spot.
		QuestManager qm = si.getQuestManager();
		for (Player p : Bukkit.getOnlinePlayers()) {
			for (ActiveQuest aq : new ArrayList<>(qm.getData(p).getActive().values())) {
				Quest quest = si.getQuestRegister().getQuest(aq.getQuestId());
				Stage stage = quest == null ? null : qm.currentStage(quest, aq);
				if (stage == null) {
					continue;
				}
				for (Map.Entry<String, Objective> e : stage.getObjectives().entrySet()) {
					if (e.getValue() instanceof BossObjective boss && qm.getProgress(p, aq, e.getKey(), boss) < 1) {
						maybeStart(p, boss, now);
					}
				}
			}
		}
		for (Iterator<Fight> it = fights.values().iterator(); it.hasNext();) {
			Fight f = it.next();
			String why = update(f, now);
			if (why != null) {
				it.remove();
				end(f, why);
			}
		}
	}

	private void maybeStart(Player p, BossObjective obj, long now) {
		String key = p.getUniqueId() + "|" + obj.getKey();
		if (fights.containsKey(key) || cooldowns.containsKey(key) || !p.getWorld().getName().equals(obj.getWorld())) {
			return;
		}
		double dx = p.getLocation().getX() - obj.getX(), dz = p.getLocation().getZ() - obj.getZ();
		if (dx * dx + dz * dz > (double) obj.getRadius() * obj.getRadius()) {
			return;
		}
		Location spot = obj.spot();
		if (spot == null || Math.abs(p.getLocation().getY() - spot.getY()) > obj.getRadius() + 8) {
			return; // e.g. walking over a dungeon's boss room on the surface
		}
		Fight f = new Fight(key, p.getUniqueId(), obj, spot, levelScale(obj.getQuestLevel()));
		f.boss = spawnBoss(f);
		if (f.boss == null) {
			cooldowns.put(key, now + 30_000);
			si.getLogger().warning("Couldn't spawn boss " + obj.getEntity() + " for " + obj.getKey());
			return;
		}
		f.bar = Bukkit.createBossBar(f.obj.getName(), BarColor.RED, BarStyle.SEGMENTED_10);
		f.nextAbility = now + 4000;
		fights.put(key, f);
		spot.getWorld().playSound(spot, Sound.ENTITY_WITHER_SPAWN, 1f, 1.2f);
		spot.getWorld().spawnParticle(Particle.LARGE_SMOKE, spot.clone().add(0, 1, 0), 40, 1, 1, 1, 0.02);
		for (Player near : playersInArena(f)) {
			near.sendMessage(ChatColor.DARK_RED + "" + ChatColor.BOLD + Text.strip(f.obj.getName()) + ChatColor.RED + " awakens!");
		}
		p.sendMessage(ChatColor.GRAY + "Stay within " + obj.getArena() + " blocks. Dying, or leaving for " + arenaTimeout()
				+ " seconds, resets the fight.");
	}

	/** @return null to keep going, or why the fight is over ("" = quietly). */
	private String update(Fight f, long now) {
		Player holder = Bukkit.getPlayer(f.holder);
		if (holder == null) {
			return "";
		}
		if (!stillNeeded(holder, f.obj)) {
			return "";
		}
		if (f.boss == null || !f.boss.isValid()) {
			return f.boss != null && f.boss.isDead() ? "" : "the boss was lost";
		}
		// Holder outside the arena too long?
		if (inArena(f, holder)) {
			f.outsideSince = -1;
		} else if (f.outsideSince < 0) {
			f.outsideSince = now;
			holder.sendMessage(ChatColor.RED + "You left the arena! Go back within " + arenaTimeout() + " seconds or the fight resets.");
		} else if (now - f.outsideSince > arenaTimeout() * 1000L) {
			return "you stayed out of the arena";
		}
		// Keep the boss home.
		if (!f.boss.getWorld().equals(f.spot.getWorld()) || f.boss.getLocation().distance(f.spot) > f.obj.getArena()) {
			f.boss.teleport(f.spot);
		}
		f.minions.removeIf(m -> !m.isValid());
		List<Player> inArena = playersInArena(f);
		target(f, holder, inArena);
		// Health bar for everyone in the arena.
		double max = maxHealth(f.boss);
		double frac = Math.max(0, Math.min(1, f.boss.getHealth() / max));
		f.bar.setProgress(frac);
		for (Player p : new ArrayList<>(f.bar.getPlayers())) {
			if (!inArena.contains(p)) {
				f.bar.removePlayer(p);
			}
		}
		inArena.forEach(f.bar::addPlayer);
		// Phases: minion waves at 66% and 33%.
		if (f.phase == 0 && frac <= 0.66 || f.phase == 1 && frac <= 0.33) {
			f.phase++;
			for (Player p : inArena) {
				p.sendMessage(ChatColor.RED + Text.strip(f.obj.getName()) + (f.phase == 2 ? " is enraged!" : " calls for help!"));
			}
			spawnMinions(f, 2 + Math.min(4, inArena.size() - 1));
			f.boss.getWorld().playSound(f.boss.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 1f, 1f);
		}
		// Abilities.
		if (!f.obj.getAbilities().isEmpty() && now >= f.nextAbility && !inArena.isEmpty()) {
			String ability = f.obj.getAbilities().get(random.nextInt(f.obj.getAbilities().size()));
			useAbility(f, ability, inArena);
			f.nextAbility = now + (f.phase >= 2 ? 4000 : 7000) + random.nextInt(2000);
		}
		return null;
	}

	/** @return true if the holder still has this boss objective in their current stage, not done yet. */
	private boolean stillNeeded(Player holder, BossObjective obj) {
		QuestManager qm = si.getQuestManager();
		String questId = obj.getKey().substring(0, obj.getKey().lastIndexOf(':'));
		ActiveQuest aq = qm.getData(holder).getActive(questId);
		Quest quest = si.getQuestRegister().getQuest(questId);
		Stage stage = aq == null || quest == null ? null : qm.currentStage(quest, aq);
		if (stage == null) {
			return false;
		}
		for (Map.Entry<String, Objective> e : stage.getObjectives().entrySet()) {
			if (e.getValue() instanceof BossObjective b && b.getKey().equals(obj.getKey())) {
				return qm.getProgress(holder, aq, e.getKey(), b) < 1;
			}
		}
		return false;
	}

	private boolean inArena(Fight f, Player p) {
		return p.isOnline() && !p.isDead() && p.getWorld().equals(f.spot.getWorld())
				&& p.getLocation().distanceSquared(f.spot) <= (double) f.obj.getArena() * f.obj.getArena();
	}

	private List<Player> playersInArena(Fight f) {
		List<Player> out = new ArrayList<>();
		for (Player p : f.spot.getWorld().getPlayers()) {
			if (inArena(f, p) && p.getGameMode() != org.bukkit.GameMode.SPECTATOR) {
				out.add(p);
			}
		}
		return out;
	}

	/** The boss goes for the holder when it can, else the nearest player in the arena; minions too. */
	private void target(Fight f, Player holder, List<Player> inArena) {
		Player prefer = inArena.contains(holder) ? holder : nearest(f.boss.getLocation(), inArena);
		if (f.boss instanceof Mob mob && prefer != null) {
			LivingEntity t = mob.getTarget();
			if (!(t instanceof Player tp) || !inArena.contains(tp)) {
				mob.setTarget(prefer);
			}
		}
		for (LivingEntity m : f.minions) {
			if (m instanceof Mob mob && (mob.getTarget() == null || !(mob.getTarget() instanceof Player))) {
				Player n = nearest(m.getLocation(), inArena);
				if (n != null) {
					mob.setTarget(n);
				}
			}
		}
	}

	private static Player nearest(Location from, List<Player> players) {
		Player best = null;
		double bestD = Double.MAX_VALUE;
		for (Player p : players) {
			double d = p.getLocation().distanceSquared(from);
			if (d < bestD) {
				bestD = d;
				best = p;
			}
		}
		return best;
	}

	// -- Spawning -----------------------------------

	private LivingEntity spawnBoss(Fight f) {
		Entity e;
		try {
			e = f.spot.getWorld().spawnEntity(f.spot, f.obj.getEntity(), false);
		} catch (IllegalArgumentException ex) {
			return null;
		}
		if (!(e instanceof LivingEntity le)) {
			e.remove();
			return null;
		}
		prepare(le, f.obj.getHealth() * f.scale);
		le.setCustomName(f.obj.getName());
		le.setCustomNameVisible(true);
		le.setGlowing(true);
		AttributeInstance kb = le.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
		if (kb != null) {
			kb.setBaseValue(Math.max(kb.getBaseValue(), 0.6));
		}
		le.getPersistentDataContainer().set(bossKey, PersistentDataType.STRING, f.key);
		return le;
	}

	private void spawnMinions(Fight f, int count) {
		Location c = f.boss.getLocation();
		for (int i = 0; i < count && f.minions.size() < MAX_MINIONS; i++) {
			Location at = c.clone().add(random.nextInt(5) - 2, 0, random.nextInt(5) - 2);
			if (!at.getBlock().isPassable() || !at.clone().add(0, 1, 0).getBlock().isPassable()) {
				at = c.clone();
			}
			Entity e;
			try {
				e = at.getWorld().spawnEntity(at, f.obj.getMinions(), false);
			} catch (IllegalArgumentException ex) {
				return;
			}
			if (!(e instanceof LivingEntity le)) {
				e.remove();
				return;
			}
			prepare(le, f.scale);
			le.getPersistentDataContainer().set(minionKey, PersistentDataType.STRING, f.key);
			at.getWorld().spawnParticle(Particle.SMOKE, at.clone().add(0, 1, 0), 15, 0.3, 0.5, 0.3, 0.02);
			f.minions.add(le);
		}
	}

	/** Health x multiplier, adult, armed, not saved with the world, drops nothing it was given. */
	private static void prepare(LivingEntity le, double healthMultiplier) {
		AttributeInstance hp = le.getAttribute(Attribute.MAX_HEALTH);
		if (hp != null) {
			hp.setBaseValue(Math.min(2048, hp.getBaseValue() * Math.max(0.1, healthMultiplier)));
			le.setHealth(hp.getValue());
		}
		le.setRemoveWhenFarAway(false);
		le.setPersistent(false);
		if (le instanceof Ageable a) {
			a.setAdult();
		}
		EntityEquipment eq = le.getEquipment();
		if (eq != null) {
			if (le instanceof WitherSkeleton) {
				eq.setItemInMainHand(new ItemStack(Material.STONE_SWORD));
			} else if (le instanceof AbstractSkeleton) {
				eq.setItemInMainHand(new ItemStack(Material.BOW));
			} else if (le instanceof Zombie) {
				eq.setItemInMainHand(new ItemStack(Material.IRON_SWORD));
			}
			eq.setItemInMainHandDropChance(0f);
		}
	}

	private static double maxHealth(LivingEntity le) {
		AttributeInstance hp = le.getAttribute(Attribute.MAX_HEALTH);
		return hp != null ? hp.getValue() : Math.max(1, le.getHealth());
	}

	// -- Abilities ----------------------------------

	private void useAbility(Fight f, String ability, List<Player> inArena) {
		LivingEntity boss = f.boss;
		Location at = boss.getLocation();
		switch (ability) {
			case "slam" -> {
				// Wind-up, then a shockwave around the boss.
				at.getWorld().playSound(at, Sound.ENTITY_RAVAGER_ROAR, 1f, 0.6f);
				at.getWorld().spawnParticle(Particle.LARGE_SMOKE, at, 30, 1.5, 0.1, 1.5, 0.01);
				Bukkit.getScheduler().runTaskLater(si, () -> {
					if (!boss.isValid()) {
						return;
					}
					Location c = boss.getLocation();
					c.getWorld().playSound(c, Sound.ENTITY_GENERIC_EXPLODE, 1f, 0.8f);
					c.getWorld().spawnParticle(Particle.EXPLOSION, c, 6, 2, 0.2, 2, 0);
					for (Player p : playersInArena(f)) {
						if (p.getLocation().distanceSquared(c) <= 25) {
							hurt(p, boss, 3 * f.obj.getDamage() * f.scale);
							Vector away = p.getLocation().toVector().subtract(c.toVector()).setY(0);
							if (away.lengthSquared() < 0.01) {
								away = new Vector(1, 0, 0);
							}
							p.setVelocity(away.normalize().multiply(1.1).setY(0.6));
						}
					}
				}, 20L);
			}
			case "summon" -> {
				at.getWorld().playSound(at, Sound.ENTITY_EVOKER_PREPARE_SUMMON, 1f, 1f);
				spawnMinions(f, 2);
			}
			case "fire" -> {
				at.getWorld().playSound(at, Sound.ENTITY_BLAZE_SHOOT, 1f, 0.8f);
				for (int i = 0; i < 24; i++) {
					double a = Math.PI * 2 * i / 24;
					at.getWorld().spawnParticle(Particle.FLAME, at.clone().add(Math.cos(a) * 5, 0.3, Math.sin(a) * 5), 3, 0.1, 0.1, 0.1, 0.01);
				}
				for (Player p : inArena) {
					if (p.getLocation().distanceSquared(at) <= 36) {
						p.setFireTicks(Math.max(p.getFireTicks(), 80));
						hurt(p, boss, 1.5 * f.obj.getDamage() * f.scale);
					}
				}
			}
			case "teleport" -> {
				List<Player> far = new ArrayList<>();
				for (Player p : inArena) {
					if (p.getLocation().distanceSquared(at) > 36) {
						far.add(p);
					}
				}
				Player victim = (far.isEmpty() ? inArena : far).get(random.nextInt((far.isEmpty() ? inArena : far).size()));
				Location behind = victim.getLocation().clone().subtract(victim.getLocation().getDirection().setY(0).normalize().multiply(2));
				if (!passable(behind.getBlock()) || !passable(behind.clone().add(0, 1, 0).getBlock())) {
					behind = victim.getLocation().clone();
				}
				behind.setDirection(victim.getLocation().toVector().subtract(behind.toVector()));
				at.getWorld().spawnParticle(Particle.PORTAL, at.clone().add(0, 1, 0), 40, 0.5, 1, 0.5, 0.2);
				at.getWorld().playSound(at, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 0.8f);
				boss.teleport(behind);
				behind.getWorld().spawnParticle(Particle.PORTAL, behind.clone().add(0, 1, 0), 40, 0.5, 1, 0.5, 0.2);
				behind.getWorld().playSound(behind, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 0.8f);
				if (boss instanceof Mob mob) {
					mob.setTarget(victim);
				}
			}
			default -> { }
		}
	}

	private static boolean passable(Block b) {
		return b.isPassable() && !b.isLiquid();
	}

	private void hurt(Player p, LivingEntity boss, double amount) {
		abilityDamage = true;
		try {
			p.damage(amount, boss);
		} finally {
			abilityDamage = false;
		}
	}

	// -- Ending -------------------------------------

	/** Removes the boss, minions and bar. */
	private void clear(Fight f) {
		if (f.boss != null && f.boss.isValid()) {
			f.boss.remove();
		}
		f.minions.forEach(m -> {
			if (m.isValid()) {
				m.remove();
			}
		});
		f.minions.clear();
		if (f.bar != null) {
			f.bar.removeAll();
		}
	}

	/** A fight that's over without a win. @param why "" = quietly (quest gone, holder left the server). */
	private void end(Fight f, String why) {
		clear(f);
		cooldowns.put(f.key, System.currentTimeMillis() + 10_000);
		Player holder = Bukkit.getPlayer(f.holder);
		if (!why.isEmpty() && holder != null) {
			holder.sendMessage(ChatColor.RED + "The fight with " + Text.strip(f.obj.getName()) + " is lost: " + why
					+ ". Come back to try again.");
		}
	}

	private Fight fightOf(Entity e, NamespacedKey key) {
		String k = e.getPersistentDataContainer().get(key, PersistentDataType.STRING);
		return k == null ? null : fights.get(k);
	}

	@EventHandler(priority = EventPriority.HIGH)
	public void onDeath(EntityDeathEvent e) {
		LivingEntity dead = e.getEntity();
		if (dead.getPersistentDataContainer().has(minionKey, PersistentDataType.STRING)) {
			e.getDrops().clear();
			e.setDroppedExp(0);
			return;
		}
		Fight f = fightOf(dead, bossKey);
		if (f == null) {
			return;
		}
		e.getDrops().clear();
		e.setDroppedExp(0);
		fights.remove(f.key);
		f.boss = null;
		clear(f);
		win(f);
	}

	private void win(Fight f) {
		Location at = f.spot;
		at.getWorld().playSound(at, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
		String name = Text.strip(f.obj.getName());
		// XP split by damage dealt.
		long pool = si.getProgression().bossXp(f.obj.getQuestLevel());
		double total = f.damage.values().stream().mapToDouble(Double::doubleValue).sum();
		for (Map.Entry<UUID, Double> d : f.damage.entrySet()) {
			Player p = Bukkit.getPlayer(d.getKey());
			if (p == null || total <= 0) {
				continue;
			}
			double share = d.getValue() / total;
			long xp = Math.round(pool * share);
			p.sendMessage(ChatColor.GOLD + name + " is defeated! " + ChatColor.GRAY + "You dealt " + Math.round(share * 100)
					+ "% of the damage: " + ChatColor.AQUA + "+" + Levels.format(xp) + " XP");
			si.getLevels().giveXp(p, xp);
		}
		Player holder = Bukkit.getPlayer(f.holder);
		if (holder == null) {
			return;
		}
		if (!f.damage.containsKey(f.holder)) {
			holder.sendMessage(ChatColor.GOLD + name + " is defeated!");
		}
		if (f.obj.getDrop() != null) {
			String questId = f.obj.getKey().substring(0, f.obj.getKey().lastIndexOf(':'));
			Quest quest = si.getQuestRegister().getQuest(questId);
			if (quest != null) {
				si.getQuestItems().give(holder, quest, f.obj.getDrop());
			}
		}
		si.getQuestManager().addProgress(holder, BossObjective.class, o -> o.getKey().equals(f.obj.getKey()) ? 1 : 0);
	}

	@EventHandler
	public void onPlayerDeath(PlayerDeathEvent e) {
		UUID id = e.getEntity().getUniqueId();
		for (Iterator<Fight> it = fights.values().iterator(); it.hasNext();) {
			Fight f = it.next();
			if (f.holder.equals(id)) {
				it.remove();
				end(f, "you died");
			}
		}
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent e) {
		UUID id = e.getPlayer().getUniqueId();
		for (Iterator<Fight> it = fights.values().iterator(); it.hasNext();) {
			Fight f = it.next();
			if (f.holder.equals(id)) {
				it.remove();
				end(f, "");
			}
		}
	}

	// -- Damage -------------------------------------

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onBossHurt(EntityDamageByEntityEvent e) {
		Fight f = fightOf(e.getEntity(), bossKey);
		if (f == null || !(e.getEntity() instanceof LivingEntity boss)) {
			return;
		}
		Player by = playerBehind(e.getDamager());
		if (by != null) {
			f.damage.merge(by.getUniqueId(), Math.min(e.getFinalDamage(), boss.getHealth()), Double::sum);
		}
	}

	/** Bosses and minions hit harder; they don't hurt each other. */
	@EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
	public void onBossHits(EntityDamageByEntityEvent e) {
		Entity source = e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Entity s ? s : e.getDamager();
		boolean isBoss = source.getPersistentDataContainer().has(bossKey, PersistentDataType.STRING);
		boolean isMinion = source.getPersistentDataContainer().has(minionKey, PersistentDataType.STRING);
		if (!isBoss && !isMinion) {
			return;
		}
		if (e.getEntity().getPersistentDataContainer().has(bossKey, PersistentDataType.STRING)
				|| e.getEntity().getPersistentDataContainer().has(minionKey, PersistentDataType.STRING)) {
			e.setCancelled(true);
			return;
		}
		if (abilityDamage) {
			return;
		}
		String key = source.getPersistentDataContainer().get(isBoss ? bossKey : minionKey, PersistentDataType.STRING);
		Fight f = fights.get(key);
		if (f != null) {
			e.setDamage(e.getDamage() * f.scale * (isBoss ? f.obj.getDamage() : 1));
		}
	}

	private static Player playerBehind(Entity damager) {
		if (damager instanceof Player p) {
			return p;
		}
		if (damager instanceof Projectile pr && pr.getShooter() instanceof Player p) {
			return p;
		}
		if (damager instanceof Tameable t && t.getOwner() instanceof Player p) {
			return p;
		}
		return null;
	}

	// -- Keeping them tidy --------------------------

	private boolean tagged(Entity e) {
		return e.getPersistentDataContainer().has(bossKey, PersistentDataType.STRING)
				|| e.getPersistentDataContainer().has(minionKey, PersistentDataType.STRING);
	}

	/** No burning in daylight. */
	@EventHandler(ignoreCancelled = true)
	public void onCombust(EntityCombustEvent e) {
		if (!(e instanceof EntityCombustByEntityEvent) && !(e instanceof EntityCombustByBlockEvent) && tagged(e.getEntity())) {
			e.setCancelled(true);
		}
	}

	/** No zombie-to-drowned, piglin-to-zombified-piglin etc. */
	@EventHandler(ignoreCancelled = true)
	public void onTransform(EntityTransformEvent e) {
		if (tagged(e.getEntity())) {
			e.setCancelled(true);
		}
	}

	/** Leftovers from a crash (they're normally not saved): removed when their chunk loads. */
	@EventHandler
	public void onEntitiesLoad(EntitiesLoadEvent e) {
		for (Entity en : e.getEntities()) {
			if (!tagged(en)) {
				continue;
			}
			String k = en.getPersistentDataContainer().get(
					en.getPersistentDataContainer().has(bossKey, PersistentDataType.STRING) ? bossKey : minionKey, PersistentDataType.STRING);
			Fight f = fights.get(k);
			if (f == null || (f.boss != en && !f.minions.contains(en))) {
				en.remove();
			}
		}
	}
}
