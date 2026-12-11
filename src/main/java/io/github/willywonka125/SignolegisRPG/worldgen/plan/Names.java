package io.github.willywonka125.SignolegisRPG.worldgen.plan;

import io.github.willywonka125.SignolegisRPG.worldgen.config.Style;

/** Deterministic place names derived from ids. */
public final class Names {
    private Names() {}

    private static final String[] PREFIX = {
            "Ash", "Oak", "Elder", "Raven", "Stone", "Mill", "Thorn", "Wolf", "Brook", "Fair", "Frost", "Gold",
            "Green", "High", "Iron", "Kings", "Marsh", "North", "Red", "Silver", "Storm", "West", "East", "Black",
            "White", "Wind", "Hawk", "Briar", "Elm", "Willow", "Amber", "Bright", "Copper", "Deep", "Dun", "Glen",
            "Hollow", "Moss", "Pine", "Rose", "Cold", "Crow", "Hart", "Lark", "Oxen", "Salt", "Sun", "Wren"
    };
    private static final String[] VILLAGE = {"by", "ham", "stead", "thorpe", "wick", "field", "ley", "worth", "cote"};
    private static final String[] TOWN = {"ford", "bury", "ton", "brook", "bridge", "wood", "dale", "mere", "well"};
    private static final String[] CITY = {"port", "gate", "haven", "mouth", "castle", "chester", "minster", "hold"};

    private static final String[] D_ADJ = {"Sunken", "Forgotten", "Hollow", "Silent", "Black", "Withered", "Lost",
            "Cursed", "Ashen", "Drowned", "Shattered", "Weeping", "Nameless", "Bleak"};
    private static final String[] CRYPT = {"Crypt", "Catacombs", "Tomb", "Ossuary", "Barrow", "Sepulchre", "Undercroft"};
    private static final String[] DEEP = {"Vault", "Depths", "Halls", "Sanctum", "Abyss", "Forge", "Warrens"};

    public static String settlement(long id, Style style, boolean ruined) {
        String suffix = switch (style) {
            case VILLAGE -> VILLAGE[(int) Math.floorMod(Hash.of(id, 2), (long) VILLAGE.length)];
            case TOWN -> TOWN[(int) Math.floorMod(Hash.of(id, 2), (long) TOWN.length)];
            case CITY -> CITY[(int) Math.floorMod(Hash.of(id, 2), (long) CITY.length)];
        };
        String name = PREFIX[(int) Math.floorMod(Hash.of(id, 1), (long) PREFIX.length)] + suffix;
        return ruined ? "Ruins of " + name : name;
    }

    private static final String[] INN_ADJ = {"Gilded", "Drunken", "Prancing", "Sleeping", "Golden", "Rusty", "Merry",
            "Crooked", "Wandering", "Laughing", "Silver", "Red", "Green", "Black", "Jolly", "Weary", "Hungry", "Dancing"};
    private static final String[] INN_NOUN = {"Stag", "Boar", "Pony", "Griffin", "Dragon", "Goose", "Lion", "Hound",
            "Fox", "Bear", "Owl", "Swan", "Ox", "Raven", "Kettle", "Tankard", "Lantern", "Plough", "Anvil", "Crown"};
    private static final String[] FIRST = {"Aldric", "Bram", "Cedric", "Doran", "Edric", "Fenwick", "Godric", "Hollis",
            "Ingram", "Jory", "Kendrick", "Leofric", "Merrick", "Osric", "Percival", "Roderick", "Tobin", "Wystan",
            "Agnes", "Brenna", "Edith", "Gwen", "Hilda", "Isolde", "Maud", "Rowena", "Sybil", "Ysolde"};
    private static final String[] WIZ_EPITHET = {"the Grey", "the Wise", "the Mad", "the Elder", "the Blue",
            "Starseer", "the Forgotten", "Stormcaller", "the Learned", "the Unseen", "Moonshadow", "the Wanderer"};
    private static final String[] SAINT = {"Alban", "Brigid", "Columba", "Dunstan", "Edmund", "Hild", "Oswald",
            "Swithun", "Wilfrid", "Aidan", "Cuthbert", "Frideswide"};
    private static final String[] CAMP_ADJ = {"Redhand", "Blackthorn", "Wolfstooth", "Crowfoot", "Ashblade",
            "Grimwater", "Bloodfern", "Hollowjaw"};

    private static String pick(String[] a, long id, long salt) {
        return a[(int) Math.floorMod(Hash.of(id, salt), (long) a.length)];
    }

    private static String place(long id) {
        return pick(PREFIX, id, 21) + pick(VILLAGE, id, 22);
    }

    /** Name for a countryside site of the given type key. */
    public static String countryside(String type, long id) {
        return switch (type) {
            case "inn" -> inn(id);
            case "farmstead" -> pick(PREFIX, id, 11) + pick(new String[]{"field", "croft", "acre", "stead", "meadow"}, id, 12) + " Farm";
            case "windmill" -> place(id) + " Mill";
            case "cottage" -> pick(FIRST, id, 13) + "'s Cottage";
            case "wizard_tower" -> "Tower of " + pick(FIRST, id, 14) + " " + pick(WIZ_EPITHET, id, 15);
            case "shrine" -> "Shrine of Saint " + pick(SAINT, id, 16);
            case "lookout" -> place(id) + " Watch";
            case "stone_circle" -> "Stones of " + place(id);
            case "graveyard" -> place(id) + " Chapel";
            case "mine" -> place(id) + " Mine";
            case "bandit_camp" -> pick(CAMP_ADJ, id, 17) + " Camp";
            case "ruin" -> "Ruins of " + place(id);
            default -> place(id);
        };
    }

    public static String inn(long id) {
        return "The " + pick(INN_ADJ, id, 8) + " " + pick(INN_NOUN, id, 9);
    }

    private static final String[] V_PRE = {"Ember", "Cinder", "Ash", "Brim", "Smoulder", "Scorch", "Pyre", "Char",
            "Soot", "Wyrm", "Wrath", "Dread", "Black", "Red", "Burn", "Gloom"};
    private static final String[] V_SUF = {"peak", "horn", "crown", "maw", "spire", "forge", "fell", "tor", "heart"};
    private static final String[] V_TITLE = {"The Burning Throne", "The Ember King", "The Smoking Crown", "The Black Anvil",
            "The Sleeping Wyrm", "The Red Maw", "The Ashen Father", "The Cinder Hearth"};

    public static String volcano(long id) {
        if (Hash.unit(Hash.of(id, 31)) < 0.2) return pick(V_TITLE, id, 32);
        return "Mount " + pick(V_PRE, id, 33) + pick(V_SUF, id, 34);
    }

    public static String dungeon(long id, boolean deep) {
        String[] nouns = deep ? DEEP : CRYPT;
        String noun = nouns[(int) Math.floorMod(Hash.of(id, 3), (long) nouns.length)];
        if (Hash.unit(Hash.of(id, 4)) < 0.5) {
            return "The " + D_ADJ[(int) Math.floorMod(Hash.of(id, 5), (long) D_ADJ.length)] + " " + noun;
        }
        String place = PREFIX[(int) Math.floorMod(Hash.of(id, 6), (long) PREFIX.length)]
                + TOWN[(int) Math.floorMod(Hash.of(id, 7), (long) TOWN.length)];
        return noun + " of " + place;
    }
}
