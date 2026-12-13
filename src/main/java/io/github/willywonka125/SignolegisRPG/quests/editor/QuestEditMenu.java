package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.quests.editor.EditorSchemas.EntryKind;
import io.github.willywonka125.SignolegisRPG.util.QuestNPC;
import io.github.willywonka125.SignolegisRPG.util.Text;
import net.citizensnpcs.api.CitizensAPI;
import net.citizensnpcs.api.npc.NPC;

/** One quest's main editor page: basic settings, links to the other pages, Save and Discard. */
class QuestEditMenu extends EditorMenu {

	private static final int INFO_SLOT = 4;
	private static final int NAME_SLOT = 19;
	private static final int DESCRIPTION_SLOT = 20;
	private static final int COMPLETIONS_SLOT = 21;
	private static final int COOLDOWN_SLOT = 22;
	private static final int GIVERS_SLOT = 23;
	private static final int ANNOUNCE_SLOT = 24;
	private static final int ANNOUNCE_REPEAT_SLOT = 25;
	private static final int HIDDEN_SLOT = 28;
	private static final int REQUIREMENTS_SLOT = 29;
	private static final int STAGES_SLOT = 30;
	private static final int REWARDS_SLOT = 31;
	private static final int DIALOGUE_SLOT = 32;
	private static final int LEVEL_SLOT = 33;
	private static final int AUTO_LEVEL_SLOT = 34;
	private static final int QUEST_ITEMS_SLOT = 35;
	private static final int STAGE_TOTAL_SLOT = 37;
	private static final int DISCARD_SLOT = 48;
	private static final int SAVE_SLOT = 50;

	/** Where the shared buttons sit on a template's page, which also holds its offering and target settings. */
	private static final Map<Integer, Integer> TEMPLATE_SLOTS = Map.of(NAME_SLOT, 10, DESCRIPTION_SLOT, 11, DIALOGUE_SLOT, 12,
			STAGES_SLOT, 13, REWARDS_SLOT, 14, REQUIREMENTS_SLOT, 15, QUEST_ITEMS_SLOT, 16, LEVEL_SLOT, 37, AUTO_LEVEL_SLOT, 38,
			STAGE_TOTAL_SLOT, 17);

	QuestEditMenu(QuestEditor editor, Player player) {
		super(editor, player, 54, (editor.getDraft(player).isTemplate() ? "Edit template: " : "Edit quest: ") + editor.getDraft(player).getId());
	}

	@Override
	protected void draw() {
		QuestDraft d = draft();
		if (d == null) {
			return;
		}
		inv.clear();
		if (d.isTemplate()) {
			new TemplatePage(this).draw(d);
		}
		button(INFO_SLOT, Material.BOOK, ChatColor.GOLD + Text.color(d.name),
				ChatColor.DARK_GRAY + "id: " + d.getId(),
				d.isNew() ? ChatColor.GOLD + "New " + (d.isTemplate() ? "template" : "quest") + " (not saved yet)"
						: ChatColor.GRAY + "File: quests/" + (d.isTemplate() ? "templates/" : "") + d.getId() + ".yml",
				"",
				ChatColor.GRAY + "Changes are only live after Save.",
				ChatColor.GRAY + "Closing the menu keeps them; reopen with",
				ChatColor.GRAY + "/sg quest " + (d.isTemplate() ? "template " : "edit ") + d.getId());

		button(at(d, NAME_SLOT), Material.NAME_TAG, ChatColor.YELLOW + "Name",
				ChatColor.WHITE + Text.color(d.name), "", ChatColor.DARK_GRAY + "Click to change");
		List<String> descLore = new ArrayList<>(d.description.isEmpty() ? List.of(ChatColor.DARK_GRAY + "(none)") : wrapped(Text.color(d.description)));
		descLore.add("");
		descLore.add(ChatColor.DARK_GRAY + "Click to change");
		button(at(d, DESCRIPTION_SLOT), Material.PAPER, ChatColor.YELLOW + "Description", descLore);
		// Templates have their own limits under Template settings; generated quests ignore these.
		if (!d.isTemplate()) {
			button(COMPLETIONS_SLOT, Material.REPEATER, ChatColor.YELLOW + "Max completions",
					ChatColor.WHITE + (d.maxCompletions == 0 ? "Unlimited" : String.valueOf(d.maxCompletions)),
					"", ChatColor.DARK_GRAY + "Left-click +1, right-click -1",
					ChatColor.DARK_GRAY + "Shift = 5 at a time; 0 = unlimited");
			button(GIVERS_SLOT, Material.VILLAGER_SPAWN_EGG, ChatColor.YELLOW + "Quest NPCs", giversLore(d));
			button(COOLDOWN_SLOT, Material.CLOCK, ChatColor.YELLOW + "Cooldown",
					ChatColor.WHITE + (d.cooldown == 0 ? "None" : Text.formatDuration(d.cooldown)),
					ChatColor.GRAY + "Wait before it can be repeated.",
					"", ChatColor.DARK_GRAY + "Click to change");
		}
		// Generated quests are never announced or hidden.
		if (!d.isTemplate()) {
			button(ANNOUNCE_SLOT, Material.BELL, ChatColor.YELLOW + "Announce when available",
					ChatColor.WHITE + (d.announce ? "Yes" : "No"),
					ChatColor.GRAY + "Tell players once when they can",
					ChatColor.GRAY + "start it (if an NPC offers it).",
					"", ChatColor.DARK_GRAY + "Click to switch");
			List<String> repeatLore = new ArrayList<>();
			repeatLore.add(ChatColor.WHITE + (d.announceRepeat ? "Yes" : "No"));
			repeatLore.addAll(wrapped("Tell players again each time the cooldown runs out."));
			if (d.announceRepeat && (!d.announce || d.cooldown == 0 || d.maxCompletions == 1)) {
				repeatLore.add(ChatColor.GOLD + "Only works with announcing on, a cooldown, and more than 1 completion.");
			}
			repeatLore.add("");
			repeatLore.add(ChatColor.DARK_GRAY + "Click to switch");
			button(ANNOUNCE_REPEAT_SLOT, Material.NOTE_BLOCK, ChatColor.YELLOW + "Announce again after cooldown", repeatLore);
			List<String> hiddenLore = new ArrayList<>();
			hiddenLore.add(d.hidden ? ChatColor.WHITE + "Yes" : ChatColor.WHITE + "No");
			hiddenLore.addAll(wrapped("Yes = NPCs don't show this quest to a player until they meet its requirements."));
			if (d.hidden && d.prerequisites.isEmpty()) {
				hiddenLore.add(ChatColor.GOLD + "No requirements yet, so it's never hidden.");
			}
			hiddenLore.add("");
			hiddenLore.add(ChatColor.DARK_GRAY + "Click to switch");
			button(HIDDEN_SLOT, d.hidden ? Material.ENDER_EYE : Material.ENDER_PEARL, ChatColor.YELLOW + "Hidden until requirements are met", hiddenLore);
		}
		button(at(d, REQUIREMENTS_SLOT), Material.IRON_BARS, ChatColor.YELLOW + "Requirements",
				ChatColor.WHITE + "" + d.prerequisites.size() + " requirement(s)",
				ChatColor.GRAY + "What a player needs to start it.", "", ChatColor.DARK_GRAY + "Click to edit");
		button(at(d, STAGES_SLOT), Material.BOOKSHELF, ChatColor.YELLOW + "Stages",
				ChatColor.WHITE + "" + d.stages.size() + " stage(s)",
				ChatColor.GRAY + "Done in order; each has objectives.", "", ChatColor.DARK_GRAY + "Click to edit");
		button(at(d, STAGE_TOTAL_SLOT), d.hideStageTotal ? Material.GRAY_DYE : Material.LIME_DYE, ChatColor.YELLOW + "Show total stages",
				ChatColor.WHITE + (d.hideStageTotal ? "No: \"Stage 2\"" : "Yes: \"Stage 2/5\""),
				ChatColor.GRAY + "What players see while doing it.", "", ChatColor.DARK_GRAY + "Click to switch");
		button(at(d, REWARDS_SLOT), Material.DIAMOND, ChatColor.YELLOW + "Rewards",
				ChatColor.WHITE + "" + d.rewards.size() + " reward(s)", "", ChatColor.DARK_GRAY + "Click to edit");
		button(at(d, DIALOGUE_SLOT), Material.OAK_SIGN, ChatColor.YELLOW + "Dialogue",
				ChatColor.WHITE + "" + d.dialogue.size() + " of " + QuestDraft.DIALOGUE_KEYS.length + " lines set",
				ChatColor.GRAY + "What the quest giver says.", "", ChatColor.DARK_GRAY + "Click to edit");

		button(at(d, LEVEL_SLOT), Material.EXPERIENCE_BOTTLE, ChatColor.YELLOW + "Quest level",
				ChatColor.WHITE + (d.isTemplate() && d.levelAuto ? "Auto (zone level)" : "Level " + d.level),
				ChatColor.GRAY + "XP rewards scale with it: a standard",
				ChatColor.GRAY + "quest gives 25% of this level's XP.",
				"", ChatColor.DARK_GRAY + "Left-click +1, right-click -1",
				ChatColor.DARK_GRAY + "Shift = 10 at a time",
				ChatColor.DARK_GRAY + (d.isTemplate() ? "Below 1 = Auto" : ""));

		if (d.isTemplate()) {
			button(at(d, AUTO_LEVEL_SLOT), d.levelAuto ? Material.LIME_DYE : Material.GRAY_DYE, ChatColor.YELLOW + "Auto level",
					ChatColor.WHITE + (d.levelAuto ? "Yes" : "No"),
					ChatColor.GRAY + "Yes = generated quests get the level",
					ChatColor.GRAY + "of the zone they are in.",
					"", ChatColor.DARK_GRAY + "Click to switch");
		}
		int questItems = d.raw().getConfigurationSection("quest_items") == null ? 0 : d.raw().getConfigurationSection("quest_items").getKeys(false).size();
		button(at(d, QUEST_ITEMS_SLOT), Material.AMETHYST_SHARD, ChatColor.YELLOW + "Quest items", ChatColor.WHITE + "" + questItems + " item(s)",
				ChatColor.GRAY + "Special items bosses drop and", ChatColor.GRAY + "Find objectives hide.", "", ChatColor.DARK_GRAY + "Click to edit");
		button(BACK_SLOT, Material.ARROW, ChatColor.YELLOW + (d.isTemplate() ? "All templates" : "All quests"), ChatColor.GRAY + "Your changes are kept.");
		button(DISCARD_SLOT, Material.BARRIER, ChatColor.RED + "Discard changes",
				isArmed(DISCARD_SLOT) ? ChatColor.RED + "" + ChatColor.BOLD + "Click again to discard!" : ChatColor.GRAY + "Click twice to throw your changes away.");
		button(SAVE_SLOT, Material.EMERALD_BLOCK, ChatColor.GREEN + "" + ChatColor.BOLD + "Save",
				ChatColor.GRAY + (d.isTemplate() ? "Checks the template, then installs it." : "Checks the quest, then makes it live."),
				ChatColor.GRAY + (d.isTemplate() ? "Quests already made from it" : "Players on this quest keep their progress"),
				ChatColor.GRAY + (d.isTemplate() ? "don't change." : "on objectives that still exist."));
	}

	private static int at(QuestDraft d, int slot) {
		return d.isTemplate() ? TEMPLATE_SLOTS.getOrDefault(slot, slot) : slot;
	}

	private List<String> giversLore(QuestDraft d) {
		List<String> lore = new ArrayList<>();
		for (NPC npc : CitizensAPI.getNPCRegistry()) {
			QuestNPC trait = npc.getTraitNullable(QuestNPC.class);
			if (trait != null && trait.getQuests().contains(d.getId())) {
				lore.add(ChatColor.WHITE + npc.getName() + ChatColor.DARK_GRAY + " (#" + npc.getId() + ")");
			}
		}
		if (lore.isEmpty()) {
			lore.add(ChatColor.DARK_GRAY + "(no NPC offers it)");
		}
		if (lore.size() > LISTED) {
			int more = lore.size() - LISTED;
			lore.subList(LISTED, lore.size()).clear();
			lore.add(ChatColor.GRAY + "... and " + more + " more");
		}
		lore.add("");
		if (d.isNew()) {
			lore.add(ChatColor.GRAY + "Save the quest first, then click here");
			lore.add(ChatColor.GRAY + "to pick NPCs that offer it.");
		} else {
			lore.add(ChatColor.DARK_GRAY + "Click, then right-click an NPC to add/remove it.");
			lore.add(ChatColor.DARK_GRAY + "(This applies right away, not on Save.)");
		}
		return lore;
	}

	@Override
	public void handleClick(HumanEntity who, int slot, ClickType click) {
		QuestDraft d = draft();
		if (d == null) {
			return;
		}
		if (d.isTemplate() && slot != BACK_SLOT && slot != DISCARD_SLOT && slot != SAVE_SLOT) {
			Integer shared = TEMPLATE_SLOTS.entrySet().stream().filter(e -> e.getValue() == slot).map(Map.Entry::getKey).findFirst().orElse(null);
			if (shared == null) {
				new TemplatePage(this).click(d, slot, click);
				return;
			}
			handle(d, shared, click);
			return;
		}
		handle(d, slot, click);
	}

	private void handle(QuestDraft d, int slot, ClickType click) {
		switch (slot) {
		case NAME_SLOT -> editor.prompt(player, "Type the quest's name.", text -> {
			d.name = text;
			return null;
		}, reopen());
		case DESCRIPTION_SLOT -> editor.prompt(player, "Type the quest's description (shown in menus). Type '-' for none.", text -> {
			d.description = text.equals("-") ? "" : text;
			return null;
		}, reopen());
		case COMPLETIONS_SLOT -> {
			int step = click.isShiftClick() ? 5 : 1;
			d.maxCompletions = Math.max(0, d.maxCompletions + (click.isRightClick() ? -step : step));
			draw();
		}
		case QUEST_ITEMS_SLOT -> new QuestItemsMenu(editor, player).show();
		case STAGE_TOTAL_SLOT -> {
			d.hideStageTotal = !d.hideStageTotal;
			draw();
		}
		case AUTO_LEVEL_SLOT -> {
			if (d.isTemplate()) {
				d.levelAuto = !d.levelAuto;
				draw();
			}
		}
		case LEVEL_SLOT -> {
			int step = click.isShiftClick() ? 10 : 1;
			int level = (d.isTemplate() && d.levelAuto ? 0 : d.level) + (click.isRightClick() ? -step : step);
			d.levelAuto = d.isTemplate() && level < 1; // counting down past 1 goes back to Auto
			d.level = Math.max(1, level);
			draw();
		}
		case COOLDOWN_SLOT -> editor.prompt(player, "Type the cooldown: seconds, or e.g. 30m, 12h, 1d. 0 = none.", text -> {
			long seconds = Text.parseDuration(text);
			if (seconds < 0) {
				return "That's not a time (examples: 90, 30m, 12h, 1d).";
			}
			d.cooldown = seconds;
			return null;
		}, reopen());
		case GIVERS_SLOT -> {
			if (d.isNew()) {
				return;
			}
			editor.pickNpc(player, "Which NPC should offer (or stop offering) '" + d.getId() + "'?", npc -> {
				QuestNPC trait = npc.getOrAddTrait(QuestNPC.class);
				if (trait.addQuest(d.getId())) {
					Chat.send(player, ChatColor.GREEN + npc.getName() + " now offers this quest.");
				} else {
					trait.removeQuest(d.getId());
					if (trait.getQuests().isEmpty()) {
						npc.removeTrait(QuestNPC.class);
					}
					Chat.send(player, ChatColor.YELLOW + npc.getName() + " no longer offers this quest.");
				}
			}, reopen());
		}
		case ANNOUNCE_SLOT -> {
			d.announce = !d.announce;
			draw();
		}
		case ANNOUNCE_REPEAT_SLOT -> {
			d.announceRepeat = !d.announceRepeat;
			draw();
		}
		case HIDDEN_SLOT -> {
			d.hidden = !d.hidden;
			draw();
		}
		case REQUIREMENTS_SLOT -> new EntryListMenu(editor, player, EntryKind.CONDITION).show();
		case STAGES_SLOT -> new StageListMenu(editor, player).show();
		case REWARDS_SLOT -> new EntryListMenu(editor, player, EntryKind.REWARD).show();
		case DIALOGUE_SLOT -> new DialogueMenu(editor, player).show();
		case BACK_SLOT -> listMenu(d).show();
		case DISCARD_SLOT -> {
			if (confirmClick(DISCARD_SLOT)) {
				editor.discard(player);
				listMenu(d).show();
			} else {
				draw();
			}
		}
		case SAVE_SLOT -> {
			if (editor.save(player)) {
				listMenu(d).show();
			}
		}
		default -> { }
		}
	}

	private EditorMenu listMenu(QuestDraft d) {
		return d.isTemplate() ? new TemplateListMenu(editor, player, 0) : new QuestListEditMenu(editor, player, 0);
	}
}
