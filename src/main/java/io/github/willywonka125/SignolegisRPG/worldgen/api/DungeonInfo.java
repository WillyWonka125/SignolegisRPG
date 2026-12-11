package io.github.willywonka125.SignolegisRPG.worldgen.api;

import java.util.List;
import java.util.UUID;

/**
 * An underground dungeon. Fully planned from the seed: rooms, chests, spawners and the boss spawn
 * point are known before the area is generated.
 *
 * @param theme                  "CRYPT" (stone bricks) or "DEEP" (deepslate, below Y 0)
 * @param tier                   difficulty 1..5 (deeper and further from 0,0 = harder)
 * @param entranceRoom           floor position in the entrance room
 * @param surfaceEntrancePlanned a stairway to a surface crypt is planned; whether it was actually built
 *                               (skipped over water / inside settlements) is visible as a
 *                               {@link PoiKind#DUNGEON_ENTRANCE} point of interest once generated
 * @param bossSpawn              standing position on the boss room dais
 */
public record DungeonInfo(long id, String name, String theme, int tier, UUID worldId, BlockPos min, BlockPos max,
                          BlockPos entranceRoom, boolean surfaceEntrancePlanned, BlockPos bossSpawn,
                          List<Room> rooms, List<LootChestInfo> chests, List<Spawner> spawners) {

    /**
     * @param type ENTRANCE, CORRIDOR, ROOM, SPAWNER, TREASURE or BOSS
     */
    public record Room(String type, BlockPos min, BlockPos max) {}

    /**
     * @param entityType lower-case entity type name, e.g. "skeleton"
     */
    public record Spawner(BlockPos pos, String entityType) {}

    public boolean contains(int x, int y, int z) {
        return x >= min.x() && x <= max.x() && y >= min.y() && y <= max.y() && z >= min.z() && z <= max.z();
    }
}
