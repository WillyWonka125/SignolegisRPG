package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * Every file in quests/templates (45 per page), plus New template.
 * Left-click = edit, shift + right-click = delete (asks for /sg confirm).
 */
class TemplateListMenu extends EditorMenu {

	private static final int PER_PAGE = 45;

	private final int page;
	private final List<String> ids = new ArrayList<>();

	TemplateListMenu(QuestEditor editor, Player player, int page) {
		super(editor, player, 54, "Quest templates");
		this.page = page;
	}

	@Override
	protected void draw() {
		inv.clear();
		ids.clear();
		File[] files = editor.getPlugin().getGeneratedQuests().getTemplateFolder().listFiles((d, n) -> n.endsWith(".yml"));
		if (files != null) {
			Arrays.sort(files);
			for (File f : files) {
				ids.add(f.getName().substring(0, f.getName().length() - 4));
			}
		}
		QuestDraft draft = editor.getDraft(player);
		for (int i = 0; i < PER_PAGE && page * PER_PAGE + i < ids.size(); i++) {
			String id = ids.get(page * PER_PAGE + i);
			boolean loaded = editor.getPlugin().getGeneratedQuests().getTemplates().containsKey(id);
			YamlConfiguration yml = YamlConfiguration.loadConfiguration(
					new File(editor.getPlugin().getGeneratedQuests().getTemplateFolder(), id + ".yml"));
			List<String> lore = new ArrayList<>();
			lore.add(ChatColor.DARK_GRAY + "id: " + id);
			lore.add(ChatColor.GRAY + "pools: " + String.join(", ", yml.getStringList("template.pools")));
			lore.add(loaded ? ChatColor.GREEN + "Loaded" : ChatColor.RED + "Not loaded (broken or left out; see console)");
			if (draft != null && draft.isTemplate() && draft.getId().equals(id)) {
				lore.add(ChatColor.GOLD + "You have unsaved changes");
			}
			lore.add("");
			lore.add(ChatColor.DARK_GRAY + "Left-click to edit");
			lore.add(ChatColor.DARK_GRAY + "Right-click to copy");
			lore.add(ChatColor.DARK_GRAY + "Shift + right-click to delete");
			button(i, loaded ? Material.WRITABLE_BOOK : Material.BARRIER, ChatColor.GOLD + Text.color(yml.getString("name", id)), lore);
		}
		pageButtons(page, PER_PAGE, ids.size());
		button(ADD_SLOT, Material.LIME_DYE, ChatColor.GREEN + "New template", ChatColor.GRAY + "You'll be asked for its id.");
		button(53, Material.BOOK, ChatColor.AQUA + "Ordinary quests", ChatColor.GRAY + "Back to the quest list.");
		if (draft != null && draft.isNew() && draft.isTemplate()) {
			button(BACK_SLOT, Material.WRITABLE_BOOK, ChatColor.GOLD + "Unsaved new template: " + draft.getId(),
					ChatColor.GRAY + "Click to keep editing it.");
		}
	}

	@Override
	public void handleClick(HumanEntity who, int slot, ClickType click) {
		if (slot == PREV_SLOT && page > 0) {
			new TemplateListMenu(editor, player, page - 1).show();
			return;
		}
		if (slot == NEXT_SLOT && (page + 1) * PER_PAGE < ids.size()) {
			new TemplateListMenu(editor, player, page + 1).show();
			return;
		}
		if (slot == 53) {
			new QuestListEditMenu(editor, player, 0).show();
			return;
		}
		if (slot == ADD_SLOT) {
			String[] chosen = new String[1];
			editor.prompt(player, "Type the new template's id (a-z, 0-9 and _, e.g. lost_ring).", text -> {
				String id = text.toLowerCase();
				if (!editor.checkNewTemplateId(player, id)) {
					return "Pick another id.";
				}
				chosen[0] = id;
				return null;
			}, () -> {
				if (chosen[0] != null) {
					editor.createTemplate(player, chosen[0]);
				} else {
					show();
				}
			});
			return;
		}
		QuestDraft draft = editor.getDraft(player);
		if (slot == BACK_SLOT && draft != null && draft.isNew() && draft.isTemplate()) {
			new QuestEditMenu(editor, player).show();
			return;
		}
		if (slot >= PER_PAGE || page * PER_PAGE + slot >= ids.size()) {
			return;
		}
		String id = ids.get(page * PER_PAGE + slot);
		if (click == ClickType.LEFT) {
			editor.editTemplate(player, id);
		} else if (click == ClickType.RIGHT) {
			String[] chosen = new String[1];
			editor.prompt(player, "Type the id for the copy of '" + id + "'.", text -> {
				String newId = text.toLowerCase();
				if (!editor.checkNewTemplateId(player, newId)) {
					return "Pick another id.";
				}
				chosen[0] = newId;
				return null;
			}, () -> {
				if (chosen[0] != null) {
					editor.copyTemplate(player, id, chosen[0]);
				} else {
					show();
				}
			});
		} else if (click == ClickType.SHIFT_RIGHT) {
			player.closeInventory();
			editor.deleteTemplate(player, id);
		}
	}
}
