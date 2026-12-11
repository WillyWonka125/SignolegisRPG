package io.github.willywonka125.SignolegisRPG.worldgen.gen;

import org.bukkit.block.BlockFace;

/**
 * A rotated rectangle in chunk-local coordinates. Structures are written in frame coordinates:
 * {@code u} runs along the front (left to right as seen from the street), {@code v} runs from the
 * front (v = 0, facing the street) to the back.
 */
public final class Frame {
    public final int ox, oz, ux, uz, vx, vz, w, d;

    private Frame(int ox, int oz, int ux, int uz, int vx, int vz, int w, int d) {
        this.ox = ox;
        this.oz = oz;
        this.ux = ux;
        this.uz = uz;
        this.vx = vx;
        this.vz = vz;
        this.w = w;
        this.d = d;
    }

    /** Frame covering the inclusive rect, with its front facing {@code facing}. */
    public static Frame of(int x0, int z0, int x1, int z1, BlockFace facing) {
        int sx = x1 - x0 + 1, sz = z1 - z0 + 1;
        return switch (facing) {
            case SOUTH -> new Frame(x1, z1, -1, 0, 0, -1, sx, sz);
            case WEST -> new Frame(x0, z1, 0, -1, 1, 0, sz, sx);
            case EAST -> new Frame(x1, z0, 0, 1, -1, 0, sz, sx);
            default -> new Frame(x0, z0, 1, 0, 0, 1, sx, sz); // NORTH
        };
    }

    /** Sub-frame with the same orientation. */
    public Frame sub(int u0, int v0, int w, int d) {
        return new Frame(x(u0, v0), z(u0, v0), ux, uz, vx, vz, w, d);
    }

    public int x(int u, int v) {
        return ox + u * ux + v * vx;
    }

    public int z(int u, int v) {
        return oz + u * uz + v * vz;
    }

    public BlockFace front() {
        return face(-vx, -vz);
    }

    public BlockFace back() {
        return face(vx, vz);
    }

    public BlockFace right() {
        return face(ux, uz);
    }

    public BlockFace left() {
        return face(-ux, -uz);
    }

    /** True when the u axis runs east-west. */
    public boolean uIsX() {
        return ux != 0;
    }

    static BlockFace face(int dx, int dz) {
        if (dx > 0) return BlockFace.EAST;
        if (dx < 0) return BlockFace.WEST;
        if (dz > 0) return BlockFace.SOUTH;
        return BlockFace.NORTH;
    }
}
