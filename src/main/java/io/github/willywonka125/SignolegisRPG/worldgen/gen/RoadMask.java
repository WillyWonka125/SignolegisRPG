package io.github.willywonka125.SignolegisRPG.worldgen.gen;

import io.github.willywonka125.SignolegisRPG.worldgen.plan.Road;
import java.util.List;

/** Which columns of the chunk are road, and how they sit within the road. */
public final class RoadMask {
    public static final byte NONE = 0, ROAD = 1, SIDE = 2, MAIN = 3;

    final byte[] kind = new byte[256];
    final boolean[] edge = new boolean[256];
    final int[] along = new int[256];
    final boolean[] axisX = new boolean[256];
    private final double[] dist = new double[256];
    boolean any;
    /** Inter-settlement roads rasterised into this mask, and which one each column belongs to (-1: none). */
    final java.util.List<Road> roadList = new java.util.ArrayList<>();
    final int[] roadIdx = new int[256];
    /** Columns just outside a road's edge (cutting walls, tunnel walls, embankment shoulders). */
    final int[] shoulderRoad = new int[256];
    final int[] shoulderAlong = new int[256];
    final boolean[] shoulderAxisX = new boolean[256];
    private final double[] shoulderDist = new double[256];

    public RoadMask() {
        java.util.Arrays.fill(dist, Double.MAX_VALUE);
        java.util.Arrays.fill(shoulderDist, Double.MAX_VALUE);
        java.util.Arrays.fill(roadIdx, -1);
        java.util.Arrays.fill(shoulderRoad, -1);
    }

    /** True when the column is a shoulder: beside a road, not on one. */
    boolean isShoulder(int i) {
        return kind[i] == NONE && shoulderRoad[i] >= 0;
    }

    static int idx(int lx, int lz) {
        return lx * 16 + lz;
    }

    public boolean isRoad(int lx, int lz) {
        return Build.inChunk(lx, lz) && kind[idx(lx, lz)] != NONE;
    }

    private void mark(int lx, int lz, byte k, boolean e, int al, boolean ax) {
        int i = idx(lx, lz);
        if (kind[i] != NONE) {
            // Overlap (street intersection): only an edge if it's an edge of both.
            edge[i] &= e;
            if (k > kind[i]) kind[i] = k;
            return;
        }
        kind[i] = k;
        edge[i] = e;
        along[i] = al;
        axisX[i] = ax;
        any = true;
    }

    /** Street on the west edge of the chunk, running north-south. */
    public void vStreet(int width, boolean main, int baseZ) {
        for (int lx = 0; lx < width; lx++)
            for (int lz = 0; lz < 16; lz++)
                mark(lx, lz, main ? MAIN : SIDE, lx == 0 || lx == width - 1, baseZ + lz, false);
    }

    /** Street on the north edge of the chunk, running east-west. */
    public void hStreet(int width, boolean main, int baseX) {
        for (int lz = 0; lz < width; lz++)
            for (int lx = 0; lx < 16; lx++)
                mark(lx, lz, main ? MAIN : SIDE, lz == 0 || lz == width - 1, baseX + lx, true);
    }

    /** Rasterise settlement streets (polylines with their own widths). */
    public void streets(List<io.github.willywonka125.SignolegisRPG.worldgen.plan.SettlementLayout.Street> streets, int baseX, int baseZ) {
        double[] out = new double[4];
        for (var st : streets) {
            double half = st.width() / 2.0;
            byte k = st.main() ? MAIN : SIDE;
            for (int lx = 0; lx < 16; lx++) {
                for (int lz = 0; lz < 16; lz++) {
                    st.nearest(baseX + lx + 0.5, baseZ + lz + 0.5, out);
                    int i = idx(lx, lz);
                    if (out[0] > half || out[0] >= dist[i]) continue;
                    dist[i] = out[0];
                    if (k > kind[i]) kind[i] = k;
                    edge[i] = out[0] > half - 1;
                    along[i] = (int) out[1];
                    axisX[i] = Math.abs(out[2]) >= Math.abs(out[3]);
                    any = true;
                }
            }
        }
    }

    /** Rasterise inter-settlement roads. */
    public void roads(List<Road> roads, int width, int baseX, int baseZ) {
        double half = width / 2.0;
        double[] out = new double[4];
        for (Road r : roads) {
            int ri = roadList.size();
            roadList.add(r);
            for (int lx = 0; lx < 16; lx++) {
                for (int lz = 0; lz < 16; lz++) {
                    r.nearest(baseX + lx + 0.5, baseZ + lz + 0.5, out);
                    int i = idx(lx, lz);
                    if (out[0] <= half + 1.5 && out[0] < shoulderDist[i]) {
                        shoulderDist[i] = out[0];
                        shoulderRoad[i] = ri;
                        shoulderAlong[i] = (int) Math.round(out[1]);
                        shoulderAxisX[i] = Math.abs(out[2]) >= Math.abs(out[3]);
                    }
                    if (out[0] > half || out[0] >= dist[i]) continue;
                    dist[i] = out[0];
                    kind[i] = ROAD;
                    edge[i] = out[0] > half - 1;
                    along[i] = (int) Math.round(out[1]);
                    axisX[i] = Math.abs(out[2]) >= Math.abs(out[3]);
                    roadIdx[i] = ri;
                    any = true;
                }
            }
        }
    }
}
