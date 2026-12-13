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

import io.github.willywonka125.SignolegisRPG.quests.generated.QuestTemplate;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * The parts of a template's main page that ordinary quests don't have: who offers it, its limits and its
 * target place (the template: section). Reward amounts are set on the rewards themselves ({@link AmountMenu}).
 */
class TemplatePage {

	private static final List<String> PLACES = List.of("settlement", "dungeon", "volcano", "site", "world_tree");
	private static final List<String> RUINED = List.of("never", "only", "any");

	/** Row labels down the left side. */
	private static final int QUEST_LABEL = 9, OFFER_LABEL = 18, PLACES_LABEL = 27, OTHER_LABEL = 36;
	private static final int POOLS = 19, WEIGHT = 20, SHARED = 21, COOLDOWN = 22, MAX_COMPLETIONS = 23, CREATOR = 24;
	private static final int PLACE = 28, SUBTYPE = 29, MIN_DIST = 30, MAX_DIST = 31, MIN_TIER = 32, MAX_TIER = 33, RUINED_SLOT = 34, SKIP_GIVER = 35;
	private static final int PLACES_PEOPLE = 28;
	private static final int TOWN_NAME = 37, REMOVE_TARGET = 40;
	/** Only dungeons and volcanoes have tiers; only settlements can be ruined. */
	private static final List<String> TIERED = List.of("dungeon", "volcano");

	private final EditorMenu menu;
	private final QuestEditor editor;
	private final Player player;

	TemplatePage(EditorMenu menu) {
		this.menu = menu;
		this.editor = menu.editor;
		this.player = menu.player;
	}

	private ConfigurationSection t(QuestDraft d) {
		ConfigurationSection s = d.raw().getConfigurationSection("template");
		return s != null ? s : d.raw().createSection("template");
	}

	void draw(QuestDraft d) {
		menu.button(QUEST_LABEL, Material.OAK_SIGN, ChatColor.GOLD + "The quest", ChatColor.GRAY + "What the player does and gets.");
		menu.button(OFFER_LABEL, Material.OAK_SIGN, ChatColor.GOLD + "Offering it", ChatColor.GRAY + "Who offers it, and how often.");
		menu.button(PLACES_LABEL, Material.OAK_SIGN, ChatColor.GOLD + "Places & people", ChatColor.GRAY + "Where the quest goes and who's in it.");
		menu.button(OTHER_LABEL, Material.OAK_SIGN, ChatColor.GOLD + "Level");
		ConfigurationSection t = t(d);
		menu.button(CREATOR, Material.PLAYER_HEAD, ChatColor.YELLOW + "Creator", ChatColor.WHITE + t.getString("creator", "human"),
				ChatColor.GRAY + "Who wrote it. config.yml can turn", ChatColor.GRAY + "a creator's templates off.",
				ChatColor.DARK_GRAY + "Click to switch human/claude");
		menu.button(WEIGHT, Material.ANVIL, ChatColor.YELLOW + "Weight", ChatColor.WHITE + String.valueOf(t.getInt("weight", 10)),
				ChatColor.GRAY + "How often it's picked vs. others.",
				ChatColor.GRAY + "Default-pool ones count less for", ChatColor.GRAY + "givers with job templates.", ChatColor.DARK_GRAY + "Left +1, right -1, shift = 10");
		menu.button(POOLS, Material.CHEST, ChatColor.YELLOW + "Pools (giver jobs)", ChatColor.WHITE + String.join(", ", pools(t)),
				ChatColor.GRAY + "Which givers offer it.", ChatColor.DARK_GRAY + "Click to pick");
		menu.button(SHARED, Material.BEACON, ChatColor.YELLOW + "Shared", ChatColor.WHITE + (t.getBoolean("shared") ? "Yes" : "No"),
				ChatColor.GRAY + "Yes = first player to finish claims it.", ChatColor.DARK_GRAY + "Click to switch");
		long cooldown = cooldown(t);
		menu.button(COOLDOWN, Material.CLOCK, ChatColor.YELLOW + "Cooldown", ChatColor.WHITE + (cooldown <= 0 ? "None" : Text.formatDuration(cooldown)),
				ChatColor.GRAY + "How long a player waits after finishing", ChatColor.GRAY + "one before taking another from this template.",
				ChatColor.DARK_GRAY + "Click to change");
		menu.button(MAX_COMPLETIONS, Material.REPEATER, ChatColor.YELLOW + "Max completions",
				ChatColor.WHITE + (t.getInt("max_completions", 0) == 0 ? "Unlimited" : String.valueOf(t.getInt("max_completions"))),
				ChatColor.GRAY + "How many of this template's quests", ChatColor.GRAY + "one player can ever finish.",
				ChatColor.DARK_GRAY + "Left +1, right -1, shift = 5; 0 = unlimited");

		int towns = t.isConfigurationSection("target") ? targetCount(t) : 0;
		menu.button(PLACES_PEOPLE, Material.FILLED_MAP, ChatColor.YELLOW + "Places & People",
				ChatColor.WHITE + String.valueOf(towns) + " target place" + (towns == 1 ? "" : "s") + ", "
						+ PlacesMenu.names(d, "buildings").size() + " building(s), "
						+ (PlacesMenu.names(d, "people").size() + PlacesMenu.otherNpcs(d).size()) + " person(s)",
				ChatColor.GRAY + "Target places, named buildings", ChatColor.GRAY + "and people.", ChatColor.DARK_GRAY + "Click to edit");
	}

	/** The settings of the target the draft is showing (see {@link TownMenu}). */
	void drawTarget(QuestDraft d) {
		ConfigurationSection t = t(d);
		int count = targetCount(t);
		d.shownTarget = Math.max(1, Math.min(d.shownTarget, count));
		int n = d.shownTarget;
		ConfigurationSection tg = t.getConfigurationSection(QuestTemplate.targetKey(n));
		menu.button(PLACE, Material.COMPASS, ChatColor.YELLOW + "Target " + n,
				ChatColor.WHITE + (tg == null ? "None" : Text.pretty(tg.getString("place", "?"))),
				ChatColor.GRAY + "What {" + QuestTemplate.placePrefix(n) + ".*} placeholders point at.", ChatColor.DARK_GRAY + "Click to pick");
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
				menu.button(SUBTYPE, Material.NAME_TAG, ChatColor.YELLOW + "Subtype", subLore);
			}
			menu.button(MIN_DIST, Material.LEAD, ChatColor.YELLOW + "Min distance", ChatColor.WHITE + String.valueOf(tg.getInt("min_distance", 0)),
					ChatColor.GRAY + "Blocks from the giver.", ChatColor.DARK_GRAY + "Left +50, right -50 (shift: 250)");
			menu.button(MAX_DIST, Material.LEAD, ChatColor.YELLOW + "Max distance", ChatColor.WHITE + String.valueOf(tg.getInt("max_distance", 1000)),
					ChatColor.GRAY + "At most 4000.", ChatColor.DARK_GRAY + "Left +50, right -50 (shift: 250)");
			// A leftover tier or ruined setting on the wrong kind of place stops the template ever being offered.
			if (TIERED.contains(kind) || tg.getInt("min_tier", 0) > 0) {
				menu.button(MIN_TIER, Material.IRON_INGOT, ChatColor.YELLOW + "Min tier", ChatColor.WHITE + String.valueOf(tg.getInt("min_tier", 0)),
						TIERED.contains(kind) ? ChatColor.GRAY + "Lowest tier that counts." : ChatColor.RED + "This kind has no tiers: set to 0.",
						ChatColor.DARK_GRAY + "Left +1, right -1");
			}
			if (TIERED.contains(kind)) {
				menu.button(MAX_TIER, Material.GOLD_INGOT, ChatColor.YELLOW + "Max tier", ChatColor.WHITE + (tg.getInt("max_tier", 0) == 0 ? "No limit" : String.valueOf(tg.getInt("max_tier"))),
						ChatColor.DARK_GRAY + "Left +1, right -1");
			}
			if (kind.equals("settlement") || !ruined.equals("never")) {
				menu.button(RUINED_SLOT, Material.COBWEB, ChatColor.YELLOW + "Ruined settlements", ChatColor.WHITE + ruined,
						kind.equals("settlement") ? ChatColor.GRAY + "never, only, or any." : ChatColor.RED + "Only settlements can be ruined: set to 'never'.",
						ChatColor.DARK_GRAY + "Click to cycle");
			}
			menu.button(SKIP_GIVER, Material.BARRIER, ChatColor.YELLOW + "Skip giver's own place", ChatColor.WHITE + (tg.getBoolean("skip_giver_place", true) ? "Yes" : "No"),
					ChatColor.DARK_GRAY + "Click to switch");
		}

		menu.button(TOWN_NAME, Material.OAK_SIGN, ChatColor.YELLOW + "Name",
				ChatColor.WHITE + (tg == null || tg.getString("name", "").isEmpty() ? "None" : tg.getString("name")),
				ChatColor.GRAY + "Optional: then {name.*} works like", ChatColor.GRAY + "{" + QuestTemplate.placePrefix(n) + ".*} in text.",
				ChatColor.DARK_GRAY + "Click to type one; type - for none");
		menu.button(TOWN_NAME - 1, Material.PAPER, ChatColor.GRAY + (n == 1 ? "Distances are from the giver." : "Distances are from target " + (n - 1) + "."));
		if (n == count) {
			menu.button(REMOVE_TARGET, Material.RED_DYE, ChatColor.RED + "Remove this target",
					ChatColor.GRAY + "Buildings, people and stages still", ChatColor.GRAY + "using it stop the template loading.",
					ChatColor.DARK_GRAY + "Shift-right-click");
		}
	}

	private static List<String> pools(ConfigurationSection t) {
		return t.isList("pools") ? t.getStringList("pools") : t.isString("pools") ? List.of(t.getString("pools")) : List.of("default");
	}

	/** @return How many target settings there are (at least 1, for the one not set yet). */
	static int targetCount(ConfigurationSection template) {
		int count = 1;
		while (count < QuestTemplate.MAX_TARGETS && template.isConfigurationSection(QuestTemplate.targetKey(count + 1))) {
			count++;
		}
		return count;
	}

	private ConfigurationSection target(QuestDraft d) {
		String key = QuestTemplate.targetKey(d.shownTarget);
		ConfigurationSection tg = t(d).getConfigurationSection(key);
		return tg != null ? tg : t(d).createSection(key);
	}

	/** @return The cooldown in seconds; the file may say 3600 or "1h". */
	private static long cooldown(ConfigurationSection t) {
		return t.isString("cooldown") ? Text.parseDuration(t.getString("cooldown")) : t.getLong("cooldown", 0);
	}

	private void setPlace(ConfigurationSection t, String key, String kind) {
		if (kind.equals("none")) {
			t.set(key, null);
			return;
		}
		if (kind.equalsIgnoreCase(t.getString(key + ".place"))) {
			return;
		}
		t.set(key + ".place", kind);
		t.set(key + ".subtype", null); // the old kind's settings don't fit
		if (!TIERED.contains(kind)) {
			t.set(key + ".min_tier", null);
			t.set(key + ".max_tier", null);
		}
		if (!kind.equals("settlement")) {
			t.set(key + ".ruined", null);
		}
	}

	private static String cycle(List<String> values, String current) {
		int i = values.indexOf(current == null ? "" : current.toLowerCase(Locale.ROOT));
		return values.get((i + 1) % values.size());
	}

	/** A click on the main page. */
	void click(QuestDraft d, int slot, ClickType click) {
		ConfigurationSection t = t(d);
		int step = click.isRightClick() ? -1 : 1;
		switch (slot) {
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
			}, menu::show);
			return;
		}
		case MAX_COMPLETIONS -> t.set("max_completions", Math.max(0, t.getInt("max_completions", 0) + step * (click.isShiftClick() ? 5 : 1)));
		case PLACES_PEOPLE -> {
			new PlacesMenu(editor, player).show();
			return;
		}
		default -> {
			return;
		}
		}
		menu.draw();
	}

	/** A click on a target's page. */
	void clickTarget(QuestDraft d, int slot, ClickType click) {
		ConfigurationSection t = t(d);
		int step = click.isRightClick() ? -1 : 1;
		switch (slot) {
		case PLACE -> {
			String key = QuestTemplate.targetKey(d.shownTarget);
			new OptionPickerMenu(editor, player, "Pick the target place", new ArrayList<>(PLACES), o -> null, false,
					() -> List.of(t.getString(key + ".place", "none").toLowerCase(Locale.ROOT)),
					picked -> setPlace(t, key, picked.get(0)), menu::show, 0).show();
			return;
		}
		case TOWN_NAME -> {
			String key = QuestTemplate.targetKey(d.shownTarget);
			editor.prompt(player, "Type a short name for this place, letters a-z only (e.g. camp), or - for none.", text -> {
				String name = text.equals("-") ? "" : text.toLowerCase(Locale.ROOT);
				if (!name.isEmpty() && !QuestTemplate.isBuildingName(name)) {
					return "Use letters a-z only, and not a word like giver, place or reward.";
				}
				if (!name.isEmpty() && !name.equals(t.getString(key + ".name")) && PlacesMenu.taken(d, name)) {
					return "Something is already called that.";
				}
				t.set(key + ".name", name.isEmpty() ? null : name);
				return null;
			}, menu::show);
			return;
		}
		case REMOVE_TARGET -> {
			if (d.shownTarget != targetCount(t) || click != ClickType.SHIFT_RIGHT) {
				return;
			}
			t.set(QuestTemplate.targetKey(d.shownTarget), null);
			new PlacesMenu(editor, player).show();
			return;
		}
		case SUBTYPE -> {
			if (t.isConfigurationSection(QuestTemplate.targetKey(d.shownTarget))) {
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
		default -> {
			return;
		}
		}
		menu.draw();
	}
}
