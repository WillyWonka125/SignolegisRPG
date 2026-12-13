package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.util.List;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

/**
 * Settings for "another NPC" in a template (template.other_npc): how far from the quest giver it may be,
 * whether to take the closest one, and which jobs (pools) it may have.
 */
class OtherNpcMenu extends EditorMenu {

	private static final int MIN = 20, MAX = 22, CLOSEST = 24, POOLS = 31;
	private static final String PATH = "template.other_npc";

	private final Runnable back;

	OtherNpcMenu(QuestEditor editor, Player player, Runnable back) {
		super(editor, player, 54, "Another NPC");
		this.back = back;
	}

	private ConfigurationSection spec(QuestDraft d) {
		ConfigurationSection s = d.raw().getConfigurationSection(PATH);
		if (s == null) {
			s = d.raw().createSection(PATH);
			s.set("min_distance", 0);
			s.set("max_distance", 500);
			s.set("closest", false);
		}
		return s;
	}

	@Override
	protected void draw() {
		QuestDraft d = draft();
		if (d == null) {
			return;
		}
		inv.clear();
		ConfigurationSection s = spec(d);
		String how = ChatColor.DARK_GRAY + "Left +10, right -10, shift = 50";
		button(MIN, Material.LEAD, ChatColor.YELLOW + "Min distance", ChatColor.WHITE + String.valueOf(s.getInt("min_distance", 0)),
				ChatColor.GRAY + "Blocks from the quest giver.", ChatColor.GRAY + "Closer NPCs are never picked.", how);
		button(MAX, Material.LEAD, ChatColor.YELLOW + "Max distance", ChatColor.WHITE + String.valueOf(s.getInt("max_distance", 500)),
				ChatColor.GRAY + "Blocks from the quest giver.", ChatColor.GRAY + "Further NPCs are never picked.", how);
		button(CLOSEST, Material.COMPASS, ChatColor.YELLOW + "Select closest NPC", ChatColor.WHITE + (s.getBoolean("closest") ? "Yes" : "No (random)"),
				ChatColor.GRAY + "Yes = the closest NPC that fits the", ChatColor.GRAY + "distances. No = a random one that fits.",
				ChatColor.DARK_GRAY + "Click to switch");
		List<String> pools = s.getStringList("pools");
		button(POOLS, Material.CHEST, ChatColor.YELLOW + "Professions (pools)", ChatColor.WHITE + (pools.isEmpty() ? "Any quest giver" : String.join(", ", pools)),
				ChatColor.GRAY + "Which jobs the NPC may have.", ChatColor.DARK_GRAY + "Click to pick");
		button(40, Material.PAPER, ChatColor.GRAY + "If no NPC fits when the quest is made,",
				ChatColor.GRAY + "this template is skipped for that giver.");
		backButton();
	}

	@Override
	public void handleClick(HumanEntity who, int slot, ClickType click) {
		QuestDraft d = draft();
		if (d == null) {
			return;
		}
		ConfigurationSection s = spec(d);
		int step = (click.isShiftClick() ? 50 : 10) * (click.isRightClick() ? -1 : 1);
		switch (slot) {
		case BACK_SLOT -> {
			back.run();
			return;
		}
		case MIN -> s.set("min_distance", Math.max(0, Math.min(s.getInt("min_distance", 0) + step, s.getInt("max_distance", 500) - 1)));
		case MAX -> s.set("max_distance", Math.max(s.getInt("min_distance", 0) + 1, Math.min(s.getInt("max_distance", 500) + step, 4000)));
		case CLOSEST -> s.set("closest", !s.getBoolean("closest"));
		case POOLS -> {
			new TemplatePoolsMenu(editor, player, 0, PATH + ".pools", () -> new OtherNpcMenu(editor, player, back).show(), true).show();
			return;
		}
		default -> {
			return;
		}
		}
		draw();
	}
}
