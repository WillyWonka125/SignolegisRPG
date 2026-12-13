package io.github.willywonka125.SignolegisRPG.quests.generated;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.bukkit.configuration.ConfigurationSection;

import io.github.willywonka125.SignolegisRPG.integration.places.PlaceKind;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceRef;

/**
 * Which generated place a template's quest is about (template.target). Picked at random among the
 * places that fit, around the giver.
 * <pre>
 * target:
 *   place: settlement        # settlement, dungeon, volcano, site or world_tree
 *   subtype: [town, city]    # optional: settlement type, dungeon theme or site type (one, or a list)
 *   min_tier: 1              # optional (dungeons and volcanoes)
 *   max_tier: 3              # optional; 0 = no limit
 *   min_distance: 150        # blocks from the giver; default 0
 *   max_distance: 1200       # default 1000, at most 4000
 *   ruined: never            # never (default), only, or any
 *   skip_giver_place: true   # don't pick the place the giver stands in (default true)
 *   name: camp               # optional short name: {camp.name} etc. work like {place.name}
 * </pre>
 */
public record TargetSpec(PlaceKind kind, List<String> subtypes, int minTier, int maxTier, int minDistance, int maxDistance,
		String ruined, boolean skipGiverPlace, String name) {

	static final int MAX_DISTANCE = 4000;

	static TargetSpec load(ConfigurationSection s) {
		String placeName = s.getString("place");
		if (placeName == null) {
			throw new IllegalArgumentException("target needs 'place' (settlement, dungeon, volcano, site or world_tree)");
		}
		PlaceKind kind;
		try {
			kind = PlaceKind.valueOf(placeName.toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException ex) {
			throw new IllegalArgumentException("unknown target place '" + placeName + "'");
		}
		if (kind == PlaceKind.BUILDING) {
			throw new IllegalArgumentException("building targets aren't supported yet (buildings are only known once generated)");
		}
		List<String> subtypes = new ArrayList<>();
		if (s.isList("subtype")) {
			s.getStringList("subtype").forEach(t -> subtypes.add(t.toLowerCase(Locale.ROOT)));
		} else if (s.isString("subtype")) {
			subtypes.add(s.getString("subtype").toLowerCase(Locale.ROOT));
		}
		int minDistance = Math.max(0, s.getInt("min_distance", 0));
		int maxDistance = s.getInt("max_distance", 1000);
		if (maxDistance <= minDistance || maxDistance > MAX_DISTANCE) {
			throw new IllegalArgumentException("max_distance must be more than min_distance and at most " + MAX_DISTANCE);
		}
		String ruined = s.getString("ruined", "never").toLowerCase(Locale.ROOT);
		if (!List.of("never", "only", "any").contains(ruined)) {
			throw new IllegalArgumentException("ruined must be never, only or any");
		}
		return new TargetSpec(kind, List.copyOf(subtypes), s.getInt("min_tier", 0), s.getInt("max_tier", 0), minDistance, maxDistance,
				ruined, s.getBoolean("skip_giver_place", true), s.getString("name", "").toLowerCase(Locale.ROOT));
	}

	/** @return true if this place, this far from the giver, may be the target. */
	public boolean accepts(PlaceRef p, double distance) {
		if (p.kind() != kind || distance < minDistance || distance > maxDistance) {
			return false;
		}
		if (!subtypes.isEmpty() && !subtypes.contains(p.type().toLowerCase(Locale.ROOT))) {
			return false;
		}
		if (p.tier() < minTier || (maxTier > 0 && p.tier() > maxTier)) {
			return false;
		}
		return switch (ruined) {
			case "only" -> p.ruined();
			case "any" -> true;
			default -> !p.ruined();
		};
	}

	/** @return e.g. "town/city settlement, tier 1+, 150-1200 blocks away". */
	public String describe() {
		StringBuilder b = new StringBuilder();
		if (!subtypes.isEmpty()) {
			b.append(String.join("/", subtypes)).append(' ');
		}
		b.append(kind.name().toLowerCase(Locale.ROOT).replace('_', ' '));
		if (minTier > 0 || maxTier > 0) {
			b.append(", tier ").append(minTier).append(maxTier > 0 ? "-" + maxTier : "+");
		}
		if (!ruined.equals("never")) {
			b.append(ruined.equals("only") ? ", ruined" : ", ruined or not");
		}
		b.append(", ").append(minDistance).append('-').append(maxDistance).append(" blocks away");
		return b.toString();
	}
}
