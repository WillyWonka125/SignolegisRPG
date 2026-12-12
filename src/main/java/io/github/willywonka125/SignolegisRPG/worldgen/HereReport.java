package io.github.willywonka125.SignolegisRPG.worldgen;

import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.worldgen.api.AnchorInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.AnchorRole;
import io.github.willywonka125.SignolegisRPG.worldgen.api.CountrysideInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.DungeonInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.PoiInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.PoiKind;
import io.github.willywonka125.SignolegisRPG.worldgen.api.RoadInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.SettlementInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.SettlementsAPI;
import io.github.willywonka125.SignolegisRPG.worldgen.api.VolcanoInfo;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;

/**
 * {@code /swg here}: every generated feature the player is in or near. Settlements, the building
 * they stand in, countryside sites, dungeons, volcanoes, roads, nearby buildings, quest anchors
 * and loot chests.
 */
final class HereReport {

    /** How far away a feature still counts as "near". */
    static final int NEAR = 96;
    /** Radius for the nearby-buildings list and the anchor and chest counts. */
    private static final int CLOSE = 32;
    private static final int MAX_LISTED = 5;

    private final WorldGen plugin;
    private final SettlementsAPI api;
    private final CommandSender sender;
    private final World world;
    private final int x, y, z;
    private final List<String> lines = new ArrayList<>();
    private final Map<Long, String> settlementNames = new java.util.HashMap<>();

    HereReport(WorldGen plugin, CommandSender sender, Location at) {
        this.plugin = plugin;
        this.api = plugin.publicApi();
        this.sender = sender;
        this.world = at.getWorld();
        this.x = at.getBlockX();
        this.y = at.getBlockY();
        this.z = at.getBlockZ();
    }

    void send() {
        lines.add(ChatColor.GOLD + "--- Here: " + x + " " + y + " " + z + " ---");
        int found = lines.size();
        List<PoiInfo> pois = api.poisNear(world, x, y, z, NEAR);
        settlement();
        building(pois);
        countryside();
        dungeons();
        volcanoes();
        worldTrees();
        roads();
        if (lines.size() == found) lines.add(ChatColor.YELLOW + "Nothing generated within " + NEAR + " blocks: open countryside.");
        nearbyBuildings(pois);
        anchorsAndChests();
        lines.add(ChatColor.DARK_GRAY + "Surveys queued: " + plugin.surveys().queuedSurveys()
                + ", deferred chunk builds queued: " + plugin.surveys().queuedBuilds()
                + ", pending chunks: " + plugin.store(world).pendingCount());
        Chat.block(sender, lines);
    }

    // ------------------------------------------------------------------ features

    private void settlement() {
        Optional<SettlementInfo> at = api.settlementAt(world, x, z);
        if (at.isPresent()) {
            SettlementInfo s = at.get();
            lines.add(ChatColor.GREEN + "In " + s.name() + ChatColor.GRAY + " - " + article(s.type())
                    + (s.ruined() ? " (ruined)" : "") + ", radius " + s.radiusChunks() + " chunks, centre "
                    + s.centerX() + " " + s.centerZ() + " (" + dist(s.centerX(), s.centerZ()) + ")" + state(s));
            return;
        }
        // Not inside one: the nearest settlement whose outline is within NEAR blocks.
        SettlementInfo best = null;
        int bestEdge = Integer.MAX_VALUE;
        for (SettlementInfo s : api.settlementsNear(world, x, z, NEAR + 16 * 16)) {
            int edge = edgeDistance(s.minX(), s.minZ(), s.maxX(), s.maxZ());
            if (edge <= NEAR && edge < bestEdge) {
                best = s;
                bestEdge = edge;
            }
        }
        if (best != null) {
            lines.add(ChatColor.GREEN + "Near " + best.name() + ChatColor.GRAY + " - " + article(best.type())
                    + ", edge " + bestEdge + " blocks " + direction(nearestX(best.minX(), best.maxX()), nearestZ(best.minZ(), best.maxZ()))
                    + state(best));
        }
    }

    /** The building, plaza or site structure the player is standing in. */
    private void building(List<PoiInfo> pois) {
        pois.stream()
                .filter(p -> p.contains(x, y, z) || p.contains(x, y - 1, z))
                .min(Comparator.comparingLong(HereReport::volume))
                .ifPresent(p -> lines.add(ChatColor.AQUA + "Inside " + poiName(p) + ChatColor.GRAY + owner(p)
                        + ", entrance " + p.entrance().x() + " " + p.entrance().y() + " " + p.entrance().z()));
    }

    private void countryside() {
        List<CountrysideInfo> near = api.countrysideNear(world, x, z, NEAR);
        for (int i = 0; i < Math.min(MAX_LISTED, near.size()); i++) {
            CountrysideInfo c = near.get(i);
            List<PoiInfo> parts = api.poisOfSite(world, c.id());
            String state;
            if (!parts.isEmpty()) state = "";
            else if (api.siteState(world, c.id()) == io.github.willywonka125.SignolegisRPG.worldgen.api.SiteState.FAILED) state = " [not built: ground unsuitable]";
            // Chunks generated before v0.10.0 didn't record failures.
            else if (world.isChunkGenerated(c.centerX() >> 4, c.centerZ() >> 4)) state = " [not built: ground unsuitable]";
            else state = " [not generated yet]";
            boolean at = parts.stream().anyMatch(p -> p.contains(x, y, z) || p.contains(x, y - 1, z))
                    || Math.hypot(c.centerX() - x, c.centerZ() - z) <= 16;
            lines.add(ChatColor.GREEN + (at ? "At " : "Near ") + c.name() + ChatColor.GRAY + " - " + pretty(c.type())
                    + (at ? "" : ", " + dist(c.centerX(), c.centerZ())) + state);
        }
    }

    private void dungeons() {
        Optional<DungeonInfo> in = api.dungeonAt(world, x, y, z);
        if (in.isPresent()) {
            DungeonInfo d = in.get();
            String room = d.rooms().stream()
                    .filter(r -> x >= r.min().x() && x <= r.max().x() && y >= r.min().y() && y <= r.max().y()
                            && z >= r.min().z() && z <= r.max().z())
                    .map(r -> pretty(r.type())).findFirst().orElse("a corridor");
            lines.add(ChatColor.DARK_RED + "In dungeon " + d.name() + ChatColor.GRAY + " - " + pretty(d.theme()) + ", tier "
                    + d.tier() + ", in " + room + "; boss room " + d.bossSpawn().x() + " " + d.bossSpawn().y() + " "
                    + d.bossSpawn().z() + ", " + d.rooms().size() + " rooms");
            return;
        }
        for (DungeonInfo d : api.dungeonsNear(world, x, z, NEAR + 64)) {
            int edge = edgeDistance(d.min().x(), d.min().z(), d.max().x(), d.max().z());
            if (edge > NEAR) continue;
            String where = edge == 0
                    ? (y > d.max().y() ? "right below you (" + (y - d.max().y()) + " blocks down)" : "right above you")
                    : edge + " blocks " + direction(nearestX(d.min().x(), d.max().x()), nearestZ(d.min().z(), d.max().z()));
            lines.add(ChatColor.DARK_RED + "Near dungeon " + d.name() + ChatColor.GRAY + " - tier " + d.tier() + ", " + where
                    + (d.surfaceEntrancePlanned() ? ", has a surface entrance" : ", no surface entrance"));
            return;
        }
    }

    private void volcanoes() {
        Optional<VolcanoInfo> on = api.volcanoAt(world, x, z);
        if (on.isPresent()) {
            VolcanoInfo v = on.get();
            int d = (int) v.distance(x + 0.5, z + 0.5);
            String part = d <= v.radius() / 5 ? "at the summit" : v.onCone(x + 0.5, z + 0.5) ? "on the cone" : "in the ash fields";
            lines.add(ChatColor.GOLD + "On " + v.name() + ChatColor.GRAY + " - volcano tier " + v.tier() + ", " + part + ", "
                    + d + " blocks from the crater; " + v.tubeEntrances().size() + " lava tube entrances, shrine at "
                    + v.shrine().x() + " " + v.shrine().y() + " " + v.shrine().z());
            return;
        }
        for (VolcanoInfo v : api.volcanoesNear(world, x, z, 2000)) {
            int edge = (int) v.distance(x + 0.5, z + 0.5) - v.radius();
            if (edge > NEAR * 2) continue;
            lines.add(ChatColor.GOLD + "Near " + v.name() + ChatColor.GRAY + " - volcano, cone foot " + Math.max(0, edge)
                    + " blocks " + direction(v.center().x(), v.center().z()));
            return;
        }
    }

    private void worldTrees() {
        var planner = plugin.planner(world.getSeed()).worldTrees();
        var at = planner.at(x, z);
        if (at != null) {
            double d = at.distance(x + 0.5, z + 0.5);
            String where = d <= at.hollowRadius(y) ? "inside the trunk" : d <= at.radius() + 5 ? "at the trunk"
                    : "under the canopy, trunk " + dist(at.x(), at.z());
            lines.add(ChatColor.DARK_GREEN + "At " + capital(at.name()) + ChatColor.GRAY + " - world tree, " + where
                    + ", top at Y " + at.topY());
            return;
        }
        for (var t : planner.within(x, z, 1000)) {
            int edge = (int) t.distance(x + 0.5, z + 0.5) - t.zone();
            if (edge > NEAR * 2) continue;
            lines.add(ChatColor.DARK_GREEN + "Near " + capital(t.name()) + ChatColor.GRAY + " - world tree, canopy edge "
                    + Math.max(0, edge) + " blocks " + direction(t.x(), t.z()));
            return;
        }
    }

    private static String capital(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private void roads() {
        RoadInfo best = null;
        double bestD = Double.MAX_VALUE;
        for (RoadInfo r : api.roadsNear(world, x, z, CLOSE)) {
            double d = distanceToRoad(r);
            if (d < bestD) {
                bestD = d;
                best = r;
            }
        }
        if (best == null || bestD > CLOSE) return;
        String between = settlementName(best.fromSettlementId()) + " - " + settlementName(best.toSettlementId());
        lines.add(ChatColor.GREEN + (bestD <= 2.5 ? "On the road " : "Near the road ") + ChatColor.GRAY + between
                + (bestD <= 2.5 ? "" : ", " + (int) bestD + " blocks away") + ", " + (int) best.length() + " blocks long");
    }

    private void nearbyBuildings(List<PoiInfo> pois) {
        List<PoiInfo> close = pois.stream()
                .filter(p -> !p.contains(x, y, z) && !p.contains(x, y - 1, z))
                .filter(p -> p.entrance().distanceSquared(x, y, z) <= CLOSE * CLOSE)
                .sorted(Comparator.comparingDouble(p -> p.entrance().distanceSquared(x, y, z)))
                .toList();
        if (close.isEmpty()) return;
        String list = close.stream().limit(MAX_LISTED)
                .map(p -> poiName(p) + " " + dist(p.entrance().x(), p.entrance().z()))
                .collect(Collectors.joining(", "));
        lines.add(ChatColor.GRAY + "Within " + CLOSE + " blocks (" + close.size() + "): " + list
                + (close.size() > MAX_LISTED ? ", ..." : ""));
    }

    private void anchorsAndChests() {
        List<AnchorInfo> anchors = api.anchorsNear(world, x, y, z, CLOSE / 2, null);
        int chests = api.lootChestsNear(world, x, y, z, CLOSE / 2).size();
        if (anchors.isEmpty() && chests == 0) return;
        Map<AnchorRole, Integer> byRole = new EnumMap<>(AnchorRole.class);
        for (AnchorInfo a : anchors) byRole.merge(a.role(), 1, Integer::sum);
        String roles = byRole.entrySet().stream()
                .map(e -> e.getValue() + " " + pretty(e.getKey().name()))
                .collect(Collectors.joining(", "));
        lines.add(ChatColor.GRAY + "Within " + CLOSE / 2 + " blocks: " + chests + " loot chest" + (chests == 1 ? "" : "s")
                + (roles.isEmpty() ? "" : "; quest anchors: " + roles));
    }

    // ------------------------------------------------------------------ helpers

    private String state(SettlementInfo s) {
        return switch (s.state()) {
            case PLANNED -> ChatColor.DARK_GRAY + " [not surveyed yet]";
            case CANCELLED -> ChatColor.DARK_GRAY + " [skipped: mostly water or too hilly]";
            case SURVEYED -> s.baseY().isPresent() ? ChatColor.DARK_GRAY + " [base Y " + s.baseY().getAsInt() + "]" : "";
        };
    }

    private String owner(PoiInfo p) {
        if (p.settlementId() != 0) return " in " + settlementName(p.settlementId());
        if (p.siteId() != 0) return "";
        if (p.dungeonId() != 0) return " (dungeon entrance)";
        return "";
    }

    private String settlementName(long id) {
        return settlementNames.computeIfAbsent(id, k -> api.settlement(world, k).map(SettlementInfo::name).orElse("?"));
    }

    private static String poiName(PoiInfo p) {
        String kind = pretty(p.kind().name());
        if (p.name() == null || p.name().isBlank() || p.name().equalsIgnoreCase(kind)) return kind;
        return p.name() + (p.kind() == PoiKind.HOUSE ? "" : " (" + kind + ")");
    }

    private static long volume(PoiInfo p) {
        return (long) (p.max().x() - p.min().x() + 1) * (p.max().y() - p.min().y() + 1) * (p.max().z() - p.min().z() + 1);
    }

    private double distanceToRoad(RoadInfo r) {
        double best = Double.MAX_VALUE, px = x + 0.5, pz = z + 0.5;
        List<RoadInfo.Point> pts = r.points();
        for (int i = 0; i + 1 < pts.size(); i++) {
            RoadInfo.Point a = pts.get(i), b = pts.get(i + 1);
            double dx = b.x() - a.x(), dz = b.z() - a.z(), len2 = dx * dx + dz * dz;
            double t = len2 == 0 ? 0 : Math.max(0, Math.min(1, ((px - a.x()) * dx + (pz - a.z()) * dz) / len2));
            best = Math.min(best, Math.hypot(a.x() + t * dx - px, a.z() + t * dz - pz));
        }
        return best;
    }

    /** Horizontal distance from the player to a box, 0 when inside it. */
    private int edgeDistance(int minX, int minZ, int maxX, int maxZ) {
        int dx = Math.max(0, Math.max(minX - x, x - maxX));
        int dz = Math.max(0, Math.max(minZ - z, z - maxZ));
        return (int) Math.round(Math.hypot(dx, dz));
    }

    private int nearestX(int min, int max) {
        return Math.max(min, Math.min(max, x));
    }

    private int nearestZ(int min, int max) {
        return Math.max(min, Math.min(max, z));
    }

    /** "42 blocks NE" (or "here"). */
    private String dist(int tx, int tz) {
        int d = (int) Math.round(Math.hypot(tx - x, tz - z));
        return d <= 1 ? "here" : d + " blocks " + direction(tx, tz);
    }

    /** Compass direction from the player to a point. North is -Z. */
    private String direction(int tx, int tz) {
        double dx = tx - x, dz = tz - z;
        if (dx == 0 && dz == 0) return "";
        String[] names = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
        double angle = Math.toDegrees(Math.atan2(-dx, dz)); // 0 = south, 90 = west
        return names[Math.floorMod(Math.round(angle / 45), 8)];
    }

    private static String pretty(String id) {
        return id.toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    private static String article(String noun) {
        return ("aeiou".indexOf(Character.toLowerCase(noun.charAt(0))) >= 0 ? "an " : "a ") + pretty(noun);
    }
}
