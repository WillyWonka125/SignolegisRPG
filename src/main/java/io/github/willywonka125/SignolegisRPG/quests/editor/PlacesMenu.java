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

import io.github.willywonka125.SignolegisRPG.quests.generated.OtherNpcSpec;
import io.github.willywonka125.SignolegisRPG.quests.generated.PersonSpec;
import io.github.willywonka125.SignolegisRPG.quests.generated.QuestTemplate;
import io.github.willywonka125.SignolegisRPG.util.Text;

/** Everywhere and everyone a template's quest talks about: towns, buildings in them, people in those. */
class PlacesMenu extends EditorMenu {

	private static final int HOME = 0, ADD_TOWN = 8, BUILDINGS = 9, ADD_BUILDING = 26, PEOPLE = 27, ADD_PERSON = 44;

	private final List<String> buildings = new ArrayList<>();
	/** Person names; an "other NPC" is its number ("1".."4"). */
	private final List<String> people = new ArrayList<>();

	PlacesMenu(QuestEditor editor, Player player) {
		super(editor, player, 54, "Places & People");
	}

	/** @return The names of the template's entries under template.&lt;section&gt;. */
	static List<String> names(QuestDraft d, String section) {
		ConfigurationSection s = d.raw().getConfigurationSection("template." + section);
		return s == null ? new ArrayList<>() : new ArrayList<>(s.getKeys(false));
	}

	/** @return The other NPCs (1-4) the template has settings for or talks about. */
	static List<Integer> otherNpcs(QuestDraft d) {
		String text = d.toYaml().saveToString();
		List<Integer> out = new ArrayList<>();
		for (int n = 1; n <= OtherNpcSpec.MAX; n++) {
			if (d.raw().isConfigurationSection("template." + OtherNpcSpec.key(n)) || text.contains("{" + OtherNpcSpec.prefix(n) + ".")) {
				out.add(n);
			}
		}
		return out;
	}

	/** @return e.g. "Target 2 (camp)" for "target2", "The giver's town" for "giver", or a building's name. */
	static String label(QuestDraft d, String at) {
		if (at.equals("giver")) {
			return "The giver's town";
		}
		if (!at.startsWith("target")) {
			return at;
		}
		String name = d.raw().getString("template." + at + ".name", "");
		return "Target " + (at.length() == 6 ? "1" : at.substring(6)) + (name.isEmpty() ? "" : " (" + name + ")");
	}

	/** @return true if a town, building or person is already called this. */
	static boolean taken(QuestDraft d, String name) {
		for (int n = 1; n <= QuestTemplate.MAX_TARGETS; n++) {
			if (name.equals(d.raw().getString("template." + QuestTemplate.targetKey(n) + ".name"))) {
				return true;
			}
		}
		return names(d, "buildings").contains(name) || names(d, "people").contains(name);
	}

	@Override
	protected void draw() {
		QuestDraft d = draft();
		if (d == null) {
			return;
		}
		inv.clear();
		button(HOME, Material.RED_BED, ChatColor.GOLD + "The giver's town", ChatColor.GRAY + "Always there.");
		int towns = towns(d);
		for (int n = 1; n <= towns; n++) {
			String key = QuestTemplate.targetKey(n);
			ConfigurationSection s = d.raw().getConfigurationSection("template." + key);
			button(HOME + n, Material.COMPASS, ChatColor.YELLOW + label(d, key),
					ChatColor.WHITE + Text.pretty(s.getString("place", "?")),
					ChatColor.GRAY + "Text: {" + QuestTemplate.placePrefix(n) + ".name}", ChatColor.DARK_GRAY + "Click to edit");
		}
		if (towns < QuestTemplate.MAX_TARGETS) {
			button(ADD_TOWN, Material.LIME_DYE, ChatColor.GREEN + "Add a target place",
					ChatColor.GRAY + "A settlement, site, dungeon...");
		}
		buildings.clear();
		buildings.addAll(names(d, "buildings"));
		for (int i = 0; i < buildings.size() && BUILDINGS + i < ADD_BUILDING; i++) {
			String name = buildings.get(i);
			String in = d.raw().getString("template.buildings." + name + ".in",
					"settlement".equalsIgnoreCase(d.raw().getString("template.target.place", "")) ? "target" : "giver");
			button(BUILDINGS + i, Material.BRICKS, ChatColor.YELLOW + name,
					ChatColor.GRAY + "Building in " + label(d, in.toLowerCase(Locale.ROOT)), ChatColor.GRAY + "Text: {" + name + ".desc}",
					"", ChatColor.DARK_GRAY + "Left-click to edit", deleteHint(BUILDINGS + i));
		}
		if (buildings.size() < ADD_BUILDING - BUILDINGS) {
			button(ADD_BUILDING, Material.LIME_DYE, ChatColor.GREEN + "Add a building", ChatColor.GRAY + "You'll be asked to name it.");
		}
		people.clear();
		people.addAll(names(d, "people"));
		otherNpcs(d).forEach(n -> people.add(String.valueOf(n)));
		for (int i = 0; i < people.size() && PEOPLE + i < ADD_PERSON; i++) {
			String name = people.get(i);
			boolean other = Character.isDigit(name.charAt(0));
			String shown = other ? OtherNpcSpec.prefix(Integer.parseInt(name)) : name;
			button(PEOPLE + i, other ? Material.VILLAGER_SPAWN_EGG : Material.PLAYER_HEAD, ChatColor.YELLOW + shown,
					ChatColor.GRAY + (other ? "A quest giver anywhere near the giver"
							: "At " + label(d, d.raw().getString("template.people." + name + ".at", "giver"))),
					ChatColor.GRAY + "Text: {" + shown + ".name}", "", ChatColor.DARK_GRAY + "Left-click to edit",
					deleteHint(PEOPLE + i));
		}
		if (people.size() < ADD_PERSON - PEOPLE) {
			button(ADD_PERSON, Material.LIME_DYE, ChatColor.GREEN + "Add a person", ChatColor.GRAY + "You'll be asked to name them.");
		}
		backButton();
	}

	private static int towns(QuestDraft d) {
		ConfigurationSection t = d.raw().getConfigurationSection("template");
		return t == null || !t.isConfigurationSection("target") ? 0 : TemplatePage.targetCount(t);
	}

	@Override
	public void handleClick(HumanEntity who, int slot, ClickType click) {
		QuestDraft d = draft();
		if (d == null) {
			return;
		}
		int towns = towns(d);
		if (slot == BACK_SLOT) {
			new QuestEditMenu(editor, player).show();
		} else if (slot > HOME && slot <= towns) {
			d.shownTarget = slot;
			new TownMenu(editor, player).show();
		} else if (slot == ADD_TOWN && towns < QuestTemplate.MAX_TARGETS) {
			d.raw().set("template." + QuestTemplate.targetKey(towns + 1) + ".place", "settlement");
			d.shownTarget = towns + 1;
			new TownMenu(editor, player).show();
		} else if (slot >= BUILDINGS && slot < BUILDINGS + buildings.size() && slot < ADD_BUILDING) {
			entry(slot, click, "template.buildings." + buildings.get(slot - BUILDINGS),
					() -> new BuildingsMenu(editor, player, buildings.get(slot - BUILDINGS)).show());
		} else if (slot == ADD_BUILDING) {
			add("building", "tavern", name -> {
				d.raw().set("template.buildings." + name + ".kind", "inn");
				new BuildingsMenu(editor, player, name).show();
			});
		} else if (slot >= PEOPLE && slot < PEOPLE + people.size() && slot < ADD_PERSON) {
			String name = people.get(slot - PEOPLE);
			if (Character.isDigit(name.charAt(0))) {
				int n = Integer.parseInt(name);
				entry(slot, click, "template." + OtherNpcSpec.key(n), () -> new OtherNpcMenu(editor, player, n, this::show).show());
			} else {
				entry(slot, click, "template.people." + name, () -> new PersonMenu(editor, player, name).show());
			}
		} else if (slot == ADD_PERSON) {
			add("person", "smuggler", name -> {
				d.raw().set("template.people." + name + ".at", "giver");
				d.raw().set("template.people." + name + ".source", PersonSpec.EITHER);
				new PersonMenu(editor, player, name).show();
			});
		}
	}

	private void entry(int slot, ClickType click, String path, Runnable open) {
		QuestDraft d = draft();
		if (click == ClickType.SHIFT_RIGHT) {
			if (confirmClick(slot)) {
				d.raw().set(path, null);
			}
			draw();
		} else {
			open.run();
		}
	}

	private void add(String what, String example, java.util.function.Consumer<String> create) {
		String[] chosen = new String[1];
		editor.prompt(player, "Type a short name for the " + what + ", letters a-z only (e.g. " + example + "). It becomes {"
				+ example + ".name}.", text -> {
					String name = text.toLowerCase(Locale.ROOT);
					if (!QuestTemplate.isBuildingName(name)) {
						return "Use letters a-z only, and not a word like giver, place or reward.";
					}
					if (draft() != null && taken(draft(), name)) {
						return "Something is already called that.";
					}
					chosen[0] = name;
					return null;
				}, () -> {
					if (chosen[0] != null && draft() != null) {
						create.accept(chosen[0]);
					} else {
						show();
					}
				});
	}
}
