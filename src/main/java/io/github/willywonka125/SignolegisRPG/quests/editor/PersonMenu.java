package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import io.github.willywonka125.SignolegisRPG.quests.generated.PersonSpec;
import io.github.willywonka125.SignolegisRPG.quests.generated.QuestTemplate;

/** One person of a template (template.people.&lt;name&gt;): where they are, who they can be and their job. */
class PersonMenu extends EditorMenu {

	private static final int WHERE = 20, SOURCE = 22, POOLS = 24, HOW = 40;

	private final String name;
	private final String path;

	PersonMenu(QuestEditor editor, Player player, String name) {
		super(editor, player, 54, "Person: " + name);
		this.name = name;
		this.path = "template.people." + name;
	}

	/** @return Every town and building they could be at. */
	private static List<String> spots(QuestDraft d) {
		List<String> out = new ArrayList<>(List.of("giver"));
		for (int n = 1; n <= QuestTemplate.MAX_TARGETS; n++) {
			if (d.raw().isConfigurationSection("template." + QuestTemplate.targetKey(n))) {
				out.add(QuestTemplate.targetKey(n));
			}
		}
		out.addAll(PlacesMenu.names(d, "buildings"));
		return out;
	}

	@Override
	protected void draw() {
		QuestDraft d = draft();
		if (d == null) {
			return;
		}
		inv.clear();
		String at = d.raw().getString(path + ".at", "giver");
		button(WHERE, Material.COMPASS, ChatColor.YELLOW + "Where they are", ChatColor.WHITE + PlacesMenu.label(d, at),
				spots(d).contains(at) ? ChatColor.GRAY + "A town or building from the list." : ChatColor.RED + "That's gone: pick again.",
				ChatColor.DARK_GRAY + "Click to pick");
		String source = d.raw().getString(path + ".source", PersonSpec.EITHER);
		button(SOURCE, Material.VILLAGER_SPAWN_EGG, ChatColor.YELLOW + "Who plays them",
				ChatColor.WHITE + (source.equals(PersonSpec.EXISTING) ? "Only an NPC already there"
						: source.equals(PersonSpec.SPAWN) ? "A new NPC made for the quest" : "One already there, else a new one"),
				ChatColor.GRAY + "New NPCs are visible to everyone and", ChatColor.GRAY + "leave when the quest is over.",
				ChatColor.DARK_GRAY + "Click to switch");
		List<String> pools = d.raw().getStringList(path + ".pools");
		button(POOLS, Material.CHEST, ChatColor.YELLOW + "Jobs (pools)", ChatColor.WHITE + (pools.isEmpty() ? "Any" : String.join(", ", pools)),
				ChatColor.GRAY + "A new NPC gets the first one.", ChatColor.DARK_GRAY + "Click to pick");
		button(HOW, Material.OAK_SIGN, ChatColor.AQUA + "Using them", ChatColor.WHITE + "{" + name + ".name}" + ChatColor.GRAY + " in text",
				ChatColor.GRAY + "In a Talk or Deliver objective,", ChatColor.GRAY + "click the NPC field to pick them.");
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
		} else if (slot == WHERE) {
			List<String> spots = spots(d);
			List<String> options = spots.stream().map(s -> PlacesMenu.label(d, s)).toList();
			new OptionPickerMenu(editor, player, "Where are they?", options, o -> null, false,
					() -> List.of(PlacesMenu.label(d, d.raw().getString(path + ".at", "giver"))),
					picked -> d.raw().set(path + ".at", spots.get(options.indexOf(picked.get(0)))), this::show, 0).show();
		} else if (slot == SOURCE) {
			int i = PersonSpec.SOURCES.indexOf(d.raw().getString(path + ".source", PersonSpec.EITHER));
			d.raw().set(path + ".source", PersonSpec.SOURCES.get((i + 1) % PersonSpec.SOURCES.size()));
			draw();
		} else if (slot == POOLS) {
			new TemplatePoolsMenu(editor, player, 0, path + ".pools", () -> new PersonMenu(editor, player, name).show(), true).show();
		}
	}
}
