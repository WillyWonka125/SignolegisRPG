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
	private static final int OTHER_NPC = 29, AMOUNTS = 31;
	/** Only dungeons and volcanoes have tiers; only settlements can be ruined. */
	private static final List<String> TIERED = List.of("dungeon", "volcano");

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
				ChatColor.GRAY + "Who wrote it. config.yml can turn", ChatColor.GRAY + "a creator's templates off.",
				ChatColor.DARK_GRAY + "Click to switch human/claude");
		button(WEIGHT, Material.ANVIL, ChatColor.YELLOW + "Weight", ChatColor.WHITE + String.valueOf(t.getInt("weight", 10)),
				ChatColor.GRAY + "How often it's picked vs. others.", ChatColor.DARK_GRAY + "Left +1, right -1, shift = 10");
		button(POOLS, Material.CHEST, ChatColor.YELLOW + "Pools (giver jobs)", ChatColor.WHITE + String.join(", ", pools(t)),
				ChatColor.GRAY + "Which givers offer it.", ChatColor.DARK_GRAY + "Click to pick");
		button(SHARED, Material.BEACON, ChatColor.YELLOW + "Shared", ChatColor.WHITE + (t.getBoolean("shared") ? "Yes" : "No"),
				ChatColor.GRAY + "Yes = first player to finish claims it.", ChatColor.DARK_GRAY + "Click to switch");
		long cooldown = cooldown(t);
		button(COOLDOWN, Material.CLOCK, ChatColor.YELLOW + "Cooldown", ChatColor.WHITE + (cooldown <= 0 ? "None" : Text.formatDuration(cooldown)),
				ChatColor.GRAY + "How long a player waits after finishing", ChatColor.GRAY + "one before taking another from this template.",
				ChatColor.DARK_GRAY + "Click to change");
		button(MAX_COMPLETIONS, Material.REPEATER, ChatColor.YELLOW + "Max completions",
				ChatColor.WHITE + (t.getInt("max_completions", 0) == 0 ? "Unlimited" : String.valueOf(t.getInt("max_completions"))),
				ChatColor.GRAY + "How many of this template's quests", ChatColor.GRAY + "one player can ever finish.",
				ChatColor.DARK_GRAY + "Left +1, right -1, shift = 5; 0 = unlimited");

		ConfigurationSection tg = t.getConfigurationSection("target");
		button(PLACE, Material.COMPASS, ChatColor.YELLOW + "Target place", ChatColor.WHITE + (tg == null ? "None" : Text.pretty(tg.getString("place", "?"))),
				ChatColor.GRAY + "What {place.*} placeholders point at.", ChatColor.DARK_GRAY + "Click to pick");
		if (tg != null) {
			String kind = tg.getString("place", "").toLowerCase(Locale.ROOT);
			List<String> subs = tg.isList("subtype") ? tg.getStringList("subtype") : tg.isString("subtype") ? List.of(tg.getString("subtype")) : List.of();
			String ruined = tg.getString("ruined", "never").toLowerCase(Locale.ROOT);
			if (!kind.equals("volcano") && !kind.equals("world_tree") || !subs.isEmpty()) {
				List<String> subLore = new ArrayList<>();
				subLore.add(ChatColor.WHITE + (subs.isEmpty() ? "Any" : String.join(", ", subs)));
				subLore.add(ChatColor.GRAY + "Which kinds of " + kind + " count.");
				if (subs.contains("ruins") && ruined.equals("never")) {
					subLore.add(ChatColor.GOLD + "'ruins' never matches while Ruined is 'never'.");
				}
				subLore.add(ChatColor.DARK_GRAY + "Click to pick");
				button(SUBTYPE, Material.NAME_TAG, ChatColor.YELLOW + "Subtype", subLore);
			}
			button(MIN_DIST, Material.LEAD, ChatColor.YELLOW + "Min distance", ChatColor.WHITE + String.valueOf(tg.getInt("min_distance", 0)),
					ChatColor.GRAY + "Blocks from the giver.", ChatColor.DARK_GRAY + "Left +50, right -50 (shift: 250)");
			button(MAX_DIST, Material.LEAD, ChatColor.YELLOW + "Max distance", ChatColor.WHITE + String.valueOf(tg.getInt("max_distance", 1000)),
					ChatColor.GRAY + "At most 4000.", ChatColor.DARK_GRAY + "Left +50, right -50 (shift: 250)");
			// A leftover tier or ruined setting on the wrong kind of place stops the template ever being offered.
			if (TIERED.contains(kind) || tg.getInt("min_tier", 0) > 0) {
				button(MIN_TIER, Material.IRON_INGOT, ChatColor.YELLOW + "Min tier", ChatColor.WHITE + String.valueOf(tg.getInt("min_tier", 0)),
						TIERED.contains(kind) ? ChatColor.GRAY + "Lowest tier that counts." : ChatColor.RED + "This kind has no tiers: set to 0.",
						ChatColor.DARK_GRAY + "Left +1, right -1");
			}
			if (TIERED.contains(kind)) {
				button(MAX_TIER, Material.GOLD_INGOT, ChatColor.YELLOW + "Max tier", ChatColor.WHITE + (tg.getInt("max_tier", 0) == 0 ? "No limit" : String.valueOf(tg.getInt("max_tier"))),
						ChatColor.DARK_GRAY + "Left +1, right -1");
			}
			if (kind.equals("settlement") || !ruined.equals("never")) {
				button(RUINED_SLOT, Material.COBWEB, ChatColor.YELLOW + "Ruined settlements", ChatColor.WHITE + ruined,
						kind.equals("settlement") ? ChatColor.GRAY + "never, only, or any." : ChatColor.RED + "Only settlements can be ruined: set to 'never'.",
						ChatColor.DARK_GRAY + "Click to cycle");
			}
			button(SKIP_GIVER, Material.BARRIER, ChatColor.YELLOW + "Skip giver's own place", ChatColor.WHITE + (tg.getBoolean("skip_giver_place", true) ? "Yes" : "No"),
					ChatColor.DARK_GRAY + "Click to switch");
		}

		ConfigurationSection other = t.getConfigurationSection("other_npc");
		button(OTHER_NPC, Material.VILLAGER_SPAWN_EGG, ChatColor.YELLOW + "Another NPC",
				ChatColor.WHITE + (other == null ? "Default settings" : other.getInt("min_distance", 0) + "-" + other.getInt("max_distance", 1000) + " blocks"),
				ChatColor.GRAY + "Who {other.npc} and {other.name} can be.", ChatColor.GRAY + "Only matters if the quest uses them.",
				ChatColor.DARK_GRAY + "Click to edit");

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
		lore.add(ChatColor.DARK_GRAY + "Click to edit");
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

	/** @return The cooldown in seconds; the file may say 3600 or "1h". */
	private static long cooldown(ConfigurationSection t) {
		return t.isString("cooldown") ? Text.parseDuration(t.getString("cooldown")) : t.getLong("cooldown", 0);
	}

	private void setPlace(ConfigurationSection t, String kind) {
		if (kind.equals("none")) {
			t.set("target", null);
			return;
		}
		if (kind.equalsIgnoreCase(t.getString("target.place"))) {
			return;
		}
		t.set("target.place", kind);
		t.set("target.subtype", null); // the old kind's settings don't fit
		if (!TIERED.contains(kind)) {
			t.set("target.min_tier", null);
			t.set("target.max_tier", null);
		}
		if (!kind.equals("settlement")) {
			t.set("target.ruined", null);
		}
	}

	private static String cycle(List<String> values, String current) {
		int i = values.indexOf(current == null ? "" : current.toLowerCase(Locale.ROOT));
		return values.get((i + 1) % values.size());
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
			new TemplatePoolsMenu(editor, player, 0).show();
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
			List<String> options = new ArrayList<>(PLACES);
			options.add(0, "none");
			new OptionPickerMenu(editor, player, "Pick the target place", options, o -> null, false,
					() -> List.of(t.getString("target.place", "none").toLowerCase(Locale.ROOT)),
					picked -> setPlace(t, picked.get(0)), this::show, 0).show();
			return;
		}
		case OTHER_NPC -> {
			new OtherNpcMenu(editor, player, this::show).show();
			return;
		}
		case SUBTYPE -> {
			if (t.isConfigurationSection("target")) {
				new TemplateSubtypeMenu(editor, player).show();
			}
			return;
		}
		case MIN_DIST -> {
			int blocks = click.isShiftClick() ? 250 : 50;
			ConfigurationSection tg = target(d);
			int min = Math.max(0, tg.getInt("min_distance", 0) + step * blocks);
			tg.set("min_distance", Math.min(min, Math.max(0, tg.getInt("max_distance", 1000) - 1)));
		}
		case MAX_DIST -> {
			int blocks = click.isShiftClick() ? 250 : 50;
			ConfigurationSection tg = target(d);
			int max = Math.min(4000, tg.getInt("max_distance", 1000) + step * blocks);
			tg.set("max_distance", Math.max(max, tg.getInt("min_distance", 0) + 1));
		}
		case MIN_TIER -> {
			int maxTier = target(d).getInt("max_tier", 0);
			int v = Math.max(0, target(d).getInt("min_tier", 0) + step);
			target(d).set("min_tier", maxTier > 0 ? Math.min(v, maxTier) : v);
		}
		case MAX_TIER -> {
			int v = Math.max(0, target(d).getInt("max_tier", 0) + step);
			target(d).set("max_tier", v > 0 ? Math.max(v, target(d).getInt("min_tier", 0)) : 0);
		}
		case RUINED_SLOT -> target(d).set("ruined", cycle(RUINED, target(d).getString("ruined", "never")));
		case SKIP_GIVER -> target(d).set("skip_giver_place", !target(d).getBoolean("skip_giver_place", true));
		case AMOUNTS -> {
			new TemplateAmountsMenu(editor, player, null).show();
			return;
		}
		default -> {
			return;
		}
		}
		draw();
	}
}
