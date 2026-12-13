package io.github.willywonka125.SignolegisRPG.integration.places;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.bukkit.Location;
import org.bukkit.World;

/**
 * What SignolegisRPG can ask about generated places (towns, dungeons, volcanoes, countryside sites,
 * world trees). The rest of the plugin only uses this interface; the one implementation that talks
 * to SettlementsWorldGen lives in the integration.swg package, and {@link NoPlaces} answers when that
 * plugin is missing, too old, or switched off.
 * <p>
 * All methods are meant for the main server thread. Results for worlds that aren't enabled
 * ({@link #isActive(World)} false) are always empty.
 */
public interface Places {

	/** @return true if place data is available at all (the generator plugin is installed, new enough and enabled). */
	boolean isAvailable();

	/** @return One line for admins: which generator plugin is used, or why none is. */
	String describe();

	/** @return true if quests may use generated places in this world (it uses the generator and is enabled in config.yml). */
	boolean isActive(World world);

	/**
	 * @return Every place the location is in: the settlement (not cancelled ones), dungeon, volcano cone,
	 * countryside site and world tree canopy, in that order. Empty if none.
	 */
	List<PlaceRef> placesAt(Location loc);

	/**
	 * The generated building the location is inside (its bounding box), if any; the smallest one if
	 * several overlap. Slower than {@link #placesAt}: it may read saved building data from disk.
	 * @return A place of kind {@link PlaceKind#BUILDING}, or empty.
	 */
	Optional<PlaceRef> buildingAt(Location loc);

	/**
	 * Finds a place again by its id, searching near a remembered position (its saved centre).
	 * @return The place, or empty if it isn't there (e.g. the world was reset).
	 */
	Optional<PlaceRef> find(World world, PlaceKind kind, long id, int nearX, int nearZ);

	/**
	 * Places of one kind whose centre is within the radius (horizontal distance), from the planned layout:
	 * places nobody has visited yet are included. Cancelled settlements are left out. Not available for
	 * {@link PlaceKind#BUILDING} (empty), since buildings are only known once generated.
	 * @return The places, in no particular order.
	 */
	List<PlaceRef> near(World world, PlaceKind kind, int x, int z, int radius);

	/**
	 * @param role Only this role (e.g. "NPC"), or null for every role.
	 * @return Quest anchors within the radius, nearest first.
	 */
	List<AnchorRef> anchorsNear(Location loc, int radius, String role);

	/**
	 * Quest anchors in a place's generated buildings: every building of a settlement, or the parts of a
	 * countryside site, volcano or world tree. Grows as more of the place generates.
	 * @param role Only this role (e.g. "NPC"), or null for every role.
	 * @return The anchors (empty for dungeons and buildings, or before anything generated).
	 */
	List<AnchorRef> anchorsOf(World world, PlaceKind kind, long id, String role);

	/**
	 * Spots for quest bosses and hidden quest items in a place, known even before it generates where possible:
	 * role BOSS_SPAWN = a dungeon's or volcano's boss dais; HIDING_SPOT = a building's hiding spots, or the
	 * spot on top of a dungeon's or volcano's loot chests. Default: {@link #anchorsOf}.
	 * @return The spots (may be empty).
	 */
	default List<AnchorRef> spotsOf(PlaceRef place, String role) {
		World w = org.bukkit.Bukkit.getWorld(place.world());
		return w == null ? List.of() : anchorsOf(w, place.kind(), place.id(), role);
	}

	/**
	 * Buildings a settlement is planned to have, known before it generates. Likely, not certain: a
	 * building can still be skipped on bad ground.
	 * @return How many of each kind (e.g. INN=1, HOUSE=40), by building kind name. Empty if unknown.
	 */
	Map<String, Integer> plannedBuildings(World world, long settlementId);

	/**
	 * The same planned buildings one by one, with their names, home features and doors.
	 * @return The buildings; empty if unknown.
	 */
	default List<BuildingRef> buildingsOf(World world, long settlementId) {
		return List.of();
	}

	/**
	 * The loot chests the generator put in a building (e.g. the one a quest giver works in).
	 * @param poiId The building's id (an anchor's poiId).
	 * @return The chest blocks' locations; empty if unknown or the building has none.
	 */
	default List<org.bukkit.Location> buildingChests(World world, long poiId) {
		return List.of();
	}

	/**
	 * A settlement is only planned until the world generator has surveyed its ground, and the survey may skip it
	 * (too wet or hilly), so nothing is ever built there.
	 * @return true if this place is certain to exist. Always true for other kinds.
	 */
	default boolean isSurveyed(PlaceRef place) {
		return true;
	}

	/** Asks for a planned settlement's ground to be surveyed, in the background (a few at a time). */
	default void survey(PlaceRef place) {
	}
}
