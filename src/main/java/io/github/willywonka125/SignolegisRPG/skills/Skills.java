package io.github.willywonka125.SignolegisRPG.skills;

import java.io.File;
import java.io.IOException;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.core.PlayerStore;
import io.github.willywonka125.SignolegisRPG.util.Chat;

/**
 * Player skill levels and XP, saved in plugins/SignolegisRPG/skills.yml. Skills are separate from the player's
 * level. All numbers can be changed under "skills:" in config.yml; perk numbers have defaults in the code
 * (override with skills.perks.&lt;skill&gt;.&lt;perk&gt;.max / .full_level).
 */
public class Skills implements Listener {

	/** One player's levels and XP. */
	public static class PlayerSkills {
		final int[] level = new int[Skill.values().length];
		final long[] xp = new long[Skill.values().length];
		boolean dirty;

		PlayerSkills() {
			java.util.Arrays.fill(level, 1);
		}
	}

	private final Signolegis si;
	private final Random random = new Random();
	private final Map<UUID, PlayerSkills> players = new HashMap<>();
	private final File file;
	private YamlConfiguration yaml;
	private boolean fileDirty = false;
	/** Players written into the YAML since the last save, for the database. */
	private final java.util.Set<UUID> changed = new java.util.HashSet<>();

	public Skills(Signolegis instance) {
		si = instance;
		file = new File(instance.getDataFolder(), "skills.yml");
	}

	public void start() {
		yaml = YamlConfiguration.loadConfiguration(file);
		PlayerStore db = si.getPlayerStore();
		if (db != null) { // the database's rows win over the YAML copy
			for (UUID id : db.players(PlayerStore.SKILLS)) {
				YamlConfiguration row = new YamlConfiguration();
				try {
					row.loadFromString(db.get(PlayerStore.SKILLS, id));
				} catch (org.bukkit.configuration.InvalidConfigurationException ex) {
					si.getLogger().severe("Could not read skills for " + id + ": " + ex.getMessage());
					continue;
				}
				row.getValues(true).forEach((k, v) -> {
					if (!(v instanceof ConfigurationSection)) {
						yaml.set("players." + id + "." + k, v);
					}
				});
			}
		}
		Bukkit.getScheduler().runTaskTimer(si, this::saveAll, 1200L, 1200L);
	}

	public void stop() {
		saveAll();
	}

	// -- Data ---------------------------------------

	private PlayerSkills data(UUID id) {
		return players.computeIfAbsent(id, k -> {
			PlayerSkills d = new PlayerSkills();
			ConfigurationSection s = yaml == null ? null : yaml.getConfigurationSection("players." + id);
			if (s != null) {
				for (Skill skill : Skill.values()) {
					d.level[skill.ordinal()] = Math.max(1, s.getInt(skill.key() + ".level", 1));
					d.xp[skill.ordinal()] = Math.max(0, s.getLong(skill.key() + ".xp", 0));
				}
			}
			return d;
		});
	}

	public int getLevel(Player p, Skill skill) {
		return data(p.getUniqueId()).level[skill.ordinal()];
	}

	public long getXp(Player p, Skill skill) {
		return data(p.getUniqueId()).xp[skill.ordinal()];
	}

	/** @return The sum of all of the player's skill levels. */
	public int powerLevel(Player p) {
		int sum = 0;
		for (Skill s : Skill.values()) {
			sum += getLevel(p, s);
		}
		return sum;
	}

	public int maxLevel() {
		return Math.max(2, si.getConfig().getInt("skills.max_level", 100));
	}

	/** @return XP needed to go from this skill level to the next: base x level ^ exponent. */
	public long xpToNext(int level) {
		double base = si.getConfig().getDouble("skills.xp.base", 20);
		double exponent = si.getConfig().getDouble("skills.xp.exponent", 1.6);
		return Math.max(1, Math.round(base * Math.pow(Math.max(1, level), exponent)));
	}

	/** Sets a skill's level (admin). XP towards the next level resets. */
	public void setLevel(Player p, Skill skill, int level) {
		PlayerSkills d = data(p.getUniqueId());
		d.level[skill.ordinal()] = Math.max(1, Math.min(maxLevel(), level));
		d.xp[skill.ordinal()] = 0;
		d.dirty = true;
	}

	/** Gives skill XP (applies the xp_multiplier setting) and handles level-ups. */
	public void addXp(Player p, Skill skill, double amount) {
		if (si.getPerks() != null) {
			amount *= si.getPerks().xpFactor(p, skill);
		}
		long xp = Math.round(amount * si.getConfig().getDouble("skills.xp_multiplier", 1.0));
		if (xp <= 0) {
			return;
		}
		PlayerSkills d = data(p.getUniqueId());
		int i = skill.ordinal();
		if (d.level[i] >= maxLevel()) {
			return;
		}
		int old = d.level[i];
		d.dirty = true;
		d.xp[i] += xp;
		while (d.level[i] < maxLevel() && d.xp[i] >= xpToNext(d.level[i])) {
			d.xp[i] -= xpToNext(d.level[i]);
			d.level[i]++;
		}
		if (d.level[i] >= maxLevel()) {
			d.xp[i] = 0;
		}
		if (d.level[i] > old) {
			p.sendMessage(Chat.PREFIX + skill.color() + "" + ChatColor.BOLD + skill.label() + " level up! "
					+ ChatColor.YELLOW + "Now level " + d.level[i] + ".");
			p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.8f);
			// Skills with no active ability skip the "ability unlocked" message.
			announceUnlocks(p, skill, Abilities.hasAbility(skill) ? old : Math.max(old, activeUnlock()), d.level[i]);
		} else if (si.getConfig().getBoolean("skills.xp_popup", true)) {
			actionBar(p, skill.color() + skill.label() + ChatColor.GRAY + " +" + xp + " XP " + ChatColor.DARK_GRAY + "("
					+ d.xp[i] + "/" + xpToNext(d.level[i]) + ")");
		}
	}

	private void announceUnlocks(Player p, Skill skill, int from, int to) {
		if (!skill.crafting() && from < activeUnlock() && to >= activeUnlock()) {
			Chat.send(p, ChatColor.GOLD + "You unlocked " + skill.abilityName() + "! " + ChatColor.GRAY + skill.trigger() + ".");
		}
		if (from < rareUnlock() && to >= rareUnlock()) {
			Chat.send(p, ChatColor.LIGHT_PURPLE + "A rare " + skill.label() + " passive is now unlocked. See /skills " + skill.key() + ".");
		}
	}

	public static void actionBar(Player p, String text) {
		p.spigot().sendMessage(net.md_5.bungee.api.ChatMessageType.ACTION_BAR, net.md_5.bungee.api.chat.TextComponent.fromLegacyText(text));
	}

	// -- Perk math ----------------------------------

	/** @return The level the active ability unlocks at. */
	public int activeUnlock() {
		return si.getConfig().getInt("skills.unlock_active", 5);
	}

	/** @return The level the rare passives unlock at. */
	public int rareUnlock() {
		return si.getConfig().getInt("skills.unlock_rare", 70);
	}

	public boolean activeUnlocked(Player p, Skill skill) {
		return getLevel(p, skill) >= activeUnlock();
	}

	public boolean rareUnlocked(Player p, Skill skill) {
		return getLevel(p, skill) >= rareUnlock();
	}

	/**
	 * @return A perk's strength at this level: 0 at level 1 rising in a straight line to max at full_level.
	 * Chances are fractions (0.25 = 25%). Config: skills.perks.&lt;skill&gt;.&lt;perk&gt;.max and .full_level.
	 */
	public double perk(Skill skill, String perk, int level, double defaultMax, int defaultFull) {
		String path = "skills.perks." + skill.key() + "." + perk;
		double max = si.getConfig().getDouble(path + ".max", defaultMax);
		int full = Math.max(2, si.getConfig().getInt(path + ".full_level", defaultFull));
		return max * Math.max(0, Math.min(1.0, (level - 1) / (double) (full - 1)));
	}

	/** @return perk() for this player's level, with a default full level of 100. */
	public double perk(Player p, Skill skill, String perk, double defaultMax) {
		return perk(skill, perk, getLevel(p, skill), defaultMax, 100);
	}

	/** @return true with this chance (0-1). */
	public boolean roll(double chance) {
		return chance > 0 && random.nextDouble() < chance;
	}

	public Random random() {
		return random;
	}

	// -- Saving -------------------------------------

	private void saveAll() {
		if (yaml == null) {
			return;
		}
		for (Map.Entry<UUID, PlayerSkills> e : players.entrySet()) {
			if (e.getValue().dirty) {
				write(e.getKey(), e.getValue());
			}
		}
		if (!fileDirty) {
			return;
		}
		fileDirty = false;
		PlayerStore db = si.getPlayerStore();
		if (db != null) {
			Map<UUID, String> rows = new HashMap<>();
			for (UUID id : changed) {
				YamlConfiguration row = new YamlConfiguration();
				for (Skill skill : Skill.values()) {
					String path = "players." + id + "." + skill.key();
					row.set(skill.key() + ".level", yaml.getInt(path + ".level", 1));
					row.set(skill.key() + ".xp", yaml.getLong(path + ".xp", 0));
				}
				rows.put(id, row.saveToString());
			}
			changed.clear();
			db.saveSkills(rows, yaml.saveToString());
			return;
		}
		changed.clear();
		try {
			si.getDataFolder().mkdirs();
			yaml.save(file);
		} catch (IOException ex) {
			si.getLogger().warning("Couldn't save skills.yml: " + ex.getMessage());
		}
	}

	private void write(UUID id, PlayerSkills d) {
		d.dirty = false;
		fileDirty = true;
		changed.add(id);
		for (Skill s : Skill.values()) {
			yaml.set("players." + id + "." + s.key() + ".level", d.level[s.ordinal()]);
			yaml.set("players." + id + "." + s.key() + ".xp", d.xp[s.ordinal()]);
		}
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onQuit(PlayerQuitEvent e) {
		UUID id = e.getPlayer().getUniqueId();
		PlayerSkills d = players.remove(id);
		if (d != null && yaml != null && d.dirty) {
			write(id, d);
		}
	}

	/** @return A copy of the player's levels, for display. */
	public Map<Skill, Integer> levels(Player p) {
		Map<Skill, Integer> out = new EnumMap<>(Skill.class);
		for (Skill s : Skill.values()) {
			out.put(s, getLevel(p, s));
		}
		return out;
	}
}
