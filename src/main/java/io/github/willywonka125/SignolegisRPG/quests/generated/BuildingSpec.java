package io.github.willywonka125.SignolegisRPG.quests.generated;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

import org.bukkit.configuration.ConfigurationSection;

import io.github.willywonka125.SignolegisRPG.integration.places.BuildingRef;

/**
 * A building a template's quest talks about (template.buildings.&lt;id&gt;), giving the {&lt;id&gt;.name} etc.
 * placeholders. Picked from the planned buildings of the target settlement or of the giver's town.
 * <pre>
 * buildings:
 *   tavern: { kind: inn }                       # in the target settlement, or the giver's town without a target
 *   seller: { kind: [apothecary, shop] }        # the first kind the settlement has
 *   home: { kind: home, in: giver }             # a home in the giver's town, even with a target
 * </pre>
 *
 * @param id      the placeholder group (a-z)
 * @param kinds   building kinds, the preferred one first; "home" = any home with a feature
 * @param in "giver" = the giver's town; "target", "target2", ... = that target settlement
 */
record BuildingSpec(String id, List<String> kinds, String in) {

	boolean atGiver() {
		return in.equals("giver");
	}

	/** Any home with something to recognise it by. */
	static final String HOME = "home";

	/** Kinds a settlement's plan can contain, plus "home". */
	static final Set<String> KINDS = Set.of(HOME, "house", "apartment", "inn", "bakery", "apothecary", "shop", "library",
			"blacksmith", "warehouse", "market_hall", "church", "cathedral", "manor", "castle", "palace", "stable",
			"guardhouse", "dock", "barn", "tower", "gatehouse", "plaza");

	/** Every kind a quest may name: the plan's kinds plus the data-driven building kinds (buildings/*.yml). */
	static final Set<String> ALL_KINDS = allKinds();

	private static Set<String> allKinds() {
		Set<String> all = new java.util.HashSet<>(KINDS);
		boolean on = false;
		for (io.github.willywonka125.SignolegisRPG.worldgen.api.PoiKind k : io.github.willywonka125.SignolegisRPG.worldgen.api.PoiKind.values()) {
			if (k == io.github.willywonka125.SignolegisRPG.worldgen.api.PoiKind.TAVERN) on = true;
			if (on) all.add(k.name().toLowerCase(Locale.ROOT));
			if (k == io.github.willywonka125.SignolegisRPG.worldgen.api.PoiKind.BARBER_SURGEON) break;
		}
		return Set.copyOf(all);
	}

	/** Placeholder groups that already mean something else. */
	static final Set<String> RESERVED = Set.of("giver", "place", "reward", "zone", "boss", "relic", "item", "items", "player", "pay");

	/** @param settlements which targets are settlements, e.g. ["target", "target3"] */
	static BuildingSpec load(String id, ConfigurationSection s, List<String> settlements) {
		if (!id.matches("[a-z]+") || RESERVED.contains(id)) {
			throw new IllegalArgumentException("building names may only use a-z and can't be " + RESERVED + " ('" + id + "')");
		}
		if (s == null) {
			throw new IllegalArgumentException("building '" + id + "' needs { kind: ... }");
		}
		List<String> kinds = new ArrayList<>();
		if (s.isList("kind")) {
			s.getStringList("kind").forEach(k -> kinds.add(k.toLowerCase(Locale.ROOT)));
		} else if (s.isString("kind")) {
			kinds.add(s.getString("kind").toLowerCase(Locale.ROOT));
		}
		if (kinds.isEmpty() || !ALL_KINDS.containsAll(kinds)) {
			throw new IllegalArgumentException("building '" + id + "': kind must be one of " + ALL_KINDS);
		}
		String in = s.getString("in", settlements.contains("target") ? "target" : "giver").toLowerCase(Locale.ROOT);
		if (!in.equals("giver") && !settlements.contains(in)) {
			throw new IllegalArgumentException("building '" + id + "': in must be giver, or a target that is a settlement ('" + in + "' isn't)");
		}
		return new BuildingSpec(id, List.copyOf(kinds), in);
	}

	/**
	 * Picks a building of the first kind there is one of, avoiding those in taken. Homes with a feature no
	 * other home has are preferred, so "the house with the red door" means one house.
	 */
	Optional<BuildingRef> pick(List<BuildingRef> buildings, Set<BuildingRef> taken, Random random) {
		for (String kind : kinds) {
			List<BuildingRef> fit = buildings.stream()
					.filter(b -> !taken.contains(b) && (kind.equals(HOME) ? !b.feature().isEmpty() : kind.equals(b.kind())))
					.toList();
			if (fit.isEmpty()) {
				continue;
			}
			List<BuildingRef> unique = fit.stream().filter(b -> !b.feature().isEmpty() && alone(b, buildings)).toList();
			List<BuildingRef> from = unique.isEmpty() ? fit : unique;
			return Optional.of(from.get(random.nextInt(from.size())));
		}
		return Optional.empty();
	}

	/**
	 * Picks every spec's building, no building twice.
	 * @param towns the buildings of each town, by "giver", "target", "target2", ...
	 * @return By spec id, or empty if one of them isn't there.
	 */
	static Optional<Map<String, BuildingRef>> pickAll(List<BuildingSpec> specs, Map<String, List<BuildingRef>> towns, Random random) {
		Map<String, BuildingRef> out = new LinkedHashMap<>();
		Set<BuildingRef> taken = new java.util.HashSet<>();
		for (BuildingSpec spec : specs) {
			Optional<BuildingRef> b = spec.pick(towns.getOrDefault(spec.in, List.of()), taken, random);
			if (b.isEmpty()) {
				return Optional.empty();
			}
			out.put(spec.id, b.get());
			taken.add(b.get());
		}
		return Optional.of(out);
	}

	/** @return true if no other building has this one's feature. */
	private static boolean alone(BuildingRef b, List<BuildingRef> buildings) {
		return buildings.stream().filter(o -> o.feature().equals(b.feature())).count() == 1;
	}

	/**
	 * How to tell someone which building it is, for mid-sentence use: a home by its feature ("the house with
	 * the red door"; "the Ashby house, with the red door" if others look the same), anything else by name.
	 * @param all the settlement's buildings
	 */
	static String describe(BuildingRef b, List<BuildingRef> all) {
		if (b.feature().isEmpty()) {
			return name(b);
		}
		String f = b.feature();
		// Plurals and mass nouns go without "the": flower boxes, ivy-covered walls, lanterns by the door.
		String with = f.endsWith("door") && !f.startsWith("lanterns") || f.endsWith("banner") || f.endsWith("chimney")
				? "with the " + f : "with " + f;
		return alone(b, all) || b.name().isEmpty() ? "the house " + with : "the " + b.name() + ", " + with;
	}

	private static String name(BuildingRef b) {
		return b.name().isEmpty() ? "the " + b.kind().replace('_', ' ') : b.name();
	}

	/** Adds {&lt;id&gt;.name} .desc .feature .kind .x .z .world. */
	void put(Map<String, Object> values, BuildingRef b, List<BuildingRef> all, String world) {
		values.put(id + ".name", name(b));
		values.put(id + ".desc", describe(b, all));
		values.put(id + ".feature", b.feature());
		values.put(id + ".kind", b.kind().replace('_', ' '));
		values.put(id + ".x", b.x());
		values.put(id + ".z", b.z());
		values.put(id + ".world", world);
	}

	/** Stand-in values, to check a template. */
	void putExample(Map<String, Object> values, String world) {
		BuildingRef b = new BuildingRef(kinds.get(0), "Example", "", 0, 500);
		put(values, b, List.of(b), world);
	}
}
