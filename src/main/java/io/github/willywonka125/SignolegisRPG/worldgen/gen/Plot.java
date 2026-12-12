package io.github.willywonka125.SignolegisRPG.worldgen.gen;

import java.util.Arrays;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.EntityType;
import org.bukkit.loot.LootTables;

/** A {@link Frame} bound to a {@link Build} and a floor height: write with (u, relativeY, v). */
public final class Plot {
    public final Build b;
    public final Frame f;
    /** World Y of the floor block. */
    public final int y0;

    public Plot(Build b, Frame f, int floorY) {
        this(b, f, floorY, true);
    }

    private Plot(Build b, Frame f, int floorY, boolean begin) {
        this.b = b;
        this.f = f;
        this.y0 = floorY;
        if (begin) b.beginStructure(floorY);
    }

    /** Same structure and floor height, different frame (e.g. a roof wider than the walls). */
    public Plot withFrame(Frame other) {
        return new Plot(b, other, y0, false);
    }

    public void set(int u, int y, int v, BlockData d) {
        b.set(f.x(u, v), y0 + y, f.z(u, v), d);
    }

    public void set(int u, int y, int v, Material m) {
        b.set(f.x(u, v), y0 + y, f.z(u, v), m);
    }

    public void setRaw(int u, int y, int v, Material m) {
        b.setRaw(f.x(u, v), y0 + y, f.z(u, v), m);
    }

    public void fill(int u0, int y0r, int v0, int u1, int y1r, int v1, BlockData d) {
        for (int u = u0; u <= u1; u++)
            for (int v = v0; v <= v1; v++)
                for (int y = y0r; y <= y1r; y++) set(u, y, v, d);
    }

    /** Record a quest anchor at frame position (u, relativeY, v). */
    public void anchor(io.github.willywonka125.SignolegisRPG.worldgen.api.AnchorRole role, int u, int y, int v, String hint) {
        b.ctx.rec.anchor(role, b.ctx.baseX + f.x(u, v), y0 + y, b.ctx.baseZ + f.z(u, v), hint);
    }

    public void loot(int u, int y, int v, LootTables t) {
        b.loot(f.x(u, v), y0 + y, f.z(u, v), t);
    }

    public void sign(int u, int y, int v, BlockData d, String[] lines) {
        b.sign(f.x(u, v), y0 + y, f.z(u, v), d, lines);
    }

    public void spawn(int u, int y, int v, EntityType t) {
        b.spawn(f.x(u, v), y0 + y, f.z(u, v), t);
    }

    /** Fills from just below relative height {@code fromY} down to the natural ground. */
    public void fillDown(int u, int v, int fromY, Material m) {
        int lx = f.x(u, v), lz = f.z(u, v);
        if (!Build.inChunk(lx, lz)) return;
        int g = b.ctx.terrain().ground(lx, lz);
        for (int y = y0 + fromY - 1; y > g && y > y0 + fromY - 40; y--) b.setRaw(lx, y, lz, m);
    }

    // ---------------------------------------------------------------- site preparation

    /**
     * Median ground height over a frame area, or {@link Terrain#NONE} when the area is too steep,
     * too wet, or crosses the chunk edge.
     */
    public static int floorFor(ChunkCtx ctx, Frame f, int u0, int v0, int u1, int v1) {
        Terrain t = ctx.terrain();
        int n = (u1 - u0 + 1) * (v1 - v0 + 1);
        int[] hs = new int[n];
        int i = 0, water = 0;
        for (int u = u0; u <= u1; u++) {
            for (int v = v0; v <= v1; v++) {
                int lx = f.x(u, v), lz = f.z(u, v);
                if (!Build.inChunk(lx, lz)) return Terrain.NONE;
                if (t.isWater(lx, lz)) water++;
                hs[i++] = t.ground(lx, lz);
            }
        }
        if (water > n * ctx.cfg.maxWaterFraction) return Terrain.NONE;
        Arrays.sort(hs);
        if (hs[n - 1] - hs[0] > ctx.cfg.maxSlope) return Terrain.NONE;
        return hs[n / 2];
    }

    /**
     * Levels the footprint (u0..u1, v0..v1) to {@code floorY}: fills foundation below, clears
     * terrain and trees above. A {@code margin} ring around it is cleared down to floor level too.
     */
    public static void prepare(Build b, Frame f, int floorY, int u0, int v0, int u1, int v1,
                               int margin, int clearHeight, Material foundation) {
        Terrain t = b.ctx.terrain();
        BlockData air = Blocks.of(Material.AIR);
        for (int u = u0 - margin; u <= u1 + margin; u++) {
            for (int v = v0 - margin; v <= v1 + margin; v++) {
                int lx = f.x(u, v), lz = f.z(u, v);
                if (!Build.inChunk(lx, lz)) continue;
                boolean inner = u >= u0 && u <= u1 && v >= v0 && v <= v1;
                int g = t.ground(lx, lz);
                if (inner) {
                    for (int y = Math.max(g + 1, floorY - 40); y <= floorY; y++) b.setRaw(lx, y, lz, foundation);
                } else if (g > floorY) {
                    b.setRaw(lx, floorY, lz, t.groundType(lx, lz));
                }
                // Clear above the floor, but only up to the column's highest block: everything above
                // it is already air, so no need to read or write it.
                int top = Math.max(t.top(lx, lz), g);
                int hi = Math.min(floorY + clearHeight, top);
                for (int y = floorY + 1; y <= hi; y++) {
                    if (!b.type(lx, y, lz).isAir()) b.setRaw(lx, y, lz, air);
                }
                // Remove tree remains hanging over the site.
                for (int y = floorY + clearHeight + 1; y <= Math.min(top, floorY + clearHeight + 12); y++) {
                    Material m = b.type(lx, y, lz);
                    if (Tag.LEAVES.isTagged(m) || Tag.LOGS.isTagged(m)) b.setRaw(lx, y, lz, air);
                }
            }
        }
    }
}
