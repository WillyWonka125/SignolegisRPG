package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import io.github.willywonka125.SignolegisRPG.quests.QuestRegister;

/** Picks a template's pools (giver jobs): click a pool to switch it on or off, or create a new one. */
class TemplatePoolsMenu extends EditorMenu {

	private static final int PER_PAGE = 45;
	/** The giver jobs that exist by default. */
	private static final List<String> KNOWN = List.of("default", "innkeeper", "priest", "blacksmith", "merchant", "librarian",
			"steward", "guard", "watchman", "wizard", "farmer", "miller", "herder", "woodcutter", "miner", "gravedigger", "elder",
			"baker", "apothecary", "watch_captain", "stablehand", "fisherman", "bishop", "chancellor", "master", "servant");

	private final int page;
	/** Where the pool list is kept in the file, e.g. template.pools. */
	private final String path;
	/** Reopens the menu this one came from. */
	private final Runnable back;
	/** true = the list may be empty (meaning any); false = at least "default" stays on. */
	private final boolean mayBeEmpty;
	private final List<String> all = new ArrayList<>();

	TemplatePoolsMenu(QuestEditor editor, Player player, int page) {
		this(editor, player, page, "template.pools", () -> new TemplateSettingsMenu(editor, player).show(), false);
	}

	TemplatePoolsMenu(QuestEditor editor, Player player, int page, String path, Runnable back, boolean mayBeEmpty) {
		super(editor, player, 54, "Template pools");
		this.page = page;
		this.path = path;
		this.back = back;
		this.mayBeEmpty = mayBeEmpty;
	}

	private List<String> chosen(QuestDraft d) {
		List<String> list = d.raw().isList(path) ? new ArrayList<>(d.raw().getStringList(path))
				: d.raw().isString(path) ? new ArrayList<>(List.of(d.raw().getString(path))) : new ArrayList<>();
		list.replaceAll(p -> p.toLowerCase(Locale.ROOT));
		return list;
	}

	@Override
	protected void draw() {
		QuestDraft d = draft();
		if (d == null) {
			return;
		}
		inv.clear();
		List<String> chosen = chosen(d);
		TreeSet<String> names = new TreeSet<>(KNOWN);
		names.addAll(chosen);
		File[] files = editor.getPlugin().getGeneratedQuests().getTemplateFolder().listFiles((dir, n) -> n.endsWith(".yml"));
		if (files != null) {
			for (File f : files) {
				YamlConfiguration yml = YamlConfiguration.loadConfiguration(f);
				for (String p : yml.getStringList("template.pools")) {
					names.add(p.toLowerCase(Locale.ROOT));
				}
			}
		}
		all.clear();
		all.addAll(names);
		for (int i = 0; i < PER_PAGE && page * PER_PAGE + i < all.size(); i++) {
			String pool = all.get(page * PER_PAGE + i);
			boolean on = chosen.contains(pool);
			button(i, on ? Material.LIME_DYE : Material.GRAY_DYE, (on ? ChatColor.GREEN : ChatColor.GRAY) + pool,
					on ? ChatColor.GREEN + "On" : ChatColor.DARK_GRAY + "Off", "", ChatColor.DARK_GRAY + "Click to switch");
		}
		pageButtons(page, PER_PAGE, all.size());
		button(ADD_SLOT, Material.NETHER_STAR, ChatColor.GREEN + "Create new pool", ChatColor.GRAY + "Type a name; it's switched on.");
		backButton();
	}

	@Override
	public void handleClick(HumanEntity who, int slot, ClickType click) {
		QuestDraft d = draft();
		if (d == null) {
			return;
		}
		if (slot == BACK_SLOT) {
			back.run();
			return;
		}
		if (slot == PREV_SLOT && page > 0) {
			new TemplatePoolsMenu(editor, player, page - 1, path, back, mayBeEmpty).show();
			return;
		}
		if (slot == NEXT_SLOT && (page + 1) * PER_PAGE < all.size()) {
			new TemplatePoolsMenu(editor, player, page + 1, path, back, mayBeEmpty).show();
			return;
		}
		if (slot == ADD_SLOT) {
			editor.prompt(player, "Type the new pool's name (a-z, 0-9 and _).", text -> {
				String name = text.toLowerCase(Locale.ROOT);
				if (!QuestRegister.ID_PATTERN.matcher(name).matches()) {
					return "Pool names can only use a-z, 0-9 and _.";
				}
				List<String> list = chosen(d);
				if (!list.contains(name)) {
					list.add(name);
				}
				d.raw().set(path, list);
				return null;
			}, reopen());
			return;
		}
		if (slot >= PER_PAGE || page * PER_PAGE + slot >= all.size()) {
			return;
		}
		String pool = all.get(page * PER_PAGE + slot);
		List<String> list = chosen(d);
		if (!list.remove(pool)) {
			list.add(pool);
		}
		if (list.isEmpty() && !mayBeEmpty) {
			list.add("default"); // a template needs at least one pool
		}
		d.raw().set(path, list);
		draw();
	}
}
