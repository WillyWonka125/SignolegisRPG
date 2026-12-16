package io.github.willywonka125.SignolegisRPG.worldgen.custom;

import io.github.willywonka125.SignolegisRPG.worldgen.api.AnchorRole;
import io.github.willywonka125.SignolegisRPG.worldgen.api.PoiKind;
import io.github.willywonka125.SignolegisRPG.worldgen.config.Style;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.EntityType;
import org.bukkit.loot.LootTables;

/**
 * A building defined in a buildings/*.yml file: a fixed footprint, a legend of blocks and layers of
 * character grids. See docs/BUILDING_FORMAT.md. Parsing collects every problem so a file's author
 * sees them all at once.
 */
public record BuildingDef(String id, String name, PoiKind kind, List<String> signPatterns, int w, int d,
                          Map<Style, Double> weights, Zone zone, int max, Roof roof, Map<Character, Entry> legend,
                          List<Layer> layers, int signCol, int signY) {

    public enum Zone { ANY, CORE, MID, EDGE;
        public boolean matches(double distFrac) {
            return switch (this) {
                case ANY -> true;
                case CORE -> distFrac < 0.4;
                case MID -> distFrac >= 0.4 && distFrac < 0.8;
                case EDGE -> distFrac >= 0.8;
            };
        }
    }

    /** @param type none, gable or hip; @param top roof start height (-1 = top wall layer) */
    public record Roof(String type, int top, boolean steep, boolean ridgeAlongU, boolean ridgeSet) {}

    /**
     * One legend entry. {@code block} is a block id with optional [properties], or $palette_token.
     * {@code facing} is front/back/left/right (relative to the street). The rest are extras.
     */
    public record Entry(String block, String facing, AnchorRole anchorRole, String anchorHint, String npc,
                        LootTables loot, EntityType spawn) {}

    /** Rows listed back wall first, front (street side) last; characters left to right as seen from the street. */
    public record Layer(int y0, int y1, String[] rows) {}

    public double weight(Style s) {
        return weights.getOrDefault(s, 0.0);
    }

    public int height() {
        int top = 0;
        for (Layer l : layers) top = Math.max(top, l.y1());
        return top;
    }

    /** Blocks above the top wall layer that the roof needs. */
    public int roofRise() {
        if (roof.type().equals("none")) return 0;
        int span = roof.type().equals("hip") ? Math.min(w, d) : (ridgeAlongU() ? d : w);
        return roof.steep() ? 2 * ((span + 1) / 2) + 2 : span / 2 + 2;
    }

    public boolean ridgeAlongU() {
        return roof.ridgeSet() ? roof.ridgeAlongU() : w >= d;
    }

    static final java.util.regex.Pattern ID = java.util.regex.Pattern.compile("[a-z][a-z0-9_]*");

    /** Thrown with every problem found. */
    public static final class BadBuilding extends Exception {
        public final List<String> problems;

        BadBuilding(List<String> problems) {
            super(String.join("; ", problems));
            this.problems = problems;
        }
    }

    public static BuildingDef parse(String fileName, ConfigurationSection c) throws BadBuilding {
        List<String> bad = new ArrayList<>();
        String id = c.getString("id", "");
        if (!ID.matcher(id).matches()) bad.add("id must be lower case letters, digits and _ (got '" + id + "')");
        String name = c.getString("name", id);
        PoiKind kind = null;
        try {
            kind = PoiKind.valueOf(c.getString("kind", "").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            bad.add("kind '" + c.getString("kind") + "' isn't a building kind (see the list in docs/BUILDING_FORMAT.md)");
        }
        List<String> sign = c.getStringList("sign");
        if (c.isString("sign")) sign = List.of(c.getString("sign"));

        int w = c.getInt("size.w", 0), d = c.getInt("size.d", 0);
        if (w < 4 || w > 25 || d < 4 || d > 25) bad.add("size.w and size.d must each be 4 to 25 (got " + w + " x " + d + ")");

        Map<Style, Double> weights = new EnumMap<>(Style.class);
        ConfigurationSection ap = c.getConfigurationSection("appears");
        if (ap == null) bad.add("appears: is missing (chance per lot for village, town, city)");
        else for (Style s : Style.values()) {
            double v = ap.getDouble(s.name().toLowerCase(Locale.ROOT), 0);
            if (v < 0 || v > 0.5) bad.add("appears." + s.name().toLowerCase(Locale.ROOT) + " must be 0 to 0.5");
            weights.put(s, v);
        }
        Zone zone = Zone.ANY;
        try {
            zone = Zone.valueOf(c.getString("zone", "any").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            bad.add("zone must be any, core, mid or edge");
        }
        int max = c.getInt("max", 2);

        String rt = c.getString("roof.type", "none").toLowerCase(Locale.ROOT);
        if (!List.of("none", "gable", "hip").contains(rt)) bad.add("roof.type must be none, gable or hip");
        String ridge = c.getString("roof.ridge", "").toLowerCase(Locale.ROOT);
        if (!ridge.isEmpty() && !ridge.equals("width") && !ridge.equals("depth")) bad.add("roof.ridge must be width or depth");
        Roof roof = new Roof(rt, c.getInt("roof.top", -1), c.getBoolean("roof.steep", false), ridge.equals("width"),
                !ridge.isEmpty());

        Map<Character, Entry> legend = new LinkedHashMap<>();
        ConfigurationSection lg = c.getConfigurationSection("legend");
        if (lg == null) bad.add("legend: is missing");
        else for (String key : lg.getKeys(false)) {
            if (key.length() != 1) {
                bad.add("legend key '" + key + "' must be one character (put quotes around it: \"" + key + "\"; "
                        + "unquoted y, n, yes, no, on, off, true, false turn into words)");
                continue;
            }
            legend.put(key.charAt(0), entry(key, lg, bad));
        }

        List<Layer> layers = new ArrayList<>();
        List<Map<?, ?>> raw = c.getMapList("layers");
        if (raw.isEmpty()) bad.add("layers: is missing");
        for (int i = 0; i < raw.size(); i++) {
            Map<?, ?> m = raw.get(i);
            String where = "layer " + (i + 1);
            int y0, y1;
            Object y = m.get("y");
            if (y instanceof Number n) y0 = y1 = n.intValue();
            else if (y instanceof List<?> l && l.size() == 2 && l.get(0) instanceof Number a && l.get(1) instanceof Number b) {
                y0 = a.intValue();
                y1 = b.intValue();
            } else {
                bad.add(where + ": y must be a number (2) or a range ([1, 3])");
                continue;
            }
            if (y0 < 0 || y1 < y0 || y1 > 40) bad.add(where + ": y out of range (0 is the floor)");
            Object rowsObj = m.get("rows");
            if (!(rowsObj instanceof List<?> rl) || rl.size() != d) {
                bad.add(where + " (y " + y + "): rows must be a list of exactly " + d + " strings (size.d)");
                continue;
            }
            String[] rows = new String[rl.size()];
            boolean ok = true;
            for (int r = 0; r < rl.size(); r++) {
                String row = String.valueOf(rl.get(r));
                if (row.length() != w) {
                    bad.add(where + " (y " + y + "): row " + (r + 1) + " is " + row.length() + " characters, must be " + w + " (size.w)");
                    ok = false;
                    continue;
                }
                for (char ch : row.toCharArray()) {
                    if (ch != ' ' && ch != '.' && !legend.containsKey(ch)) {
                        bad.add(where + " (y " + y + "): character '" + ch + "' isn't in the legend");
                        ok = false;
                        break;
                    }
                }
                rows[r] = row;
            }
            if (ok) layers.add(new Layer(y0, y1, rows));
        }
        int signCol = c.getInt("sign_at.col", -1), signY = c.getInt("sign_at.y", 3);
        if (!bad.isEmpty()) throw new BadBuilding(bad);
        return new BuildingDef(id, name, kind, List.copyOf(sign), w, d, weights, zone, Math.max(1, max), roof,
                legend, layers, signCol, signY);
    }

    private static Entry entry(String key, ConfigurationSection lg, List<String> bad) {
        String block, facing = "", anchor = "", npc = "", loot = "", spawn = "";
        if (lg.isString(key)) {
            block = lg.getString(key);
        } else if (lg.isConfigurationSection(key)) {
            ConfigurationSection e = lg.getConfigurationSection(key);
            block = e.getString("block", "air");
            facing = e.getString("facing", "");
            anchor = e.getString("anchor", "");
            npc = e.getString("npc", "");
            loot = e.getString("loot", "");
            spawn = e.getString("spawn", "");
        } else {
            bad.add("legend '" + key + "': must be a block name or a map with block:");
            return new Entry("air", "", null, "", "", null, null);
        }
        block = block.trim();
        if (block.startsWith("$")) {
            String tok = block.substring(1, block.contains("[") ? block.indexOf('[') : block.length());
            if (!CustomBuilder.TOKENS.contains(tok)) bad.add("legend '" + key + "': unknown palette word $" + tok
                    + " (allowed: " + CustomBuilder.TOKENS + ")");
        } else {
            String mat = block.contains("[") ? block.substring(0, block.indexOf('[')) : block;
            if (Material.matchMaterial(mat.trim()) == null) bad.add("legend '" + key + "': unknown block '" + mat + "'");
        }
        if (!facing.isEmpty() && !List.of("front", "back", "left", "right").contains(facing)) {
            bad.add("legend '" + key + "': facing must be front, back, left or right");
        }
        AnchorRole role = null;
        String hint = "";
        if (!anchor.isEmpty()) {
            String[] parts = anchor.split(":", 2);
            try {
                role = AnchorRole.valueOf(parts[0].trim().toUpperCase(Locale.ROOT));
                hint = parts.length > 1 ? parts[1].trim() : "";
            } catch (IllegalArgumentException ex) {
                bad.add("legend '" + key + "': anchor role '" + parts[0] + "' unknown (e.g. NPC, INTERIOR, QUEST_GIVER)");
            }
        }
        LootTables lt = null;
        if (!loot.isEmpty()) {
            try {
                lt = LootTables.valueOf(loot.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                bad.add("legend '" + key + "': unknown loot table '" + loot + "' (e.g. VILLAGE_TOOLSMITH)");
            }
        }
        EntityType et = null;
        if (!spawn.isEmpty()) {
            try {
                et = EntityType.valueOf(spawn.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                bad.add("legend '" + key + "': unknown mob '" + spawn + "'");
            }
        }
        return new Entry(block, facing, role, hint, npc, lt, et);
    }
}
