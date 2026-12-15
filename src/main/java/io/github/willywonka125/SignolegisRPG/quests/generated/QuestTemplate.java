package io.github.willywonka125.SignolegisRPG.quests.generated;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import org.bukkit.configuration.ConfigurationSection;

import io.github.willywonka125.SignolegisRPG.integration.places.PlaceKind;
import io.github.willywonka125.SignolegisRPG.quests.QuestRegister;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * A quest template: quests/templates/&lt;id&gt;.yml. An ordinary quest (name, description, stages, rewards,
 * dialogue) with {placeholders}, plus a template: section saying how to fill them in. See the README.txt
 * in that folder.
 *
 * @param id The file name without .yml.
 * @param weight How often it's picked compared to the pool's other templates.
 * @param pools The pools (giver groups) it belongs to.
 * @param shared true = one quest for everyone: the first player to finish it claims it, and it ends for the rest.
 * @param cooldown Seconds a player must wait after finishing one of these before taking another (0 = none).
 * @param maxCompletions How many of these a player can ever finish (0 = no limit).
 * @param target The place the quest is about, or null for quests without one.
 * @param moreTargets Further places (template.target2, target3, ...), used as {place2.*}, {place3.*}, ... Each is
 *        looked for around the one before it.
 * @param rewardAmounts Named amounts, scaled by tier and distance: {reward.&lt;name&gt;}.
 * @param body The quest settings (plain maps and lists), placeholders not yet filled in.
 * @param creator Who wrote it: template.creator, "claude" or "human" (default human).
 * @param buildings Named buildings of the target or giver settlement the quest talks about.
 * @param otherNpcs Which other NPCs the template uses, by number: {other.*} is 1, {other2.*} 2, ...
 */
public record QuestTemplate(String id, int weight, List<String> pools, boolean shared, long cooldown, int maxCompletions,
		TargetSpec target, Map<String, RewardFormula> rewardAmounts, Map<String, Object> body, String creator,
		List<BuildingSpec> buildings, Map<Integer, OtherNpcSpec> otherNpcs, List<TargetSpec> moreTargets, List<PersonSpec> people) {

	public static final String DEFAULT_POOL = "default";

	/** How many target places a template can have. */
	public static final int MAX_TARGETS = 4;

	/** @return The template.* key of target n (from 1): target, target2, ... */
	public static String targetKey(int n) {
		return n == 1 ? "target" : "target" + n;
	}

	/** @return The placeholder prefix of target n (from 1): place, place2, ... */
	public static String placePrefix(int n) {
		return n == 1 ? "place" : "place" + n;
	}

	/** @return Every target, in order; empty if the quest has none. */
	public List<TargetSpec> targets() {
		List<TargetSpec> all = new ArrayList<>();
		if (target != null) {
			all.add(target);
			all.addAll(moreTargets);
		}
		return all;
	}

	/** @return true for "deep" templates: ones with a BOSS or FIND objective (offered more often far out). */
	public boolean deep() {
		return body.get("stages") instanceof List<?> stages && stages.stream().anyMatch(st -> st instanceof Map<?, ?> m
				&& m.get("objectives") instanceof Map<?, ?> objs && objs.values().stream().anyMatch(o -> o instanceof Map<?, ?> om
						&& ("BOSS".equalsIgnoreCase(String.valueOf(om.get("type"))) || "FIND".equalsIgnoreCase(String.valueOf(om.get("type"))))));
	}
	/** @return The kinds template.buildings may ask for, "home" first. */
	public static List<String> buildingKinds() {
		return BuildingSpec.ALL_KINDS.stream().sorted(java.util.Comparator.comparing((String k) -> !k.equals(BuildingSpec.HOME))
				.thenComparing(k -> k)).toList();
	}

	/** @return true if a named building can be called this (it becomes the {name.desc} placeholders). */
	public static boolean isBuildingName(String name) {
		return name.matches("[a-z]+") && !BuildingSpec.RESERVED.contains(name) && !name.equals("other");
	}

	/** Allowed values of template.creator. */
	public static final List<String> CREATORS = List.of("human", "claude");

	/** @throws IllegalArgumentException with the reason, if the template is broken. */
	static QuestTemplate load(String id, ConfigurationSection yml) {
		ConfigurationSection t = yml.getConfigurationSection("template");
		if (t == null) {
			throw new IllegalArgumentException("missing the 'template:' section");
		}
		int weight = t.getInt("weight", 10);
		if (weight < 1) {
			throw new IllegalArgumentException("weight must be at least 1");
		}
		List<String> pools = new ArrayList<>();
		if (t.isList("pools")) {
			t.getStringList("pools").forEach(p -> pools.add(p.toLowerCase(Locale.ROOT)));
		} else if (t.isString("pools")) {
			pools.add(t.getString("pools").toLowerCase(Locale.ROOT));
		}
		if (pools.isEmpty()) {
			pools.add(DEFAULT_POOL);
		}
		long cooldown = t.isString("cooldown") ? Text.parseDuration(t.getString("cooldown")) : t.getLong("cooldown", 0);
		int maxCompletions = t.getInt("max_completions", 0);
		if (cooldown < 0 || maxCompletions < 0) {
			throw new IllegalArgumentException("cooldown and max_completions can't be negative");
		}
		String creator = t.getString("creator", "human").toLowerCase(Locale.ROOT);
		if (!CREATORS.contains(creator)) {
			throw new IllegalArgumentException("creator must be Claude or Human, not '" + t.getString("creator") + "'");
		}
		TargetSpec target = t.isConfigurationSection("target") ? TargetSpec.load(t.getConfigurationSection("target")) : null;

		List<TargetSpec> more = new ArrayList<>();
		for (int n = 2; n <= MAX_TARGETS; n++) {
			ConfigurationSection s = t.getConfigurationSection(targetKey(n));
			if (s == null) {
				continue;
			}
			if (target == null || n != more.size() + 2) {
				throw new IllegalArgumentException(targetKey(n) + " needs " + targetKey(n - 1) + " before it");
			}
			try {
				more.add(TargetSpec.load(s));
			} catch (IllegalArgumentException ex) {
				throw new IllegalArgumentException(targetKey(n) + ": " + ex.getMessage());
			}
		}

		Map<String, RewardFormula> amounts = new LinkedHashMap<>();
		ConfigurationSection amountSection = t.getConfigurationSection("reward_amounts");
		if (amountSection != null) {
			for (String name : amountSection.getKeys(false)) {
				if (!QuestRegister.ID_PATTERN.matcher(name).matches()) {
					throw new IllegalArgumentException("reward amount names may only use a-z, 0-9 and _ ('" + name + "')");
				}
				amounts.put(name, RewardFormula.load(amountSection, name));
			}
		}

		List<BuildingSpec> buildings = new ArrayList<>();
		ConfigurationSection buildingSection = t.getConfigurationSection("buildings");
		List<TargetSpec> targets = new ArrayList<>();
		if (target != null) {
			targets.add(target);
			targets.addAll(more);
		}
		Set<String> names = new HashSet<>(); // every entry's name, each may be used once
		List<String> settlements = new ArrayList<>();
		for (int n = 1; n <= targets.size(); n++) {
			TargetSpec spec = targets.get(n - 1);
			if (spec.kind() == PlaceKind.SETTLEMENT) {
				settlements.add(targetKey(n));
			}
			if (!spec.name().isEmpty() && (!isBuildingName(spec.name()) || !names.add(spec.name()))) {
				throw new IllegalArgumentException(targetKey(n) + ": name '" + spec.name() + "' is taken or not allowed");
			}
		}
		if (buildingSection != null) {
			for (String name : buildingSection.getKeys(false)) {
				buildings.add(BuildingSpec.load(name, buildingSection.getConfigurationSection(name), settlements));
				if (!names.add(name)) {
					throw new IllegalArgumentException("two entries are called '" + name + "'");
				}
			}
		}
		List<PersonSpec> people = new ArrayList<>();
		ConfigurationSection peopleSection = t.getConfigurationSection("people");
		if (peopleSection != null) {
			List<String> buildingNames = buildings.stream().map(BuildingSpec::id).toList();
			for (String name : peopleSection.getKeys(false)) {
				people.add(PersonSpec.load(name, peopleSection.getConfigurationSection(name), targets.size(), buildingNames));
				if (!names.add(name)) {
					throw new IllegalArgumentException("two entries are called '" + name + "'");
				}
			}
		}

		Map<String, Object> body = new LinkedHashMap<>();
		for (String key : yml.getKeys(false)) {
			if (!key.equals("template")) {
				body.put(key, QuestRegister.toPlain(yml.get(key)));
			}
		}
		if (!body.containsKey("stages")) {
			throw new IllegalArgumentException("has no stages");
		}
		if (hasWait(body.get("stages"))) {
			throw new IllegalArgumentException("has a WAIT step, which generated quests don't use (players don't like waiting); remove it");
		}
		String unquoted = Placeholders.unquoted(body);
		if (unquoted != null) {
			throw new IllegalArgumentException("put placeholders in quotes, e.g. amount: \"{" + unquoted + "}\" (without quotes YAML reads {...} as a list of settings)");
		}
		if (amounts.values().stream().anyMatch(RewardFormula::paysItemValue) && !ItemPrices.hasDelivery(body)) {
			throw new IllegalArgumentException("money paid by item value needs a DELIVER objective");
		}
		// Only those the quest talks about (a leftover other_npc section is ignored).
		Map<Integer, OtherNpcSpec> others = new TreeMap<>();
		String text = body.toString();
		for (int n = 1; n <= OtherNpcSpec.MAX; n++) {
			if (text.contains("{" + OtherNpcSpec.prefix(n) + ".")) {
				ConfigurationSection s = t.getConfigurationSection(OtherNpcSpec.key(n));
				others.put(n, s != null ? OtherNpcSpec.load(s) : OtherNpcSpec.DEFAULT);
			}
		}
		return new QuestTemplate(id, weight, List.copyOf(pools), t.getBoolean("shared", false), cooldown, maxCompletions, target,
				Map.copyOf(amounts), body, creator, List.copyOf(buildings), others, List.copyOf(more), List.copyOf(people));
	}

	private static boolean hasWait(Object node) {
		if (node instanceof Map<?, ?> map) {
			return "WAIT".equalsIgnoreCase(String.valueOf(map.get("type"))) || map.values().stream().anyMatch(QuestTemplate::hasWait);
		}
		return node instanceof List<?> list && list.stream().anyMatch(QuestTemplate::hasWait);
	}

	/** @return true if givers with this pool offer it. */
	public boolean inPool(String pool) {
		return pool != null && pools.contains(pool.toLowerCase(Locale.ROOT));
	}

	/** @return true if givers with any of these pools offer it. */
	public boolean inAnyPool(List<String> givenPools) {
		return givenPools.stream().anyMatch(this::inPool);
	}
}
