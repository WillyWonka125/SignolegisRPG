package io.github.willywonka125.SignolegisRPG.quests.editor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.bukkit.Material;

/**
 * What the editor knows about each objective / reward / prerequisite type: its icon, a short explanation,
 * and which settings it has. These must match what the type's constructor reads.
 * A type that isn't listed here (e.g. one added later) can still be edited: its existing settings are shown as text.
 */
public final class EditorSchemas {

	/** The three kinds of entries in a quest. */
	public enum EntryKind {
		OBJECTIVE("Objective"), REWARD("Reward"), CONDITION("Requirement");

		public final String label;

		EntryKind(String label) {
			this.label = label;
		}
	}

	/** How a setting is edited. */
	public enum FieldKind {
		/** Typed in chat. */
		TEXT,
		/** Whole number, typed in chat. */
		INT,
		/** Seconds, typed in chat; 90, 30m, 2h or 1d also work. */
		DURATION,
		/** Number with decimals, typed in chat. */
		DOUBLE,
		/** Click to switch on/off. */
		BOOL,
		/** Right-click a Citizens NPC (or type its id). */
		NPC,
		/** Entity type, typed in chat. */
		ENTITY,
		/** Item list, picked from your inventory. */
		ITEMS,
		/** world/x/y/z, set to where you stand. */
		LOCATION,
		/** Another quest, picked from a menu. */
		QUEST,
		/** One of the field's choices: click to cycle. Changing it clears the type's PLACE field. */
		CHOICE,
		/** A generated place (place/id/world/x/z/name), set to the one you stand in. Key "id" (for isSet). */
		PLACE
	}

	/**
	 * One setting. For LOCATION, key is unused (it covers world, x, y and z).
	 * choices: the values a CHOICE field cycles through (empty for other kinds).
	 */
	public record Field(String key, FieldKind kind, String label, boolean required, String help, List<String> choices) {
		public Field(String key, FieldKind kind, String label, boolean required, String help) {
			this(key, kind, label, required, help, List.of());
		}
	}

	/** One type. defaults are put into a new entry of this type. */
	public record TypeInfo(String type, Material icon, String summary, List<Field> fields, Map<String, Object> defaults) { }

	private static final Map<EntryKind, Map<String, TypeInfo>> TYPES = new LinkedHashMap<>();

	private static final Field DESCRIPTION = new Field("description", FieldKind.TEXT, "Description", false,
			"Replaces the generated text shown to players.");

	static {
		for (EntryKind kind : EntryKind.values()) {
			TYPES.put(kind, new LinkedHashMap<>());
		}
		objective("KILL", Material.IRON_SWORD, "Kill mobs.", Map.of("amount", 1),
				new Field("entity", FieldKind.ENTITY, "Mob type", false, "Empty = any mob (not with a spawn spot)."),
				new Field("amount", FieldKind.INT, "Amount", true, "How many to kill."),
				new Field("", FieldKind.LOCATION, "Spawn spot", false,
						"Optional. Click to use where you stand: the quest spawns the mobs there, and only they count."),
				new Field("radius", FieldKind.INT, "Spawn radius", false, "How close the player must come. Default 24."),
				DESCRIPTION);
		objective("COLLECT", Material.CHEST, "Have items in your inventory (nothing is taken).", Map.of(),
				new Field("items", FieldKind.ITEMS, "Items", true, "Click items in your inventory to add them."),
				DESCRIPTION);
		objective("DELIVER", Material.HOPPER, "Bring items to an NPC (they are taken).", Map.of(),
				new Field("npc", FieldKind.NPC, "NPC", true, "Who to bring the items to."),
				new Field("items", FieldKind.ITEMS, "Items", true, "Click items in your inventory to add them."),
				DESCRIPTION);
		objective("PAY", Material.GOLD_INGOT, "Pay money to an NPC.", Map.of("amount", 50),
				new Field("npc", FieldKind.NPC, "NPC", true, "Who to pay."),
				new Field("amount", FieldKind.INT, "Amount", true, "How much money."),
				new Field("min_amount", FieldKind.INT, "Lowest amount", false, "Templates: ask a random amount from this up to Amount."),
				DESCRIPTION);
		objective("TALK", Material.PLAYER_HEAD, "Right-click an NPC.", Map.of(),
				new Field("npc", FieldKind.NPC, "NPC", true, "Who to talk to."),
				DESCRIPTION);
		objective("LOCATION", Material.COMPASS, "Go to a place.", Map.of("radius", 3),
				new Field("", FieldKind.LOCATION, "Location", true, "Click to use where you are standing."),
				new Field("radius", FieldKind.DOUBLE, "Radius", false, "How close counts, in blocks. Default 3."),
				DESCRIPTION);
		objective("ENTER", Material.FILLED_MAP, "Go into a generated place (a town, dungeon, site...).", Map.of("place", "settlement"),
				new Field("place", FieldKind.CHOICE, "Kind of place", true, "What kind of place counts.",
						List.of("settlement", "dungeon", "volcano", "site", "world_tree", "building")),
				new Field("id", FieldKind.PLACE, "Which place", false,
						"Stand in the place and click. Empty = any place of this kind (narrow it down below)."),
				new Field("subtype", FieldKind.TEXT, "Subtype", false,
						"Only for 'any place': settlement type (village, town...), site type, dungeon theme or building kind (inn, smithy...)."),
				new Field("min_tier", FieldKind.INT, "Minimum tier", false, "Only for 'any place': dungeons and volcanoes of this tier or higher."),
				DESCRIPTION);
		objective("BOSS", Material.WITHER_SKELETON_SKULL, "Beat a boss that appears when the player comes near the spot.",
				Map.of("entity", "ZOMBIE", "name", "&4Boss"),
				new Field("", FieldKind.LOCATION, "Spot", true, "Click to use where you are standing."),
				new Field("entity", FieldKind.ENTITY, "Mob type", true, "What the boss is."),
				new Field("name", FieldKind.TEXT, "Name", false, "Shown above it and on its health bar."),
				new Field("health", FieldKind.DOUBLE, "Health x", false, "Times the mob's normal health. Default 6."),
				new Field("damage", FieldKind.DOUBLE, "Damage x", false, "Times the mob's normal damage. Default 1.5."),
				new Field("minions", FieldKind.ENTITY, "Minions", false, "Mob type of its helpers. Empty = same as the boss."),
				new Field("abilities", FieldKind.TEXT, "Abilities", false, "Any of slam, summon, fire, teleport (comma separated)."),
				new Field("drop", FieldKind.TEXT, "Drop", false, "Key of a quest item (quest_items in the file) the player gets."),
				DESCRIPTION);
		objective("FIND", Material.SPYGLASS, "Find a hidden quest item at a spot (sparkles nearby).", Map.of(),
				new Field("", FieldKind.LOCATION, "Spot", true, "Click to use where you are standing."),
				new Field("item", FieldKind.TEXT, "Item", true, "Key of a quest item (quest_items in the file)."),
				DESCRIPTION);
		objective("WAIT", Material.CLOCK, "Wait, counted from the start of the stage.", Map.of("seconds", 60),
				new Field("seconds", FieldKind.DURATION, "Time", true, "Seconds, or e.g. 30m, 2h, 1d."),
				DESCRIPTION);
		objective("LEVEL", Material.EXPERIENCE_BOTTLE, "Reach a level (SignolegisRPG level, not vanilla XP).", Map.of("level", 10),
				new Field("level", FieldKind.INT, "Level", true, "The level to reach."),
				DESCRIPTION);

		reward("XP", Material.EXPERIENCE_BOTTLE, "Give level XP, scaled by the quest's level.", Map.of("size", "standard"),
				new Field("size", FieldKind.CHOICE, "Size", false,
						"Scaled by quest level: quick, standard, long, story (config points); auto = from the quest's complexity.",
						List.of("auto", "quick", "standard", "long", "story")),
				new Field("amount", FieldKind.INT, "Fixed amount", false, "Instead of a size."));
		reward("ITEMS", Material.CHEST, "Give items (extra ones drop at the player's feet).", Map.of(),
				new Field("items", FieldKind.ITEMS, "Items", true, "Click items in your inventory to add them."));
		reward("COMMAND", Material.COMMAND_BLOCK, "Run a console command; {player} = the player's name.", Map.of(),
				new Field("command", FieldKind.TEXT, "Command", true, "Without the /, e.g. give {player} diamond 1"),
				new Field("description", FieldKind.TEXT, "Description", false, "Shown in reward lists; empty = hidden."));
		reward("MONEY", Material.GOLD_INGOT, "Give money (needs Vault and an economy plugin).", Map.of("amount", 100),
				new Field("amount", FieldKind.DOUBLE, "Amount", true, "How much money."));

		reward("GEAR", Material.DIAMOND_SWORD, "Give a generated weapon, armour piece or tool at the quest's level.",
				Map.of("slot", "any"),
				new Field("slot", FieldKind.CHOICE, "Kind", false, "What kind of gear.", List.of("any", "weapon", "armor", "tool")),
				new Field("name", FieldKind.TEXT, "Name", false, "Empty = a generated name."));

		condition("QUEST_COMPLETED", Material.WRITTEN_BOOK, "Must have completed another quest.", Map.of(),
				new Field("quest", FieldKind.QUEST, "Quest", true, "Click to pick the quest."),
				new Field("times", FieldKind.INT, "Times completed", false, "How many times it must be completed. Default 1."));
		condition("PERMISSION", Material.NAME_TAG, "Must have a permission.", Map.of(),
				new Field("permission", FieldKind.TEXT, "Permission", true, "e.g. signolegis.rank.knight"),
				new Field("description", FieldKind.TEXT, "Description", false, "Shown when the player doesn't have it."));
		condition("LEVEL", Material.EXPERIENCE_BOTTLE, "Must be at least this level (SignolegisRPG level, not vanilla XP).", Map.of("level", 5),
				new Field("level", FieldKind.INT, "Level", true, "Minimum level."));
	}

	private EditorSchemas() { }

	private static void objective(String type, Material icon, String summary, Map<String, Object> defaults, Field... fields) {
		add(EntryKind.OBJECTIVE, type, icon, summary, defaults, fields);
	}

	private static void reward(String type, Material icon, String summary, Map<String, Object> defaults, Field... fields) {
		add(EntryKind.REWARD, type, icon, summary, defaults, fields);
	}

	private static void condition(String type, Material icon, String summary, Map<String, Object> defaults, Field... fields) {
		add(EntryKind.CONDITION, type, icon, summary, defaults, fields);
	}

	private static void add(EntryKind kind, String type, Material icon, String summary, Map<String, Object> defaults, Field... fields) {
		TYPES.get(kind).put(type, new TypeInfo(type, icon, summary, List.of(fields), defaults));
	}

	/** @return The known types of this kind, in display order. */
	public static List<TypeInfo> types(EntryKind kind) {
		return new ArrayList<>(TYPES.get(kind).values());
	}

	/**
	 * @return What the editor knows about this entry's type. For a type it doesn't know, a stand-in whose
	 * fields are the entry's existing settings, edited as text.
	 */
	public static TypeInfo info(EntryKind kind, QuestDraft.Entry entry) {
		TypeInfo known = TYPES.get(kind).get(entry.getType());
		if (known != null) {
			return known;
		}
		List<Field> fields = new ArrayList<>();
		for (String key : entry.values.keySet()) {
			if (!key.equals("type")) {
				fields.add(new Field(key, FieldKind.TEXT, key, false, "Unknown type: edited as text."));
			}
		}
		return new TypeInfo(entry.getType(), Material.PAPER, "A type the editor doesn't know.", fields, Map.of());
	}
}
