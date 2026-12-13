package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import io.github.willywonka125.SignolegisRPG.util.Text;

/** Picks the subtypes of a template's target place (e.g. town and city): click to switch each on or off. */
class TemplateSubtypeMenu extends EditorMenu {

	/** Settlement building kinds: the PoiKind entries before the countryside ones. */
	static final List<String> BUILDING_KINDS = java.util.Arrays.stream(io.github.willywonka125.SignolegisRPG.worldgen.api.PoiKind.values())
			.takeWhile(k -> k != io.github.willywonka125.SignolegisRPG.worldgen.api.PoiKind.ROADSIDE_INN)
			.map(k -> k.name().toLowerCase(java.util.Locale.ROOT)).toList();
	private static final Map<String, List<String>> SUBTYPES = Map.of(
			"settlement", List.of("hamlet", "village", "town", "city", "capitol", "ruins"),
			"dungeon", List.of("crypt", "deep"),
			"building", BUILDING_KINDS,
			"site", List.of("inn", "farmstead", "windmill", "cottage", "wizard_tower", "shrine", "lookout", "stone_circle",
					"graveyard", "mine", "bandit_camp", "ruin"));
	private static final int ANY_SLOT = 49;

	TemplateSubtypeMenu(QuestEditor editor, Player player) {
		super(editor, player, 54, "Target subtypes");
	}

	private List<String> chosen(QuestDraft d) {
		var raw = d.raw();
		String path = path(d) + ".subtype";
		List<String> list = raw.isList(path) ? new ArrayList<>(raw.getStringList(path))
				: raw.isString(path) ? new ArrayList<>(List.of(raw.getString(path))) : new ArrayList<>();
		list.replaceAll(s -> s.toLowerCase(Locale.ROOT));
		return list;
	}

	/** The settings of the target the template page is showing. */
	private static String path(QuestDraft d) {
		return "template." + io.github.willywonka125.SignolegisRPG.quests.generated.QuestTemplate.targetKey(d.shownTarget);
	}

	private List<String> options(QuestDraft d) {
		return SUBTYPES.getOrDefault(String.valueOf(d.raw().getString(path(d) + ".place", "")).toLowerCase(Locale.ROOT), List.of());
	}

	@Override
	protected void draw() {
		QuestDraft d = draft();
		if (d == null) {
			return;
		}
		inv.clear();
		List<String> chosen = chosen(d);
		List<String> options = options(d);
		for (int i = 0; i < options.size() && i < 45; i++) {
			boolean on = chosen.contains(options.get(i));
			button(i, on ? Material.LIME_DYE : Material.GRAY_DYE, (on ? ChatColor.GREEN : ChatColor.GRAY) + Text.pretty(options.get(i)),
					on ? ChatColor.GREEN + "On" : ChatColor.DARK_GRAY + "Off", "", ChatColor.DARK_GRAY + "Click to switch");
		}
		if (options.isEmpty()) {
			button(22, Material.BARRIER, ChatColor.GRAY + "This kind of place has no subtypes.");
		}
		button(ANY_SLOT, chosen.isEmpty() ? Material.LIME_DYE : Material.GRAY_DYE, ChatColor.YELLOW + "Any subtype",
				ChatColor.GRAY + "Click to switch all of them off.", ChatColor.GRAY + "Nothing chosen = any subtype.");
		backButton();
	}

	@Override
	public void handleClick(HumanEntity who, int slot, ClickType click) {
		QuestDraft d = draft();
		if (d == null) {
			return;
		}
		if (slot == BACK_SLOT) {
			new QuestEditMenu(editor, player).show();
			return;
		}
		List<String> chosen = chosen(d);
		if (slot == ANY_SLOT) {
			chosen.clear();
		} else if (slot < options(d).size() && slot < 45) {
			String s = options(d).get(slot);
			if (!chosen.remove(s)) {
				chosen.add(s);
			}
		} else {
			return;
		}
		d.raw().set(path(d) + ".subtype", chosen.isEmpty() ? null : chosen);
		draw();
	}
}
