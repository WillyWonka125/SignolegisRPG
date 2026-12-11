package io.github.willywonka125.SignolegisRPG.worldgen.plan;

/**
 * A road between two settlements as a polyline in block coordinates.
 *
 * @param xs      polyline X coordinates
 * @param zs      polyline Z coordinates
 * @param cumLen  cumulative length at each point (for spacing bridge pillars / lamps)
 * @param overgrown true when one end is a ruin: the road is patchy
 * @param fromId    id of the settlement at the start
 * @param toId      id of the settlement at the end
 */
public record Road(double[] xs, double[] zs, double[] cumLen, int minX, int minZ, int maxX, int maxZ,
                   boolean overgrown, long fromId, long toId) {

    public static Road of(double[] xs, double[] zs, boolean overgrown, long fromId, long toId) {
        double[] cum = new double[xs.length];
        double minX = xs[0], maxX = xs[0], minZ = zs[0], maxZ = zs[0];
        for (int i = 1; i < xs.length; i++) {
            cum[i] = cum[i - 1] + Math.hypot(xs[i] - xs[i - 1], zs[i] - zs[i - 1]);
            minX = Math.min(minX, xs[i]);
            maxX = Math.max(maxX, xs[i]);
            minZ = Math.min(minZ, zs[i]);
            maxZ = Math.max(maxZ, zs[i]);
        }
        return new Road(xs, zs, cum, (int) Math.floor(minX), (int) Math.floor(minZ),
                (int) Math.ceil(maxX), (int) Math.ceil(maxZ), overgrown, fromId, toId);
    }

    public double length() {
        return cumLen[cumLen.length - 1];
    }

    /** Point at distance t along the road: {x, z}. */
    public double[] at(double t) {
        int lo = 0, hi = xs.length - 1;
        if (t <= 0) return new double[]{xs[0], zs[0]};
        if (t >= cumLen[hi]) return new double[]{xs[hi], zs[hi]};
        while (hi - lo > 1) { // binary search for the segment
            int mid = (lo + hi) >>> 1;
            if (cumLen[mid] <= t) lo = mid;
            else hi = mid;
        }
        double seg = cumLen[hi] - cumLen[lo];
        double f = seg == 0 ? 0 : (t - cumLen[lo]) / seg;
        return new double[]{xs[lo] + (xs[hi] - xs[lo]) * f, zs[lo] + (zs[hi] - zs[lo]) * f};
    }

    public boolean intersects(int x0, int z0, int x1, int z1, int pad) {
        return maxX + pad >= x0 && minX - pad <= x1 && maxZ + pad >= z0 && minZ - pad <= z1;
    }

    /**
     * Distance from point to this polyline.
     *
     * @param out out[0] = distance, out[1] = distance along the road, out[2]/out[3] = segment direction
     */
    public void nearest(double px, double pz, double[] out) {
        double best2 = Double.MAX_VALUE;
        int bi = 0;
        double bt = 0;
        for (int i = 0; i + 1 < xs.length; i++) {
            double ax = xs[i], az = zs[i], dx = xs[i + 1] - ax, dz = zs[i + 1] - az;
            double len2 = dx * dx + dz * dz;
            double t = len2 == 0 ? 0 : ((px - ax) * dx + (pz - az) * dz) / len2;
            t = t < 0 ? 0 : t > 1 ? 1 : t;
            double ex = px - (ax + t * dx), ez = pz - (az + t * dz);
            double d2 = ex * ex + ez * ez; // squared: no sqrt in the loop
            if (d2 < best2) {
                best2 = d2;
                bi = i;
                bt = t;
            }
        }
        double dx = xs[bi + 1] - xs[bi], dz = zs[bi + 1] - zs[bi], len = Math.sqrt(dx * dx + dz * dz);
        out[0] = Math.sqrt(best2);
        out[1] = cumLen[bi] + bt * len;
        out[2] = len == 0 ? 1 : dx / len;
        out[3] = len == 0 ? 0 : dz / len;
    }
}
