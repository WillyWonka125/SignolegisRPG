package io.github.willywonka125.SignolegisRPG.quests.generated;

import java.util.Random;

/** Random names for generated quests: {boss.name} and {relic.name}. */
final class NameGen {

	private static final String[] BOSS_FIRST = { "Morvath", "Kessra", "Ulgrim", "Sereth", "Draven", "Ashka", "Volgar", "Nyxa",
			"Brannoc", "Thessaly", "Grol", "Ithren", "Vask", "Mirelda", "Korrin", "Zeph", "Hadra", "Orsk", "Lyssa", "Torvald" };
	private static final String[] BOSS_TITLE = { "the Hollow", "the Cinder Warden", "the Gravebound", "the Unburied",
			"Rot-Tongue", "the Ash Queen", "Ironjaw", "the Pale", "the Drowned King", "Bonecaller", "the Faithless",
			"the Last Miner", "the Hungering", "of the Black Pit", "the Oathbreaker", "Stonehide", "the Forgotten",
			"the Rust Knight", "the Lantern-Thief", "Nightweaver" };
	private static final String[] RELIC_ADJ = { "Ember", "Grave", "Silver", "Ashen", "Sunken", "Hollow", "Runed", "Gilded",
			"Weeping", "Starlit", "Cracked", "Blessed", "Thorned", "Moonlit", "Iron", "Whispering", "Frost", "Old" };
	private static final String[] RELIC_NOUN = { "Chalice", "Locket", "Crown", "Lantern", "Seal", "Idol", "Reliquary", "Censer",
			"Signet", "Horn", "Tablet", "Key", "Compass", "Bell", "Circlet", "Talisman", "Ledger", "Heart" };

	private NameGen() { }

	static String boss(Random r) {
		return BOSS_FIRST[r.nextInt(BOSS_FIRST.length)] + " " + BOSS_TITLE[r.nextInt(BOSS_TITLE.length)];
	}

	static String relic(Random r) {
		return RELIC_ADJ[r.nextInt(RELIC_ADJ.length)] + " " + RELIC_NOUN[r.nextInt(RELIC_NOUN.length)];
	}
}
