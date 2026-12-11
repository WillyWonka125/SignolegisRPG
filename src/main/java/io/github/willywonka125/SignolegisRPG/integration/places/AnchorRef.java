package io.github.willywonka125.SignolegisRPG.integration.places;

/**
 * A quest anchor: a spot inside a generated structure meant for quest content (an air block a player
 * can stand in).
 *
 * @param role  NPC, QUEST_GIVER, NOTICE_BOARD, BOSS_SPAWN, HIDING_SPOT, ENTRANCE, INTERIOR, BED or LOOKOUT
 *              (new roles may appear; treat unknown ones as "not for us")
 * @param hint  detail, e.g. "innkeeper", "tavern", "facing:SOUTH", "bandit chief"; never null, may be ""
 * @param world world name
 * @param x     block x
 * @param y     block y (the block the player stands in, not the floor)
 * @param z     block z
 * @param poiId the generated building it belongs to, or 0 (dungeon and volcano anchors from the plan)
 */
public record AnchorRef(String role, String hint, String world, int x, int y, int z, long poiId) {

	/** @return Distance from a point (block centres). */
	public double distance(double px, double py, double pz) {
		double dx = x + 0.5 - px, dy = y - py, dz = z + 0.5 - pz;
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}
}
