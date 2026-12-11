package io.github.willywonka125.SignolegisRPG.quests.objectives;

import java.util.List;
import java.util.Locale;

import org.bukkit.configuration.ConfigurationSection;

import io.github.willywonka125.SignolegisRPG.integration.places.PlaceKind;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceRef;
import io.github.willywonka125.SignolegisRPG.quests.Objective;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * ENTER: go into a generated place (from the world generator; counted: once reached, it stays done).
 * Counts straight away if the player is already there when the stage starts.
 * <pre>
 * One place (copy the line from /sg quest here, or use the editor):
 *   { type: ENTER, place: settlement, id: 123, world: newworld, x: 410, z: -980, name: "Ashford" }
 * Any place of a kind, optionally narrowed down:
 *   { type: ENTER, place: dungeon, min_tier: 3 }
 *   { type: ENTER, place: settlement, subtype: town }
 *   { type: ENTER, place: site, subtype: graveyard }
 *   { type: ENTER, place: building, subtype: inn }
 * </pre>
 * place: settlement, dungeon, volcano, site, world_tree or building. Optional: world (limits "any" to one
 * world), subtype (settlement type, site type, dungeon theme or building kind), min_tier (dungeons and
 * volcanoes), name (shown to players), description.
 */
public class EnterObjective implements Objective {

	private final PlaceKind place;
	/** The one place, or null for any place matching the filters. */
	private final Long id;
	private final String world;
	private final int x, z;
	private final String subtype;
	private final int minTier;
	private final String name;
	private final String description;

	public EnterObjective(ConfigurationSection section) {
		String placeName = section.getString("place");
		if (placeName == null) {
			throw new IllegalArgumentException("'place' is required (settlement, dungeon, volcano, site, world_tree or building)");
		}
		try {
			place = PlaceKind.valueOf(placeName.toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException ex) {
			throw new IllegalArgumentException("unknown place '" + placeName + "' (use settlement, dungeon, volcano, site, world_tree or building)");
		}
		world = section.getString("world");
		if (section.isSet("id")) {
			if (!section.isInt("id") && !section.isLong("id")) {
				throw new IllegalArgumentException("'id' must be a number (copy it from /sg quest here)");
			}
			if (world == null) {
				throw new IllegalArgumentException("'world' is required with 'id'");
			}
			id = section.getLong("id");
		} else {
			id = null;
		}
		x = section.getInt("x");
		z = section.getInt("z");
		String sub = section.getString("subtype");
		subtype = sub == null || sub.isBlank() ? null : sub.trim();
		minTier = section.getInt("min_tier", 0);
		name = section.getString("name");
		description = section.getString("description", defaultDescription());
	}

	private String defaultDescription() {
		if (id != null) {
			String what = name != null ? name : Text.pretty(place.name()) + " #" + id;
			return (place == PlaceKind.DUNGEON || place == PlaceKind.BUILDING ? "Enter " : "Travel to ") + what;
		}
		String what = subtype != null ? Text.pretty(subtype) : Text.pretty(place.name());
		String verb = place == PlaceKind.DUNGEON || place == PlaceKind.BUILDING ? "Enter any " : "Visit any ";
		return verb + what.toLowerCase(Locale.ROOT) + (minTier > 0 ? " (tier " + minTier + "+)" : "");
	}

	/** @return What kind of place counts. */
	public PlaceKind getPlace() {
		return place;
	}

	/** @return The one place's id, or null for "any place" objectives. */
	public Long getId() {
		return id;
	}

	/** @return The world (null = any world, only for "any place" objectives). */
	public String getWorld() {
		return world;
	}

	/** @return The saved centre x (used to find the place again after a restart). */
	public int getX() {
		return x;
	}

	/** @return The saved centre z. */
	public int getZ() {
		return z;
	}

	/** @return true if being in one of these places counts. */
	public boolean matchesAny(List<PlaceRef> places) {
		for (PlaceRef p : places) {
			if (matches(p)) {
				return true;
			}
		}
		return false;
	}

	/** @return true if being in this place counts. */
	public boolean matches(PlaceRef p) {
		if (p == null || p.kind() != place) {
			return false;
		}
		if (world != null && !world.equalsIgnoreCase(p.world())) {
			return false;
		}
		if (id != null) {
			return id == p.id();
		}
		return (subtype == null || subtype.equalsIgnoreCase(p.type())) && p.tier() >= minTier;
	}

	/**
	 * @return An ENTER objective line for this one place, for pasting into a quest file, e.g.
	 * { type: ENTER, place: settlement, id: 123, world: w, x: 1, z: 2, name: "Ashford" }.
	 */
	public static String yamlLine(PlaceRef p) {
		return "{ type: ENTER, place: " + p.kind().name().toLowerCase(Locale.ROOT) + ", id: " + p.id() + ", world: " + p.world()
				+ ", x: " + p.x() + ", z: " + p.z() + ", name: \"" + p.name().replace("\\", "").replace("\"", "'") + "\" }";
	}

	@Override
	public int getRequired() {
		return 1;
	}

	@Override
	public String getDescription() {
		return description;
	}

	/** Getting there (distance is counted separately, as the quest's travel). */
	@Override
	public double complexity() {
		return 2;
	}
}
