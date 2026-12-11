package io.github.willywonka125.SignolegisRPG.worldgen.gen;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.MultipleFacing;
import org.bukkit.block.data.Orientable;
import org.bukkit.block.data.type.Bed;
import org.bukkit.block.data.type.Door;
import org.bukkit.block.data.type.Farmland;
import org.bukkit.block.data.type.Lantern;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.block.data.type.Slab;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.block.data.type.Wall;
import org.bukkit.Axis;

/** BlockData factories and material classification helpers. */
public final class Blocks {
    private Blocks() {}

    private static final Map<Material, BlockData> CACHE = new ConcurrentHashMap<>();

    public static BlockData of(Material m) {
        return CACHE.computeIfAbsent(m, Bukkit::createBlockData).clone();
    }

    public static Material wood(String woodType, String suffix) {
        return Material.valueOf(woodType + "_" + suffix);
    }

    public static BlockData stairs(Material m, BlockFace facing, boolean upsideDown) {
        BlockData d = of(m);
        if (d instanceof Stairs s) {
            s.setFacing(facing);
            s.setHalf(upsideDown ? Bisected.Half.TOP : Bisected.Half.BOTTOM);
        }
        return d;
    }

    public static BlockData slab(Material m, boolean top) {
        BlockData d = of(m);
        if (d instanceof Slab s) s.setType(top ? Slab.Type.TOP : Slab.Type.BOTTOM);
        return d;
    }

    public static BlockData facing(Material m, BlockFace f) {
        BlockData d = of(m);
        if (d instanceof Directional dir && dir.getFaces().contains(f)) dir.setFacing(f);
        return d;
    }

    public static BlockData door(Material m, BlockFace facing, boolean upper) {
        BlockData d = of(m);
        if (d instanceof Door door) {
            door.setFacing(facing);
            door.setHalf(upper ? Bisected.Half.TOP : Bisected.Half.BOTTOM);
        }
        return d;
    }

    public static BlockData bed(Material m, BlockFace facing, boolean head) {
        BlockData d = of(m);
        if (d instanceof Bed b) {
            b.setFacing(facing);
            b.setPart(head ? Bed.Part.HEAD : Bed.Part.FOOT);
        }
        return d;
    }

    public static BlockData lantern(boolean hanging) {
        BlockData d = of(Material.LANTERN);
        if (d instanceof Lantern l) l.setHanging(hanging);
        return d;
    }

    public static BlockData leaves(Material m) {
        BlockData d = of(m);
        if (d instanceof Leaves l) l.setPersistent(true);
        return d;
    }

    public static BlockData crop(Material m, double growth) {
        BlockData d = of(m);
        if (d instanceof Ageable a) a.setAge((int) Math.round(growth * a.getMaximumAge()));
        return d;
    }

    public static BlockData farmland() {
        BlockData d = of(Material.FARMLAND);
        if (d instanceof Farmland f) f.setMoisture(f.getMaximumMoisture());
        return d;
    }

    public static BlockData log(Material m, Axis axis) {
        BlockData d = of(m);
        if (d instanceof Orientable o && o.getAxes().contains(axis)) o.setAxis(axis);
        return d;
    }

    /** Fence, glass pane, iron bars or wall connected towards the given faces. */
    public static BlockData connected(Material m, BlockFace... faces) {
        BlockData d = of(m);
        if (d instanceof MultipleFacing mf) {
            for (BlockFace f : faces) if (mf.getAllowedFaces().contains(f)) mf.setFace(f, true);
        } else if (d instanceof Wall w) {
            boolean ns = false, ew = false;
            for (BlockFace f : faces) {
                w.setHeight(f, Wall.Height.LOW);
                if (f == BlockFace.NORTH || f == BlockFace.SOUTH) ns = true; else ew = true;
            }
            // A straight wall run has no post; corners, ends and crossings do.
            w.setUp(faces.length != 2 || (ns && ew));
        }
        return d;
    }

    // ---------------------------------------------------------------- classification

    /** Natural ground a building or road can stand on (excludes trees, plants, snow layers). */
    public static boolean isGround(Material m) {
        if (!m.isSolid()) return false;
        if (Tag.LEAVES.isTagged(m) || Tag.LOGS.isTagged(m)) return false;
        return switch (m) {
            case SNOW, CACTUS, BAMBOO, PUMPKIN, MELON, BEE_NEST, MUSHROOM_STEM, BROWN_MUSHROOM_BLOCK,
                 RED_MUSHROOM_BLOCK, ICE, MANGROVE_ROOTS, MOSS_CARPET, POINTED_DRIPSTONE,
                 COBWEB, SWEET_BERRY_BUSH -> false;
            default -> true;
        };
    }

    /** Liquid / aquatic blocks that mark a water column. */
    public static boolean isWaterLike(Material m) {
        return switch (m) {
            case WATER, ICE, SEAGRASS, TALL_SEAGRASS, KELP, KELP_PLANT, BUBBLE_COLUMN -> true;
            default -> false;
        };
    }

    /** Small plants and other non-solid decoration that a growing structure may replace. */
    public static boolean isPlant(Material m) {
        return !m.isSolid() && !m.isAir() && m != Material.WATER && m != Material.LAVA;
    }

    public static boolean isWood(Material m) {
        return Tag.PLANKS.isTagged(m) || Tag.LOGS.isTagged(m) || Tag.WOODEN_STAIRS.isTagged(m)
                || Tag.WOODEN_SLABS.isTagged(m) || Tag.WOODEN_FENCES.isTagged(m) || Tag.WOODEN_TRAPDOORS.isTagged(m);
    }

    /**
     * Organic or breakable materials that don't last centuries: wood, cloth, straw, wax, paper and
     * glass. Ancient ruins keep only stone, brick, clay, metal and earth.
     */
    public static boolean isPerishable(Material m) {
        if (isWood(m) || Tag.WOODEN_DOORS.isTagged(m) || Tag.FENCE_GATES.isTagged(m) || Tag.SIGNS.isTagged(m)
                || Tag.ALL_HANGING_SIGNS.isTagged(m) || Tag.WOODEN_BUTTONS.isTagged(m)
                || Tag.WOODEN_PRESSURE_PLATES.isTagged(m) || Tag.BEDS.isTagged(m) || Tag.WOOL.isTagged(m)
                || Tag.WOOL_CARPETS.isTagged(m) || Tag.BANNERS.isTagged(m) || Tag.CANDLES.isTagged(m)) {
            return true;
        }
        String n = m.name();
        if (n.contains("GLASS") || n.contains("TORCH") || n.endsWith("_WOOD") || n.endsWith("_HYPHAE")
                || n.startsWith("BAMBOO") || n.endsWith("_SHELF")) {
            return true;
        }
        return switch (m) {
            case CRAFTING_TABLE, BOOKSHELF, CHISELED_BOOKSHELF, LECTERN, LOOM, BARREL, COMPOSTER, CARTOGRAPHY_TABLE,
                 FLETCHING_TABLE, SMITHING_TABLE, JUKEBOX, NOTE_BLOCK, BEEHIVE, BEE_NEST, SCAFFOLDING, LADDER,
                 HAY_BLOCK, TARGET, CAMPFIRE, SOUL_CAMPFIRE, CHEST, TRAPPED_CHEST, CAKE, PAINTING, ITEM_FRAME,
                 DRIED_KELP_BLOCK, WHEAT, CARROTS, POTATOES, BEETROOTS, LANTERN, SOUL_LANTERN, BELL -> true;
            default -> false;
        };
    }

    /** Blocks that rarely survive abandonment. */
    public static boolean isFragile(Material m) {
        String n = m.name();
        return Tag.DOORS.isTagged(m) || Tag.BEDS.isTagged(m) || n.contains("GLASS") || n.contains("LANTERN")
                || n.contains("TORCH") || n.contains("CARPET") || n.equals("WHEAT") || n.equals("CARROTS")
                || n.equals("POTATOES") || n.equals("BEETROOTS") || n.equals("BELL") || n.endsWith("_WOOL")
                || n.equals("CHEST") || n.equals("BARREL") || n.equals("FLOWER_POT") || n.equals("LADDER");
    }
}
