package io.github.willywonka125.SignolegisRPG.quests.generated;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.Test;

/**
 * Checks every quest template bundled in src/main/resources/quest_templates without a server:
 * it loads, its placeholders can all be filled, and it only uses known types, pools, entities and items.
 * Run with: mvn test -Dtest=BundledTemplatesTest
 * Only some files: -Dtemplates.prefix=farmer_ (checks files whose names start with that).
 */
class BundledTemplatesTest {

	private static final File FOLDER = new File("src/main/resources/quest_templates");

	/** Giver jobs (pools) of the quest givers placed at generated towns and sites, plus default. */
	static final Set<String> POOLS = Set.of("default", "innkeeper", "priest", "blacksmith", "merchant", "librarian", "steward",
			"guard", "watchman", "wizard", "farmer", "miller", "herder", "woodcutter", "miner", "gravedigger", "elder", "baker",
			"apothecary", "watch_captain", "stablehand", "fisherman", "bishop", "chancellor", "master", "servant");
	static final Set<String> OBJECTIVES = Set.of("KILL", "COLLECT", "DELIVER", "TALK", "LOCATION", "WAIT", "LEVEL", "ENTER",
			"BOSS", "FIND");
	static final Set<String> REWARDS = Set.of("XP", "ITEMS", "COMMAND", "MONEY", "GEAR");
	static final Set<String> ABILITIES = Set.of("slam", "summon", "fire", "teleport");
	static final Set<String> SLOTS = Set.of("weapon", "armor", "tool", "any");
	static final Set<String> PLACES = Set.of("settlement", "dungeon", "volcano", "site", "world_tree", "building");
	static final Set<String> SIZES = Set.of("quick", "standard", "long", "story", "auto");
	/** template.target.subtype values per place kind (lower case; the server ignores case). */
	static final Map<String, Set<String>> SUBTYPES = Map.of(
			"settlement", Set.of("hamlet", "village", "town", "city", "capitol", "ruins"),
			"dungeon", Set.of("crypt", "deep"),
			"site", Set.of("inn", "farmstead", "windmill", "cottage", "wizard_tower", "shrine", "lookout", "stone_circle",
					"graveyard", "mine", "bandit_camp", "ruin"));

	@Test
	void allBundledTemplatesAreValid() {
		String prefix = System.getProperty("templates.prefix", "");
		File[] files = FOLDER.listFiles((d, n) -> n.endsWith(".yml") && n.startsWith(prefix));
		assertTrue(files != null && files.length > 0, "no templates found in " + FOLDER);
		List<String> problems = new ArrayList<>();
		for (File f : files) {
			String id = f.getName().substring(0, f.getName().length() - 4);
			try {
				check(id, f, problems);
			} catch (RuntimeException | LinkageError e) {
				problems.add(f.getName() + ": " + e);
			}
		}
		if (!problems.isEmpty()) {
			fail(problems.size() + " problem(s):\n  " + String.join("\n  ", problems));
		}
	}

	private static void check(String id, File f, List<String> problems) {
		String where = f.getName() + ": ";
		if (!id.matches("[a-z0-9_]+")) {
			problems.add(where + "file name may only use a-z, 0-9 and _");
		}
		YamlConfiguration yml = YamlConfiguration.loadConfiguration(f);
		if (yml.getKeys(false).isEmpty()) {
			problems.add(where + "empty or not valid YAML");
			return;
		}
		if (!yml.isSet("template.creator")) {
			problems.add(where + "bundled templates must say template.creator (Claude or Human)");
		}
		QuestTemplate t = QuestTemplate.load(id, yml);
		for (String pool : t.pools()) {
			if (!POOLS.contains(pool)) {
				problems.add(where + "unknown pool '" + pool + "' (use one of " + POOLS + ")");
			}
		}
		if (t.target() != null) {
			String kind = yml.getString("template.target.place", "");
			Set<String> known = SUBTYPES.get(kind);
			for (String sub : t.target().subtypes()) {
				if (known == null || !known.contains(sub)) {
					problems.add(where + "unknown subtype '" + sub + "' for place " + kind + (known == null ? "" : " (use " + known + ")"));
				}
			}
		}
		if (!yml.isString("name") || !yml.isString("description")) {
			problems.add(where + "needs a name and a description");
		}
		if (!yml.isString("dialogue.offer") || !yml.isString("dialogue.complete")) {
			problems.add(where + "needs dialogue.offer and dialogue.complete");
		}

		// Fill the placeholders like the server does, then look for leftovers.
		Map<String, Object> values = new HashMap<>();
		values.put("giver.name", "Example");
		values.put("giver.place", "Example");
		values.put("giver.npc", 1);
		values.put("zone.level", 1);
		values.put("other.npc", 1);
		values.put("other.name", "Example");
		values.put("other.place", "Example");
		values.put("boss.name", "Example the Boss");
		values.put("relic.name", "Example Relic");
		t.rewardAmounts().keySet().forEach(n -> values.put("reward." + n, 10));
		if (t.target() != null) {
			for (String k : List.of("name", "world", "kind", "type", "direction")) {
				values.put("place." + k, "example");
			}
			for (String k : List.of("id", "x", "z", "tier", "distance", "boss_x", "boss_y", "boss_z", "hide_x", "hide_y", "hide_z")) {
				values.put("place." + k, 1);
			}
		}
		t.buildings().forEach(bs -> bs.putExample(values, "example"));
		Object body = Placeholders.apply(t.body(), values);
		Set<String> left = Placeholders.leftovers(body);
		if (!left.isEmpty()) {
			problems.add(where + "unknown placeholders " + left + (t.target() == null && left.stream().anyMatch(s -> s.startsWith("place."))
					? " ({place.*} needs a template.target)" : ""));
		}

		@SuppressWarnings("unchecked")
		Map<String, Object> b = (Map<String, Object>) body;
		// Quest items: { material, name, lore }.
		Set<String> questItems = new java.util.HashSet<>();
		if (b.get("quest_items") instanceof Map<?, ?> qi) {
			for (Map.Entry<?, ?> e : qi.entrySet()) {
				String key = String.valueOf(e.getKey());
				questItems.add(key);
				if (!key.matches("[a-z0-9_]+") || !(e.getValue() instanceof Map<?, ?> item)) {
					problems.add(where + "quest item '" + key + "' must be a-z, 0-9, _ with { material, name }");
					continue;
				}
				material(where + "quest item " + key + ": ", String.valueOf(item.get("material")), problems);
				if (item.get("name") == null) {
					problems.add(where + "quest item " + key + " needs a name");
				}
			}
		} else if (b.get("quest_items") != null) {
			problems.add(where + "quest_items must be key: { material, name, lore }");
		}
		Set<String> usedItems = new java.util.HashSet<>();
		Set<String> givenItems = new java.util.HashSet<>();
		boolean deep = t.deep();
		Object stages = b.get("stages");
		if (!(stages instanceof List<?> stageList) || stageList.isEmpty()) {
			problems.add(where + "needs at least one stage");
			return;
		}
		for (Object s : stageList) {
			if (!(s instanceof Map<?, ?> stage) || !(stage.get("objectives") instanceof Map<?, ?> objs) || objs.isEmpty()) {
				problems.add(where + "every stage needs a description and objectives");
				continue;
			}
			for (Map.Entry<?, ?> e : objs.entrySet()) {
				if (e.getValue() instanceof Map<?, ?> obj && obj.get("conversation") != null) {
					String type = String.valueOf(obj.get("type"));
					if (!type.equals("TALK") && !type.equals("DELIVER")) {
						problems.add(where + "objective " + e.getKey() + ": only TALK and DELIVER can have a conversation");
					}
					try {
						io.github.willywonka125.SignolegisRPG.quests.Conversation.parse(obj.get("conversation"));
					} catch (IllegalArgumentException ex) {
						problems.add(where + "objective " + e.getKey() + ": " + ex.getMessage());
					}
				}
				if (!String.valueOf(e.getKey()).matches("[a-z0-9_]+")) {
					problems.add(where + "objective id '" + e.getKey() + "' may only use a-z, 0-9 and _");
				}
				if (e.getValue() instanceof Map<?, ?> obj) {
					checkObjective(where + "objective " + e.getKey() + ": ", obj, problems, questItems, usedItems, givenItems);
				} else {
					problems.add(where + "objective " + e.getKey() + " isn't a { type: ... } map");
				}
			}
		}
		for (String used : usedItems) {
			if (!givenItems.contains(used)) {
				problems.add(where + "quest item '" + used + "' is asked for but no BOSS drop or FIND gives it");
			}
		}
		boolean gear = false;
		if (b.get("rewards") instanceof List<?> rewards) {
			for (Object r : rewards) {
				if (r instanceof Map<?, ?> reward) {
					checkReward(where, reward, problems);
					gear |= "GEAR".equals(String.valueOf(reward.get("type")));
				}
			}
		} else {
			problems.add(where + "needs rewards");
		}
		if (deep && !gear) {
			problems.add(where + "quests with a BOSS or FIND must give a GEAR reward");
		}
	}

	private static void checkObjective(String where, Map<?, ?> obj, List<String> problems, Set<String> questItems,
			Set<String> usedItems, Set<String> givenItems) {
		String type = String.valueOf(obj.get("type"));
		if (!OBJECTIVES.contains(type)) {
			problems.add(where + "unknown type '" + type + "'");
			return;
		}
		switch (type) {
		case "KILL" -> {
			if (obj.get("entity") != null) {
				entity(where, String.valueOf(obj.get("entity")), problems);
			}
			positive(where, obj.get("amount"), problems);
		}
		case "COLLECT", "DELIVER" -> {
			if (obj.get("items") instanceof List<?> list) {
				for (Object o : list) {
					if (o instanceof Map<?, ?> m && m.get("quest_item") != null) {
						String k = String.valueOf(m.get("quest_item"));
						usedItems.add(k);
						if (!questItems.contains(k)) {
							problems.add(where + "quest_item '" + k + "' isn't in quest_items");
						}
					}
				}
				List<Object> plain = list.stream().filter(o -> !(o instanceof Map<?, ?> m && m.get("quest_item") != null)).map(o -> (Object) o).toList();
				if (!plain.isEmpty()) {
					items(where, plain, problems);
				}
			} else {
				items(where, null, problems);
			}
		}
		case "BOSS" -> {
			entity(where, String.valueOf(obj.get("entity")), problems);
			if (obj.get("minions") != null) {
				entity(where, String.valueOf(obj.get("minions")), problems);
			}
			if (obj.get("world") == null || obj.get("x") == null || obj.get("z") == null) {
				problems.add(where + "needs world, x and z (usually \"{place.boss_x}\" etc.)");
			}
			if (obj.get("abilities") instanceof List<?> abilities) {
				for (Object a : abilities) {
					if (!ABILITIES.contains(String.valueOf(a))) {
						problems.add(where + "unknown ability '" + a + "' (use " + ABILITIES + ")");
					}
				}
			}
			if (obj.get("drop") != null) {
				String k = String.valueOf(obj.get("drop"));
				givenItems.add(k);
				if (!questItems.contains(k)) {
					problems.add(where + "drop '" + k + "' isn't in quest_items");
				}
			}
			positive(where, obj.get("health"), problems);
		}
		case "FIND" -> {
			String k = String.valueOf(obj.get("item"));
			givenItems.add(k);
			if (!questItems.contains(k)) {
				problems.add(where + "item '" + k + "' isn't in quest_items");
			}
			if (obj.get("world") == null || obj.get("x") == null || obj.get("y") == null || obj.get("z") == null) {
				problems.add(where + "needs world, x, y and z (usually \"{place.hide_x}\" etc.)");
			}
		}
		case "ENTER" -> {
			if (!PLACES.contains(String.valueOf(obj.get("place")))) {
				problems.add(where + "place must be one of " + PLACES);
			}
		}
		case "WAIT" -> positive(where, obj.get("seconds"), problems);
		case "LOCATION" -> {
			if (obj.get("world") == null || obj.get("x") == null || obj.get("z") == null) {
				problems.add(where + "needs world, x and z");
			}
		}
		default -> { }
		}
		if (("TALK".equals(type) || "DELIVER".equals(type)) && obj.get("npc") == null) {
			problems.add(where + "needs npc (usually \"{giver.npc}\")");
		}
	}

	private static void checkReward(String where, Map<?, ?> reward, List<String> problems) {
		String type = String.valueOf(reward.get("type"));
		if (!REWARDS.contains(type)) {
			problems.add(where + "unknown reward type '" + type + "'");
		} else if (type.equals("XP") && !(SIZES.contains(String.valueOf(reward.get("size"))) || reward.get("amount") != null)) {
			problems.add(where + "XP reward needs size: " + SIZES + " (or amount)");
		} else if (type.equals("ITEMS")) {
			items(where + "ITEMS reward: ", reward.get("items"), problems);
		} else if (type.equals("GEAR") && reward.get("slot") != null && !SLOTS.contains(String.valueOf(reward.get("slot")))) {
			problems.add(where + "GEAR slot must be one of " + SLOTS);
		}
	}

	private static void items(String where, Object list, List<String> problems) {
		if (!(list instanceof List<?> items) || items.isEmpty()) {
			problems.add(where + "needs items: [ { material: WHEAT, amount: 16 } ]");
			return;
		}
		for (Object o : items) {
			if (!(o instanceof Map<?, ?> item)) {
				problems.add(where + "each item is { material: ..., amount: ... }");
				continue;
			}
			material(where, String.valueOf(item.get("material")), problems);
			positive(where, item.get("amount"), problems);
		}
	}

	private static void material(String where, String material, List<String> problems) {
		try {
			// Only the name: isItem() and similar need a running server.
			if (Material.valueOf(material).name().startsWith("LEGACY_")) {
				problems.add(where + "use the modern name, not " + material);
			}
		} catch (IllegalArgumentException e) {
			problems.add(where + "unknown material '" + material + "'");
		}
	}

	private static void entity(String where, String name, List<String> problems) {
		try {
			EntityType.valueOf(name);
		} catch (IllegalArgumentException e) {
			problems.add(where + "unknown entity '" + name + "'");
		}
	}

	private static void positive(String where, Object n, List<String> problems) {
		if (n != null && !(n instanceof Number num && num.doubleValue() > 0)) {
			problems.add(where + "amount must be a positive number, not '" + n + "'");
		}
	}
}
