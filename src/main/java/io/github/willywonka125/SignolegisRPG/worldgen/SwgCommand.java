package io.github.willywonka125.SignolegisRPG.worldgen;

import io.github.willywonka125.SignolegisRPG.worldgen.api.PoiInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.PoiKind;
import io.github.willywonka125.SignolegisRPG.worldgen.config.GenConfig;
import io.github.willywonka125.SignolegisRPG.worldgen.config.SettlementType;
import io.github.willywonka125.SignolegisRPG.worldgen.gen.SettlementChunkGenerator;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.CountrysidePlanner;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Settlement;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.SettlementPlanner;
import io.github.willywonka125.SignolegisRPG.worldgen.survey.HeightStore;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

/** /swg reload | locate [type] | tp [type] | here */
final class SwgCommand implements TabExecutor {
    private final WorldGen plugin;

    SwgCommand(WorldGen plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("city")) args = new String[]{"tp", "city"};
        String sub = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("city")) {
            sub = "tp";
            args = new String[]{"tp", "city"};
        }
        switch (sub) {
            case "find" -> {
                if (args.length < 2) {
                    sender.sendMessage(ChatColor.RED + "Usage: /swg find <type>. Types: " + String.join(", ", allFindTypes()));
                    return true;
                }
                String type = args[1].toLowerCase(Locale.ROOT);
                if (type.equals("dungeon")) return onCommand(sender, command, label, new String[]{"dungeon"});
                if (type.equals("volcano")) return onCommand(sender, command, label, new String[]{"volcano"});
                if (type.equals("world_tree")) {
                    if (!(sender instanceof Player player) || !plugin.isManaged(player.getWorld())) {
                        sender.sendMessage(ChatColor.RED + "Run this in-game, in a world made with the SignolegisRPG generator.");
                    } else {
                        findWorldTree(player);
                    }
                    return true;
                }
                if (plugin.genConfig().types.stream().anyMatch(t -> t.name().equalsIgnoreCase(type))) {
                    return onCommand(sender, command, label, new String[]{"tp", type});
                }
                if (!GenConfig.COUNTRYSIDE_TYPES.contains(type)) {
                    sender.sendMessage(ChatColor.RED + "Unknown type '" + type + "'. Types: " + String.join(", ", allFindTypes()));
                    return true;
                }
                if (!(sender instanceof Player player) || !plugin.isManaged(player.getWorld())) {
                    sender.sendMessage(ChatColor.RED + "Run this in-game, in a world made with the SignolegisRPG generator.");
                    return true;
                }
                findCountryside(player, type);
                return true;
            }
            case "benchmark" -> {
                World w = sender instanceof Player pl ? pl.getWorld() : plugin.getServer().getWorlds().get(0);
                int radius = 16;
                try {
                    if (args.length > 1) radius = Math.max(2, Math.min(64, Integer.parseInt(args[1])));
                } catch (NumberFormatException ignored) {
                    // keep default
                }
                new Benchmark(plugin, w, radius, sender, false).begin();
                return true;
            }
            case "randomtp" -> {
                randomTeleport(sender, args);
                return true;
            }
            case "mapexport" -> {
                List<World> worlds = new ArrayList<>();
                for (World w : plugin.getServer().getWorlds()) if (plugin.isManaged(w)) worlds.add(w);
                if (worlds.isEmpty()) {
                    sender.sendMessage(ChatColor.RED + "No worlds use this generator.");
                    return true;
                }
                for (World w : worlds) {
                    plugin.markers().exportAsync(w, r -> sender.sendMessage(r == null
                            ? ChatColor.RED + "Map export failed for " + w.getName() + " (see console)."
                            : ChatColor.GREEN + "Map markers for " + w.getName() + ": " + r.settlements() + " settlements, "
                            + r.sites() + " countryside sites, " + r.pois() + " generated POIs over " + r.regions()
                            + " region files" + ChatColor.GRAY + " -> " + r.file().getPath()));
                }
                sender.sendMessage(ChatColor.GRAY + "Exporting map markers (open the world in MC Map Viewer to see them)...");
                return true;
            }
            case "reload" -> {
                plugin.reloadGenConfig();
                sender.sendMessage(ChatColor.GREEN + "worldgen.yml reloaded. Changes apply to newly generated chunks only.");
                return true;
            }
            case "dungeon" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage("Run this in-game.");
                    return true;
                }
                World world = player.getWorld();
                if (!plugin.isManaged(world)) {
                    sender.sendMessage(ChatColor.RED + "This world doesn't use the SignolegisRPG world generator.");
                    return true;
                }
                Location loc = player.getLocation();
                var d = plugin.publicApi().nearestDungeon(world, loc.getBlockX(), loc.getBlockZ(), x -> true);
                if (d.isEmpty()) {
                    sender.sendMessage(ChatColor.YELLOW + "No dungeon found nearby.");
                    return true;
                }
                var di = d.get();
                Location target = di.entranceRoom().toLocation(world);
                target.setYaw(loc.getYaw());
                player.teleport(target);
                sender.sendMessage(ChatColor.GREEN + "Teleported into " + di.name() + ChatColor.GRAY + " (tier " + di.tier()
                        + ", " + di.rooms().size() + " rooms, boss room at " + di.bossSpawn().x() + " " + di.bossSpawn().y()
                        + " " + di.bossSpawn().z() + ")");
                return true;
            }
            case "volcano" -> {
                if (!(sender instanceof Player player) || !plugin.isManaged(player.getWorld())) {
                    sender.sendMessage(ChatColor.RED + "Run this in-game, in a world made with the SignolegisRPG generator.");
                    return true;
                }
                World world = player.getWorld();
                Location loc = player.getLocation();
                var v = plugin.publicApi().nearestVolcano(world, loc.getBlockX(), loc.getBlockZ(), 100000, x -> true);
                if (v.isEmpty()) {
                    sender.sendMessage(ChatColor.YELLOW + (plugin.genConfig().volcanoesEnabled
                            ? "No volcano found within 100000 blocks." : "Volcanoes are disabled in worldgen.yml."));
                    return true;
                }
                var vi = v.get();
                boolean below = args.length > 1 && args[1].equalsIgnoreCase("chamber");
                Location target = (below ? vi.bossSpawn() : vi.shrine()).toLocation(world);
                target.setYaw(loc.getYaw());
                player.teleport(target);
                int dist = (int) vi.distance(loc.getX(), loc.getZ());
                sender.sendMessage(ChatColor.GOLD + "Teleported to " + vi.name() + (below ? " (magma chamber)" : " (rim shrine)")
                        + ChatColor.GRAY + " - tier " + vi.tier() + ", " + vi.tubeEntrances().size() + " lava tubes, "
                        + dist + " blocks from where you were. Use /swg volcano chamber to go below.");
                return true;
            }
            case "here" -> {
                here(sender, args);
                return true;
            }
            case "locate", "tp" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage("Run this in-game.");
                    return true;
                }
                World world = player.getWorld();
                if (!SettlementChunkGenerator.isOurs(world)) {
                    sender.sendMessage(ChatColor.RED + "This world doesn't use the SignolegisRPG world generator.");
                    return true;
                }
                SettlementPlanner planner = plugin.planner(world.getSeed());
                Location loc = player.getLocation();
                String type = args.length > 1 ? args[1] : null;
                if (type != null && plugin.genConfig().types.stream().noneMatch(t -> t.name().equalsIgnoreCase(type))) {
                    sender.sendMessage(ChatColor.RED + "Unknown type '" + type + "'. Types: " + typeNames());
                    return true;
                }
                HeightStore store = plugin.store(world);
                boolean flatten = plugin.genConfig().flatten;
                // Skip settlements already known to be cancelled (site mostly water / too hilly).
                java.util.Set<Long> skipped = new java.util.HashSet<>();
                java.util.function.Predicate<Settlement> ok = c -> !skipped.contains(c.id())
                        && (!flatten || store.height(c.id()) != HeightStore.CANCELLED);
                Settlement s = planner.nearest(loc.getBlockX(), loc.getBlockZ(), type, 64, ok);
                if (sub.equals("tp") && flatten) {
                    // Survey candidates until one turns out buildable.
                    for (int attempt = 0; s != null && attempt < 8; attempt++) {
                        if (plugin.surveys().surveyNow(world, s) != HeightStore.CANCELLED) break;
                        skipped.add(s.id());
                        s = planner.nearest(loc.getBlockX(), loc.getBlockZ(), type, 64, ok);
                    }
                    if (s != null && store.height(s.id()) == HeightStore.CANCELLED) s = null;
                }
                if (s == null) {
                    sender.sendMessage(ChatColor.YELLOW + "No " + (type == null ? "settlement" : type) + " found nearby.");
                    return true;
                }
                if (sub.equals("tp")) {
                    teleportTo(player, s);
                    sender.sendMessage(ChatColor.GREEN + "Teleported to " + describe(s, null));
                } else {
                    sender.sendMessage(ChatColor.GREEN + "Nearest: " + describe(s, loc) + status(world, s));
                }
                return true;
            }
            default -> {
                sender.sendMessage(ChatColor.GOLD + "/swg reload" + ChatColor.GRAY + " - reload worldgen.yml");
                sender.sendMessage(ChatColor.GOLD + "/swg locate [type]" + ChatColor.GRAY + " - nearest settlement");
                sender.sendMessage(ChatColor.GOLD + "/swg tp [type]" + ChatColor.GRAY + " - teleport to nearest settlement");
                sender.sendMessage(ChatColor.GOLD + "/swg city" + ChatColor.GRAY + " (or /city) - teleport to the nearest city");
                sender.sendMessage(ChatColor.GOLD + "/swg dungeon" + ChatColor.GRAY + " - teleport into the nearest dungeon");
                sender.sendMessage(ChatColor.GOLD + "/swg volcano [chamber]" + ChatColor.GRAY
                        + " - teleport to the nearest volcano's rim shrine (or into its magma chamber)");
                sender.sendMessage(ChatColor.GOLD + "/swg find <type>" + ChatColor.GRAY + " - teleport to the nearest of any type: "
                        + String.join(", ", allFindTypes()));
                sender.sendMessage(ChatColor.GOLD + "/swg randomtp <settlement type|any> <distance> [tolerance]" + ChatColor.GRAY
                        + " - random settlement about that far from 0,0");
                sender.sendMessage(ChatColor.GOLD + "/swg here [x y z [world]]" + ChatColor.GRAY + " - everything generated you're in or near");
                sender.sendMessage(ChatColor.GOLD + "/swg mapexport" + ChatColor.GRAY + " - write swg-markers.json for MC Map Viewer now");
                sender.sendMessage(ChatColor.GRAY + "Types: " + typeNames());
                return true;
            }
        }
    }

    /** /swg here, or /swg here <x> <y> <z> [world] (also from the console). */
    private void here(CommandSender sender, String[] args) {
        Location at;
        if (args.length >= 4) {
            World w = args.length >= 5 ? plugin.getServer().getWorld(args[4])
                    : sender instanceof Player p ? p.getWorld() : plugin.getServer().getWorlds().get(0);
            if (w == null) {
                sender.sendMessage(ChatColor.RED + "Unknown world '" + args[4] + "'.");
                return;
            }
            try {
                at = new Location(w, Integer.parseInt(args[1]), Integer.parseInt(args[2]), Integer.parseInt(args[3]));
            } catch (NumberFormatException e) {
                sender.sendMessage(ChatColor.RED + "Usage: /swg here [<x> <y> <z> [world]]");
                return;
            }
        } else if (sender instanceof Player p) {
            at = p.getLocation();
        } else {
            sender.sendMessage(ChatColor.RED + "From the console, use: /swg here <x> <y> <z> [world]");
            return;
        }
        if (!SettlementChunkGenerator.isOurs(at.getWorld())) {
            sender.sendMessage(ChatColor.RED + "This world doesn't use the SignolegisRPG world generator.");
            return;
        }
        new HereReport(plugin, sender, at).send();
    }

    private void teleportTo(Player player, Settlement s) {
        World world = player.getWorld();
        Location loc = player.getLocation();
        int x = s.centerBlockX(), z = s.centerBlockZ();
        // Loads/generates the plaza chunk, then stand on top.
        int y = world.getHighestBlockYAt(x, z) + 1;
        player.teleport(new Location(world, x + 0.5, y, z + 0.5, loc.getYaw(), loc.getPitch()));
    }

    private List<String> allFindTypes() {
        List<String> out = new ArrayList<>(GenConfig.COUNTRYSIDE_TYPES);
        out.add("dungeon");
        out.add("volcano");
        out.add("world_tree");
        for (SettlementType t : plugin.genConfig().types) out.add(t.name());
        return out;
    }

    /** Teleport to the doorway of the nearest world tree. */
    private void findWorldTree(Player player) {
        World world = player.getWorld();
        Location loc = player.getLocation();
        if (!plugin.genConfig().worldTreesEnabled) {
            player.sendMessage(ChatColor.YELLOW + "World trees are disabled in worldgen.yml.");
            return;
        }
        var t = plugin.planner(world.getSeed()).worldTrees().nearest(loc.getBlockX(), loc.getBlockZ(), 60000, x -> true);
        if (t == null) {
            player.sendMessage(ChatColor.YELLOW + "No world tree found within 60000 blocks.");
            return;
        }
        world.getChunkAt(t.x() >> 4, t.z() >> 4); // generates the trunk (and records its point of interest)
        List<PoiInfo> pois = plugin.pois(world).forSite(t.id());
        Location target;
        if (!pois.isEmpty()) {
            target = pois.get(0).entrance().toLocation(world);
        } else {
            int ex = (int) Math.floor(t.x() + 0.5 + Math.cos(t.facing()) * (t.radius() + 8));
            int ez = (int) Math.floor(t.z() + 0.5 + Math.sin(t.facing()) * (t.radius() + 8));
            target = new Location(world, ex + 0.5, world.getHighestBlockYAt(ex, ez) + 1, ez + 0.5);
        }
        // Face the doorway.
        target.setYaw((float) Math.toDegrees(Math.atan2(-(t.x() + 0.5 - target.getX()), t.z() + 0.5 - target.getZ())));
        player.teleport(target);
        int dist = (int) Math.hypot(t.x() - loc.getX(), t.z() - loc.getZ());
        player.sendMessage(ChatColor.GREEN + "Teleported to " + t.name() + ChatColor.GRAY + " (world tree, "
                + (t.topY() - (int) target.getY()) + " blocks tall, " + dist + " blocks from where you were)");
    }

    /** Teleport to the nearest countryside site of a type, skipping sites that couldn't be built. */
    private void findCountryside(Player player, String type) {
        World world = player.getWorld();
        Location loc = player.getLocation();
        CountrysidePlanner cp = plugin.countryside(world.getSeed());
        java.util.Set<Long> failed = new java.util.HashSet<>();
        int maxBlocks = type.equals("wizard_tower") ? 60000 : 20000;
        for (int attempt = 0; attempt < 10; attempt++) {
            CountrysidePlanner.Site s = cp.nearest(loc.getBlockX(), loc.getBlockZ(), type, maxBlocks,
                    c -> !failed.contains(c.id()));
            if (s == null) break;
            world.getChunkAt(s.cx(), s.cz()); // generates and populates it if needed
            List<PoiInfo> pois = plugin.pois(world).forSite(s.id());
            if (pois.isEmpty()) { // ground unsuitable, or generated before this plugin version
                failed.add(s.id());
                continue;
            }
            PoiInfo main = pois.stream().filter(p -> p.kind() != PoiKind.FARM_FIELD).findFirst().orElse(pois.get(0));
            Location target = main.entrance().toLocation(world);
            target.setYaw(loc.getYaw());
            player.teleport(target);
            int dist = (int) Math.hypot(s.centerX() - loc.getX(), s.centerZ() - loc.getZ());
            player.sendMessage(ChatColor.GREEN + "Teleported to " + s.name() + ChatColor.GRAY + " (" + type + ", "
                    + dist + " blocks from where you were)");
            return;
        }
        player.sendMessage(ChatColor.YELLOW + "No " + type + " found within " + maxBlocks + " blocks.");
    }

    /** /swg randomtp <type|any> <distance> [tolerance] */
    private void randomTeleport(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player) || !plugin.isManaged(player.getWorld())) {
            sender.sendMessage(ChatColor.RED + "Run this in-game, in a world made with the SignolegisRPG generator.");
            return;
        }
        if (args.length < 3) {
            sender.sendMessage(ChatColor.RED + "Usage: /swg randomtp <" + typeNames().replace(", ", "|") + "|any> <distance> [tolerance]");
            return;
        }
        String type = args[1].toLowerCase(Locale.ROOT);
        if (!type.equals("any") && plugin.genConfig().types.stream().noneMatch(t -> t.name().equalsIgnoreCase(type))) {
            sender.sendMessage(ChatColor.RED + "Unknown settlement type '" + type + "'. Types: " + typeNames() + ", any");
            return;
        }
        int dist, tol;
        try {
            dist = Math.abs(Integer.parseInt(args[2]));
            tol = args.length > 3 ? Math.abs(Integer.parseInt(args[3])) : Math.max(300, dist / 10);
        } catch (NumberFormatException e) {
            sender.sendMessage(ChatColor.RED + "Distance and tolerance must be whole numbers of blocks.");
            return;
        }
        World world = player.getWorld();
        SettlementPlanner planner = plugin.planner(world.getSeed());
        HeightStore store = plugin.store(world);
        boolean flatten = plugin.genConfig().flatten;
        int R = plugin.genConfig().regionSize * 16;
        int outer = dist + tol, inner = Math.max(0, dist - tol);
        List<Settlement> cands = new ArrayList<>();
        for (int rx = Math.floorDiv(-outer, R) - 1; rx <= Math.floorDiv(outer, R) + 1; rx++) {
            for (int rz = Math.floorDiv(-outer, R) - 1; rz <= Math.floorDiv(outer, R) + 1; rz++) {
                double rc = Math.hypot(rx * R + R / 2.0, rz * R + R / 2.0);
                if (rc > outer + R || rc < inner - R) continue; // region can't hold a match
                Settlement s = planner.settlementInRegion(rx, rz);
                if (s == null || (!type.equals("any") && !s.type().name().equalsIgnoreCase(type))) continue;
                double d = Math.hypot(s.centerBlockX(), s.centerBlockZ());
                if (d < inner || d > outer) continue;
                if (flatten && store.height(s.id()) == HeightStore.CANCELLED) continue;
                cands.add(s);
            }
        }
        java.util.Collections.shuffle(cands, new java.util.Random());
        for (int i = 0; i < Math.min(8, cands.size()); i++) {
            Settlement s = cands.get(i);
            if (flatten && plugin.surveys().surveyNow(world, s) == HeightStore.CANCELLED) continue;
            teleportTo(player, s);
            int d = (int) Math.hypot(s.centerBlockX(), s.centerBlockZ());
            sender.sendMessage(ChatColor.GREEN + "Teleported to " + describe(s, null) + ChatColor.GRAY + " - " + d
                    + " blocks from 0,0 (" + cands.size() + " candidates between " + inner + " and " + outer + ")");
            return;
        }
        sender.sendMessage(ChatColor.YELLOW + "No " + (type.equals("any") ? "settlement" : type) + " found between "
                + inner + " and " + outer + " blocks from 0,0. Try a larger tolerance.");
    }

    private String describe(Settlement s, Location from) {
        String txt = io.github.willywonka125.SignolegisRPG.worldgen.plan.Names.settlement(s.id(), s.type().style(), s.type().ruined())
                + ", a " + s.type().name() + " (radius " + s.radius() + " chunks) centred at "
                + s.centerBlockX() + ", " + s.centerBlockZ();
        if (from != null) {
            int dist = (int) Math.hypot(s.centerBlockX() - from.getX(), s.centerBlockZ() - from.getZ());
            txt += " - " + dist + " blocks away";
        }
        return txt;
    }

    private String status(World world, Settlement s) {
        if (!plugin.genConfig().flatten) return "";
        int h = plugin.store(world).height(s.id());
        if (h == HeightStore.UNKNOWN) return ChatColor.GRAY + " [not surveyed yet]";
        if (h == HeightStore.CANCELLED) return ChatColor.GRAY + " [skipped: mostly water or too hilly]";
        return ChatColor.GRAY + " [base Y " + h + "]";
    }

    private String typeNames() {
        return String.join(", ", plugin.genConfig().types.stream().map(SettlementType::name).toList());
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            if (command.getName().equalsIgnoreCase("city")) return out;
            for (String s : List.of("reload", "locate", "tp", "city", "dungeon", "volcano", "find", "randomtp", "here", "mapexport")) {
                if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(s);
            }
        } else if (args.length == 2) {
            String a0 = args[0].toLowerCase(Locale.ROOT), pre = args[1].toLowerCase(Locale.ROOT);
            List<String> opts = new ArrayList<>();
            if (a0.equals("locate") || a0.equals("tp") || a0.equals("randomtp")) {
                for (SettlementType t : plugin.genConfig().types) opts.add(t.name());
                if (a0.equals("randomtp")) opts.add("any");
            } else if (a0.equals("find")) {
                opts.addAll(allFindTypes());
            } else if (a0.equals("volcano")) {
                opts.add("chamber");
            }
            for (String o : opts) if (o.startsWith(pre)) out.add(o);
        } else if (args.length == 3 && args[0].equalsIgnoreCase("randomtp")) {
            out.addAll(List.of("1000", "2500", "5000", "10000"));
        }
        return out;
    }
}
