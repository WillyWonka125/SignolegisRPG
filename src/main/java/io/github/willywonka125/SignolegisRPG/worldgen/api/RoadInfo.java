package io.github.willywonka125.SignolegisRPG.worldgen.api;

import java.util.List;

/**
 * A road between two settlements, as a polyline (block coordinates, no Y: roads follow the ground).
 * Planned from the seed. Parts over ocean are not built, and roads to cancelled settlements aren't
 * built at all.
 */
public record RoadInfo(long fromSettlementId, long toSettlementId, List<Point> points, double length) {

    public record Point(double x, double z) {}

    /** Point at a distance along the road (clamped to its ends). */
    public Point pointAt(double distance) {
        double left = Math.max(0, Math.min(length, distance));
        for (int i = 0; i + 1 < points.size(); i++) {
            Point a = points.get(i), b = points.get(i + 1);
            double seg = Math.hypot(b.x() - a.x(), b.z() - a.z());
            if (left <= seg || i + 2 == points.size()) {
                double t = seg == 0 ? 0 : Math.min(1, left / seg);
                return new Point(a.x() + (b.x() - a.x()) * t, a.z() + (b.z() - a.z()) * t);
            }
            left -= seg;
        }
        return points.get(points.size() - 1);
    }
}
