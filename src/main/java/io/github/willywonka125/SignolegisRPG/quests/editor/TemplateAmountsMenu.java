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

import io.github.willywonka125.SignolegisRPG.quests.QuestRegister;

/**
 * A template's reward amounts ({reward.&lt;name&gt;}). Two pages in one class: the list (editing == null)
 * and one amount, whose base / per tier / per 100 blocks are adjusted with click buttons.
 */
class TemplateAmountsMenu extends EditorMenu {

	private static final int PER_PAGE = 45;
	private static final int BASE = 20, PER_TIER = 22, PER_100 = 24, REMOVE = 49;
	private static final int ADD_MONEY = 51, ADD_XP = 52;

	private final String editing;
	private final List<String> names = new ArrayList<>();

	TemplateAmountsMenu(QuestEditor editor, Player player, String editing) {
		super(editor, player, 54, editing == null ? "Reward amounts" : "Amount: " + editing);
		this.editing = editing;
	}

	private ConfigurationSection amounts(QuestDraft d) {
		ConfigurationSection s = d.raw().getConfigurationSection("template.reward_amounts");
		return s != null ? s : d.raw().createSection("template.reward_amounts");
	}

	/** Turns "name: 25" into the { base, per_tier, per_100_blocks } form so it can be adjusted. */
	private ConfigurationSection formula(QuestDraft d, String name) {
		ConfigurationSection a = amounts(d);
		if (!a.isConfigurationSection(name)) {
			double base = a.getDouble(name, 0);
			a.set(name + ".base", base);
			a.set(name + ".per_tier", 0.0);
			a.set(name + ".per_100_blocks", 0.0);
		}
		return a.getConfigurationSection(name);
	}

	private static String num(double v) {
		return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
	}

	@Override
	protected void draw() {
		QuestDraft d = draft();
		if (d == null) {
			return;
		}
		inv.clear();
		ConfigurationSection a = amounts(d);
		if (editing == null) {
			names.clear();
			names.addAll(a.getKeys(false));
			String text = d.toYaml().saveToString();
			for (int i = 0; i < PER_PAGE && i < names.size(); i++) {
				String n = names.get(i);
				ConfigurationSection f = a.isConfigurationSection(n) ? a.getConfigurationSection(n) : null;
				button(i, Material.GOLD_NUGGET, ChatColor.YELLOW + "{reward." + n + "}",
						ChatColor.GRAY + (f == null ? "base " + num(a.getDouble(n)) : "base " + num(f.getDouble("base")) + ", +" + num(f.getDouble("per_tier"))
								+ "/tier, +" + num(f.getDouble("per_100_blocks")) + "/100 blocks"),
						text.contains("{reward." + n + "}") ? ChatColor.DARK_GRAY + "Used by the quest." : ChatColor.GOLD + "Nothing uses it yet.",
						"", ChatColor.DARK_GRAY + "Click to adjust");
			}
			button(ADD_MONEY, Material.EMERALD, ChatColor.GREEN + "Add money", ChatColor.GRAY + "{reward.money}");
			button(ADD_XP, Material.EXPERIENCE_BOTTLE, ChatColor.GREEN + "Add xp", ChatColor.GRAY + "{reward.xp}");
			button(ADD_SLOT, Material.NETHER_STAR, ChatColor.GREEN + "Add other amount", ChatColor.GRAY + "Type a name (a-z, 0-9, _).");
			backButton();
			return;
		}
		ConfigurationSection f = formula(d, editing);
		String how = ChatColor.DARK_GRAY + "Left +1, right -1, shift = 10";
		button(BASE, Material.GOLD_INGOT, ChatColor.YELLOW + "Base", ChatColor.WHITE + num(f.getDouble("base")), ChatColor.GRAY + "Amount for a tier 0 target next door.", how);
		button(PER_TIER, Material.IRON_INGOT, ChatColor.YELLOW + "Per tier", ChatColor.WHITE + num(f.getDouble("per_tier")), ChatColor.GRAY + "Added for each tier of the target", ChatColor.GRAY + "(dungeons and volcanoes only).", how);
		button(PER_100, Material.LEAD, ChatColor.YELLOW + "Per 100 blocks", ChatColor.WHITE + num(f.getDouble("per_100_blocks")), ChatColor.GRAY + "Added for each 100 blocks of distance.", how);
		button(REMOVE, Material.BARRIER, ChatColor.RED + "Remove this amount", isArmed(REMOVE) ? ChatColor.RED + "Click again to remove!" : ChatColor.GRAY + "Click twice.");
		backButton();
	}

	@Override
	public void handleClick(HumanEntity who, int slot, ClickType click) {
		QuestDraft d = draft();
		if (d == null) {
			return;
		}
		if (slot == BACK_SLOT) {
			if (editing == null) {
				new TemplateSettingsMenu(editor, player).show();
			} else {
				new TemplateAmountsMenu(editor, player, null).show();
			}
			return;
		}
		ConfigurationSection a = amounts(d);
		if (editing == null) {
			if (slot == ADD_MONEY || slot == ADD_XP) {
				String n = slot == ADD_MONEY ? "money" : "xp";
				if (!a.contains(n)) {
					a.set(n, slot == ADD_MONEY ? 25 : 30);
				}
				new TemplateAmountsMenu(editor, player, n).show();
			} else if (slot == ADD_SLOT) {
				String[] chosen = new String[1];
				editor.prompt(player, "Type the new amount's name (a-z, 0-9 and _). It becomes {reward.<name>}.", text -> {
					String n = text.toLowerCase(Locale.ROOT);
					if (!QuestRegister.ID_PATTERN.matcher(n).matches()) {
						return "Names can only use a-z, 0-9 and _.";
					}
					if (!a.contains(n)) {
						a.set(n, 10);
					}
					chosen[0] = n;
					return null;
				}, () -> new TemplateAmountsMenu(editor, player, chosen[0]).show());
			} else if (slot < PER_PAGE && slot < names.size()) {
				new TemplateAmountsMenu(editor, player, names.get(slot)).show();
			}
			return;
		}
		String key = switch (slot) {
		case BASE -> "base";
		case PER_TIER -> "per_tier";
		case PER_100 -> "per_100_blocks";
		default -> null;
		};
		if (key != null) {
			ConfigurationSection f = formula(d, editing);
			double step = click.isShiftClick() ? 10 : 1;
			f.set(key, Math.max(0, f.getDouble(key) + (click.isRightClick() ? -step : step)));
			draw();
		} else if (slot == REMOVE && confirmClick(REMOVE)) {
			a.set(editing, null);
			new TemplateAmountsMenu(editor, player, null).show();
		} else if (slot == REMOVE) {
			draw();
		}
	}
}
