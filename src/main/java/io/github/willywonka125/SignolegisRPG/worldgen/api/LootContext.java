package io.github.willywonka125.SignolegisRPG.worldgen.api;

import java.util.UUID;
import org.bukkit.NamespacedKey;

/**
 * Where a chest is being generated.
 *
 * @param poiKind        building kind for settlement/ruin chests, else null
 * @param settlementType settlement type name, else null
 * @param settlementId   owning settlement, else 0
 * @param dungeonId      owning dungeon, else 0
 * @param dungeonTier    dungeon difficulty 1..5, else 0
 * @param dungeonRoom    dungeon room type (ROOM, SPAWNER, TREASURE, BOSS), else null; for volcano chests
 *                       "TUBE" or "CHAMBER"
 * @param dungeonTier    also the volcano's tier (4..5) for volcano chests
 */
public record LootContext(UUID worldId, String worldName, Source source, int x, int y, int z, NamespacedKey defaultTable,
                          PoiKind poiKind, String settlementType, long settlementId, long dungeonId, int dungeonTier,
                          String dungeonRoom) {

    public enum Source { SETTLEMENT, RUIN, DUNGEON, VOLCANO }
}
