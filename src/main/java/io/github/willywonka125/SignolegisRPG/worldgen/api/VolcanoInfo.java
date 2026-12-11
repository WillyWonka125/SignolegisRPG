package io.github.willywonka125.SignolegisRPG.worldgen.api;

import java.util.List;
import java.util.UUID;

/**
 * A volcano. Fully planned from the seed: shape, lava tubes, magma chamber, loot and spawners are
 * known before the area is generated.
 *
 * <p>Layout: a cone with a lava lake in its crater and a small shrine on the rim. Lava tubes
 * open on the flanks and wind down into a magma chamber under the crater: a lava lake with a
 * blackstone island (boss dais, treasure) reached by bridges from the tube ends.
 *
 * @param center        crater centre at peak height
 * @param radius        radius of the cone's foot in blocks (the scorched ash ring reaches ~1.45x further)
 * @param lavaLevel     surface level of the crater lava lake
 * @param tier          difficulty 4..5 (5 beyond 3000 blocks from 0,0); endgame content
 * @param shrine        standing position at the rim shrine (a natural quest giver / hand-in spot)
 * @param tubeEntrances standing positions in the mouths of the lava tubes
 * @param bossSpawn     standing position on the dais of the chamber island
 * @param chests        planned loot chests (tube alcoves and chamber island)
 * @param spawners      planned spawners (empty if disabled in the config)
 */
public record VolcanoInfo(long id, String name, UUID worldId, BlockPos center, int radius, int lavaLevel, int tier,
                          BlockPos shrine, List<BlockPos> tubeEntrances, BlockPos bossSpawn,
                          List<LootChestInfo> chests, List<DungeonInfo.Spawner> spawners) {

    /** Horizontal distance from the crater centre. */
    public double distance(double x, double z) {
        return Math.hypot(x - (center.x() + 0.5), z - (center.z() + 0.5));
    }

    /** On the cone (not just the scorched land around it). */
    public boolean onCone(double x, double z) {
        return distance(x, z) <= radius;
    }
}
