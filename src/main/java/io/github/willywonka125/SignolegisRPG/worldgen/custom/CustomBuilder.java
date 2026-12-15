package io.github.willywonka125.SignolegisRPG.worldgen.custom;

import io.github.willywonka125.SignolegisRPG.worldgen.custom.BuildingDef.Entry;
import io.github.willywonka125.SignolegisRPG.worldgen.custom.BuildingDef.Layer;
import io.github.willywonka125.SignolegisRPG.worldgen.api.AnchorRole;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.Blocks;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.Palette;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.Plot;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.structure.HouseBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import org.bukkit.Axis;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.EntityType;

/** Stamps a {@link BuildingDef} onto a plot. */
public final class CustomBuilder {
    private CustomBuilder() {}

    /** Words usable in a legend as {@code $word}: the settlement's own materials. */
    public static final Set<String> TOKENS = Set.of("planks", "log", "stone", "stone_block", "stone_stairs", "stone_wall",
            "wall_lower", "wall_upper", "corner", "foundation", "floor", "roof_block", "roof_stairs", "flat_roof",
            "fence", "gate", "door", "slab", "stairs", "window", "leaves", "path", "trapdoor");

    /** What front/back/left/right mean for one building. */
    public record Faces(BlockFace front, BlockFace back, BlockFace left, BlockFace right, boolean uIsX) {
        static Faces of(Plot p) {
            return new Faces(p.f.front(), p.f.back(), p.f.left(), p.f.right(), p.f.uIsX());
        }

        /** Fixed faces for checking a definition without a plot. */
        public static Faces sample() {
            return new Faces(BlockFace.NORTH, BlockFace.SOUTH, BlockFace.WEST, BlockFace.EAST, true);
        }
    }

    private static final ConcurrentHashMap<String, BlockData> CACHE = new ConcurrentHashMap<>();
    private static final java.util.Set<String> WARNED = ConcurrentHashMap.newKeySet();

    static Material token(Palette pal, String tok, SplittableRandom r) {
        return switch (tok) {
            case "planks" -> pal.planks;
            case "log" -> pal.log;
            case "stone" -> pal.stone(r);
            case "stone_block" -> pal.stoneBlock;
            case "stone_stairs" -> pal.stoneStairs;
            case "stone_wall" -> pal.stoneWall;
            case "wall_lower" -> pal.wallLower;
            case "wall_upper" -> pal.wallUpper;
            case "corner" -> pal.corner;
            case "foundation" -> pal.foundation;
            case "floor" -> pal.floor;
            case "roof_block" -> pal.roofBlock;
            case "roof_stairs" -> pal.roofStairs;
            case "flat_roof" -> pal.flatRoof;
            case "fence" -> pal.fence;
            case "gate" -> pal.gate;
            case "door" -> pal.door;
            case "slab" -> pal.slab;
            case "stairs" -> pal.stairs;
            case "window" -> pal.window;
            case "leaves" -> pal.leaves;
            case "path" -> pal.path;
            case "trapdoor" -> Blocks.wood(pal.wood, "TRAPDOOR");
            default -> Material.AIR;
        };
    }

    /** The block-data string for a legend entry ("minecraft:oak_stairs[facing=east]"), faces made absolute. */
    public static String dataString(Entry e, Faces fc, Palette pal, SplittableRandom r) {
        String spec = e.block();
        String props = "";
        int br = spec.indexOf('[');
        if (br >= 0) {
            props = spec.substring(br + 1, spec.lastIndexOf(']') > br ? spec.lastIndexOf(']') : spec.length());
            spec = spec.substring(0, br);
        }
        spec = spec.trim();
        Material m = spec.startsWith("$") ? token(pal, spec.substring(1), r) : Material.matchMaterial(spec);
        if (m == null) m = Material.AIR;
        List<String> out = new ArrayList<>();
        boolean hasFacing = false;
        for (String kv : props.split(",")) {
            if (kv.isBlank()) continue;
            String[] p = kv.split("=", 2);
            String k = p[0].trim(), v = p.length > 1 ? p[1].trim() : "true";
            switch (k) {
                case "front", "back", "left", "right" -> {
                    out.add(face(fc, k).name().toLowerCase(Locale.ROOT) + "=" + v);
                    continue;
                }
                case "facing" -> {
                    hasFacing = true;
                    if (isRel(v)) v = face(fc, v).name().toLowerCase(Locale.ROOT);
                }
                case "axis" -> {
                    if (v.equals("u")) v = fc.uIsX() ? "x" : "z";
                    else if (v.equals("v")) v = fc.uIsX() ? "z" : "x";
                }
                default -> { }
            }
            out.add(k + "=" + v);
        }
        if (!e.facing().isEmpty() && !hasFacing) out.add("facing=" + face(fc, e.facing()).name().toLowerCase(Locale.ROOT));
        String id = "minecraft:" + m.name().toLowerCase(Locale.ROOT);
        return out.isEmpty() ? id : id + "[" + String.join(",", out) + "]";
    }

    private static boolean isRel(String v) {
        return v.equals("front") || v.equals("back") || v.equals("left") || v.equals("right");
    }

    private static BlockFace face(Faces fc, String rel) {
        return switch (rel) {
            case "front" -> fc.front();
            case "back" -> fc.back();
            case "left" -> fc.left();
            default -> fc.right();
        };
    }

    /**
     * Legend entries the server rejects (block names are checked when the file loads; the [states] can only be
     * checked on a running server).
     * @return One line per bad entry.
     */
    public static java.util.List<String> badBlocks(BuildingDef def) {
        java.util.List<String> out = new java.util.ArrayList<>();
        Palette pal = new Palette(Palette.Climate.TEMPERATE, io.github.willywonka125.SignolegisRPG.worldgen.config.Style.TOWN,
                new SplittableRandom(1));
        for (var en : def.legend().entrySet()) {
            String s = dataString(en.getValue(), Faces.sample(), pal, new SplittableRandom(1));
            try {
                Bukkit.createBlockData(s);
            } catch (IllegalArgumentException ex) {
                out.add(def.id() + " '" + en.getKey() + "': " + s + " is not a valid block");
            }
        }
        return out;
    }

    /** Parses a block-data string, or null (with one warning per string) if it's not valid. */
    public static BlockData data(String s, String owner) {
        BlockData cached = CACHE.get(s);
        if (cached != null) return cached;
        try {
            BlockData d = Bukkit.createBlockData(s);
            CACHE.put(s, d);
            return d;
        } catch (IllegalArgumentException e) {
            if (WARNED.add(s)) {
                Bukkit.getLogger().log(Level.WARNING, "Building " + owner + ": bad block '" + s + "': " + e.getMessage());
            }
            return null;
        }
    }

    public static void build(Plot p, BuildingDef def, Palette pal, SplittableRandom r, boolean villagers, String[] signLines) {
        Faces fc = Faces.of(p);
        int w = def.w(), d = def.d();
        Entry air = new Entry("air", "", null, "", "", null, null);
        for (Layer layer : def.layers()) {
            for (int y = layer.y0(); y <= layer.y1(); y++) {
                for (int row = 0; row < d; row++) {
                    int v = d - 1 - row;
                    String line = layer.rows()[row];
                    for (int col = 0; col < w; col++) {
                        char ch = line.charAt(col);
                        if (ch == ' ') continue;
                        int u = w - 1 - col;
                        Entry e = ch == '.' ? def.legend().getOrDefault('.', air) : def.legend().get(ch);
                        if (e == null) continue;
                        BlockData bd = data(dataString(e, fc, pal, r), def.id());
                        if (bd != null) p.set(u, y, v, bd);
                        extras(p, e, u, y, v, villagers);
                    }
                }
            }
        }
        if (!p.b.ruined()) roof(p, def, pal);
        if (signLines != null) sign(p, def, pal, signLines);
    }

    private static void extras(Plot p, Entry e, int u, int y, int v, boolean villagers) {
        if (e.anchorRole() != null) p.anchor(e.anchorRole(), u, y, v, e.anchorHint());
        if (!e.npc().isEmpty()) {
            p.anchor(AnchorRole.NPC, u, y, v, e.npc());
            if (villagers && !p.b.ruined()) p.spawn(u, y, v, EntityType.VILLAGER);
        }
        if (e.loot() != null) p.loot(u, y, v, e.loot());
        if (e.spawn() != null && !p.b.ruined()) p.spawn(u, y, v, e.spawn());
    }

    private static void roof(Plot p, BuildingDef def, Palette pal) {
        BuildingDef.Roof rf = def.roof();
        if (rf.type().equals("none")) return;
        int top = rf.top() >= 0 ? rf.top() : def.height();
        if (rf.type().equals("hip")) {
            HouseBuilder.hip(p, def.w(), def.d(), top, pal.roofStairs, pal.roofBlock);
        } else {
            HouseBuilder.gable(p, def.w(), def.d(), top, def.ridgeAlongU(), rf.steep(), true, pal.roofStairs, pal.roofBlock,
                    Blocks.of(pal.wallUpper), Blocks.log(pal.log, Axis.Y));
        }
    }

    private static void sign(Plot p, BuildingDef def, Palette pal, String[] lines) {
        int u = def.signCol() >= 0 ? def.w() - 1 - def.signCol() : def.w() / 2 + 1;
        if (u < 0 || u >= def.w()) return;
        Material m = Material.matchMaterial(pal.wood + "_WALL_HANGING_SIGN");
        if (m == null) m = Material.OAK_WALL_HANGING_SIGN;
        p.sign(u, def.signY(), -1, Blocks.facing(m, p.f.front()), lines);
    }
}
