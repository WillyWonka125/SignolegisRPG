package io.github.willywonka125.SignolegisRPG.worldgen.plan;

import io.github.willywonka125.SignolegisRPG.util.Words;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.SettlementLayout.Lot;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.SettlementLayout.Prog;
import java.util.ArrayList;
import java.util.List;

/**
 * Names and recognisable features of settlement buildings, from the lot alone, so the plan, the
 * sign over the door and the recorded point of interest always agree. Built from words.yml.
 */
public final class BuildingNames {
    private BuildingNames() {}

    /** Widest line a hanging sign shows comfortably. */
    public static final int SIGN_LINE = 13;

    /**
     * Display name of the building on this lot ("The Gilded Goose", "Ashby Manor", "Ashby house"),
     * or "" for lots that have none (gardens, fields, farms).
     */
    public static String name(Lot lot) {
        long id = lot.id();
        return switch (lot.prog()) {
            case INN -> fitting(id, Words.list("tavern_patterns"));
            case BAKERY -> fitting(id, List.of("The {adjective} Loaf", "The {colour} Oven", "{family_name}'s Bakery",
                    "The {adjective} Crust", "{given_name}'s Bakehouse", "The {animal} Bakery"));
            case APOTHECARY -> fitting(id, List.of("{given_name}'s Remedies", "The {colour} Mortar", "The {adjective} Phial",
                    "{family_name} Apothecary", "The {adjective} Herb", "The {animal}'s Cure"));
            case GUARDHOUSE -> fitting(id, List.of("The Watch House", "The {colour} Watch", "The {adjective} Guard",
                    "{family_name} Barracks"));
            case STABLE -> fitting(id, List.of("{family_name}'s Stables", "The {adjective} Stirrup", "The {colour} Mare",
                    "The {adjective} Horseshoe", "{given_name}'s Livery"));
            case DOCK -> fitting(id, List.of("{family_name}'s Wharf", "The {adjective} Pier", "{given_name}'s Fishery",
                    "The {colour} Anchor", "The {adjective} Net"));
            case MANOR -> fitting(id, List.of("{family_name} Manor", "Chateau {family_name}", "{family_name} Hall",
                    "{family_name} House"));
            case SHOP -> fitting(id, List.of("{family_name}, {trade}", "The {adjective} {object}", "{given_name}'s Goods",
                    "The {colour} {object}"));
            case LIBRARY -> fitting(id, List.of("{family_name} Library", "The {adjective} Quill", "The {colour} Book"));
            case BLACKSMITH -> fitting(id, List.of("{family_name}'s Forge", "The {adjective} Anvil", "The {colour} Hammer"));
            case WAREHOUSE -> fitting(id, List.of("{family_name} Storehouse", "{family_name} & Sons"));
            case MARKET -> "Market Hall";
            case CUSTOM -> {
                var def = io.github.willywonka125.SignolegisRPG.worldgen.custom.BuildingRegistry.get(lot.bid());
                yield def == null ? "" : def.signPatterns().isEmpty() ? def.name() : fitting(id, def.signPatterns());
            }
            case CHURCH -> Words.fill("Church of St. {given_name}", id);
            case CATHEDRAL -> Words.fill("Cathedral of St. {given_name}", id);
            case HOUSE, ROW, TOWNHOUSE, COTTAGE, HALF_TIMBERED, WORKSHOP_HOUSE, APARTMENT ->
                    Words.fill("{family_name}", Hash.of(id, 0xFA41L)) + " house";
            default -> "";
        };
    }

    /** Whether the building hangs its name on a sign by the door. Homes don't. */
    public static boolean hasSign(Prog prog) {
        return switch (prog) {
            case INN, BAKERY, APOTHECARY, GUARDHOUSE, STABLE, DOCK, MANOR, SHOP, LIBRARY, BLACKSMITH, WAREHOUSE -> true;
            default -> false;
        };
    }

    /** Whether this lot's building hangs a name sign (data-driven buildings do when they list sign patterns). */
    public static boolean hasSign(Lot lot) {
        if (lot.prog() != Prog.CUSTOM) return hasSign(lot.prog());
        var def = io.github.willywonka125.SignolegisRPG.worldgen.custom.BuildingRegistry.get(lot.bid());
        return def != null && !def.signPatterns().isEmpty();
    }

    /** The name broken into at most four sign lines. */
    public static String[] signLines(String name) {
        List<String> lines = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : name.split(" ")) {
            if (cur.length() > 0 && cur.length() + 1 + word.length() > SIGN_LINE) {
                lines.add(cur.toString());
                cur.setLength(0);
            }
            if (cur.length() > 0) cur.append(' ');
            cur.append(word);
        }
        if (cur.length() > 0) lines.add(cur.toString());
        while (lines.size() > 4) { // join the tail; it overflows rather than vanishing
            String last = lines.remove(lines.size() - 1);
            lines.set(lines.size() - 1, lines.get(lines.size() - 1) + " " + last);
        }
        // Centre short names vertically.
        String[] out = new String[4];
        int pad = lines.size() <= 2 ? 1 : 0;
        for (int i = 0; i < 4; i++) {
            int j = i - pad;
            out[i] = j >= 0 && j < lines.size() ? lines.get(j) : "";
        }
        return out;
    }

    /** First pattern result (trying a few seeds) that fits a sign; the last try otherwise. */
    private static String fitting(long id, List<String> patterns) {
        String name = "";
        for (int attempt = 0; attempt < 8; attempt++) {
            long h = Hash.of(id, 0x5167L, attempt);
            String pattern = patterns.get((int) Math.floorMod(h, (long) patterns.size()));
            name = Words.fill(pattern, Hash.mix(h));
            if (fits(name)) return name;
        }
        return name;
    }

    private static boolean fits(String name) {
        int lines = 0, cur = -1;
        for (String word : name.split(" ")) {
            if (word.length() > SIGN_LINE) return false;
            if (cur < 0 || cur + 1 + word.length() > SIGN_LINE) {
                lines++;
                cur = word.length();
            } else {
                cur += 1 + word.length();
            }
        }
        return lines <= 3;
    }

    // ---------------------------------------------------------------- house features

    /** What makes a home recognisable from the street. */
    public enum FeatureType { DOOR, BANNER, FLOWER_BOXES, CHIMNEY, IVY, LANTERNS }

    /**
     * @param text   for quests: "red door", "blue banner", "flower boxes"... ("the house with the red door")
     * @param colour lower-case dye colour for DOOR (red, pink, teal, purple, pale, yellow, orange) and
     *               BANNER (a dye colour such as light_blue), else ""
     */
    public record Feature(FeatureType type, String colour, String text) {}

    /** Door colours and the wood whose door looks that colour. */
    private static final String[][] DOORS = {{"red", "MANGROVE"}, {"pink", "CHERRY"}, {"teal", "WARPED"},
            {"purple", "CRIMSON"}, {"pale", "PALE_OAK"}, {"yellow", "BAMBOO"}, {"orange", "ACACIA"}};
    private static final String[] BANNERS = {"red", "blue", "green", "yellow", "white", "black", "purple", "orange",
            "light_blue", "lime", "magenta", "cyan", "brown", "pink"};

    /** Wood type (as in Material names) of a DOOR feature's colour. */
    public static String doorWood(String colour) {
        for (String[] d : DOORS) if (d[0].equals(colour)) return d[1];
        return "OAK";
    }

    /** The home's feature, or null for buildings that aren't homes. Every home has exactly one. */
    public static Feature feature(Lot lot) {
        if (!lot.prog().isHome()) return null;
        long h = Hash.of(lot.id(), 0xFEA7L);
        double x = Hash.unit(h);
        if (x < 0.32) {
            String[] d = DOORS[(int) Math.floorMod(Hash.of(h, 1), (long) DOORS.length)];
            return new Feature(FeatureType.DOOR, d[0], d[0] + " door");
        }
        if (x < 0.55) {
            String c = BANNERS[(int) Math.floorMod(Hash.of(h, 2), (long) BANNERS.length)];
            return new Feature(FeatureType.BANNER, c, c.replace('_', ' ') + " banner");
        }
        if (x < 0.72) return new Feature(FeatureType.FLOWER_BOXES, "", "flower boxes");
        if (x < 0.84) return new Feature(FeatureType.IVY, "", "ivy-covered walls");
        if (x < 0.93) return new Feature(FeatureType.CHIMNEY, "", "smoking chimney");
        return new Feature(FeatureType.LANTERNS, "", "lanterns by the door");
    }
}
