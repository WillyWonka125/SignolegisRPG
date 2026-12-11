package io.github.willywonka125.SignolegisRPG.worldgen;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import javax.imageio.ImageIO;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

/**
 * Debug images of generated terrain (used after benchmarks with -Dswg.benchmark.map=true): a shaded
 * top-down map, vertical sections through the centre and horizontal slices. Main thread only;
 * the area must already be generated.
 */
final class MapDump {
    private MapDump() {}

    private static int rgb(Material m) {
        if (m == Material.LAVA) return 0xFF6A00;
        if (m == Material.WATER) return 0x3060D0;
        if (m == Material.MAGMA_BLOCK) return 0xB0400F;
        if (m.isAir()) return 0xFFFFFF;
        try {
            Color c = m.createBlockData().getMapColor();
            int v = c.asRGB();
            return v == 0 ? 0x808080 : v;
        } catch (RuntimeException e) {
            return 0x808080;
        }
    }

    /**
     * Vertical section that follows a road's centreline from arc position t0 to t1 (one image
     * column per block along the road), 40 blocks below to 30 above the road's mean height.
     */
    static void roadSection(World w, io.github.willywonka125.SignolegisRPG.worldgen.plan.Road road, double t0, double t1, File out) throws IOException {
        t0 = Math.max(0, t0);
        t1 = Math.min(road.length(), t1);
        int n = (int) (t1 - t0) + 1;
        if (n < 2) return;
        int sum = 0;
        int[][] cols = new int[n][2];
        for (int k = 0; k < n; k++) {
            double[] p = road.at(t0 + k);
            cols[k][0] = (int) Math.floor(p[0]);
            cols[k][1] = (int) Math.floor(p[1]);
            sum += w.getHighestBlockYAt(cols[k][0], cols[k][1]);
        }
        int mid = sum / n, yLo = Math.max(w.getMinHeight(), mid - 40), yHi = Math.min(w.getMaxHeight() - 1, mid + 30);
        BufferedImage img = new BufferedImage(n, yHi - yLo + 1, BufferedImage.TYPE_INT_RGB);
        for (int k = 0; k < n; k++)
            for (int y = yLo; y <= yHi; y++) img.setRGB(k, yHi - y, rgb(w.getBlockAt(cols[k][0], y, cols[k][1]).getType()));
        out.getParentFile().mkdirs();
        ImageIO.write(img, "png", out);
        // Text: per position, the top block and the road surface (first path/paving block from the top)
        StringBuilder sb = new StringBuilder("t x,z top(y,type) road(y,type) air-above-road\n");
        for (int k = 0; k < n; k++) {
            int x = cols[k][0], z = cols[k][1], top = w.getHighestBlockYAt(x, z);
            int ry = Integer.MIN_VALUE;
            Material rm = null;
            for (int y = top; y > top - 30; y--) {
                Material m = w.getBlockAt(x, y, z).getType();
                if (m == Material.DIRT_PATH || m == Material.COBBLESTONE || m == Material.SMOOTH_SANDSTONE || m == Material.GRAVEL
                        || m == Material.MOSSY_COBBLESTONE || m == Material.SPRUCE_PLANKS || m == Material.STONE_BRICKS) {
                    if (w.getBlockAt(x, y + 1, z).getType().isAir() && w.getBlockAt(x, y + 2, z).getType().isAir()) {
                        ry = y;
                        rm = m;
                        break;
                    }
                }
            }
            int air = 0;
            if (rm != null) while (air < 12 && w.getBlockAt(x, ry + 1 + air, z).getType().isAir()) air++;
            sb.append(String.format("%5.0f %d,%d top(%d,%s) road(%s,%s) %d%n", t0 + k, x, z, top,
                    w.getBlockAt(x, top, z).getType().name().toLowerCase(), rm == null ? "-" : String.valueOf(ry),
                    rm == null ? "-" : rm.name().toLowerCase(), air));
        }
        java.nio.file.Files.writeString(new File(out.getParentFile(), out.getName().replace(".png", ".txt")).toPath(), sb.toString());
    }

    static void dump(World w, int centerX, int centerZ, int radiusBlocks, File dir, int inspectRadius, int... sliceYs)
            throws IOException {
        dir.mkdirs();
        int size = radiusBlocks * 2 + 1, x0 = centerX - radiusBlocks, z0 = centerZ - radiusBlocks;
        // Top-down, hill-shaded
        int[][] hgt = new int[size][size];
        for (int i = 0; i < size; i++)
            for (int j = 0; j < size; j++) hgt[i][j] = w.getHighestBlockYAt(x0 + i, z0 + j);
        BufferedImage top = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < size; i++) {
            for (int j = 0; j < size; j++) {
                Block b = w.getBlockAt(x0 + i, hgt[i][j], z0 + j);
                int c = rgb(b.getType());
                int slope = j > 0 ? hgt[i][j] - hgt[i][j - 1] : 0;
                double f = Math.max(0.55, Math.min(1.35, 1 + slope * 0.12));
                int r = (int) Math.min(255, ((c >> 16) & 255) * f), g = (int) Math.min(255, ((c >> 8) & 255) * f),
                        bl = (int) Math.min(255, (c & 255) * f);
                top.setRGB(i, j, (r << 16) | (g << 8) | bl);
            }
        }
        ImageIO.write(top, "png", new File(dir, "map-top.png"));
        // Legend: top blocks within the central half of the map, with their colours
        java.util.Map<Material, Integer> counts = new java.util.TreeMap<>();
        for (int i = size / 4; i < size * 3 / 4; i++)
            for (int j = size / 4; j < size * 3 / 4; j++) counts.merge(w.getBlockAt(x0 + i, hgt[i][j], z0 + j).getType(), 1, Integer::sum);
        StringBuilder sb = new StringBuilder("top blocks (central half): material count colour\n");
        counts.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue())
                .forEach(e -> sb.append(String.format("%-28s %6d #%06X%n", e.getKey(), e.getValue(), rgb(e.getKey()))));
        java.util.Map<Material, Integer> secCounts = new java.util.TreeMap<>();
        for (int i = 0; i < size; i++)
            for (int y = Math.max(w.getMinHeight(), 20); y <= Math.min(w.getMaxHeight() - 1, 230); y++)
                secCounts.merge(w.getBlockAt(x0 + i, y, centerZ).getType(), 1, Integer::sum);
        sb.append("\nx-section blocks: material count colour\n");
        secCounts.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue())
                .forEach(e -> sb.append(String.format("%-28s %6d #%06X%n", e.getKey(), e.getValue(), rgb(e.getKey()))));
        if (inspectRadius > 0) {
            sb.append("\nleaves/grass/logs on top within ").append(inspectRadius).append(" blocks of the centre:\n");
            int shown = 0;
            for (int i = 0; i < size && shown < 40; i++) {
                for (int j = 0; j < size && shown < 40; j++) {
                    int wx = x0 + i, wz = z0 + j;
                    if (Math.hypot(wx - centerX, wz - centerZ) > inspectRadius) continue;
                    Material m = w.getBlockAt(wx, hgt[i][j], wz).getType();
                    String n = m.name();
                    if (!(n.endsWith("_LEAVES") || n.endsWith("_LOG") || m == Material.GRASS_BLOCK || n.endsWith("MUSHROOM_BLOCK"))) continue;
                    StringBuilder col = new StringBuilder();
                    for (int y = hgt[i][j]; y > hgt[i][j] - 10; y--) col.append(w.getBlockAt(wx, y, wz).getType().name().toLowerCase()).append(' ');
                    sb.append(String.format("  %d,%d,%d (chunk %d,%d / in-chunk %d,%d): %s%n", wx, hgt[i][j], wz, wx >> 4, wz >> 4,
                            wx & 15, wz & 15, col));
                    shown++;
                }
            }
        }
        for (int off : new int[]{-60, -40, -20, 20, 40, 60}) {
            int cxx = centerX, czz = centerZ + off;
            int hy = w.getHighestBlockYAt(cxx, czz);
            sb.append("\ncolumn ").append(cxx).append(',').append(czz).append(" from ").append(hy).append(": ");
            for (int y = hy; y > hy - 14; y--) sb.append(w.getBlockAt(cxx, y, czz).getType().name().toLowerCase()).append(' ');
        }
        java.nio.file.Files.writeString(new File(dir, "map-legend.txt").toPath(), sb.toString());
        // Vertical sections (x and z through the centre)
        int yLo = Math.max(w.getMinHeight(), 20), yHi = Math.min(w.getMaxHeight() - 1, 230);
        for (int axis = 0; axis < 2; axis++) {
            BufferedImage sec = new BufferedImage(size, yHi - yLo + 1, BufferedImage.TYPE_INT_RGB);
            for (int i = 0; i < size; i++) {
                for (int y = yLo; y <= yHi; y++) {
                    Material m = axis == 0 ? w.getBlockAt(x0 + i, y, centerZ).getType() : w.getBlockAt(centerX, y, z0 + i).getType();
                    sec.setRGB(i, yHi - y, rgb(m));
                }
            }
            ImageIO.write(sec, "png", new File(dir, axis == 0 ? "map-section-x.png" : "map-section-z.png"));
        }
        // Horizontal slices
        for (int y : sliceYs) {
            BufferedImage sl = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
            for (int i = 0; i < size; i++)
                for (int j = 0; j < size; j++) sl.setRGB(i, j, rgb(w.getBlockAt(x0 + i, y, z0 + j).getType()));
            ImageIO.write(sl, "png", new File(dir, "map-slice-y" + y + ".png"));
        }
    }
}
