package io.github.willywonka125.SignolegisRPG.worldgen.gen.structure;

import io.github.willywonka125.SignolegisRPG.worldgen.api.AnchorRole;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.Blocks;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.Palette;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.Plot;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.BuildingNames;
import java.util.SplittableRandom;
import org.bukkit.Axis;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.TrapDoor;
import org.bukkit.entity.EntityType;
import org.bukkit.loot.LootTables;

/**
 * Medieval buildings sharing one shell: cottages, townhouses, tenements, inns, libraries, shops,
 * storehouses and the church. Walls occupy u in [0, w) and v in [0, d), the floor is at y = 0 and
 * the door in the middle of the front wall.
 *
 * <p>Shell features: stone or timbered ground floor, half-timbered upper storeys (posts every third
 * block, beams at floor lines), optional jetty (upper storeys overhang the street by one block on
 * corbels), steep or normal gable roofs (optionally gable-front, optionally without side eaves for
 * terraced row houses), hipped and flat roofs, chimneys and shutters.
 */
public final class HouseBuilder {
    private HouseBuilder() {}

    public enum Roof { GABLE, HIP, FLAT }

    public enum Kind { HOME, INN, LIBRARY, SHOP, APARTMENT, WAREHOUSE, CHURCH, BAKERY, APOTHECARY, GUARDHOUSE, MANOR,
        FISHERY, WORKSHOP }

    /**
     * @param jetty      upper storeys overhang the front by one block
     * @param gableFront gable end faces the street (ridge runs front to back)
     * @param sideEaves  roof overhangs the side walls (false for terraced row houses built wall to wall)
     */
    public record Spec(int w, int d, int floors, int floorHeight, Roof roof, boolean villager, Kind kind,
                       boolean chimney, boolean shutters, boolean jetty, boolean gableFront, boolean sideEaves) {

        /** Buildings never exceed this many storeys. */
        public static final int MAX_FLOORS = 3;

        public static Spec home(int w, int d, int floors, Roof roof, boolean villager) {
            return new Spec(w, d, Math.min(MAX_FLOORS, floors), 4, roof, villager, Kind.HOME, false, false, false, false, true);
        }

        public static Spec of(Kind kind, int w, int d, int floors, int floorHeight, Roof roof, boolean villager) {
            return new Spec(w, d, Math.min(MAX_FLOORS, floors), floorHeight, roof, villager, kind, false, false, false, false, true);
        }

        public Spec withDecor(boolean chimney, boolean shutters) {
            return new Spec(w, d, floors, floorHeight, roof, villager, kind, chimney, shutters, jetty, gableFront, sideEaves);
        }

        public Spec withJetty(boolean j) {
            return new Spec(w, d, floors, floorHeight, roof, villager, kind, chimney, shutters, j, gableFront, sideEaves);
        }

        public Spec withGableFront(boolean g) {
            return new Spec(w, d, floors, floorHeight, roof, villager, kind, chimney, shutters, jetty, g, sideEaves);
        }

        public Spec withSideEaves(boolean e) {
            return new Spec(w, d, floors, floorHeight, roof, villager, kind, chimney, shutters, jetty, gableFront, e);
        }

        /** Jetties need an upper storey and a pitched roof. */
        public boolean hasJetty() {
            return jetty && floors >= 2 && roof != Roof.FLAT;
        }

        public int topY() {
            return floors * floorHeight;
        }

        public boolean ridgeAlongU() {
            return roof != Roof.GABLE || !gableFront && w >= d;
        }

        /** Width the roof spans across its ridge (including the jetty when the ridge runs along the front). */
        public int span() {
            return ridgeAlongU() ? d + (hasJetty() ? 1 : 0) : w;
        }

        /** Medieval steep pitch (two up per block) for narrow gables; wider ones use a normal pitch. */
        public boolean steep() {
            return roof == Roof.GABLE && span() <= 7;
        }

        /** Extra space the roof needs outside the walls. */
        public int margin() {
            return roof == Roof.FLAT ? 0 : 1;
        }

        public int roofRise() {
            return switch (roof) {
                case FLAT -> 1;
                case HIP -> (Math.min(w, d) + 1) / 2 + 1;
                // Ridge sits (span + 1) / 2 steps above the wall top; +1 for the ridge block itself.
                case GABLE -> (steep() ? 2 : 1) * ((span() + 1) / 2) + 1;
            };
        }

        public int height() {
            return topY() + roofRise() + 2 + (kind == Kind.CHURCH ? 7 : 0);
        }
    }

    private static final Material[] JOB_BLOCKS = {
            Material.COMPOSTER, Material.LECTERN, Material.SMOKER, Material.BLAST_FURNACE, Material.BARREL,
            Material.CARTOGRAPHY_TABLE, Material.FLETCHING_TABLE, Material.GRINDSTONE, Material.LOOM,
            Material.SMITHING_TABLE, Material.STONECUTTER, Material.CAULDRON
    };

    private static final String[] AWNING = {"RED", "BLUE", "GREEN", "YELLOW", "ORANGE", "CYAN", "PURPLE"};

    public static void build(Plot p, Spec s, Palette pal, SplittableRandom r) {
        int w = s.w(), d = s.d(), fh = s.floorHeight(), top = s.topY();
        int doorU = w / 2;
        boolean church = s.kind() == Kind.CHURCH;
        // Stone-built: churches, storehouses, guardhouses and manors (stone corners, like a church).
        boolean grand = church || s.kind() == Kind.MANOR || s.kind() == Kind.GUARDHOUSE;
        boolean stoneAll = grand || s.kind() == Kind.WAREHOUSE || !pal.timber;
        boolean jetty = s.hasJetty();
        BlockData floor = Blocks.of(church ? Material.COBBLESTONE : pal.floor);

        p.fill(0, 0, 0, w - 1, 0, d - 1, floor);

        // Walls
        Axis uAxis = p.f.uIsX() ? Axis.X : Axis.Z, vAxis = p.f.uIsX() ? Axis.Z : Axis.X;
        BlockData post = Blocks.log(pal.corner, Axis.Y);
        for (int y = 1; y <= top; y++) {
            int vf = jetty && y >= fh ? -1 : 0;
            boolean stoneRow = stoneAll || (!pal.timberGround && y < fh);
            boolean beamRow = !stoneAll && y % fh == 0;
            Material infill = y < fh ? pal.wallLower : pal.wallUpper;
            for (int u = 0; u < w; u++) {
                for (int v = vf; v < d; v++) {
                    boolean edgeU = u == 0 || u == w - 1, edgeV = v == vf || v == d - 1;
                    if (!edgeU && !edgeV) continue;
                    BlockData bd;
                    if (edgeU && edgeV) {
                        bd = stoneAll || stoneRow ? Blocks.of(grand ? pal.stoneBlock : pal.stone(r)) : post;
                    } else if (stoneRow) {
                        bd = Blocks.of(pal.stone(r));
                    } else if (beamRow) {
                        bd = Blocks.log(pal.log, edgeV ? uAxis : vAxis);
                    } else {
                        int a = edgeV ? u : v - vf;
                        bd = a % 3 == 0 ? post : Blocks.of(infill);
                    }
                    p.set(u, y, v, bd);
                }
            }
        }
        if (jetty) {
            // Corbels under the overhang, and a support column for the ladder on the old front line.
            BlockData corbel = Blocks.stairs(pal.stairs, p.f.back(), true);
            for (int u = 0; u < w; u++) if (u % 3 == 0 || u == w - 1) p.set(u, fh - 1, -1, corbel);
            for (int y = fh; y <= (s.floors() - 1) * fh; y++) p.set(w - 2, y, 0, pal.wallUpper);
            p.set(doorU, fh - 1, -1, Blocks.lantern(true));
        }

        boolean ruin = p.b.ruined();

        for (int i = 1; i <= s.floors() && !ruin; i++) {
            Material m = (i == s.floors() && s.roof() == Roof.FLAT) ? pal.flatRoof : pal.floor;
            p.fill(1, i * fh, jetty ? 0 : 1, w - 2, i * fh, d - 2, Blocks.of(m));
        }

        windows(p, s, pal, doorU, jetty);

        // Door and doorstep
        p.set(doorU, 1, 0, Blocks.door(pal.door, p.f.back(), false));
        p.set(doorU, 2, 0, Blocks.door(pal.door, p.f.back(), true));
        p.set(doorU, 1, -1, Material.AIR);
        p.set(doorU, 2, -1, Material.AIR);
        p.set(doorU, 0, -1, Blocks.stairs(pal.stoneStairs, p.f.back(), false));
        p.fillDown(doorU, -1, 0, pal.foundation);

        p.anchor(AnchorRole.INTERIOR, w / 2, 1, d / 2, "");
        if (ruin) {
            p.anchor(AnchorRole.HIDING_SPOT, 1, 1, d - 2, "rubble");
            return;
        }

        // Roof (over the jettied front too)
        Plot rp = jetty ? p.withFrame(p.f.sub(0, -1, w, d + 1)) : p;
        int rd = jetty ? d + 1 : d;
        // Gable ends: stone on churches, otherwise timbered daub (also on stone storehouses).
        BlockData gInfill = Blocks.of(church ? pal.stoneBlock : pal.wallUpper);
        BlockData gPost = church || !pal.timber ? gInfill : post;
        switch (s.roof()) {
            case GABLE -> gable(rp, w, rd, top, s.ridgeAlongU(), s.steep(), s.sideEaves(), pal.roofStairs, pal.roofBlock,
                    gInfill, gPost);
            case HIP -> hip(rp, w, rd, top, pal.roofStairs, pal.roofBlock);
            case FLAT -> parapet(p, w, d, top, pal);
        }

        if (s.shutters() && pal.timber) shutters(p, s, pal, doorU, jetty);
        if (s.chimney() && s.roof() != Roof.FLAT) chimney(p, s, pal, r, 1, d - 1);

        switch (s.kind()) {
            case CHURCH -> {
                churchInterior(p, w, d, top, pal);
                bellTower(p, s, pal);
            }
            case INN -> inn(p, s, pal, r);
            case LIBRARY -> library(p, s, pal, r);
            case SHOP -> shop(p, s, pal, r, jetty);
            case APARTMENT -> apartment(p, s, pal, r);
            case WAREHOUSE -> warehouse(p, s, r);
            case BAKERY -> bakery(p, s, pal, r);
            case APOTHECARY -> apothecary(p, s, pal, r);
            case GUARDHOUSE -> guardhouse(p, s, pal, r);
            case MANOR -> manor(p, s, pal, r);
            case FISHERY -> fishery(p, s, pal, r);
            case WORKSHOP -> workshop(p, s, pal, r);
            default -> home(p, s, pal, r);
        }
    }

    // ---------------------------------------------------------------- signs and house features

    /**
     * A wall hanging sign with the building's name, beside the door at the top of the ground floor.
     * It faces away from the wall so its bracket sticks out of the wall (not along it) and the board
     * is readable from along the street.
     */
    public static void signboard(Plot p, Spec s, Palette pal, String[] lines) {
        int u = s.w() / 2 + 1;
        if (u >= s.w()) return;
        Material m = Material.matchMaterial(pal.wood + "_WALL_HANGING_SIGN");
        if (m == null) m = Material.OAK_WALL_HANGING_SIGN;
        p.sign(u, 3, -1, Blocks.facing(m, p.f.front()), lines);
    }

    /** Make a home recognisable from the street (see BuildingNames.feature). */
    public static void feature(Plot p, Spec s, Palette pal, BuildingNames.Feature f, SplittableRandom r) {
        if (f == null || p.b.ruined()) return;
        int w = s.w(), doorU = w / 2;
        switch (f.type()) {
            case DOOR -> {
                Material door = Material.matchMaterial(BuildingNames.doorWood(f.colour()) + "_DOOR");
                if (door == null) return;
                p.set(doorU, 1, 0, Blocks.door(door, p.f.back(), false));
                p.set(doorU, 2, 0, Blocks.door(door, p.f.back(), true));
            }
            case BANNER -> {
                Material banner = Material.matchMaterial(f.colour().toUpperCase(java.util.Locale.ROOT) + "_WALL_BANNER");
                if (banner == null || doorU < 2) return;
                p.set(doorU - 1, 2, -1, Material.AIR); // a shutter there would hide it
                p.set(doorU - 1, 3, -1, Blocks.facing(banner, p.f.front()));
            }
            case FLOWER_BOXES -> {
                Material[] flowers = {Material.POPPY, Material.DANDELION, Material.CORNFLOWER, Material.ALLIUM,
                        Material.AZURE_BLUET, Material.OXEYE_DAISY, Material.RED_TULIP, Material.PINK_TULIP};
                Material flower = flowers[r.nextInt(flowers.length)];
                for (int u = 2; u < w - 1; u += 3) {
                    if (u == doorU) continue;
                    p.set(u, 1, -1, Material.ROOTED_DIRT);
                    p.set(u, 2, -1, flower);
                }
            }
            case IVY -> {
                BlockData vine = Blocks.connected(Material.VINE, p.f.back());
                int top = s.topY();
                for (int u = 0; u < w; u++) {
                    if (Math.abs(u - doorU) <= 1 || r.nextDouble() < 0.3) continue;
                    int h = top - r.nextInt(Math.max(1, top / 2));
                    for (int y = 1; y <= h; y++) p.set(u, y, -1, vine);
                }
            }
            case LANTERNS -> {
                for (int u : new int[]{doorU - 1, doorU + 1}) {
                    if (u < 0 || u >= w) continue;
                    p.set(u, 1, -1, pal.fence);
                    p.set(u, 2, -1, Blocks.lantern(false));
                }
            }
            case CHIMNEY -> { } // built with the house (Spec.chimney)
        }
    }

    // ---------------------------------------------------------------- shell details

    /** Windows sit between the posts: positions 2, 5, 8... along each wall. */
    private static void windows(Plot p, Spec s, Palette pal, int doorU, boolean jetty) {
        int w = s.w(), d = s.d(), fh = s.floorHeight();
        BlockFace l = p.f.left(), rt = p.f.right(), fr = p.f.front(), bk = p.f.back();
        BlockData paneFB = Blocks.connected(pal.window, l, rt);
        BlockData paneLR = Blocks.connected(pal.window, fr, bk);
        int rows = s.kind() == Kind.CHURCH ? 3 : (fh >= 5 ? 2 : 1);
        for (int i = 0; i < s.floors(); i++) {
            int vf = jetty && i >= 1 ? -1 : 0;
            for (int k = 0; k < rows; k++) {
                int y = i * fh + 2 + k;
                for (int u = 2; u < w - 1; u += 3) {
                    if (!(i == 0 && Math.abs(u - doorU) <= (s.kind() == Kind.WAREHOUSE ? 1 : 0))) p.set(u, y, vf, paneFB);
                    p.set(u, y, d - 1, paneFB);
                }
                // Terraced houses (no side eaves) share side walls with their neighbours: no side windows.
                for (int v = vf + 2; v < d - 1 && s.sideEaves(); v += 3) {
                    p.set(0, y, v, paneLR);
                    p.set(w - 1, y, v, paneLR);
                }
            }
        }
    }

    private static void parapet(Plot p, int w, int d, int top, Palette pal) {
        BlockData parapet = Blocks.of(pal.wallUpper);
        for (int u = 0; u < w; u++) {
            p.set(u, top + 1, 0, parapet);
            p.set(u, top + 1, d - 1, parapet);
        }
        for (int v = 0; v < d; v++) {
            p.set(0, top + 1, v, parapet);
            p.set(w - 1, top + 1, v, parapet);
        }
    }

    /** Open wooden shutters either side of each front window. */
    private static void shutters(Plot p, Spec s, Palette pal, int doorU, boolean jetty) {
        BlockData shutter = Blocks.of(Material.valueOf(pal.wood + "_TRAPDOOR"));
        if (shutter instanceof TrapDoor t) {
            t.setOpen(true);
            t.setFacing(p.f.front()); // an open trapdoor sits on the edge opposite its facing: against the wall
        }
        for (int i = 0; i < s.floors(); i++) {
            int y = i * s.floorHeight() + 2;
            int out = (jetty && i >= 1 ? -1 : 0) - 1;
            for (int u = 2; u < s.w() - 1; u += 3) {
                if (i == 0 && u == doorU) continue;
                // Never in front of the door (an open shutter there blocks it).
                for (int su : new int[]{u - 1, u + 1}) {
                    if (i == 0 && su == doorU) continue;
                    p.set(su, y, out, shutter);
                }
            }
        }
    }

    /** Rubble-stone chimney replacing a wall column, topped with a smoking campfire. */
    private static void chimney(Plot p, Spec s, Palette pal, SplittableRandom r, int u, int v) {
        int topY = s.topY() + s.roofRise() + 1;
        for (int y = 1; y <= topY; y++) p.set(u, y, v, pal.stone(r));
        p.set(u, topY + 1, v, Material.CAMPFIRE);
    }

    /**
     * Gabled roof starting at {@code top}; the ridge runs along u when {@code alongU}. Steep roofs rise
     * two blocks per block of run. The gable ends are filled with {@code infill}, with {@code post}
     * every third block for a timbered look. Overhangs one block past the gable ends, and past the
     * eaves when {@code sideEaves}.
     */
    public static void gable(Plot p, int w, int d, int top, boolean alongU, boolean steep, boolean sideEaves,
                             Material stairs, Material block, BlockData infill, BlockData post) {
        int span = alongU ? d : w;
        int len = alongU ? w : d;
        int e0 = sideEaves ? -1 : 0, e1 = sideEaves ? span : span - 1;
        int step = steep ? 2 : 1;
        BlockFace rise1 = alongU ? p.f.back() : p.f.right();
        BlockData s1 = Blocks.stairs(stairs, rise1, false);
        BlockData s2 = Blocks.stairs(stairs, rise1.getOppositeFace(), false);
        BlockData full = Blocks.of(block);
        for (int b = e0; b <= e1; b++) {
            int fromLo = b - e0, fromHi = e1 - b;
            int e = Math.min(fromLo, fromHi);
            int y = top + step * e;
            boolean center = fromLo == fromHi;
            for (int a = -1; a <= len; a++) {
                roofSet(p, alongU, a, y, b, center ? full : fromLo < fromHi ? s1 : s2);
                if (steep && e > 0) roofSet(p, alongU, a, y - 1, b, full);
            }
            if (b >= 0 && b < span) {
                int fillTop = y - (steep && e > 0 ? 2 : 1);
                BlockData wall = b % 3 == 0 ? post : infill;
                for (int yy = top + 1; yy <= fillTop; yy++) {
                    roofSet(p, alongU, 0, yy, b, wall);
                    roofSet(p, alongU, len - 1, yy, b, wall);
                }
            }
        }
    }

    /** Back-compatible gable (normal pitch, side eaves, plain gable fill). */
    public static void gable(Plot p, int w, int d, int top, boolean alongU, Material stairs, Material block, BlockData wall) {
        gable(p, w, d, top, alongU, false, true, stairs, block, wall, wall);
    }

    /** Hipped roof: four slopes rising to a ridge (or a point), corners as full blocks. */
    public static void hip(Plot p, int w, int d, int top, Material stairs, Material block) {
        BlockData full = Blocks.of(block);
        BlockData toBack = Blocks.stairs(stairs, p.f.back(), false);
        BlockData toFront = Blocks.stairs(stairs, p.f.front(), false);
        BlockData toRight = Blocks.stairs(stairs, p.f.right(), false);
        BlockData toLeft = Blocks.stairs(stairs, p.f.left(), false);
        for (int k = 0; ; k++) {
            int u0 = k - 1, u1 = w - k, v0 = k - 1, v1 = d - k, y = top + k;
            if (u0 > u1 || v0 > v1) break;
            if (u0 == u1 || v0 == v1) {
                for (int u = u0; u <= u1; u++) for (int v = v0; v <= v1; v++) p.set(u, y, v, full);
                break;
            }
            for (int u = u0; u <= u1; u++) {
                boolean corner = u == u0 || u == u1;
                p.set(u, y, v0, corner ? full : toBack);
                p.set(u, y, v1, corner ? full : toFront);
            }
            for (int v = v0 + 1; v < v1; v++) {
                p.set(u0, y, v, toRight);
                p.set(u1, y, v, toLeft);
            }
            if (u1 - u0 <= 1 || v1 - v0 <= 1) {
                for (int u = u0 + 1; u < u1; u++) for (int v = v0 + 1; v < v1; v++) p.set(u, y + 1, v, full);
                break;
            }
        }
    }

    private static void roofSet(Plot p, boolean alongU, int a, int y, int b, BlockData data) {
        if (alongU) p.set(a, y, b, data); else p.set(b, y, a, data);
    }

    // ---------------------------------------------------------------- interiors

    private static void ladder(Plot p, Spec s) {
        if (s.floors() <= 1) return;
        for (int y = 1; y <= (s.floors() - 1) * s.floorHeight(); y++) {
            p.set(s.w() - 2, y, 1, Blocks.facing(Material.LADDER, p.f.back()));
        }
    }

    private static void bed(Plot p, Palette pal, int u, int y, int v) {
        p.set(u, y, v, Blocks.bed(pal.bed, p.f.back(), false));
        p.set(u, y, v + 1, Blocks.bed(pal.bed, p.f.back(), true));
        p.anchor(AnchorRole.BED, u + 1, y, v, "");
    }

    private static void home(Plot p, Spec s, Palette pal, SplittableRandom r) {
        int w = s.w(), d = s.d(), fh = s.floorHeight();
        ladder(p, s);
        for (int i = 0; i < s.floors(); i++) {
            int y = i * fh + 1;
            bed(p, pal, 1, y, d - 3);
            if (i == 0 || r.nextBoolean()) {
                p.set(w - 2, y, d - 2, Blocks.facing(Material.CHEST, p.f.front()));
                p.loot(w - 2, y, d - 2, lootFor(pal));
            }
            p.set(w - 2, y, d - 3, i == 0 ? Material.CRAFTING_TABLE : Material.BARREL);
            if (i == 0 && r.nextDouble() < 0.6) p.set(1, y, 1, JOB_BLOCKS[r.nextInt(JOB_BLOCKS.length)]);
            p.set(w / 2, (i + 1) * fh - 1, d / 2, Blocks.lantern(true));
        }
        if (s.villager() && !p.b.ruined()) p.spawn(w / 2, 1, d / 2, EntityType.VILLAGER);
    }

    private static void inn(Plot p, Spec s, Palette pal, SplittableRandom r) {
        int w = s.w(), d = s.d(), fh = s.floorHeight();
        ladder(p, s);
        BlockFace back = p.f.back(), front = p.f.front();
        // Bar: counter of upside-down stairs with barrels behind it.
        int cv = d - 3;
        for (int u = 1; u <= w - 3; u++) {
            p.set(u, 1, cv, Blocks.stairs(pal.stairs, front, true));
            p.set(u, 1, d - 2, u % 2 == 0 ? Material.BARREL : Material.SMOKER);
        }
        p.set(1, 2, cv, Material.BREWING_STAND);
        // Trestle tables with benches
        for (int u : new int[]{1, w - 2}) {
            p.set(u, 1, 2, pal.fence);
            p.set(u, 2, 2, Material.valueOf(pal.wood + "_PRESSURE_PLATE"));
            p.set(u, 1, 3, Blocks.stairs(pal.stairs, back, false));
        }
        p.set(w / 2, fh - 1, 2, Blocks.lantern(true));
        p.set(w / 2, fh - 1, d - 3, Blocks.lantern(true));
        p.anchor(AnchorRole.NPC, w - 2, 1, cv, "innkeeper");
        p.anchor(AnchorRole.QUEST_GIVER, w / 2, 1, 2, "tavern");
        // Guest rooms
        for (int i = 1; i < s.floors(); i++) {
            int y = i * fh + 1;
            for (int u = 1; u < w - 2; u += 2) bed(p, pal, u, y, d - 3);
            p.set(w / 2, y, 1, Blocks.facing(Material.CHEST, back));
            p.loot(w / 2, y, 1, lootFor(pal));
            p.set(w / 2, (i + 1) * fh - 1, d / 2, Blocks.lantern(true));
        }
        if (s.villager() && !p.b.ruined()) {
            p.spawn(w / 2, 1, 1, EntityType.VILLAGER);
            p.spawn(2, 1, 4, EntityType.VILLAGER);
        }
    }

    private static void library(Plot p, Spec s, Palette pal, SplittableRandom r) {
        int w = s.w(), d = s.d(), fh = s.floorHeight();
        ladder(p, s);
        int doorU = w / 2;
        for (int i = 0; i < s.floors(); i++) {
            int y0 = i * fh + 1;
            for (int y = y0; y <= y0 + 1; y++) {
                for (int u = 1; u < w - 1; u++) {
                    if (!(i == 0 && u == doorU) && !(u == w - 2 && s.floors() > 1)) p.set(u, y, 1, Material.BOOKSHELF);
                    p.set(u, y, d - 2, Material.BOOKSHELF);
                }
                for (int v = 2; v < d - 2; v++) {
                    p.set(1, y, v, Material.BOOKSHELF);
                    p.set(w - 2, y, v, Material.BOOKSHELF);
                }
            }
            p.set(w / 2, y0, d / 2, i == 0 ? Blocks.facing(Material.LECTERN, p.f.front()) : Blocks.of(Material.CRAFTING_TABLE));
            p.set(w / 2, y0 + 1, d / 2 + 1, Material.CANDLE);
            p.set(w / 2, (i + 1) * fh - 1, d / 2 - 1, Blocks.lantern(true));
        }
        p.anchor(AnchorRole.NPC, w / 2, 1, d / 2 - 1, "librarian");
        if (w >= 7 && d >= 7) {
            // An Enchantress works here: an enchanting table beside the lectern, her spot next to it.
            p.set(w / 2 + 1, 1, d / 2, Material.ENCHANTING_TABLE);
            p.anchor(AnchorRole.NPC, w / 2 + 1, 1, d / 2 + 1, "enchantress");
        }
        if (s.villager() && !p.b.ruined()) p.spawn(w / 2, 1, d / 2 - 1, EntityType.VILLAGER);
    }

    private static void shop(Plot p, Spec s, Palette pal, SplittableRandom r, boolean jetty) {
        int w = s.w(), d = s.d(), fh = s.floorHeight();
        ladder(p, s);
        if (!jetty) {
            // Striped cloth awning over the shop front (a jettied front shelters it already).
            Material a = Material.valueOf(AWNING[r.nextInt(AWNING.length)] + "_WOOL");
            for (int u = 0; u < w; u++) p.set(u, 3, -1, u % 2 == 0 ? a : Material.WHITE_WOOL);
        }
        // Goods out front
        p.set(0, 1, -1, Material.BARREL);
        if (w > 5) p.set(w - 1, 1, -1, Blocks.log(Material.HAY_BLOCK, Axis.Y));
        // Counter and goods
        for (int u = 1; u < w - 1; u++) {
            if (u == w - 2 && s.floors() > 1) continue;
            p.set(u, 1, d - 3, u % 2 == 0 ? Blocks.of(Material.BARREL) : Blocks.stairs(pal.stairs, p.f.front(), true));
        }
        p.set(1, 1, d - 2, Material.SMOKER);
        p.set(2, 1, d - 2, Blocks.facing(Material.CHEST, p.f.front()));
        p.loot(2, 1, d - 2, lootFor(pal));
        p.set(w - 2, 1, d - 2, Material.HAY_BLOCK);
        p.set(w / 2, fh - 1, 2, Blocks.lantern(true));
        for (int i = 1; i < s.floors(); i++) {
            int y = i * fh + 1;
            bed(p, pal, 1, y, d - 3);
            p.set(w / 2, (i + 1) * fh - 1, d / 2, Blocks.lantern(true));
        }
        p.anchor(AnchorRole.NPC, w / 2, 1, 2, "merchant");
        if (s.villager() && !p.b.ruined()) p.spawn(w / 2, 1, 2, EntityType.VILLAGER);
    }

    /** Tall timber tenement: a family per storey. */
    private static void apartment(Plot p, Spec s, Palette pal, SplittableRandom r) {
        int w = s.w(), d = s.d(), fh = s.floorHeight();
        ladder(p, s);
        for (int i = 0; i < s.floors(); i++) {
            int y = i * fh + 1;
            bed(p, pal, 1, y, d - 3);
            if (w >= 8) bed(p, pal, 3, y, d - 3);
            p.set(w - 2, y, d - 2, Blocks.facing(Material.CHEST, p.f.front()));
            if (i == 0) p.loot(w - 2, y, d - 2, lootFor(pal));
            p.set(w - 2, y, d - 3, i % 2 == 0 ? Material.BARREL : Material.CRAFTING_TABLE);
            p.set(w / 2, (i + 1) * fh - 1, d / 2, Blocks.lantern(true));
        }
        if (s.villager() && !p.b.ruined()) {
            p.spawn(w / 2, 1, d / 2, EntityType.VILLAGER);
            if (s.floors() > 3) p.spawn(w / 2, fh + 1, d / 2, EntityType.VILLAGER);
        }
    }

    /** Stone storehouse with a wide cart door and stacked goods. */
    private static void warehouse(Plot p, Spec s, SplittableRandom r) {
        int w = s.w(), d = s.d();
        int doorU = w / 2;
        for (int y = 1; y <= 3; y++) {
            p.set(doorU - 1, y, 0, Material.AIR);
            p.set(doorU + 1, y, 0, Material.AIR);
        }
        Material[] goods = {Material.BARREL, Material.HAY_BLOCK, Material.BARREL, Material.DRIED_KELP_BLOCK,
                Material.CHEST, Material.BARREL, Material.COMPOSTER};
        for (int u = 1; u < w - 1; u += 3) {
            if (Math.abs(u - doorU) <= 1) continue;
            for (int v = 2; v < d - 1; v++) {
                int h = 1 + r.nextInt(3);
                for (int y = 1; y <= h; y++) p.set(u, y, v, goods[r.nextInt(goods.length)]);
            }
        }
        for (int v = 2; v < d - 1; v += 3) p.set(doorU, s.topY() - 1, v, Blocks.lantern(true));
        p.anchor(AnchorRole.HIDING_SPOT, doorU, 1, d - 2, "behind the crates");
    }

    /** Bakehouse: ovens along the back, a counter with bread, flour sacks and a woodpile. */
    private static void bakery(Plot p, Spec s, Palette pal, SplittableRandom r) {
        int w = s.w(), d = s.d(), fh = s.floorHeight();
        ladder(p, s);
        BlockFace front = p.f.front();
        for (int u = 1; u < w - 1; u++) {
            if (u == w - 2 && s.floors() > 1) continue;
            p.set(u, 1, d - 2, u % 2 == 1 ? Blocks.facing(Material.SMOKER, front) : Blocks.facing(Material.FURNACE, front));
            p.set(u, 2, d - 2, Material.BRICKS);
        }
        for (int u = 1; u < w - 2; u++) p.set(u, 1, d - 4, Blocks.stairs(pal.stairs, front, true));
        p.set(1, 1, 1, Blocks.log(Material.HAY_BLOCK, Axis.Y)); // flour sacks
        p.set(1, 2, 1, Blocks.log(Material.HAY_BLOCK, Axis.Y));
        p.set(w - 2, 1, 1, Material.BARREL);
        p.set(2, 1, 1, Blocks.facing(Material.CHEST, p.f.back()));
        p.loot(2, 1, 1, LootTables.VILLAGE_PLAINS_HOUSE);
        p.set(w / 2, fh - 1, d / 2, Blocks.lantern(true));
        for (int i = 1; i < s.floors(); i++) {
            int y = i * fh + 1;
            bed(p, pal, 1, y, d - 3);
            p.set(w / 2, (i + 1) * fh - 1, d / 2, Blocks.lantern(true));
        }
        p.anchor(AnchorRole.NPC, w / 2, 1, d - 3, "baker");
        if (s.villager() && !p.b.ruined()) p.spawn(w / 2, 1, d - 3, EntityType.VILLAGER);
    }

    /** Herbalist's shop: brewing stands, a cauldron, shelves of jars and potted herbs. */
    private static void apothecary(Plot p, Spec s, Palette pal, SplittableRandom r) {
        int w = s.w(), d = s.d(), fh = s.floorHeight();
        ladder(p, s);
        Material[] herbs = {Material.POTTED_FERN, Material.POTTED_RED_MUSHROOM, Material.POTTED_BROWN_MUSHROOM,
                Material.POTTED_ALLIUM, Material.POTTED_BLUE_ORCHID, Material.POTTED_AZURE_BLUET, Material.POTTED_LILY_OF_THE_VALLEY};
        for (int u = 1; u < w - 1; u++) {
            if (u == w - 2 && s.floors() > 1) continue;
            p.set(u, 1, d - 2, u % 2 == 0 ? Material.CHISELED_BOOKSHELF : Material.BARREL);
            p.set(u, 2, d - 2, herbs[r.nextInt(herbs.length)]);
        }
        for (int u = 1; u < w - 2; u++) p.set(u, 1, d - 4, Blocks.stairs(pal.stairs, p.f.front(), true));
        p.set(1, 2, d - 4, Material.BREWING_STAND);
        if (w > 5) p.set(3, 2, d - 4, Material.BREWING_STAND);
        p.set(w - 2, 1, 1, Material.WATER_CAULDRON);
        p.set(1, 1, 1, Blocks.facing(Material.CHEST, p.f.back()));
        p.loot(1, 1, 1, LootTables.VILLAGE_TEMPLE);
        p.set(w / 2, fh - 1, d / 2, Blocks.lantern(true));
        for (int i = 1; i < s.floors(); i++) {
            int y = i * fh + 1;
            bed(p, pal, 1, y, d - 3);
            p.set(w / 2, (i + 1) * fh - 1, d / 2, Blocks.lantern(true));
        }
        p.anchor(AnchorRole.NPC, w / 2, 1, d - 3, "apothecary");
        if (s.villager() && !p.b.ruined()) p.spawn(w / 2, 1, d - 3, EntityType.VILLAGER);
    }

    /** Town watch: guard room with a weapon rack below, bunks above. */
    private static void guardhouse(Plot p, Spec s, Palette pal, SplittableRandom r) {
        int w = s.w(), d = s.d(), fh = s.floorHeight();
        ladder(p, s);
        BlockFace front = p.f.front();
        p.set(1, 1, d - 2, Material.GRINDSTONE);
        p.set(2, 1, d - 2, Blocks.facing(Material.CHEST, front));
        p.loot(2, 1, d - 2, LootTables.VILLAGE_WEAPONSMITH);
        p.set(3, 1, d - 2, Material.SMITHING_TABLE);
        p.set(1, 2, d - 2, Blocks.facing(Material.STONE_BUTTON, front)); // pegs for the rack
        // Table with stools
        p.set(w / 2, 1, d / 2, pal.fence);
        p.set(w / 2, 2, d / 2, Material.valueOf(pal.wood + "_PRESSURE_PLATE"));
        p.set(w / 2 - 1, 1, d / 2, Blocks.stairs(pal.stairs, p.f.right(), false));
        p.set(w / 2 + 1, 1, d / 2, Blocks.stairs(pal.stairs, p.f.left(), false));
        p.set(w / 2, fh - 1, d / 2, Blocks.lantern(true));
        if (s.floors() == 1) {
            bed(p, pal, 1, 1, 2); // a single room: two cots by the door
        }
        for (int i = 1; i < s.floors(); i++) { // bunk rooms upstairs
            int y = i * fh + 1;
            for (int u = 1; u < w - 2; u += 2) bed(p, pal, u, y, d - 3);
            p.set(w - 2, y, 1, Material.BARREL);
            p.set(w / 2, (i + 1) * fh - 1, d / 2, Blocks.lantern(true));
        }
        p.anchor(AnchorRole.NPC, w / 2, 1, 2, "watch captain");
        p.anchor(AnchorRole.QUEST_GIVER, w / 2 + 1, 1, 2, "guardhouse");
        if (s.villager() && !p.b.ruined()) p.spawn(w / 2, 1, 2, EntityType.VILLAGER);
    }

    /** The town's grandest house: dining hall, study, bedrooms upstairs. */
    private static void manor(Plot p, Spec s, Palette pal, SplittableRandom r) {
        int w = s.w(), d = s.d(), fh = s.floorHeight();
        ladder(p, s);
        BlockFace front = p.f.front(), back = p.f.back();
        Axis vAxis = p.f.uIsX() ? Axis.Z : Axis.X;
        // Entrance hall runner and a long dining table
        for (int v = 1; v < d - 1; v++) p.set(w / 2, 1, v, Material.RED_CARPET);
        int tu = w / 2 - 3;
        if (tu >= 2) {
            for (int v = 2; v <= d - 3; v++) {
                p.set(tu, 1, v, Blocks.log(Material.STRIPPED_DARK_OAK_LOG, vAxis));
                p.set(tu - 1, 1, v, Blocks.stairs(pal.stairs, p.f.right(), false));
                if (tu + 1 != w / 2) p.set(tu + 1, 1, v, Blocks.stairs(pal.stairs, p.f.left(), false));
            }
        }
        // Study on the other side
        int su = w / 2 + 2;
        for (int u = su; u < w - 1; u++) {
            if (u == w - 2 && s.floors() > 1) continue;
            p.set(u, 1, d - 2, Material.BOOKSHELF);
            p.set(u, 2, d - 2, Material.BOOKSHELF);
        }
        p.set(Math.min(w - 3, su + 1), 1, d / 2, Blocks.facing(Material.LECTERN, front));
        p.set(w - 2, 1, 1, Blocks.facing(Material.CHEST, back));
        p.loot(w - 2, 1, 1, LootTables.STRONGHOLD_CORRIDOR);
        // Fireplace on the back wall
        p.set(w / 2, 1, d - 2, Material.CAMPFIRE);
        p.set(w / 2 - 1, 1, d - 2, Material.BRICKS);
        p.set(w / 2 + 1, 1, d - 2, Material.BRICKS);
        p.set(w / 2, 2, d - 2, Material.BRICKS);
        for (int v = 2; v < d - 1; v += 3) p.set(w / 2, fh - 1, v, Blocks.lantern(true));
        // Bedrooms
        for (int i = 1; i < s.floors(); i++) {
            int y = i * fh + 1;
            bed(p, pal, 1, y, d - 3);
            if (w >= 10) bed(p, pal, 4, y, d - 3);
            p.set(w - 3, y, d - 2, Blocks.facing(Material.CHEST, front));
            p.loot(w - 3, y, d - 2, lootFor(pal));
            p.set(1, y, 1, Material.BOOKSHELF);
            p.set(w / 2, (i + 1) * fh - 1, d / 2, Blocks.lantern(true));
        }
        p.anchor(AnchorRole.NPC, tu > 0 ? tu : w / 2, 1, d - 2, "master");
        p.anchor(AnchorRole.NPC, w / 2 + 1, 1, 2, "servant");
        p.anchor(AnchorRole.QUEST_GIVER, w / 2, 1, d / 2, "manor hall");
        p.anchor(AnchorRole.HIDING_SPOT, w - 2, 1, d - 3, "study");
        if (s.villager() && !p.b.ruined()) {
            p.spawn(w / 2, 1, 2, EntityType.VILLAGER);
            p.spawn(w / 2 + 1, 1, d - 3, EntityType.VILLAGER);
        }
    }

    /** Fisherman's hut: barrels of fish, nets, a smoker. */
    private static void fishery(Plot p, Spec s, Palette pal, SplittableRandom r) {
        int w = s.w(), d = s.d(), fh = s.floorHeight();
        p.set(1, 1, d - 2, Material.BARREL);
        p.set(2, 1, d - 2, Material.BARREL);
        p.set(1, 2, d - 2, Material.BARREL);
        p.set(w - 2, 1, d - 2, Blocks.facing(Material.SMOKER, p.f.front()));
        p.set(w - 2, 1, 1, Blocks.facing(Material.CHEST, p.f.back()));
        p.loot(w - 2, 1, 1, LootTables.VILLAGE_FISHER);
        p.set(1, 1, 1, Material.DRIED_KELP_BLOCK);
        p.set(w / 2, fh - 1, d / 2, Blocks.lantern(true));
        p.set(w - 2, 2, d - 2, Blocks.of(Material.COBWEB)); // old nets
        p.anchor(AnchorRole.NPC, w / 2, 1, d - 2, "fisherman");
        if (s.villager() && !p.b.ruined()) p.spawn(w / 2, 1, d / 2, EntityType.VILLAGER);
    }

    /** House over a workshop: a trade's work blocks downstairs, family upstairs. */
    private static void workshop(Plot p, Spec s, Palette pal, SplittableRandom r) {
        int w = s.w(), d = s.d(), fh = s.floorHeight();
        ladder(p, s);
        Material[][] trades = {
                {Material.LOOM, Material.WHITE_WOOL, Material.BARREL},                 // weaver
                {Material.FLETCHING_TABLE, Material.TARGET, Material.BARREL},          // fletcher
                {Material.STONECUTTER, Material.STONE_BRICKS, Material.SMOOTH_STONE},   // mason
                {Material.CARTOGRAPHY_TABLE, Material.LECTERN, Material.BOOKSHELF},      // map maker
                {Material.COMPOSTER, Material.BARREL, Material.HAY_BLOCK},              // cooper
        };
        Material[] t = trades[r.nextInt(trades.length)];
        for (int u = 1; u < w - 1; u++) {
            if (u == w - 2 && s.floors() > 1) continue;
            p.set(u, 1, d - 2, t[u % t.length]);
        }
        p.set(1, 1, 1, Material.CRAFTING_TABLE);
        p.set(w - 2, 1, 1, Blocks.facing(Material.CHEST, p.f.back()));
        p.loot(w - 2, 1, 1, lootFor(pal));
        // Goods outside the door
        p.set(0, 1, -1, t[0] == Material.STONECUTTER ? Material.COBBLESTONE : Material.BARREL);
        p.set(w / 2, fh - 1, d / 2, Blocks.lantern(true));
        for (int i = 1; i < s.floors(); i++) {
            int y = i * fh + 1;
            bed(p, pal, 1, y, d - 3);
            p.set(w - 2, y, d - 2, Material.BARREL);
            p.set(w / 2, (i + 1) * fh - 1, d / 2, Blocks.lantern(true));
        }
        p.anchor(AnchorRole.NPC, w / 2, 1, d - 3, "craftsman");
        if (s.villager() && !p.b.ruined()) p.spawn(w / 2, 1, d / 2, EntityType.VILLAGER);
    }

    static LootTables lootFor(Palette pal) {
        return switch (pal.climate) {
            case DESERT, BADLANDS -> LootTables.VILLAGE_DESERT_HOUSE;
            case SAVANNA -> LootTables.VILLAGE_SAVANNA_HOUSE;
            case SNOWY -> LootTables.VILLAGE_SNOWY_HOUSE;
            case TAIGA -> LootTables.VILLAGE_TAIGA_HOUSE;
            default -> LootTables.VILLAGE_PLAINS_HOUSE;
        };
    }

    private static void churchInterior(Plot p, int w, int d, int top, Palette pal) {
        BlockFace front = p.f.front();
        for (int v = 2; v <= d - 4; v += 2) {
            for (int u = 1; u < w - 1; u++) {
                if (u == w / 2) continue;
                // Backrest towards the entrance so seated players face the altar.
                p.set(u, 1, v, Blocks.stairs(pal.stairs, front, false));
            }
        }
        p.set(w / 2, 1, d - 2, Material.CHISELED_STONE_BRICKS);
        p.set(w / 2, 2, d - 2, Material.CANDLE);
        p.set(w / 2 - 1, 1, d - 2, Material.BREWING_STAND);
        p.set(w / 2 + 1, 1, d - 2, Material.CANDLE);
        for (int v = 2; v < d - 1; v += 3) p.set(w / 2, top - 1, v, Blocks.lantern(true));
        p.anchor(AnchorRole.NPC, w / 2, 1, d - 3, "priest");
    }

    /** Stone bell tower rising out of the front gable, with a belfry and a pyramid spire. */
    private static void bellTower(Plot p, Spec s, Palette pal) {
        int w = s.w(), c = w / 2;
        int top = s.topY(), t = top + s.roofRise();
        BlockData stone = Blocks.of(pal.stoneBlock);
        for (int y = top + 1; y <= t + 3; y++) {
            for (int u = c - 1; u <= c + 1; u++) {
                for (int v = 0; v <= 2; v++) {
                    boolean corner = (u != c) && (v != 1);
                    boolean belfry = y == t + 1 || y == t + 2;
                    p.set(u, y, v, belfry && !corner ? Blocks.of(Material.AIR) : stone);
                }
            }
        }
        // Spire: stairs around the edge, then a peak.
        BlockFace back = p.f.back(), front = p.f.front(), right = p.f.right(), left = p.f.left();
        for (int u = c - 1; u <= c + 1; u++) {
            p.set(u, t + 4, 0, Blocks.stairs(pal.roofStairs, back, false));
            p.set(u, t + 4, 2, Blocks.stairs(pal.roofStairs, front, false));
        }
        p.set(c - 1, t + 4, 1, Blocks.stairs(pal.roofStairs, right, false));
        p.set(c + 1, t + 4, 1, Blocks.stairs(pal.roofStairs, left, false));
        p.set(c, t + 4, 1, pal.roofBlock);
        p.set(c, t + 5, 1, pal.roofBlock);
        p.set(c, t + 6, 1, pal.fence);
        BlockData bell = Blocks.of(Material.BELL);
        if (bell instanceof org.bukkit.block.data.type.Bell b) {
            b.setAttachment(org.bukkit.block.data.type.Bell.Attachment.CEILING);
            b.setFacing(p.f.front());
        }
        p.set(c, t + 2, 1, bell);
    }
}
