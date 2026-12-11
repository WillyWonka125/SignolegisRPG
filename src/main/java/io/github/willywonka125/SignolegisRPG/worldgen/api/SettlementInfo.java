package io.github.willywonka125.SignolegisRPG.worldgen.api;

import java.util.OptionalInt;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.World;

/**
 * A settlement. Settlements are planned from the seed, so they are known everywhere, even in
 * unexplored land; their buildings ({@link PoiInfo}) only exist once generated.
 *
 * @param id           stable id
 * @param name         generated name, e.g. "Ashford" or "Ruins of Coldmere"
 * @param type         config type name: hamlet, village, town, city, ruins, ...
 * @param radiusChunks radius in chunks around the central plaza chunk
 * @param minX         bounding box (blocks, inclusive); the actual outline is irregular, use
 *                     {@link SettlementsAPI#settlementAt} for exact membership
 * @param state        whether the terrain survey has picked a base height yet
 * @param baseY        surveyed ground height at the plaza, if surveyed
 */
public record SettlementInfo(long id, String name, String type, SettlementStyle style, boolean ruined, UUID worldId,
                             int centerX, int centerZ, int radiusChunks, int minX, int minZ, int maxX, int maxZ,
                             SurveyState state, OptionalInt baseY) {

    public enum SettlementStyle { VILLAGE, TOWN, CITY }

    public enum SurveyState {
        /** Not surveyed yet; base height unknown. */
        PLANNED,
        /** Surveyed; will be (or has been) built at {@code baseY}. */
        SURVEYED,
        /** Site turned out unsuitable (mostly water / too hilly): nothing is built. */
        CANCELLED
    }

    /** Plaza centre; Y is the base height if surveyed, otherwise the world's highest block (loads the chunk). */
    public Location center(World world) {
        int y = baseY.isPresent() ? baseY.getAsInt() + 1 : world.getHighestBlockYAt(centerX, centerZ) + 1;
        return new Location(world, centerX + 0.5, y, centerZ + 0.5);
    }

    public boolean exists() {
        return state != SurveyState.CANCELLED;
    }
}
