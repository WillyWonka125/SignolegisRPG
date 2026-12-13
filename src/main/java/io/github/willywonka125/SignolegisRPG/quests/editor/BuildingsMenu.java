package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import io.github.willywonka125.SignolegisRPG.quests.generated.QuestTemplate;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * A template's named buildings (template.buildings): the buildings its quest talks about. Two pages in one
 * class: the list (editing == null) and one building, with its types and which town it's in.
 */
class BuildingsMenu extends EditorMenu {

	private static final int KINDS = 20, WHERE = 24, HOW = 40;
	private static final String PATH = "template.buildings";

	private final String editing;

	BuildingsMenu(QuestEditor editor, Player player, String editing) {
		super(editor, player, 54, "Building: " + editing);
		this.editing = editing;
	}

	private static boolean settlementTarget(QuestDraft d) {
		return "settlement".equalsIgnoreCase(d.raw().getString("template.target.place", ""));
	}

	/** @return The towns it can be in: the giver's, and every target that is a settlement. */
	private static List<String> towns(QuestDraft d) {
		List<String> out = new ArrayList<>(List.of("giver"));
		for (int n = 1; n <= QuestTemplate.MAX_TARGETS; n++) {
			if ("settlement".equalsIgnoreCase(d.raw().getString("template." + QuestTemplate.targetKey(n) + ".place", ""))) {
				out.add(QuestTemplate.targetKey(n));
			}
		}
		return out;
	}

	private static List<String> kinds(QuestDraft d, String name) {
		String at = PATH + "." + name + ".kind";
		List<String> kinds = d.raw().isList(at) ? new ArrayList<>(d.raw().getStringList(at))
				: d.raw().isString(at) ? new ArrayList<>(List.of(d.raw().getString(at))) : new ArrayList<>();
		kinds.replaceAll(k -> k.toLowerCase(Locale.ROOT));
		return kinds;
	}

	/** @return "giver", "target", "target2", ..., with the same default as loading the file. */
	private static String where(QuestDraft d, String name) {
		return d.raw().getString(PATH + "." + name + ".in", settlementTarget(d) ? "target" : "giver").toLowerCase(Locale.ROOT);
	}

	@Override
	protected void draw() {
		QuestDraft d = draft();
		if (d == null) {
			return;
		}
		inv.clear();
		List<String> kinds = kinds(d, editing);
		String where = where(d, editing);
		button(KINDS, Material.CRAFTING_TABLE, ChatColor.YELLOW + "Building types",
				kinds.isEmpty() ? ChatColor.RED + "No type picked yet"
						: ChatColor.WHITE + String.join(", then ", kinds.stream().map(Text::pretty).toList()),
				"", ChatColor.GRAY + "The first one you pick is preferred;", ChatColor.GRAY + "the others are fallbacks.",
				ChatColor.DARK_GRAY + "Click to pick");
		button(WHERE, Material.COMPASS, ChatColor.YELLOW + "Which town", ChatColor.WHITE + PlacesMenu.label(d, where),
				towns(d).contains(where) ? ChatColor.GRAY + "The giver's, or a target settlement."
						: ChatColor.RED + "That isn't a settlement: click to change.",
				ChatColor.DARK_GRAY + "Click for the next one");
		button(HOW, Material.OAK_SIGN, ChatColor.AQUA + "Using it in text",
				ChatColor.WHITE + "{" + editing + ".desc}" + ChatColor.GRAY + " e.g. \"the house with the red door\"",
				ChatColor.WHITE + "{" + editing + ".name}" + ChatColor.GRAY + " the building's name",
				ChatColor.GRAY + "Write these in dialogue or descriptions.");
		backButton();
	}

	@Override
	public void handleClick(HumanEntity who, int slot, ClickType click) {
		QuestDraft d = draft();
		if (d == null) {
			return;
		}
		if (slot == BACK_SLOT) {
			new PlacesMenu(editor, player).show();
		} else if (slot == KINDS) {
			new OptionPickerMenu(editor, player, "Pick building types", QuestTemplate.buildingKinds(), o -> null, true,
					() -> kinds(d, editing),
					picked -> d.raw().set(PATH + "." + editing + ".kind", picked.size() == 1 ? picked.get(0) : picked), this::show, 0).show();
		} else if (slot == WHERE) {
			List<String> towns = towns(d);
			d.raw().set(PATH + "." + editing + ".in", towns.get((towns.indexOf(where(d, editing)) + 1) % towns.size()));
			draw();
		}
	}
}
