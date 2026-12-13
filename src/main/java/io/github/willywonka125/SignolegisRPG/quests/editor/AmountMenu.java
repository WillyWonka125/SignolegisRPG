package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import io.github.willywonka125.SignolegisRPG.quests.ItemSpec;
import io.github.willywonka125.SignolegisRPG.quests.generated.ItemPrices;

/**
 * One amount in a template (a reward, a kill count, an item count): fixed, or scaling with the target.
 * <p>
 * In the file a scaling amount is "{reward.&lt;name&gt;}" plus template.reward_amounts.&lt;name&gt;
 * (base, per_tier, per_100_blocks; or item_value and base for money that pays for the delivered items). The admin never deals with the name: it is made and removed here.
 */
class AmountMenu extends EditorMenu {

	private static final Pattern SCALING = Pattern.compile("\\{reward\\.([a-z0-9_]+)\\}");
	private static final String PATH = "template.reward_amounts";
	private static final int MODE = 4, FIXED = 22, BASE = 20, PER_TIER = 22, PER_100 = 24, PREVIEW = 31;
	private static final int MULTIPLIER = 20, MINIMUM = 24;

	private final Supplier<Object> get;
	private final Consumer<Object> set;
	private final String suggestedName;
	private final int fallback;
	private final Runnable back;

	/**
	 * @param suggestedName What to call the amount in the file if it starts scaling.
	 * @param fallback The number to start from when nothing is set yet.
	 */
	AmountMenu(QuestEditor editor, Player player, String title, Supplier<Object> get, Consumer<Object> set, String suggestedName,
			int fallback, Runnable back) {
		super(editor, player, 54, title);
		this.get = get;
		this.set = set;
		this.suggestedName = suggestedName.isEmpty() ? "amount" : suggestedName;
		this.fallback = fallback;
		this.back = back;
	}

	/** @return true if this value is a scaling amount. */
	static boolean isScaling(Object value) {
		return value instanceof String s && SCALING.matcher(s).matches();
	}

	/** @return e.g. "25, +10 per tier, +6 per 100 blocks". */
	static String describe(QuestDraft d, String value) {
		Matcher m = SCALING.matcher(value);
		if (d == null || !m.matches() || !d.raw().contains(PATH + "." + m.group(1))) {
			return "Scales with the target";
		}
		String at = PATH + "." + m.group(1);
		double times = d.raw().getDouble(at + ".item_value");
		if (times > 0) {
			return "Delivered items' value x " + num(times) + ", at least " + num(d.raw().getDouble(at + ".base"));
		}
		if (!d.raw().isConfigurationSection(at)) {
			return num(d.raw().getDouble(at));
		}
		return num(d.raw().getDouble(at + ".base")) + ", +" + num(d.raw().getDouble(at + ".per_tier")) + " per tier, +"
				+ num(d.raw().getDouble(at + ".per_100_blocks")) + " per 100 blocks";
	}

	/** Removes scaling amounts nothing in the template refers to any more. */
	static void prune(QuestDraft d) {
		ConfigurationSection amounts = d.raw().getConfigurationSection(PATH);
		if (amounts == null) {
			return;
		}
		for (String name : new ArrayList<>(amounts.getKeys(false))) {
			if (uses(d, name) == 0) {
				amounts.set(name, null);
			}
		}
		if (amounts.getKeys(false).isEmpty()) {
			d.raw().set(PATH, null);
		}
	}

	/** @return How often {reward.name} appears anywhere in the template. */
	private static int uses(QuestDraft d, String name) {
		return count(d.toYaml(), "{reward." + name + "}");
	}

	private static int count(Object value, String token) {
		if (value instanceof ConfigurationSection s) {
			return count(s.getValues(false), token);
		}
		if (value instanceof Map<?, ?> map) {
			return map.values().stream().mapToInt(v -> count(v, token)).sum();
		}
		if (value instanceof List<?> list) {
			return list.stream().mapToInt(v -> count(v, token)).sum();
		}
		if (!(value instanceof String s)) {
			return 0;
		}
		int n = 0;
		for (int at = s.indexOf(token); at >= 0; at = s.indexOf(token, at + 1)) {
			n++;
		}
		return n;
	}

	private static String num(double v) {
		return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
	}

	/** @return The name of the scaling amount being edited, or null if the amount is fixed. */
	private String name() {
		Matcher m = SCALING.matcher(String.valueOf(get.get()));
		return m.matches() ? m.group(1) : null;
	}

	private double fixed() {
		return get.get() instanceof Number n ? n.doubleValue() : fallback;
	}

	/** Turns "name: 25" into { base, per_tier, per_100_blocks } so each part can be adjusted. */
	private ConfigurationSection formula(QuestDraft d, String name) {
		String at = PATH + "." + name;
		if (!d.raw().isConfigurationSection(at)) {
			double base = d.raw().getDouble(at, fallback);
			d.raw().set(at, null);
			d.raw().set(at + ".base", base);
			d.raw().set(at + ".per_tier", 0.0);
			d.raw().set(at + ".per_100_blocks", 0.0);
		}
		return d.raw().getConfigurationSection(at);
	}

	@Override
	protected void draw() {
		QuestDraft d = draft();
		if (d == null) {
			return;
		}
		inv.clear();
		String name = name();
		boolean byValue = name != null && d.raw().getDouble(PATH + "." + name + ".item_value") > 0;
		List<String> mode = new ArrayList<>();
		mode.add(ChatColor.WHITE + (name == null ? "Always the same" : byValue ? "By the delivered items' value" : "By the target"));
		mode.add(ChatColor.GRAY + "By the target = more for harder or");
		mode.add(ChatColor.GRAY + "farther places.");
		if (canPayItemValue()) {
			mode.add(ChatColor.GRAY + "By item value = pays for what the");
			mode.add(ChatColor.GRAY + "Deliver objectives ask for.");
		}
		mode.add(ChatColor.DARK_GRAY + "Click to switch");
		button(MODE, name == null ? Material.GRAY_DYE : byValue ? Material.EMERALD : Material.LIME_DYE, ChatColor.YELLOW + "How it's worked out", mode);
		String how = ChatColor.DARK_GRAY + "Left +1, right -1, shift = 10";
		if (name == null) {
			button(FIXED, Material.GOLD_INGOT, ChatColor.YELLOW + "Amount", ChatColor.WHITE + num(fixed()), how,
					ChatColor.DARK_GRAY + "Press Q to type it");
		} else if (byValue) {
			drawByValue(d, name);
		} else {
			ConfigurationSection f = formula(d, name);
			button(BASE, Material.GOLD_INGOT, ChatColor.YELLOW + "Base", ChatColor.WHITE + num(f.getDouble("base")),
					ChatColor.GRAY + "The amount for an easy target nearby.", how);
			button(PER_TIER, Material.IRON_INGOT, ChatColor.YELLOW + "Per tier", ChatColor.WHITE + num(f.getDouble("per_tier")),
					ChatColor.GRAY + "Added for each tier of the target", ChatColor.GRAY + "(dungeons and volcanoes only).", how);
			button(PER_100, Material.LEAD, ChatColor.YELLOW + "Per 100 blocks", ChatColor.WHITE + num(f.getDouble("per_100_blocks")),
					ChatColor.GRAY + "Added for each 100 blocks from the giver.", how);
			double multiplier = editor.getPlugin().getConfig().getDouble("quests.generated.reward_multiplier", 1.0);
			List<String> lore = new ArrayList<>();
			for (int[] example : new int[][] { { 0, 100 }, { 0, 1000 }, { 3, 1000 } }) {
				double raw = f.getDouble("base") + f.getDouble("per_tier") * example[0] + f.getDouble("per_100_blocks") * example[1] / 100.0;
				lore.add(ChatColor.GRAY + (example[0] == 0 ? "" : "Tier " + example[0] + ", ") + example[1] + " blocks away: " + ChatColor.WHITE
						+ Math.max(1, Math.round(raw * multiplier)));
			}
			lore.add("");
			lore.add(ChatColor.DARK_GRAY + "Dialogue can quote it: {reward." + name + "}");
			if (uses(d, name) > 1) {
				lore.add(ChatColor.GOLD + "Used more than once in this template;");
				lore.add(ChatColor.GOLD + "they all change together.");
			}
			button(PREVIEW, Material.SPYGLASS, ChatColor.AQUA + "Examples", lore);
		}
		backButton();
	}

	/** Only money can pay for delivered items. */
	private boolean canPayItemValue() {
		return suggestedName.equals("money");
	}

	private void drawByValue(QuestDraft d, String name) {
		double times = d.raw().getDouble(PATH + "." + name + ".item_value");
		double minimum = d.raw().getDouble(PATH + "." + name + ".base");
		button(MULTIPLIER, Material.GOLD_INGOT, ChatColor.YELLOW + "Multiplier", ChatColor.WHITE + "x " + num(times),
				ChatColor.GRAY + "1 = pays the sell price.", ChatColor.DARK_GRAY + "Left +0.1, right -0.1, shift = 1");
		button(MINIMUM, Material.IRON_INGOT, ChatColor.YELLOW + "At least", ChatColor.WHITE + num(minimum),
				ChatColor.GRAY + "Also paid if no item has a price.", ChatColor.DARK_GRAY + "Left +1, right -1, shift = 10");

		ItemPrices prices = ItemPrices.load(editor.getPlugin());
		double multiplier = editor.getPlugin().getConfig().getDouble("quests.generated.reward_multiplier", 1.0);
		List<String> lore = new ArrayList<>();
		boolean delivers = false;
		for (QuestDraft.StageDraft stage : d.stages) {
			for (QuestDraft.Entry e : stage.objectives.values()) {
				if (!e.getType().equals("DELIVER") || !(e.values.get("items") instanceof List<?> items)) {
					continue;
				}
				delivers = true;
				if (e.values.get("pick") instanceof Number n) {
					lore.add(ChatColor.GRAY.toString() + n.intValue() + " at random of:");
				}
				for (Object o : items) {
					if (o instanceof Map<?, ?> item) {
						String material = String.valueOf(item.get("material"));
						double one = prices.applyAsDouble(material);
						Object count = item.get("amount") == null ? 1 : item.get("amount");
						String amount = (Boolean.TRUE.equals(e.values.get("random_amount")) ? "up to " : "")
								+ (isScaling(count) ? "scaling" : String.valueOf(count));
						lore.add(ChatColor.WHITE + amount + " x " + ItemSpec.labelFor(material)
								+ (one <= 0 ? ChatColor.RED + " (no price)"
										: count instanceof Number c ? ChatColor.GRAY + " = "
												+ Math.round(c.doubleValue() * one * times * multiplier)
												: ChatColor.GRAY + " (" + num(one) + " each)"));
					}
				}
			}
		}
		if (lore.size() > 10) {
			int more = lore.size() - 10;
			lore.subList(10, lore.size()).clear();
			lore.add(ChatColor.GRAY + "... and " + more + " more");
		}
		if (!delivers) {
			lore.add(ChatColor.RED + "Add a Deliver objective with items,");
			lore.add(ChatColor.RED + "or the template won't save.");
		}
		lore.add("");
		lore.add(ChatColor.DARK_GRAY + "Dialogue can quote it: {reward." + name + "}");
		button(PREVIEW, Material.SPYGLASS, ChatColor.AQUA + "What it pays", lore);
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
		String name = name();
		double step = (click.isShiftClick() ? 10 : 1) * (click.isRightClick() ? -1 : 1);
		boolean byValue = name != null && d.raw().getDouble(PATH + "." + name + ".item_value") > 0;
		if (slot == MODE && canPayItemValue() && name != null && !byValue) {
			// By the target -> by item value; the base becomes the minimum.
			ConfigurationSection f = formula(d, name);
			f.set("per_tier", null);
			f.set("per_100_blocks", null);
			f.set("item_value", 1.5);
		} else if (slot == MODE) {
			if (name == null) {
				String fresh = suggestedName;
				for (int n = 2; uses(d, fresh) > 0; n++) {
					fresh = suggestedName + "_" + n;
				}
				double base = fixed();
				d.raw().set(PATH + "." + fresh, null);
				d.raw().set(PATH + "." + fresh + ".base", base);
				d.raw().set(PATH + "." + fresh + ".per_tier", 0.0);
				d.raw().set(PATH + "." + fresh + ".per_100_blocks", 0.0);
				set.accept("{reward." + fresh + "}");
			} else {
				set.accept((int) Math.max(1, Math.round(formula(d, name).getDouble("base"))));
			}
		} else if (byValue && (slot == MULTIPLIER || slot == MINIMUM)) {
			String at = PATH + "." + name + (slot == MULTIPLIER ? ".item_value" : ".base");
			double by = slot == MULTIPLIER ? (click.isShiftClick() ? 1 : 0.1) * (click.isRightClick() ? -1 : 1) : step;
			d.raw().set(at, Math.max(slot == MULTIPLIER ? 0.1 : 0, Math.round((d.raw().getDouble(at) + by) * 10) / 10.0));
		} else if (name == null && slot == FIXED) {
			if (click == ClickType.DROP) {
				editor.prompt(player, "Type the amount (a whole number).", text -> {
					try {
						set.accept(Math.max(1, Integer.parseInt(text)));
						return null;
					} catch (NumberFormatException ex) {
						return "That's not a whole number.";
					}
				}, reopen());
				return;
			}
			set.accept((int) Math.max(1, fixed() + step));
		} else if (name != null && !byValue && (slot == BASE || slot == PER_TIER || slot == PER_100)) {
			String key = slot == BASE ? "base" : slot == PER_TIER ? "per_tier" : "per_100_blocks";
			ConfigurationSection f = formula(d, name);
			f.set(key, Math.max(0, f.getDouble(key) + step));
		} else {
			return;
		}
		draw();
	}
}
