package io.github.willywonka125.SignolegisRPG.worldgen.api;

import java.util.List;
import java.util.UUID;

/**
 * A generated structure: a building in a settlement, a countryside site (or part of one), a
 * wilderness ruin, or a dungeon entrance. Only exists once its chunk has generated.
 *
 * @param id           stable id
 * @param settlementId owning settlement, or 0
 * @param dungeonId    dungeon this leads to (for {@link PoiKind#DUNGEON_ENTRANCE}), or 0
 * @param siteId       owning countryside site ({@link CountrysideInfo#id()}), or 0
 * @param name         display name ("The Gilded Stag", "Tower of Aldric the Grey", "Ashby house"), or "" if unnamed
 * @param feature      what makes a home recognisable from the street, for quest text ("red door",
 *                     "blue banner", "flower boxes", "ivy-covered walls", "smoking chimney",
 *                     "lanterns by the door"; "the house with the red door"), or ""
 * @param min          lower corner of the bounding box (inclusive)
 * @param max          upper corner of the bounding box (inclusive)
 * @param entrance     standing spot just outside the door
 * @param floorY       Y of the floor block (players stand at floorY + 1)
 */
public record PoiInfo(long id, PoiKind kind, UUID worldId, long settlementId, long dungeonId, long siteId, String name,
                      String feature, BlockPos min, BlockPos max, BlockPos entrance, int floorY, List<AnchorInfo> anchors,
                      List<LootChestInfo> chests) {

    public List<AnchorInfo> anchors(AnchorRole role) {
        return anchors.stream().filter(a -> a.role() == role).toList();
    }

    public boolean contains(int x, int y, int z) {
        return x >= min.x() && x <= max.x() && y >= min.y() && y <= max.y() && z >= min.z() && z <= max.z();
    }
}
