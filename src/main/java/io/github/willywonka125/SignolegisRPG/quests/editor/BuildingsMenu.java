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

	private static final int PER_PAGE = 45;
	private static final int KINDS = 20, WHERE = 24, HOW = 40;
	private static final String PATH = "template.buildings";

	private final String editing;
	private final List<String> names = new ArrayList<>();

	BuildingsMenu(QuestEditor editor, Player player) {
		this(editor, player, null);
	}

	private BuildingsMenu(QuestEditor editor, Player player, String editing) {
		super(editor, player, 54, editing == null ? "Named buildings" : "Building: " + editing);
		this.editing = editing;
	}

	private static boolean settlementTarget(QuestDraft d) {
		return "settlement".equalsIgnoreCase(d.raw().getString("template.target.place", ""));
	}

	private static List<String> kinds(QuestDraft d, String name) {
		String at = PATH + "." + name + ".kind";
		List<String> kinds = d.raw().isList(at) ? new ArrayList<>(d.raw().getStringList(at))
				: d.raw().isString(at) ? new ArrayList<>(List.of(d.raw().getString(at))) : new ArrayList<>();
		kinds.replaceAll(k -> k.toLowerCase(Locale.ROOT));
		return kinds;
	}

	/** @return "target" or "giver", with the same default as loading the file. */
	private static String where(QuestDraft d, String name) {
		return d.raw().getString(PATH + "." + name + ".in", settlementTarget(d) ? "target" : "giver").toLowerCase(Locale.ROOT);
	}

	private static List<String> about(QuestDraft d, String name) {
		List<String> lore = new ArrayList<>();
		List<String> kinds = kinds(d, name);
		lore.add(kinds.isEmpty() ? ChatColor.RED + "No type picked yet"
				: ChatColor.WHITE + String.join(", then ", kinds.stream().map(Text::pretty).toList()));
		boolean target = where(d, name).equals("target");
		lore.add(ChatColor.GRAY + "In " + (target ? "the target settlement" : "the quest giver's town"));
		if (target && !settlementTarget(d)) {
			lore.add(ChatColor.RED + "The target place isn't a settlement.");
		}
		return lore;
	}

	@Override
	protected void draw() {
		QuestDraft d = draft();
		if (d == null) {
			return;
		}
		inv.clear();
		if (editing == null) {
			names.clear();
			ConfigurationSection all = d.raw().getConfigurationSection(PATH);
			if (all != null) {
				names.addAll(all.getKeys(false));
			}
			for (int i = 0; i < PER_PAGE && i < names.size(); i++) {
				List<String> lore = about(d, names.get(i));
				lore.add("");
				lore.add(ChatColor.DARK_GRAY + "Left-click to edit");
				lore.add(deleteHint(i));
				button(i, Material.BRICKS, ChatColor.YELLOW + names.get(i), lore);
			}
			button(ADD_SLOT, Material.LIME_DYE, ChatColor.GREEN + "Add building", ChatColor.GRAY + "You'll be asked to name it.");
			backButton();
			return;
		}
		List<String> kindLore = new ArrayList<>(about(d, editing));
		kindLore.add("");
		kindLore.add(ChatColor.GRAY + "The first one you pick is preferred;");
		kindLore.add(ChatColor.GRAY + "the others are fallbacks.");
		kindLore.add(ChatColor.DARK_GRAY + "Click to pick");
		button(KINDS, Material.CRAFTING_TABLE, ChatColor.YELLOW + "Building types", kindLore);
		boolean target = where(d, editing).equals("target");
		button(WHERE, Material.COMPASS, ChatColor.YELLOW + "Which town",
				ChatColor.WHITE + (target ? "The target settlement" : "The quest giver's town"),
				settlementTarget(d) ? ChatColor.DARK_GRAY + "Click to switch"
						: ChatColor.GRAY + "Pick a settlement target to use it here.");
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
		if (editing == null) {
			if (slot == BACK_SLOT) {
				new QuestEditMenu(editor, player).show();
			} else if (slot == ADD_SLOT) {
				add(d);
			} else if (slot < names.size() && slot < PER_PAGE) {
				if (click == ClickType.SHIFT_RIGHT) {
					if (confirmClick(slot)) {
						d.raw().set(PATH + "." + names.get(slot), null);
					}
					draw();
				} else {
					new BuildingsMenu(editor, player, names.get(slot)).show();
				}
			}
			return;
		}
		if (slot == BACK_SLOT) {
			new BuildingsMenu(editor, player).show();
		} else if (slot == KINDS) {
			new OptionPickerMenu(editor, player, "Pick building types", QuestTemplate.buildingKinds(), o -> null, true,
					() -> kinds(d, editing),
					picked -> d.raw().set(PATH + "." + editing + ".kind", picked.size() == 1 ? picked.get(0) : picked), this::show, 0).show();
		} else if (slot == WHERE && settlementTarget(d)) {
			d.raw().set(PATH + "." + editing + ".in", where(d, editing).equals("target") ? "giver" : "target");
			draw();
		} else if (slot == WHERE && where(d, editing).equals("target")) {
			d.raw().set(PATH + "." + editing + ".in", "giver");
			draw();
		}
	}

	private void add(QuestDraft d) {
		if (names.size() >= PER_PAGE) {
			return;
		}
		String[] chosen = new String[1];
		editor.prompt(player, "Type a short name for the building, letters a-z only (e.g. tavern). It becomes {tavern.desc}.", text -> {
			String name = text.toLowerCase(Locale.ROOT);
			if (!QuestTemplate.isBuildingName(name)) {
				return "Use letters a-z only, and not a word like giver, place or reward.";
			}
			if (!d.raw().contains(PATH + "." + name)) {
				d.raw().set(PATH + "." + name + ".kind", "inn");
			}
			chosen[0] = name;
			return null;
		}, () -> new BuildingsMenu(editor, player, chosen[0]).show());
	}
}
