package io.github.willywonka125.SignolegisRPG.integration.places;

/**
 * A generated place, as SignolegisRPG sees it: everything quests need to name it, find it again and
 * scale rewards, without depending on the world generator plugin's classes.
 *
 * @param kind   what sort of place it is
 * @param id     the generator's stable id (only unique together with kind and world)
 * @param world  world name
 * @param name   display name, e.g. "Ashford", "Ruins of Coldmere", "The Cinder Hearth"
 * @param type   detail of the kind: settlement type (hamlet, village, town, city, ruins...), site type
 *               (inn, farmstead, wizard_tower...), dungeon theme (CRYPT, DEEP), building kind (inn, church,
 *               roadside_inn...), or "volcano" / "world_tree"
 * @param x      block x of its centre (settlement plaza, crater, trunk, site's main chunk, dungeon middle;
 *               for a building, the spot outside its door)
 * @param z      block z of its centre
 * @param tier   difficulty 1..5 for dungeons and volcanoes, 0 for everything else
 * @param ruined true for ruined settlements (no living people, so no quest givers)
 * @param feature for a home ({@link PlaceKind#BUILDING}), what makes it recognisable from the street
 *               ("red door"), else ""
 */
public record PlaceRef(PlaceKind kind, long id, String world, String name, String type, int x, int z, int tier,
		boolean ruined, String feature) {

	/** A place without a feature (everything but homes). */
	public PlaceRef(PlaceKind kind, long id, String world, String name, String type, int x, int z, int tier, boolean ruined) {
		this(kind, id, world, name, type, x, z, tier, ruined, "");
	}

	/** @return A key that identifies the place, e.g. "settlement:123" (with the world, see {@link #world()}). */
	public String key() {
		return kind.name().toLowerCase() + ":" + id;
	}

	/** @return Horizontal distance from the place's centre. */
	public double distance(double px, double pz) {
		return Math.hypot(px - x, pz - z);
	}
}
