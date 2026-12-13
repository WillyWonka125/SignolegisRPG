package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceRef;
import io.github.willywonka125.SignolegisRPG.integration.places.Places;
import io.github.willywonka125.SignolegisRPG.quests.Npcs;
import io.github.willywonka125.SignolegisRPG.quests.Quest;
import io.github.willywonka125.SignolegisRPG.quests.QuestRegister;
import io.github.willywonka125.SignolegisRPG.quests.editor.EditorSchemas.EntryKind;
import io.github.willywonka125.SignolegisRPG.quests.editor.EditorSchemas.Field;
import io.github.willywonka125.SignolegisRPG.quests.editor.EditorSchemas.FieldKind;
import io.github.willywonka125.SignolegisRPG.quests.editor.EditorSchemas.TypeInfo;
import io.github.willywonka125.SignolegisRPG.quests.generated.OtherNpcSpec;
import io.github.willywonka125.SignolegisRPG.quests.generated.QuestTemplate;
import io.github.willywonka125.SignolegisRPG.util.Text;

/** Edits the settings of one objective, reward or requirement. Changes go into the draft right away. */
class EntryEditMenu extends EditorMenu {

	private static final int TYPE_SLOT = 4;
	private static final int FIRST_FIELD_SLOT = 19;
	private static final int CONVERSATION_SLOT = 40;

	private final EntryKind kind;
	private final QuestDraft.Entry entry;
	private final Runnable back;
	private final Map<Integer, Field> fieldSlots = new HashMap<>();

	/**
	 * @param title Shown as the menu title, e.g. "Stage 2: kill_1".
	 * @param back Opens the menu to go back to.
	 */
	EntryEditMenu(QuestEditor editor, Player player, EntryKind kind, QuestDraft.Entry entry, String title, Runnable back) {
		super(editor, player, 54, title);
		this.kind = kind;
		this.entry = entry;
		this.back = back;
	}

	@Override
	protected void draw() {
		if (draft() == null) {
			return;
		}
		inv.clear();
		fieldSlots.clear();
		TypeInfo info = EditorSchemas.info(kind, entry);
		List<String> typeLore = new ArrayList<>(wrapped(info.summary()));
		button(TYPE_SLOT, info.icon(), ChatColor.GOLD + kind.label + ": " + info.type(), typeLore);

		int slot = FIRST_FIELD_SLOT;
		for (Field field : info.fields()) {
			List<String> lore = new ArrayList<>();
			String value = display(entry, field, editor.getPlugin().getQuestRegister());
			if (isTemplate() && AmountMenu.isScaling(entry.values.get(field.key()))) {
				value = AmountMenu.describe(draft(), String.valueOf(entry.values.get(field.key())));
			}
			lore.add((isSet(entry, field) ? ChatColor.WHITE : field.required() ? ChatColor.RED : ChatColor.DARK_GRAY) + value);
			lore.addAll(wrapped(field.kind() == FieldKind.LOCATION && isTemplate()
					? "Where it happens. Pick the target place's hiding or boss spot, or a fixed spot where you stand." : field.help()));
			lore.add("");
			lore.add(ChatColor.DARK_GRAY + clickHint(field));
			if (!field.required() && field.kind() != FieldKind.BOOL && isSet(entry, field)) {
				lore.add(ChatColor.DARK_GRAY + "Shift + right-click to clear");
			}
			String name = (field.required() ? ChatColor.YELLOW : ChatColor.GRAY) + field.label() + (field.required() ? "" : ChatColor.DARK_GRAY + " (optional)");
			button(slot, icon(field.kind()), name, lore);
			fieldSlots.put(slot, field);
			slot++;
			if (slot % 9 == 8) {
				slot += 2; // keep a border column on both sides
			}
		}
		if (talks()) {
			List<String> lore = new ArrayList<>(ConversationMenu.preview(entry));
			if (lore.isEmpty()) {
				lore.addAll(wrapped("None: clicking the NPC just counts it."));
			}
			lore.add("");
			lore.add(ChatColor.DARK_GRAY + "Click to edit");
			button(CONVERSATION_SLOT, Material.WRITABLE_BOOK, ChatColor.GOLD + "Conversation", lore);
		}
		backButton();
	}

	/** @return true if this is an objective that can have a conversation. */
	private boolean talks() {
		return kind == EntryKind.OBJECTIVE && (entry.getType().equals("TALK") || entry.getType().equals("DELIVER") || entry.getType().equals("PAY"));
	}

	@Override
	public void handleClick(HumanEntity who, int slot, ClickType click) {
		if (draft() == null) {
			return;
		}
		if (slot == BACK_SLOT) {
			back.run();
			return;
		}
		if (slot == CONVERSATION_SLOT && talks()) {
			new ConversationMenu(editor, player, entry, this::show).show();
			return;
		}
		Field field = fieldSlots.get(slot);
		if (field == null) {
			return;
		}
		if (click == ClickType.SHIFT_RIGHT && !field.required()) {
			if (field.kind() == FieldKind.PLACE) {
				clearPlace();
			} else if (field.kind() == FieldKind.LOCATION) {
				for (String k : new String[] { "world", "x", "y", "z" }) {
					entry.values.remove(k);
				}
			} else {
				entry.values.remove(field.key());
				if (entry.getType().equals("XP") && field.key().equals("amount")) {
					entry.values.put("size", "standard");
				}
			}
			draw();
			return;
		}
		String key = field.key();
		if (isTemplate() && usesAmountMenu(field)) {
			// Fixed, or scaling with how hard and far the target is.
			String type = entry.getType();
			String suggested = key.equals("amount") && type.equals("PAY") ? "pay" : key.equals("amount") && type.equals("MONEY") ? "money" : key.equals("amount") && type.equals("XP") ? "xp"
					: key.equals("amount") && type.equals("KILL") ? "kills" : key;
			int fallback = type.equals("PAY") ? 50 : type.equals("MONEY") ? 25 : type.equals("XP") ? 30 : 1;
			new AmountMenu(editor, player, field.label(), () -> entry.values.get(key), v -> setNumber(key, v), suggested, fallback, this::show).show();
			return;
		}
		if (isTemplate() && click == ClickType.RIGHT && List.of(FieldKind.INT, FieldKind.DOUBLE, FieldKind.DURATION).contains(field.kind())
				&& !autoOptions(field).isEmpty()) {
			// Templates: right-click cycles the automatic values ({zone.level}, {reward.money}...).
			List<String> options = autoOptions(field);
			int at = options.indexOf(String.valueOf(entry.values.get(key)));
			setNumber(key, options.get((at + 1) % options.size()));
			draw();
			return;
		}
		if (field.key().equals("min_tier") && entry.getType().equals("ENTER")
				&& !List.of("dungeon", "volcano", "{place.kind}").contains(String.valueOf(entry.values.get("place")).toLowerCase().replaceFirst("^\\{place\\d\\.kind}$", "{place.kind}"))) {
			Chat.send(player, ChatColor.RED + "Only dungeons and volcanoes have tiers.");
			return;
		}
		switch (field.kind()) {
		case INT -> editor.prompt(player, "Type the " + field.label().toLowerCase() + " (a whole number)." + placeholderHint(), text -> {
			if (isPlaceholder(text)) {
				setNumber(key, text);
				return null;
			}
			try {
				setNumber(key, Integer.parseInt(text));
				return null;
			} catch (NumberFormatException ex) {
				return "That's not a whole number.";
			}
		}, reopen());
		case DOUBLE -> editor.prompt(player, "Type the " + field.label().toLowerCase() + " (a number)." + placeholderHint(), text -> {
			if (isPlaceholder(text)) {
				entry.values.put(key, text);
				return null;
			}
			try {
				entry.values.put(key, Double.parseDouble(text));
				return null;
			} catch (NumberFormatException ex) {
				return "That's not a number.";
			}
		}, reopen());
		case DURATION -> editor.prompt(player, "Type the time: seconds, or e.g. 30m, 2h, 1d." + placeholderHint(), text -> {
			if (isPlaceholder(text)) {
				entry.values.put(key, text);
				return null;
			}
			long seconds = Text.parseDuration(text);
			if (seconds <= 0) {
				return "That's not a time (examples: 90, 30m, 2h).";
			}
			entry.values.put(key, (int) Math.min(seconds, Integer.MAX_VALUE));
			return null;
		}, reopen());
		case BOOL -> {
			if (Boolean.TRUE.equals(entry.values.get(key))) {
				entry.values.remove(key);
			} else {
				entry.values.put(key, true);
			}
			draw();
		}
		case NPC -> {
			QuestDraft d = draft();
			if (d != null && d.isTemplate()) {
				// Templates have no fixed NPCs: the quest giver, or another NPC, is filled in when the quest is made.
				String value = String.valueOf(entry.values.get(key));
				int current = otherNumber(value);
				String person = personName(value);
				if (click.isRightClick() && current > 0) {
					new OtherNpcMenu(editor, player, current, this::show).show();
					return;
				}
				if (click.isRightClick() && person != null) {
					new PersonMenu(editor, player, person).show();
					return;
				}
				List<String> options = new ArrayList<>(List.of("The quest giver"));
				List<String> values = new ArrayList<>(List.of("{giver.npc}"));
				for (String name : PlacesMenu.names(d, "people")) {
					options.add(name);
					values.add("{" + name + ".npc}");
				}
				List<Integer> others = new ArrayList<>(PlacesMenu.otherNpcs(d));
				if (others.isEmpty()) {
					others.add(1);
				}
				if (current > 0 && !others.contains(current)) {
					others.add(current);
				}
				for (int n : others) {
					options.add(otherName(n));
					values.add("{" + OtherNpcSpec.prefix(n) + ".npc}");
				}
				new OptionPickerMenu(editor, player, "Which NPC?", options, o -> null, false,
						() -> values.contains(value) ? List.of(options.get(values.indexOf(value))) : List.of(),
						picked -> entry.values.put(key, values.get(options.indexOf(picked.get(0)))), this::show, 0).show();
			} else {
				editor.pickNpc(player, "Which NPC?", npc -> entry.values.put(key, npc.getId()), reopen());
			}
		}
		case ENTITY -> new OptionPickerMenu(editor, player, "Pick a mob type", mobTypes(), name -> {
			Material egg = Material.matchMaterial(name + "_SPAWN_EGG");
			return egg != null ? egg : Material.ZOMBIE_HEAD;
		}, false, () -> entry.values.get(key) == null ? List.of() : List.of(String.valueOf(entry.values.get(key)).toUpperCase()),
				picked -> entry.values.put(key, picked.get(0)), this::show, 0).show();
		case TEXT -> {
			List<String> allowed = textOptions(field);
			if (allowed == null && field.key().equals("subtype") && entry.getType().equals("ENTER")
					&& List.of("volcano", "world_tree").contains(String.valueOf(entry.values.get("place")).toLowerCase())) {
				Chat.send(player, ChatColor.RED + "That kind of place has no subtypes.");
			} else if (allowed == null) {
				editor.prompt(player, "Type the " + field.label().toLowerCase() + ".", text -> {
					entry.values.put(key, text);
					return null;
				}, reopen());
			} else if (allowed.isEmpty()) {
				Chat.send(player, ChatColor.RED + "Nothing to pick yet: this quest has no quest items. Add some under Quest items on the quest's main page.");
			} else {
				boolean multi = field.key().equals("abilities");
				new OptionPickerMenu(editor, player, "Pick " + field.label().toLowerCase(), allowed, o -> null, multi, () -> {
					Object v = entry.values.get(key);
					List<String> l = new java.util.ArrayList<>();
					if (v != null) {
						for (String p : String.valueOf(v).split(",")) {
							if (!p.isBlank()) {
								l.add(p.trim());
							}
						}
					}
					return l;
				}, picked -> {
					if (picked.isEmpty()) {
						entry.values.remove(key);
					} else {
						entry.values.put(key, String.join(", ", picked));
					}
				}, this::show, 0).show();
			}
		}
		case ITEMS -> new ItemsEditMenu(editor, player, entry, key, this::show).show();
		case LOCATION -> {
			if (isTemplate()) {
				List<String> options = new ArrayList<>();
				for (int n = 1; n <= targets(); n++) {
					options.add(targetName(n) + ": hiding spot");
					options.add(targetName(n) + ": boss spot");
				}
				int targetOptions = options.size();
				List<String> buildings = PlacesMenu.names(editor.getDraft(player), "buildings");
				buildings.forEach(b -> options.add("Building: " + b));
				options.add("Where I'm standing now");
				new OptionPickerMenu(editor, player, "Pick the spot", options, o -> null, false, () -> {
					String x = String.valueOf(entry.values.get("x"));
					String spot = buildingSpot(x) != null ? "Building: " + buildingSpot(x) : spotName(x);
					return spot == null ? List.of() : List.of(spot);
				}, picked -> {
					String choice = picked.get(0);
					int at = options.indexOf(choice);
					if (at == options.size() - 1) {
						Location here = player.getLocation();
						entry.values.put("world", here.getWorld().getName());
						entry.values.put("x", here.getBlockX());
						entry.values.put("y", here.getBlockY());
						entry.values.put("z", here.getBlockZ());
					} else if (at >= targetOptions) {
						String name = buildings.get(at - targetOptions);
						entry.values.put("world", "{" + name + ".world}");
						entry.values.put("x", "{" + name + ".x}");
						entry.values.put("y", "surface");
						entry.values.put("z", "{" + name + ".z}");
					} else {
						String prefix = QuestTemplate.placePrefix(at / 2 + 1);
						String spot = at % 2 == 0 ? "hide" : "boss";
						entry.values.put("world", "{" + prefix + ".world}");
						entry.values.put("x", "{" + prefix + "." + spot + "_x}");
						entry.values.put("y", "{" + prefix + "." + spot + "_y}");
						entry.values.put("z", "{" + prefix + "." + spot + "_z}");
					}
				}, this::show, 0).show();
				return;
			}
			Location loc = player.getLocation();
			entry.values.put("world", loc.getWorld().getName());
			entry.values.put("x", loc.getBlockX());
			entry.values.put("y", loc.getBlockY());
			entry.values.put("z", loc.getBlockZ());
			Chat.send(player, ChatColor.GREEN + "Location set to where you stand.");
			draw();
		}
		case CHOICE -> {
			List<String> choices = field.choices();
			if (choices.isEmpty()) {
				return;
			}
			int index = choices.indexOf(String.valueOf(entry.values.get(key)));
			int step = click.isRightClick() ? choices.size() - 1 : 1;
			String next = choices.get(index < 0 ? 0 : (index + step) % choices.size());
			if (!next.equals(entry.values.get(key))) {
				entry.values.put(key, next);
				if (key.equals("place")) {
					clearPlace(); // a picked place of the old kind no longer fits
				} else if (entry.getType().equals("XP") && key.equals("size")) {
					entry.values.remove("amount"); // a reward has a size or a fixed amount, not both
				}
			}
			draw();
		}
		case PLACE -> {
			if (isTemplate() && targets() > 1) {
				List<String> options = new ArrayList<>();
				for (int n = 1; n <= targets(); n++) {
					options.add(targetName(n));
				}
				new OptionPickerMenu(editor, player, "Which target?", options, o -> null, false, List::of,
						picked -> useTarget(options.indexOf(picked.get(0)) + 1), this::show, 0).show();
			} else if (isTemplate()) {
				useTarget(1);
				Chat.send(player, ChatColor.GREEN + "Set to the target place. Needs a target place in Template settings.");
				draw();
			} else {
				pickPlace();
			}
		}
		case QUEST -> {
			Object current = entry.values.get(key);
			new QuestPickerMenu(editor, player, id -> entry.values.put(key, id), this::show,
					current == null ? null : String.valueOf(current), 0).show();
		}
		}
	}

	/** Sets a number; a fixed XP amount replaces the XP size, which would otherwise win over it. */
	private void setNumber(String key, Object value) {
		entry.values.put(key, value);
		if (entry.getType().equals("XP") && key.equals("amount")) {
			entry.values.remove("size");
		}
	}

	/** Template mode: values a number field can take that are filled in when the quest is made. */
	private List<String> autoOptions(Field field) {
		return field.key().equals("level") && entry.getType().equals("LEVEL") ? List.of("{zone.level}") : List.of();
	}

	/** Templates: reward money and XP, kill counts, and anything already scaling are edited on their own page. */
	private boolean usesAmountMenu(Field field) {
		if (field.kind() != FieldKind.INT && field.kind() != FieldKind.DOUBLE && field.kind() != FieldKind.DURATION) {
			return false;
		}
		String type = entry.getType();
		return AmountMenu.isScaling(entry.values.get(field.key()))
				|| field.key().equals("amount") && (type.equals("MONEY") || type.equals("XP") || type.equals("KILL") || type.equals("PAY"));
	}

	private boolean isTemplate() {
		QuestDraft d = editor.getDraft(player);
		return d != null && d.isTemplate();
	}

	/** @return Mob types that can be picked (living, spawnable), in alphabetical order. */
	private static List<String> mobTypes() {
		List<String> list = new java.util.ArrayList<>();
		for (EntityType t : EntityType.values()) {
			if (t != EntityType.UNKNOWN && t.isAlive() && t.isSpawnable()) {
				list.add(t.name());
			}
		}
		java.util.Collections.sort(list);
		return list;
	}

	/**
	 * @return The only values a text field accepts (shown as a menu), an empty list if there are none to pick yet,
	 *         or null if it's free text.
	 */
	private List<String> textOptions(Field field) {
		String type = entry.getType();
		switch (field.key()) {
		case "abilities":
			return List.of("slam", "summon", "fire", "teleport");
		case "drop", "item":
			if (type.equals("BOSS") || type.equals("FIND")) {
				QuestDraft d = draft();
				var items = d == null ? null : d.raw().getConfigurationSection("quest_items");
				return items == null ? List.of() : new java.util.ArrayList<>(items.getKeys(false));
			}
			return null;
		case "subtype":
			if (type.equals("ENTER")) {
				return switch (String.valueOf(entry.values.get("place")).toLowerCase()) {
				case "settlement" -> List.of("hamlet", "village", "town", "city", "capitol", "ruins");
				case "dungeon" -> List.of("crypt", "deep");
				case "site" -> List.of("inn", "farmstead", "windmill", "cottage", "wizard_tower", "shrine", "lookout", "stone_circle",
						"graveyard", "mine", "bandit_camp", "ruin");
				case "building" -> TemplateSubtypeMenu.BUILDING_KINDS;
				default -> null;
				};
			}
			return null;
		default:
			return null;
		}
	}

	/** Keys a PLACE field sets. "place" stays: it's the kind, chosen on its own too. */
	private static final List<String> PLACE_KEYS = List.of("id", "world", "x", "z", "name");

	/** @return How many target places the template being edited has (at least 1). */
	private int targets() {
		QuestDraft d = editor.getDraft(player);
		var t = d == null ? null : d.raw().getConfigurationSection("template");
		return t == null ? 1 : TemplatePage.targetCount(t);
	}

	private static String targetName(int n) {
		return n == 1 ? "Target place" : "Target " + n;
	}

	/** @return The target number in a placeholder: "{place.id}" is 1, "{place2.id}" is 2. */
	private static int targetOf(String placeholder) {
		char c = placeholder.charAt("{place".length());
		return Character.isDigit(c) ? c - '0' : 1;
	}

	/** @return e.g. "Target 2: boss spot" for an x of "{place2.boss_x}", or null if it isn't a target's spot. */
	private static String spotName(String x) {
		if (!x.matches("\\{place\\d?\\.(hide|boss)_x}")) {
			return null;
		}
		return targetName(targetOf(x)) + (x.contains("hide") ? ": hiding spot" : ": boss spot");
	}

	private void useTarget(int n) {
		clearPlace();
		entry.values.put("place", "{" + QuestTemplate.placePrefix(n) + ".kind}");
		entry.values.put("id", "{" + QuestTemplate.placePrefix(n) + ".id}");
	}

	/** @return "smuggler" for "{smuggler.npc}" (a person), or null. */
	private static String personName(String value) {
		if (!value.matches("\\{[a-z]+\\.npc}") || value.equals("{giver.npc}") || value.equals("{other.npc}")) {
			return null;
		}
		return value.substring(1, value.indexOf('.'));
	}

	/** @return The building an x of "{tavern.x}" points at, or null. */
	private static String buildingSpot(String x) {
		if (!x.matches("\\{[a-z]+\\.x}") || x.equals("{place.x}")) {
			return null;
		}
		return x.substring(1, x.indexOf('.'));
	}

	private static String otherName(int n) {
		return n == 1 ? "Another NPC (anywhere near the giver)" : "Another NPC " + n;
	}

	/** @return 1 for "{other.npc}", 2 for "{other2.npc}", ...; 0 if it isn't one of those. */
	private static int otherNumber(Object value) {
		for (int n = 1; n <= OtherNpcSpec.MAX; n++) {
			if (("{" + OtherNpcSpec.prefix(n) + ".npc}").equals(value)) {
				return n;
			}
		}
		return 0;
	}

	private void clearPlace() {
		PLACE_KEYS.forEach(entry.values::remove);
	}

	/** Sets the PLACE field to a generated place the player stands in; clicking again moves on to the next one there. */
	private void pickPlace() {
		Places places = editor.getPlugin().getPlaces();
		if (!places.isAvailable()) {
			Chat.send(player, ChatColor.RED + "Generated places aren't available: " + places.describe());
			return;
		}
		Location loc = player.getLocation();
		List<PlaceRef> here = new ArrayList<>(places.placesAt(loc));
		places.buildingAt(loc).ifPresent(here::add);
		if (here.isEmpty()) {
			Chat.send(player, ChatColor.RED + "You aren't in a generated place like a town, dungeon, site or building.");
			return;
		}
		int current = -1;
		for (int i = 0; i < here.size(); i++) {
			PlaceRef p = here.get(i);
			if (p.kind().name().equalsIgnoreCase(String.valueOf(entry.values.get("place")))
					&& entry.values.get("id") instanceof Number n && n.longValue() == p.id()) {
				current = i;
			}
		}
		PlaceRef p = here.get((current + 1) % here.size());
		entry.values.put("place", p.kind().name().toLowerCase(Locale.ROOT));
		entry.values.put("id", p.id());
		entry.values.put("world", p.world());
		entry.values.put("x", p.x());
		entry.values.put("z", p.z());
		entry.values.put("name", p.name());
		Chat.send(player, ChatColor.GREEN + "Place set to " + p.name() + " (" + Text.pretty(p.kind().name()).toLowerCase(Locale.ROOT) + ")."
				+ (here.size() > 1 ? ChatColor.GRAY + " You're in " + here.size() + " places: click again for the next." : ""));
		draw();
	}

	private String clickHint(Field field) {
		return switch (field.kind()) {
			case BOOL -> "Click to switch";
			case NPC -> draft() != null && draft().isTemplate() ? "Click to pick: the quest giver or a person. Right-click: their settings" : "Click, then right-click the NPC";
			case ITEMS -> "Click to edit the items";
			case QUEST -> "Click to pick the quest";
			case LOCATION -> isTemplate() ? "Click to choose the spot" : "Click to use where you stand";
			case CHOICE -> "Left-click: next, right-click: previous";
			case PLACE -> isTemplate() ? "Click to use the target place" : "Click to use the place you stand in";
			default -> isTemplate() && usesAmountMenu(field) ? "Click to set: fixed or scaling"
					: isTemplate() && !autoOptions(field).isEmpty() ? "Click to type. Right-click: the zone's level" : "Click to change";
		};
	}

	private static Material icon(FieldKind kind) {
		return switch (kind) {
			case TEXT -> Material.WRITABLE_BOOK;
			case INT, DOUBLE -> Material.GOLD_NUGGET;
			case DURATION -> Material.CLOCK;
			case BOOL -> Material.LEVER;
			case NPC -> Material.PLAYER_HEAD;
			case ENTITY -> Material.ZOMBIE_HEAD;
			case ITEMS -> Material.CHEST;
			case LOCATION -> Material.COMPASS;
			case QUEST -> Material.BOOK;
			case CHOICE -> Material.COMPARATOR;
			case PLACE -> Material.FILLED_MAP;
		};
	}

	// -- Showing values (also used by the list menus) --

	static boolean isSet(QuestDraft.Entry entry, Field field) {
		if (field.kind() == FieldKind.LOCATION) {
			return entry.values.containsKey("world") && entry.values.containsKey("x");
		}
		if (field.kind() == FieldKind.ITEMS) {
			return entry.values.get(field.key()) instanceof List<?> list && !list.isEmpty();
		}
		return entry.values.get(field.key()) != null;
	}

	/** @return The field's value as text for a player. */
	static String display(QuestDraft.Entry entry, Field field, QuestRegister qr) {
		if (!isSet(entry, field)) {
			return field.kind() == FieldKind.BOOL ? "No" : field.required() ? "✖ Not set" : "(not set)";
		}
		Object value = entry.values.get(field.key());
		if (AmountMenu.isScaling(value)) {
			return "Scales with the target";
		}
		if (field.kind() == FieldKind.PLACE && String.valueOf(value).matches("\\{place\\d?\\.id}")) {
			return "The " + targetName(targetOf(String.valueOf(value))).toLowerCase();
		}
		if (field.kind() == FieldKind.CHOICE && String.valueOf(value).matches("\\{place\\d?\\.kind}")) {
			return "The " + targetName(targetOf(String.valueOf(value))).toLowerCase() + "'s kind";
		}
		return switch (field.kind()) {
			case LOCATION -> buildingSpot(String.valueOf(entry.values.get("x"))) != null
					? "Building: " + buildingSpot(String.valueOf(entry.values.get("x")))
					: spotName(String.valueOf(entry.values.get("x"))) != null ? spotName(String.valueOf(entry.values.get("x")))
					: entry.values.get("world") + " (" + entry.values.get("x") + ", "
					+ (entry.values.containsKey("y") ? entry.values.get("y") + ", " : "") + entry.values.get("z") + ")";
			case PLACE -> (entry.values.get("name") != null ? Text.color(String.valueOf(entry.values.get("name"))) : "#" + value)
					+ " (" + entry.values.get("world") + " " + entry.values.get("x") + ", " + entry.values.get("z") + ")";
			case CHOICE -> Text.pretty(String.valueOf(value));
			case ITEMS -> (entry.values.get("pick") instanceof Number p ? p + " at random of: " : "") + (Boolean.TRUE.equals(entry.values.get("random_amount")) ? "up to " : "")
					+ itemsText((List<?>) value);
			case NPC -> "{giver.npc}".equals(value) ? "The quest giver" : otherNumber(value) > 0 ? otherName(otherNumber(value)) + " (random)" : personName(String.valueOf(value)) != null ? personName(String.valueOf(value)) : value instanceof Number n ? Npcs.name(n.intValue()) + " (#" + n + ")" : String.valueOf(value);
			case DURATION -> value instanceof Number n ? Text.formatDuration(n.longValue()) : String.valueOf(value);
			case BOOL -> Boolean.TRUE.equals(value) ? "Yes" : "No";
			case ENTITY -> Text.pretty(String.valueOf(value));
			case QUEST -> questName(qr, String.valueOf(value));
			default -> Text.color(String.valueOf(value));
		};
	}

	/** @return The quest's name (and id), or the id with a warning if no such quest is loaded. */
	private static String questName(QuestRegister qr, String id) {
		Quest quest = qr.getQuest(id);
		return quest == null ? id + " (not loaded!)" : Text.strip(quest.getName()) + " (" + id + ")";
	}

	private static String itemsText(List<?> items) {
		List<String> parts = new ArrayList<>();
		for (Object o : items) {
			if (o instanceof Map<?, ?> m) {
				Object amount = m.get("amount");
				String mode = m.get("exact_name") != null || m.get("exact_lore") != null || m.get("exact_gear_level") != null ? "any " : "";
				parts.add((amount == null ? 1 : AmountMenu.isScaling(amount) ? "Scaling " : amount) + "x " + mode
						+ (m.get("quest_item") != null ? "quest item " + m.get("quest_item") : Text.pretty(String.valueOf(m.get("material")))) + (m.get("name") != null || m.get("lore") != null || m.get("gear_level") != null ? " (exact)" : ""));
			}
		}
		if (parts.size() <= EditorMenu.LISTED) {
			return String.join(", ", parts);
		}
		return String.join(", ", parts.subList(0, EditorMenu.LISTED)) + "\n... and " + (parts.size() - EditorMenu.LISTED) + " more";
	}

	/** Lore lines summing up an entry: one per setting. */
	static List<String> summary(EntryKind kind, QuestDraft.Entry entry, QuestRegister qr) {
		List<String> lines = new ArrayList<>();
		for (Field field : EditorSchemas.info(kind, entry).fields()) {
			if (isSet(entry, field) || field.required()) {
				ChatColor color = isSet(entry, field) ? ChatColor.WHITE : ChatColor.RED;
				lines.add(ChatColor.GRAY + field.label() + ": " + color + display(entry, field, qr));
			}
		}
		return lines;
	}

	/** In a template, a number may be a placeholder like {reward.money} (filled in when a quest is made). */
	private boolean isPlaceholder(String text) {
		QuestDraft d = draft();
		return d != null && d.isTemplate() && text.matches("\\{[a-z]+\\.[a-z0-9_]+\\}");
	}

	private String placeholderHint() {
		QuestDraft d = editor.getDraft(player);
		return d != null && d.isTemplate() && entry.getType().equals("LEVEL") ? " {zone.level} works too." : "";
	}
}
