package io.github.willywonka125.SignolegisRPG.integration.places;

/**
 * Kinds of generated places a quest can be about. Used in {@link PlaceRef}, saved in quest files
 * (by name, so don't rename the values).
 */
public enum PlaceKind {
	/** A settlement: hamlet, village, town, city or ruins. */
	SETTLEMENT,
	/** An underground dungeon. */
	DUNGEON,
	/** A volcano (its cone). */
	VOLCANO,
	/** A countryside site: roadside inn, farmstead, windmill, cottage, wizard's tower, shrine, ... */
	SITE,
	/** A world tree (the area under its canopy). */
	WORLD_TREE,
	/**
	 * One generated building or structure (inside its bounding box): a house, inn, church, roadside inn,
	 * wizard's tower, ... Its type is the building kind in lower case, e.g. "inn", "roadside_inn".
	 */
	BUILDING
}
