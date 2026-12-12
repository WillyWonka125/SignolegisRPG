package io.github.willywonka125.SignolegisRPG.worldgen.api;

/**
 * A building in a settlement's plan. Known before the settlement generates, but a planned building
 * can still be skipped (or replaced by something smaller) where the ground turns out unsuitable,
 * so treat it as likely, not certain. Once built it appears as a {@link PoiInfo} of the same kind.
 *
 * @param kind the point-of-interest kind it will be recorded as
 * @param x    approximate block x of its door
 * @param z    approximate block z of its door (no Y: the height is chosen when it generates)
 * @param name    its name as it will be recorded and signed ("The Gilded Goose", "Ashby Manor"), or ""
 * @param feature what makes a home recognisable ("red door"; see {@link PoiInfo#feature()}), or ""
 */
public record PlannedBuilding(PoiKind kind, int x, int z, String name, String feature) {
    public PlannedBuilding(PoiKind kind, int x, int z) {
        this(kind, x, z, "", "");
    }
}
