package io.github.willywonka125.SignolegisRPG.quests.rewards;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What gear each quest giver job hands out, and what it's called. Pieces are Material name endings
 * (SWORD, HOE, HELMET...) or untiered items (BOW, CROSSBOW, MACE, TRIDENT); GearReward picks the material
 * by quest level. Jobs not listed (hand-written quests, custom pools) use {@link #GENERIC}.
 *
 * @param weapons Pieces for slot: weapon.
 * @param armor Pieces for slot: armor.
 * @param tools Pieces for slot: tool.
 * @param any Pieces for slot: any (what this giver would actually have lying around; repeats = more likely).
 * @param plain Words for plain gear: "Muddy Iron Hoe".
 * @param good Adjectives for good gear: "Harvest-Blessed Iron Hoe".
 * @param suffixes Endings for good gear: "... of Good Soil".
 */
public record GearThemes(List<String> weapons, List<String> armor, List<String> tools, List<String> any,
		List<String> plain, List<String> good, List<String> suffixes) {

	/** Shared by every job's plain gear, on top of its own words. */
	static final List<String> PLAIN_COMMON = List.of("Worn", "Secondhand", "Slightly Dented", "Serviceable", "Well-Used",
			"Borrowed", "Patched-Up", "Perfectly Adequate", "Mostly Rust-Free");

	private static final List<String> WEAPONS = List.of("SWORD", "AXE", "BOW", "CROSSBOW", "MACE");
	private static final List<String> ARMOR = List.of("HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS");
	private static final List<String> TOOLS = List.of("PICKAXE", "AXE", "SHOVEL", "HOE");

	/** Anyone without a theme. Epic names are fine here: it's mostly boss quests. */
	static final GearThemes GENERIC = new GearThemes(WEAPONS, ARMOR, TOOLS,
			List.of("SWORD", "AXE", "BOW", "HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS", "PICKAXE"),
			List.of("Plain", "Sturdy"),
			List.of("Emberforged", "Stormbound", "Gravewrought", "Oathsworn", "Duskwoven", "Ironheart", "Frostbitten",
					"Sunlit", "Ashen", "Runed", "Old King's", "Hollow", "Wildgrown", "Starfallen", "Silvered", "Deepdelved",
					"Thornbound", "Ancestral"),
			List.of("of the Deep", "of Embers", "of the Watch", "of Quiet Graves", "of the Long Road", "of Stone and Root",
					"of the Lost Crew", "of Mercy", "of the Old Roads", "of Thunder", "of the Hearth", "of the Barrow",
					"of Unbroken Oaths"));

	private static final Map<String, GearThemes> JOBS = Map.ofEntries(
			Map.entry("farmer", new GearThemes(List.of("AXE"), List.of("HELMET", "BOOTS"), List.of("HOE", "SHOVEL"),
					List.of("HOE", "HOE", "SHOVEL", "BOOTS"),
					List.of("Muddy", "Hay-Stuffed", "Turnip-Stained", "Field-Worn"),
					List.of("Harvest-Blessed", "Sun-Baked", "Furrowed", "Bountiful"),
					List.of("of Good Soil", "of the First Harvest", "of the Long Furrow", "of Ripe Barley"))),
			Map.entry("miller", new GearThemes(List.of("AXE"), List.of("HELMET", "BOOTS"), List.of("HOE", "SHOVEL", "AXE"),
					List.of("HOE", "SHOVEL", "AXE", "BOOTS"),
					List.of("Flour-Dusted", "Floury", "Sack-Worn", "Creaky"),
					List.of("Millstone", "Windworn", "Fine-Ground", "Wheelwright's"),
					List.of("of the Turning Sails", "of Fine Flour", "of the Millrace"))),
			Map.entry("herder", new GearThemes(List.of("SWORD", "AXE"), List.of("BOOTS", "LEGGINGS", "HELMET"), List.of("HOE", "SHOVEL"),
					List.of("BOOTS", "LEGGINGS", "HOE"),
					List.of("Woolly", "Sheep-Chewed", "Smells-Like-Goat", "Mud-Caked"),
					List.of("Shepherd's", "Flockwarden", "Hillwalker's", "Wolfbane"),
					List.of("of the Fold", "of the High Pasture", "of the Lost Lamb"))),
			Map.entry("woodcutter", new GearThemes(List.of("AXE"), List.of("BOOTS", "HELMET"), List.of("AXE"),
					List.of("AXE", "AXE", "AXE", "BOOTS"),
					List.of("Sap-Sticky", "Splintery", "Notched", "Bark-Scuffed"),
					List.of("Oakfeller", "Timberwise", "Heartwood", "Greenwood"),
					List.of("of the Tall Pines", "of the Deep Wood", "of Fallen Oaks"))),
			Map.entry("miner", new GearThemes(List.of("AXE", "SWORD"), List.of("HELMET", "BOOTS"), List.of("PICKAXE", "SHOVEL"),
					List.of("PICKAXE", "PICKAXE", "SHOVEL", "HELMET"),
					List.of("Soot-Black", "Chipped", "Dusty", "Cave-Damp"),
					List.of("Deepdelved", "Veinseeker", "Stoneborn", "Lodefinder"),
					List.of("of the Deep Seam", "of Stone and Root", "of the Lost Crew"))),
			Map.entry("blacksmith", new GearThemes(List.of("SWORD", "AXE", "MACE"), ARMOR, List.of("PICKAXE", "AXE"),
					List.of("SWORD", "AXE", "HELMET", "CHESTPLATE", "PICKAXE"),
					List.of("Practice", "Apprentice-Made", "Lopsided", "Unpolished"),
					List.of("Emberforged", "Anvil-True", "Masterwork", "Ironheart"),
					List.of("of Embers", "of the Hammer", "of the Hot Forge"))),
			Map.entry("guard", new GearThemes(List.of("SWORD", "CROSSBOW", "AXE"), ARMOR, List.of("SHOVEL"),
					List.of("SWORD", "CROSSBOW", "HELMET", "CHESTPLATE", "LEGGINGS"),
					List.of("Watch-Issue", "Standard-Issue", "Dented", "Barracks"),
					List.of("Oathsworn", "Gatewarden", "Captain's", "Shieldwall"),
					List.of("of the Watch", "of the Gate", "of Unbroken Oaths"))),
			Map.entry("watchman", new GearThemes(List.of("BOW", "CROSSBOW", "SWORD"), List.of("HELMET", "BOOTS", "LEGGINGS"), List.of("SHOVEL"),
					List.of("BOW", "CROSSBOW", "HELMET", "BOOTS"),
					List.of("Night-Shift", "Rain-Soaked", "Yawning", "Tower-Issue"),
					List.of("Farsighted", "Nightwatch", "Hawkeyed", "Lanternlit"),
					List.of("of the Long Night", "of the Lookout", "of the Watch"))),
			Map.entry("gravedigger", new GearThemes(List.of("AXE"), List.of("BOOTS", "HELMET"), List.of("SHOVEL", "HOE"),
					List.of("SHOVEL", "SHOVEL", "BOOTS"),
					List.of("Grave-Dirt", "Damp", "Muddy", "Suspiciously Clean"),
					List.of("Gravewrought", "Restful", "Barrowkeeper's", "Mournful"),
					List.of("of Quiet Graves", "of the Barrow", "of Final Rest"))),
			Map.entry("priest", new GearThemes(List.of("MACE"), List.of("HELMET", "CHESTPLATE", "BOOTS"), List.of("SHOVEL"),
					List.of("MACE", "HELMET", "BOOTS"),
					List.of("Candle-Waxed", "Incense-Smoked", "Donated", "Pew-Worn"),
					List.of("Hallowed", "Sunlit", "Blessed", "Pilgrim's"),
					List.of("of Mercy", "of the Morning Bell", "of Small Miracles"))),
			Map.entry("wizard", new GearThemes(List.of("TRIDENT", "SWORD"), List.of("HELMET", "BOOTS"), List.of("PICKAXE"),
					List.of("TRIDENT", "HELMET", "BOOTS"),
					List.of("Faintly Glowing", "Singed", "Mislabeled", "Experimental"),
					List.of("Runed", "Starfallen", "Spellwoven", "Arcane"),
					List.of("of Thunder", "of Strange Stars", "of the Seventh Sigil"))),
			Map.entry("librarian", new GearThemes(List.of("SWORD"), List.of("HELMET", "BOOTS"), List.of("SHOVEL"),
					List.of("BOOTS", "HELMET", "SWORD"),
					List.of("Ink-Stained", "Overdue", "Dog-Eared", "Dusty"),
					List.of("Scholar's", "Lorebound", "Annotated", "Well-Read"),
					List.of("of Lost Pages", "of the Quiet Stacks", "of Footnotes"))),
			Map.entry("steward", new GearThemes(List.of("SWORD"), List.of("HELMET", "CHESTPLATE", "BOOTS"), List.of("SHOVEL"),
					List.of("SWORD", "HELMET", "CHESTPLATE"),
					List.of("Inventoried", "Tax-Exempt", "Ledger-Listed", "Surplus"),
					List.of("Lord's", "Stately", "Sealed", "Chancellor's"),
					List.of("of the Manor", "of Fair Accounts", "of the Old Roads"))),
			Map.entry("merchant", new GearThemes(List.of("CROSSBOW", "SWORD"), List.of("BOOTS", "LEGGINGS", "HELMET"), List.of("PICKAXE"),
					List.of("CROSSBOW", "SWORD", "BOOTS", "LEGGINGS"),
					List.of("Discount", "Bargain-Bin", "Slightly Used", "Last Season's"),
					List.of("Gilded", "Caravan", "Far-Traded", "Premium"),
					List.of("of the Long Road", "of Good Bargains", "of Distant Markets"))),
			Map.entry("innkeeper", new GearThemes(List.of("AXE", "SWORD"), List.of("BOOTS", "HELMET"), List.of("AXE", "SHOVEL"),
					List.of("AXE", "SWORD", "BOOTS"),
					List.of("Ale-Soaked", "Greasy", "Lost-and-Found", "Tab-Settling"),
					List.of("Hearthkeeper's", "Warm-Handled", "Barkeep's", "Cellar-Kept"),
					List.of("of the Hearth", "of the Full Tankard", "of Last Orders"))),
			Map.entry("elder", new GearThemes(List.of("AXE", "SWORD"), List.of("BOOTS", "HELMET"), List.of("HOE", "SHOVEL"),
					List.of("HOE", "SHOVEL", "AXE", "BOOTS"),
					List.of("Heirloom-ish", "Rickety", "Grandad's", "Shed-Found"),
					List.of("Ancestral", "Old King's", "Village", "Time-Honored"),
					List.of("of the Old Days", "of Simpler Times", "of the Village Green"))));

	/** Where each job's spare gear comes from, for reward lines: "Maybe: something from the shed". */
	private static final Map<String, String> STASH = Map.ofEntries(
			Map.entry("farmer", "the shed"), Map.entry("miller", "behind the flour sacks"),
			Map.entry("herder", "the shepherd's hut"), Map.entry("woodcutter", "the woodpile"),
			Map.entry("miner", "the bottom of a mine cart"), Map.entry("blacksmith", "the reject pile by the forge"),
			Map.entry("guard", "the barracks"), Map.entry("watchman", "the tower's spare kit"),
			Map.entry("gravedigger", "a grave, probably"), Map.entry("priest", "the poor box"),
			Map.entry("wizard", "a cupboard that hums"), Map.entry("librarian", "the lost and found"),
			Map.entry("steward", "the manor's storeroom"), Map.entry("merchant", "the bargain bin"),
			Map.entry("innkeeper", "the lost and found behind the bar"), Map.entry("elder", "the village shed"));

	/** @return Where the job's spare gear comes from, e.g. "the shed"; "the back room" for unknown jobs. */
	public static String stash(String job) {
		return job == null ? "the back room" : STASH.getOrDefault(job.toLowerCase(Locale.ROOT).replace(' ', '_'), "the back room");
	}

	/** @return The job's theme, or GENERIC for null and unknown jobs. */
	public static GearThemes of(String job) {
		return job == null ? GENERIC : JOBS.getOrDefault(job.toLowerCase(Locale.ROOT).replace(' ', '_'), GENERIC);
	}

	/** @return Pieces for a slot (weapon, armor, tool or any). */
	public List<String> pieces(String slot) {
		List<String> l = switch (slot) {
			case "weapon" -> weapons;
			case "armor" -> armor;
			case "tool" -> tools;
			default -> any;
		};
		return l.isEmpty() ? GENERIC.pieces(slot) : l;
	}
}
