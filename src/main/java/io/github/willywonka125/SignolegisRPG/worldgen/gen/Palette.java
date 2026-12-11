package io.github.willywonka125.SignolegisRPG.worldgen.gen;

import io.github.willywonka125.SignolegisRPG.worldgen.config.Style;
import java.util.SplittableRandom;
import org.bukkit.Material;
import org.bukkit.block.Biome;

/**
 * Medieval building materials chosen from the local biome and the settlement style: timber frames
 * (dark oak / spruce / local wood) with daub infill over rubble or dressed-stone ground floors,
 * and wood-shingle, slate or clay-tile roofs. Deserts keep sandstone and flat roofs.
 */
public final class Palette {

    public enum Climate { TEMPERATE, DESERT, BADLANDS, SAVANNA, SNOWY, TAIGA, JUNGLE, SWAMP, MANGROVE, DARK, BIRCH, CHERRY, PALE }

    public final Climate climate;
    /** Frame wood (e.g. DARK_OAK): logs, doors, stairs, fences, trapdoors. */
    public final String wood;
    public final Material planks, log, leaves, fence, gate, door, slab, stairs;
    /** Ground-floor wall (stone, or infill when the ground floor is timbered too). */
    public final Material wallLower;
    /** Infill between the timbers ("daub"). */
    public final Material wallUpper;
    public final Material corner, foundation, floor;
    public final Material roofStairs, roofBlock, flatRoof;
    public final Material window, bed, stoneWall, stoneBlock, stoneStairs, path;
    /** Random mix used for stone ground floors so walls look hand-laid. */
    public final Material[] stoneMix;
    /** Upper storeys are half-timbered (posts every third block, beams at floor lines). */
    public final boolean timber;
    /** The ground floor is timbered too (cottages) instead of stone. */
    public final boolean timberGround;
    public final boolean preferFlatRoof;

    private static final String[] BED_COLORS = {"RED", "WHITE", "LIGHT_BLUE", "YELLOW", "GREEN", "BROWN", "CYAN", "ORANGE"};

    public static Climate climateOf(Biome biome) {
        String k;
        try {
            k = biome.getKey().getKey();
        } catch (RuntimeException e) {
            return Climate.TEMPERATE;
        }
        if (k.contains("desert")) return Climate.DESERT;
        if (k.contains("badlands")) return Climate.BADLANDS;
        if (k.contains("savanna")) return Climate.SAVANNA;
        if (k.contains("snowy") || k.contains("frozen") || k.contains("ice") || k.contains("grove")
                || k.contains("jagged") || k.contains("peaks")) return Climate.SNOWY;
        if (k.contains("taiga")) return Climate.TAIGA;
        if (k.contains("jungle") || k.contains("bamboo")) return Climate.JUNGLE;
        if (k.contains("mangrove")) return Climate.MANGROVE;
        if (k.contains("swamp")) return Climate.SWAMP;
        if (k.contains("dark_forest")) return Climate.DARK;
        if (k.contains("birch")) return Climate.BIRCH;
        if (k.contains("cherry")) return Climate.CHERRY;
        if (k.contains("pale")) return Climate.PALE;
        return Climate.TEMPERATE;
    }

    public Palette(Biome biome, Style style, SplittableRandom r) {
        this(climateOf(biome), style, r);
    }

    public Palette(Climate climate, Style style, SplittableRandom r) {
        this.climate = climate;
        this.wood = switch (climate) {
            case DESERT -> "BIRCH";
            case BADLANDS, DARK, SWAMP -> "DARK_OAK";
            case SAVANNA -> "ACACIA";
            case SNOWY, TAIGA -> pick(r, "SPRUCE", "SPRUCE", "DARK_OAK");
            case JUNGLE -> "JUNGLE";
            case MANGROVE -> "MANGROVE";
            case BIRCH -> pick(r, "DARK_OAK", "SPRUCE");
            case CHERRY -> "CHERRY";
            case PALE -> "PALE_OAK";
            case TEMPERATE -> pick(r, "DARK_OAK", "DARK_OAK", "DARK_OAK", "DARK_OAK", "SPRUCE", "SPRUCE", "SPRUCE", "OAK", "OAK");
        };
        planks = Blocks.wood(wood, "PLANKS");
        log = Blocks.wood(wood, "LOG");
        leaves = Blocks.wood(climate == Climate.DESERT ? "OAK" : wood, "LEAVES");
        fence = Blocks.wood(wood, "FENCE");
        gate = Blocks.wood(wood, "FENCE_GATE");
        door = Blocks.wood(wood, "DOOR");
        slab = Blocks.wood(wood, "SLAB");
        stairs = Blocks.wood(wood, "STAIRS");
        floor = Material.SPRUCE_PLANKS;
        window = Material.GLASS_PANE;
        bed = Material.valueOf(pick(r, BED_COLORS) + "_BED");
        flatRoof = Material.SMOOTH_STONE;

        boolean desert = climate == Climate.DESERT;
        boolean badlands = climate == Climate.BADLANDS;
        if (desert || badlands) {
            Material sand = badlands ? Material.RED_SANDSTONE : Material.SANDSTONE;
            Material smooth = badlands ? Material.SMOOTH_RED_SANDSTONE : Material.SMOOTH_SANDSTONE;
            Material cut = badlands ? Material.CUT_RED_SANDSTONE : Material.CUT_SANDSTONE;
            wallLower = sand;
            wallUpper = style == Style.VILLAGE ? sand : smooth;
            corner = cut;
            foundation = sand;
            roofStairs = badlands ? Material.RED_SANDSTONE_STAIRS : Material.SANDSTONE_STAIRS;
            roofBlock = smooth;
            stoneWall = badlands ? Material.RED_SANDSTONE_WALL : Material.SANDSTONE_WALL;
            stoneBlock = cut;
            stoneStairs = roofStairs;
            path = smooth;
            stoneMix = new Material[]{sand, sand, smooth};
            timber = false;
            timberGround = false;
            preferFlatRoof = true;
            return;
        }

        preferFlatRoof = false;
        timber = true;
        corner = log;
        path = Material.DIRT_PATH;
        foundation = Material.COBBLESTONE;
        stoneWall = Material.COBBLESTONE_WALL;
        stoneBlock = style == Style.VILLAGE ? Material.COBBLESTONE : Material.STONE_BRICKS;
        stoneStairs = style == Style.VILLAGE ? Material.COBBLESTONE_STAIRS : Material.STONE_BRICK_STAIRS;

        String roofWood = switch (climate) {
            case TEMPERATE, BIRCH -> pick(r, "DARK_OAK", "DARK_OAK", "SPRUCE");
            case SNOWY, TAIGA -> pick(r, "SPRUCE", "DARK_OAK");
            default -> wood;
        };
        Material woodStairs = Blocks.wood(roofWood, "STAIRS"), woodBlock = Blocks.wood(roofWood, "PLANKS");

        double roll = r.nextDouble();
        switch (style) {
            case VILLAGE -> {
                stoneMix = new Material[]{Material.COBBLESTONE, Material.COBBLESTONE, Material.MOSSY_COBBLESTONE, Material.ANDESITE};
                // Peasant cottages: daub or plank infill, sometimes on a rubble base.
                wallUpper = r.nextDouble() < 0.6 ? pick(r, Material.WHITE_TERRACOTTA, Material.CALCITE) : Blocks.wood(
                        wood.equals("DARK_OAK") ? "SPRUCE" : "OAK", "PLANKS");
                timberGround = r.nextDouble() < 0.6;
                wallLower = timberGround ? wallUpper : Material.COBBLESTONE;
                roofStairs = woodStairs;
                roofBlock = woodBlock;
            }
            case TOWN -> {
                stoneMix = new Material[]{Material.COBBLESTONE, Material.STONE_BRICKS, Material.MOSSY_STONE_BRICKS,
                        Material.COBBLESTONE, Material.STONE_BRICKS};
                wallUpper = pick(r, Material.WHITE_TERRACOTTA, Material.WHITE_TERRACOTTA, Material.CALCITE);
                timberGround = r.nextDouble() < 0.2;
                wallLower = timberGround ? wallUpper : Material.COBBLESTONE;
                roofStairs = roll < 0.55 ? woodStairs : roll < 0.9 ? Material.DEEPSLATE_TILE_STAIRS : Material.BRICK_STAIRS;
                roofBlock = roll < 0.55 ? woodBlock : roll < 0.9 ? Material.DEEPSLATE_TILES : Material.BRICKS;
            }
            default -> { // CITY
                stoneMix = new Material[]{Material.STONE_BRICKS, Material.STONE_BRICKS, Material.STONE_BRICKS,
                        Material.CRACKED_STONE_BRICKS, Material.MOSSY_STONE_BRICKS};
                wallUpper = pick(r, Material.WHITE_TERRACOTTA, Material.CALCITE, Material.WHITE_TERRACOTTA,
                        Material.SMOOTH_SANDSTONE, Material.CALCITE);
                timberGround = false;
                wallLower = Material.STONE_BRICKS;
                roofStairs = roll < 0.5 ? Material.DEEPSLATE_TILE_STAIRS : roll < 0.85 ? woodStairs : Material.BRICK_STAIRS;
                roofBlock = roll < 0.5 ? Material.DEEPSLATE_TILES : roll < 0.85 ? woodBlock : Material.BRICKS;
            }
        }
    }

    /** A random block from the stone mix (hand-laid look). */
    public Material stone(SplittableRandom r) {
        return stoneMix[r.nextInt(stoneMix.length)];
    }

    @SafeVarargs
    private static <T> T pick(SplittableRandom r, T... options) {
        return options[r.nextInt(options.length)];
    }
}
