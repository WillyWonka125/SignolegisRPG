package io.github.willywonka125.SignolegisRPG.worldgen.api;

/**
 * A quest anchor.
 *
 * @param hint  free-form detail, e.g. "innkeeper", "priest", "facing:NORTH"; never null
 * @param poiId the point of interest it belongs to (0 for dungeon anchors)
 */
public record AnchorInfo(AnchorRole role, BlockPos pos, String hint, long poiId) {}
