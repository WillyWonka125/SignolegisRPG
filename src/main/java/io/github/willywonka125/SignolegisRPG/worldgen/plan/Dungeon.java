package io.github.willywonka125.SignolegisRPG.worldgen.plan;

import java.util.List;

/**
 * A planned underground dungeon: a grid of 8x8-block cells (rooms and corridors) at a fixed
 * depth. Fully derived from the seed, including chest and spawner positions.
 *
 * @param originX    block X of the grid's north-west corner (chunk aligned)
 * @param originZ    block Z of the grid's north-west corner (chunk aligned)
 * @param floorY     Y players stand at inside the dungeon (the floor block is at floorY - 1)
 * @param entrance   index of the entrance cell
 * @param boss       index of the boss cell
 * @param surfaceEntrance whether a stairway to the surface is planned (may still be skipped at
 *                   generation if the surface is water or inside a settlement)
 */
public record Dungeon(long id, int regionX, int regionZ, int originX, int originZ, int floorY, int cellsX, int cellsZ,
                      List<Cell> cells, int entrance, int boss, Theme theme, int tier, String name,
                      boolean surfaceEntrance) {

    public static final int CELL = 8;

    public enum Theme { CRYPT, DEEP }

    public enum RoomType { ENTRANCE, CORRIDOR, ROOM, SPAWNER, TREASURE, BOSS }

    public enum FeatureType { CHEST, SPAWNER, BOSS_SPAWN }

    /**
     * A placed object inside a cell, in cell-local coordinates (x, z in 0..7; y relative to floorY).
     *
     * @param data loot table enum name for chests (e.g. SIMPLE_DUNGEON), entity type name for spawners
     */
    public record Feature(FeatureType type, int x, int y, int z, String data) {}

    /**
     * @param open which sides connect to the neighbouring cell: [north, south, east, west]
     */
    public record Cell(int gx, int gz, RoomType type, boolean[] open, long seed, List<Feature> features) {
        public boolean openN() { return open[0]; }
        public boolean openS() { return open[1]; }
        public boolean openE() { return open[2]; }
        public boolean openW() { return open[3]; }
    }

    public int height(RoomType t) {
        return switch (t) {
            case BOSS -> 7;
            case CORRIDOR -> 3;
            default -> 5;
        };
    }

    public Cell cell(int gx, int gz) {
        return cells.get(gx * cellsZ + gz);
    }

    public int cellMinX(Cell c) {
        return originX + c.gx() * CELL;
    }

    public int cellMinZ(Cell c) {
        return originZ + c.gz() * CELL;
    }

    public int minX() { return originX; }
    public int minZ() { return originZ; }
    public int maxX() { return originX + cellsX * CELL - 1; }
    public int maxZ() { return originZ + cellsZ * CELL - 1; }
    public int minY() { return floorY - 1; }
    public int maxY() { return floorY + 7; }

    public boolean contains(int x, int y, int z) {
        return x >= minX() && x <= maxX() && z >= minZ() && z <= maxZ() && y >= minY() && y <= maxY();
    }

    public boolean intersectsChunk(int cx, int cz) {
        int x0 = cx << 4, z0 = cz << 4;
        return maxX() >= x0 && minX() <= x0 + 15 && maxZ() >= z0 && minZ() <= z0 + 15;
    }

    public int centerX() {
        return originX + cellsX * CELL / 2;
    }

    public int centerZ() {
        return originZ + cellsZ * CELL / 2;
    }
}
