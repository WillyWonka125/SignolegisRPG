package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import io.github.willywonka125.SignolegisRPG.quests.QuestRegister;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * The template: section of a quest template: creator, weight, pools, sharing, limits, the target place
 * and the reward amounts. (Named buildings are not editable here; add template.buildings in the file.)
 */
class TemplateSettingsMenu extends EditorMenu {

	private static final List<String> PLACES = List.of("settlement", "dungeon", "volcano", "site", "world_tree");
	private static final List<String> RUINED = List.of("never", "only", "any");

	private static final int CREATOR = 10, WEIGHT = 11, POOLS = 12, SHARED = 13, COOLDOWN = 14, MAX_COMPLETIONS = 15;
	private static final int PLACE = 19, SUBTYPE = 20, MIN_DIST = 21, MAX_DIST = 22, MIN_TIER = 23, MAX_TIER = 24, RUINED_SLOT = 25, SKIP_GIVER = 28;
	private static final int AMOUNTS = 31;

	TemplateSettingsMenu(QuestEditor editor, Player player) {
		super(editor, player, 54, "Template settings");
	}

	private ConfigurationSection t(QuestDraft d) {
		ConfigurationSection s = d.raw().getConfigurationSection("template");
		return s != null ? s : d.raw().createSection("template");
	}

	@Override
	protected void draw() {
		QuestDraft d = draft();
		if (d == null) {
			return;
		}
		inv.clear();
		ConfigurationSection t = t(d);
		button(CREATOR, Material.PLAYER_HEAD, ChatColor.YELLOW + "Creator", ChatColor.WHITE + t.getString("creator", "human"),
				ChatColor.DARK_GRAY + "Click to switch human/claude");
		button(WEIGHT, Material.ANVIL, ChatColor.YELLOW + "Weight", ChatColor.WHITE + String.valueOf(t.getInt("weight", 10)),
				ChatColor.GRAY + "How often it's picked vs. others.", ChatColor.DARK_GRAY + "Left +1, right -1, shift = 10");
		button(POOLS, Material.CHEST, ChatColor.YELLOW + "Pools (giver jobs)", ChatColor.WHITE + String.join(", ", pools(t)),
				ChatColor.GRAY + "e.g. default, farmer, wizard", ChatColor.DARK_GRAY + "Click to change");
		button(SHARED, Material.BEACON, ChatColor.YELLOW + "Shared", ChatColor.WHITE + (t.getBoolean("shared") ? "Yes" : "No"),
				ChatColor.GRAY + "Yes = first player to finish claims it.", ChatColor.DARK_GRAY + "Click to switch");
		button(COOLDOWN, Material.CLOCK, ChatColor.YELLOW + "Cooldown", ChatColor.WHITE + (t.getLong("cooldown", 0) == 0 ? "None" : Text.formatDuration(t.getLong("cooldown", 0))),
				ChatColor.GRAY + "Wait after finishing one of these.", ChatColor.DARK_GRAY + "Click to change");
		button(MAX_COMPLETIONS, Material.REPEATER, ChatColor.YELLOW + "Max completions",
				ChatColor.WHITE + (t.getInt("max_completions", 0) == 0 ? "Unlimited" : String.valueOf(t.getInt("max_completions"))),
				ChatColor.DARK_GRAY + "Left +1, right -1, shift = 5");

		ConfigurationSection tg = t.getConfigurationSection("target");
		button(PLACE, Material.COMPASS, ChatColor.YELLOW + "Target place", ChatColor.WHITE + (tg == null ? "None" : tg.getString("place", "?")),
				ChatColor.GRAY + "What {place.*} placeholders point at.", ChatColor.DARK_GRAY + "Click to cycle");
		if (tg != null) {
			List<String> subs = tg.isList("subtype") ? tg.getStringList("subtype") : tg.isString("subtype") ? List.of(tg.getString("subtype")) : List.of();
			button(SUBTYPE, Material.NAME_TAG, ChatColor.YELLOW + "Subtype", ChatColor.WHITE + (subs.isEmpty() ? "Any" : String.join(", ", subs)),
					ChatColor.GRAY + "e.g. town, city (or - for any)", ChatColor.DARK_GRAY + "Click to change");
			button(MIN_DIST, Material.LEAD, ChatColor.YELLOW + "Min distance", ChatColor.WHITE + String.valueOf(tg.getInt("min_distance", 0)),
					ChatColor.GRAY + "Blocks from the giver.", ChatColor.DARK_GRAY + "Click to change");
			button(MAX_DIST, Material.LEAD, ChatColor.YELLOW + "Max distance", ChatColor.WHITE + String.valueOf(tg.getInt("max_distance", 1000)),
					ChatColor.GRAY + "At most 4000.", ChatColor.DARK_GRAY + "Click to change");
			button(MIN_TIER, Material.IRON_INGOT, ChatColor.YELLOW + "Min tier", ChatColor.WHITE + String.valueOf(tg.getInt("min_tier", 0)),
					ChatColor.GRAY + "Dungeons and volcanoes.", ChatColor.DARK_GRAY + "Left +1, right -1");
			button(MAX_TIER, Material.GOLD_INGOT, ChatColor.YELLOW + "Max tier", ChatColor.WHITE + (tg.getInt("max_tier", 0) == 0 ? "No limit" : String.valueOf(tg.getInt("max_tier"))),
					ChatColor.DARK_GRAY + "Left +1, right -1");
			button(RUINED_SLOT, Material.COBWEB, ChatColor.YELLOW + "Ruined", ChatColor.WHITE + tg.getString("ruined", "never"),
					ChatColor.DARK_GRAY + "Click to cycle never/only/any");
			button(SKIP_GIVER, Material.BARRIER, ChatColor.YELLOW + "Skip giver's own place", ChatColor.WHITE + (tg.getBoolean("skip_giver_place", true) ? "Yes" : "No"),
					ChatColor.DARK_GRAY + "Click to switch");
		}

		List<String> lore = new ArrayList<>();
		ConfigurationSection ra = t.getConfigurationSection("reward_amounts");
		if (ra != null) {
			for (String k : ra.getKeys(false)) {
				lore.add(ChatColor.WHITE + "{reward." + k + "} " + ChatColor.GRAY + (ra.isConfigurationSection(k)
						? "base " + ra.getDouble(k + ".base") + ", +" + ra.getDouble(k + ".per_tier") + "/tier, +" + ra.getDouble(k + ".per_100_blocks") + "/100 blocks"
						: String.valueOf(ra.get(k))));
			}
		}
		if (lore.isEmpty()) {
			lore.add(ChatColor.DARK_GRAY + "(none)");
		}
		lore.add("");
		lore.add(ChatColor.DARK_GRAY + "Click, then type: name base [per_tier] [per_100_blocks]");
		lore.add(ChatColor.DARK_GRAY + "e.g. money 25 5 2. Type '-name' to remove one.");
		button(AMOUNTS, Material.GOLD_NUGGET, ChatColor.YELLOW + "Reward amounts", lore);
		backButton();
	}

	private static List<String> pools(ConfigurationSection t) {
		return t.isList("pools") ? t.getStringList("pools") : t.isString("pools") ? List.of(t.getString("pools")) : List.of("default");
	}

	private ConfigurationSection target(QuestDraft d) {
		ConfigurationSection tg = t(d).getConfigurationSection("target");
		return tg != null ? tg : t(d).createSection("target");
	}

	private static String cycle(List<String> values, String current) {
		int i = values.indexOf(current == null ? "" : current.toLowerCase(Locale.ROOT));
		return values.get((i + 1) % values.size());
	}

	private void askInt(QuestDraft d, ConfigurationSection s, String key, String question, int min) {
		editor.prompt(player, question, text -> {
			try {
				int n = Integer.parseInt(text);
				if (n < min) {
					return "Must be at least " + min + ".";
				}
				s.set(key, n);
				return null;
			} catch (NumberFormatException ex) {
				return "That's not a whole number.";
			}
		}, reopen());
	}

	@Override
	public void handleClick(HumanEntity who, int slot, ClickType click) {
		QuestDraft d = draft();
		if (d == null) {
			return;
		}
		ConfigurationSection t = t(d);
		int step = click.isRightClick() ? -1 : 1;
		switch (slot) {
		case BACK_SLOT -> {
			new QuestEditMenu(editor, player).show();
			return;
		}
		case CREATOR -> t.set("creator", t.getString("creator", "human").equalsIgnoreCase("human") ? "claude" : "human");
		case WEIGHT -> t.set("weight", Math.max(1, t.getInt("weight", 10) + step * (click.isShiftClick() ? 10 : 1)));
		case POOLS -> {
			editor.prompt(player, "Type the pools, separated by commas (e.g. default, farmer).", text -> {
				List<String> list = new ArrayList<>();
				for (String p : text.split(",")) {
					if (!p.isBlank()) {
						list.add(p.trim().toLowerCase(Locale.ROOT));
					}
				}
				if (list.isEmpty()) {
					return "Give at least one pool.";
				}
				t.set("pools", list);
				return null;
			}, reopen());
			return;
		}
		case SHARED -> t.set("shared", t.getBoolean("shared") ? null : true);
		case COOLDOWN -> {
			editor.prompt(player, "Type the cooldown: seconds, or e.g. 30m, 12h, 1d. 0 = none.", text -> {
				long seconds = Text.parseDuration(text);
				if (seconds < 0) {
					return "That's not a time (examples: 90, 30m, 12h, 1d).";
				}
				t.set("cooldown", seconds == 0 ? null : seconds);
				return null;
			}, reopen());
			return;
		}
		case MAX_COMPLETIONS -> t.set("max_completions", Math.max(0, t.getInt("max_completions", 0) + step * (click.isShiftClick() ? 5 : 1)));
		case PLACE -> {
			String current = t.isConfigurationSection("target") ? t.getString("target.place") : null;
			if (PLACES.get(PLACES.size() - 1).equals(current)) {
				t.set("target", null);
			} else if (current == null) {
				t.set("target.place", PLACES.get(0));
			} else {
				t.set("target.place", cycle(PLACES, current));
			}
		}
		case SUBTYPE -> {
			if (!t.isConfigurationSection("target")) {
				return;
			}
			editor.prompt(player, "Type the subtype(s), separated by commas (e.g. town, city), or '-' for any.", text -> {
				List<String> list = new ArrayList<>();
				for (String p : text.split(",")) {
					if (!p.isBlank() && !p.trim().equals("-")) {
						list.add(p.trim().toLowerCase(Locale.ROOT));
					}
				}
				t.set("target.subtype", list.isEmpty() ? null : list);
				return null;
			}, reopen());
			return;
		}
		case MIN_DIST -> {
			askInt(d, target(d), "min_distance", "Type the minimum distance from the giver (blocks).", 0);
			return;
		}
		case MAX_DIST -> {
			askInt(d, target(d), "max_distance", "Type the maximum distance from the giver (blocks, at most 4000).", 1);
			return;
		}
		case MIN_TIER -> target(d).set("min_tier", Math.max(0, target(d).getInt("min_tier", 0) + step));
		case MAX_TIER -> target(d).set("max_tier", Math.max(0, target(d).getInt("max_tier", 0) + step));
		case RUINED_SLOT -> target(d).set("ruined", cycle(RUINED, target(d).getString("ruined", "never")));
		case SKIP_GIVER -> target(d).set("skip_giver_place", !target(d).getBoolean("skip_giver_place", true));
		case AMOUNTS -> {
			editor.prompt(player, "Type: name base [per_tier] [per_100_blocks] (e.g. money 25 5 2), or -name to remove.", text -> {
				if (text.startsWith("-")) {
					t.set("reward_amounts." + text.substring(1).trim(), null);
					return null;
				}
				String[] parts = text.trim().split("\\s+");
				if (parts.length < 2 || parts.length > 4 || !QuestRegister.ID_PATTERN.matcher(parts[0]).matches()) {
					return "Use: name base [per_tier] [per_100_blocks]. The name uses a-z, 0-9 and _.";
				}
				try {
					double base = Double.parseDouble(parts[1]);
					double perTier = parts.length > 2 ? Double.parseDouble(parts[2]) : 0;
					double per100 = parts.length > 3 ? Double.parseDouble(parts[3]) : 0;
					String key = "reward_amounts." + parts[0];
					if (perTier == 0 && per100 == 0) {
						t.set(key, base);
					} else {
						t.set(key + ".base", base);
						t.set(key + ".per_tier", perTier);
						t.set(key + ".per_100_blocks", per100);
					}
					return null;
				} catch (NumberFormatException ex) {
					return "Those aren't numbers.";
				}
			}, reopen());
			return;
		}
		default -> {
			return;
		}
		}
		draw();
	}
}
