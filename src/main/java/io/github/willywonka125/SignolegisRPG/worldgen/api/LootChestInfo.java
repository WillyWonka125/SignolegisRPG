package io.github.willywonka125.SignolegisRPG.worldgen.api;

/**
 * A chest generated with a loot table.
 *
 * @param lootTable namespaced key of the loot table, e.g. "minecraft:chests/simple_dungeon" (after any
 *                  {@link LootResolver} override for generated chests; the default for planned dungeon chests)
 * @param poiId     owning point of interest, or 0
 * @param dungeonId owning dungeon, or 0
 */
public record LootChestInfo(BlockPos pos, String lootTable, long poiId, long dungeonId) {}
