package io.github.willywonka125.SignolegisRPG.worldgen.api;

import java.util.UUID;

/**
 * A world tree: a colossal hollow tree with a spiral stair up to a balcony. Planned from the seed,
 * so it is known before its area generates.
 *
 * <p><b>Heights:</b> x and z are always exact. The floor of the hollow depends on the ground, which
 * is only known once the tree generates; until then ({@code generated == false}) every Y below is
 * an estimate based on sea level. Once generated the Y values are exact (taken from its
 * {@link PoiKind#WORLD_TREE} point of interest, whose {@code siteId} equals {@link #id()}).
 *
 * @param center       trunk centre on the floor of the hollow
 * @param trunkRadius  trunk radius near the ground
 * @param canopyRadius horizontal reach of the canopy and roots from the trunk centre
 * @param topY         top of the trunk
 * @param generated    true once the tree's centre chunk has generated
 * @param entrance     standing spot outside the doorway
 * @param heart        standing spot by the glowing heart inside the hollow (QUEST_GIVER anchor "heart of the tree")
 * @param keeper       standing spot across the hollow from the heart (NPC anchor "keeper of the tree")
 * @param balcony      standing spot on the balcony ring at the top of the stair (LOOKOUT anchor "balcony")
 */
public record WorldTreeInfo(long id, String name, UUID worldId, BlockPos center, int trunkRadius, int canopyRadius,
                            int topY, boolean generated, BlockPos entrance, BlockPos heart, BlockPos keeper,
                            BlockPos balcony) {

    /** Horizontal distance from the trunk centre. */
    public double distance(double x, double z) {
        return Math.hypot(x - (center.x() + 0.5), z - (center.z() + 0.5));
    }

    /** Under the canopy (the area {@link io.github.willywonka125.SignolegisRPG.worldgen.api.event.WorldTreeEnterEvent} uses). */
    public boolean underCanopy(double x, double z) {
        return distance(x, z) <= canopyRadius;
    }
}
