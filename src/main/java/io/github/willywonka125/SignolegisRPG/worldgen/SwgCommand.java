package io.github.willywonka125.SignolegisRPG.worldgen;

import io.github.willywonka125.SignolegisRPG.util.Chat;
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
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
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
    /** Players with a teleport search in progress (waiting on chunks to generate). */
    private final Set<UUID> searching = new HashSet<>();

    SwgCommand(WorldGen plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------ non-blocking searches
    //
    // Teleport commands never generate chunks on the main thread: each chunk they need goes
    // through ChunkLoader, and the next step runs in its callback. Every search ends in exactly
    // one arrive() or fail(), or is dropped quietly if the player leaves the world meanwhile.

    /**
     * Run a search for a player, one at a time each. "Searching..." only shows if the search is
     * still going after its first step (nothing was loaded yet).
     */
    private void search(Player p, String what, Runnable flow) {
        if (!searching.add(p.getUniqueId())) {
            Chat.send(p, ChatColor.YELLOW + "Still searching from your last command. One moment.");
            return;
        }
        try {
            flow.run();
        } catch (RuntimeException e) {
            fail(p, ChatColor.RED + "Search failed. See the console.");
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "Search for " + what + " failed", e);
            return;
        }
        if (searching.contains(p.getUniqueId())) Chat.info(p, "Searching for " + what + "...");
    }

    /** Load a chunk off the main thread, then run {@code then} (if the player is still around). */
    private void loadThen(Player p, World w, int cx, int cz, Runnable then) {
        ChunkLoader.load(plugin.owner(), w, cx, cz, ok -> {
            if (!stillHere(p, w)) {
                searching.remove(p.getUniqueId());
                return;
            }
            if (!ok) {
                fail(p, ChatColor.YELLOW + "Timed out waiting for terrain to generate. Try again in a moment.");
                return;
            }
            step(p, then);
        });
    }

    /** Survey a settlement off the main thread, then hand its height to {@code then}. */
    private void surveyThen(Player p, World w, Settlement s, java.util.function.IntConsumer then) {
        plugin.surveys().surveyAsync(w, s, h -> {
            if (!stillHere(p, w)) {
                searching.remove(p.getUniqueId());
                return;
            }
            if (h == HeightStore.UNKNOWN) {
                fail(p, ChatColor.YELLOW + "Timed out waiting for terrain to generate. Try again in a moment.");
                return;
            }
            step(p, () -> then.accept(h));
        });
    }

    private void step(Player p, Runnable r) {
        try {
            r.run();
        } catch (RuntimeException e) {
            fail(p, ChatColor.RED + "Search failed. See the console.");
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "Teleport search failed", e);
        }
    }

    private boolean stillHere(Player p, World w) {
        return p.isOnline() && p.getWorld().equals(w);
    }

    private void arrive(Player p, Location target, String message) {
        searching.remove(p.getUniqueId());
        p.teleport(target);
        Chat.send(p, message);
    }

    private void fail(Player p, String message) {
        searching.remove(p.getUniqueId());
        Chat.send(p, message);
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
                if (args.length >= 2 && args[1].equalsIgnoreCase("site")) {
                    if (!(sender instanceof Player player)) {
                        Chat.error(sender, "Run this in-game.");
                        return true;
                    }
                    if (args.length < 3) {
                        Chat.usage(sender, "/swg find site <building>" + ChatColor.GRAY + " (e.g. tanner, inn, town_hall)");
                        return true;
                    }
                    findBuilding(player, args[2], true);
                    return true;
                }
                if (args.length < 2) {
                    Chat.usage(sender, "/swg find <type>" + ChatColor.GRAY + " (types: " + String.join(", ", allFindTypes()) + ")");
                    return true;
                }
                String type = args[1].toLowerCase(Locale.ROOT);
                if (type.equals("dungeon")) return onCommand(sender, command, label, new String[]{"dungeon"});
                if (type.equals("volcano")) return onCommand(sender, command, label, new String[]{"volcano"});
                if (type.equals("world_tree")) {
                    if (!(sender instanceof Player player) || !plugin.isManaged(player.getWorld())) {
                        Chat.send(sender, ChatColor.RED + "Run this in-game, in a world made with the SignolegisRPG generator.");
                    } else {
                        findWorldTree(player);
                    }
                    return true;
                }
                if (knownType(type)) {
                    return onCommand(sender, command, label, new String[]{"tp", type});
                }
                if (!GenConfig.COUNTRYSIDE_TYPES.contains(type)) {
                    Chat.send(sender, ChatColor.RED + "Unknown type '" + type + "'. Types: " + String.join(", ", allFindTypes()));
                    return true;
                }
                if (!(sender instanceof Player player) || !plugin.isManaged(player.getWorld())) {
                    Chat.send(sender, ChatColor.RED + "Run this in-game, in a world made with the SignolegisRPG generator.");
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
                    Chat.send(sender, ChatColor.RED + "No worlds use this generator.");
                    return true;
                }
                for (World w : worlds) {
                    plugin.markers().exportAsync(w, r -> Chat.send(sender, r == null
                            ? ChatColor.RED + "Map export failed for " + w.getName() + ". See the console."
                            : ChatColor.GREEN + "Map markers for " + w.getName() + ": " + r.settlements() + " settlements, "
                            + r.sites() + " countryside sites, " + r.pois() + " generated POIs over " + r.regions()
                            + " region files" + ChatColor.GRAY + " -> " + r.file().getPath()));
                }
                Chat.info(sender, "Exporting map markers. Open the world in MC Map Viewer to see them.");
                return true;
            }
            case "building" -> {
                String act = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "list";
                if (act.equals("reload")) plugin.reloadGenConfig();
                var all = io.github.willywonka125.SignolegisRPG.worldgen.custom.BuildingRegistry.all();
                var bad = io.github.willywonka125.SignolegisRPG.worldgen.custom.BuildingRegistry.problems();
                if (act.equals("check") || act.equals("reload")) {
                    var pal = new io.github.willywonka125.SignolegisRPG.worldgen.gen.Palette(
                            io.github.willywonka125.SignolegisRPG.worldgen.gen.Palette.Climate.TEMPERATE,
                            io.github.willywonka125.SignolegisRPG.worldgen.config.Style.TOWN, new java.util.SplittableRandom(1));
                    var faces = io.github.willywonka125.SignolegisRPG.worldgen.custom.CustomBuilder.Faces.sample();
                    int problems = 0;
                    for (var def : all.values()) {
                        for (var en : def.legend().entrySet()) {
                            String s = io.github.willywonka125.SignolegisRPG.worldgen.custom.CustomBuilder.dataString(
                                    en.getValue(), faces, pal, new java.util.SplittableRandom(1));
                            try {
                                org.bukkit.Bukkit.createBlockData(s);
                            } catch (IllegalArgumentException ex) {
                                problems++;
                                Chat.send(sender, ChatColor.RED + def.id() + " '" + en.getKey() + "': " + s + " is not a valid block");
                            }
                        }
                    }
                    for (var e : bad.entrySet()) {
                        problems++;
                        Chat.send(sender, ChatColor.RED + e.getKey() + ":" + ChatColor.GRAY + "\n  " + e.getValue());
                    }
                    if (problems == 0) Chat.ok(sender, all.size() + " buildings OK.");
                    else Chat.send(sender, ChatColor.YELLOW + "" + problems + " problem(s).");
                } else {
                    Chat.send(sender, ChatColor.GOLD + "" + all.size() + " data-driven buildings: " + ChatColor.GRAY
                            + String.join(", ", all.keySet()) + (bad.isEmpty() ? "" : ChatColor.RED + "  (" + bad.size()
                            + " broken: /swg building check)"));
                    Chat.send(sender, ChatColor.GRAY + "/swg building reload|check. To test one, set buildings.force in worldgen.yml "
                            + "and /swg reload, then generate a new area.");
                }
                return true;
            }
            case "reload" -> {
                plugin.reloadGenConfig();
                Chat.ok(sender, "Reloaded worldgen.yml. Only new chunks use the changes.");
                return true;
            }
            case "dungeon" -> {
                if (!(sender instanceof Player player)) {
                    Chat.error(sender, "Run this in-game.");
                    return true;
                }
                World world = player.getWorld();
                if (!plugin.isManaged(world)) {
                    Chat.send(sender, ChatColor.RED + "This world doesn't use the SignolegisRPG world generator.");
                    return true;
                }
                Location loc = player.getLocation();
                var d = plugin.publicApi().nearestDungeon(world, loc.getBlockX(), loc.getBlockZ(), x -> true);
                if (d.isEmpty()) {
                    Chat.send(sender, ChatColor.YELLOW + "No dungeon found nearby.");
                    return true;
                }
                var di = d.get();
                Location target = di.entranceRoom().toLocation(world);
                target.setYaw(loc.getYaw());
                search(player, "the nearest dungeon", () -> loadThen(player, world,
                        target.getBlockX() >> 4, target.getBlockZ() >> 4, () -> arrive(player, target,
                                ChatColor.GREEN + "Teleported into " + di.name() + ChatColor.GRAY + " (tier " + di.tier()
                                + ", " + di.rooms().size() + " rooms, boss room at " + di.bossSpawn().x() + " "
                                + di.bossSpawn().y() + " " + di.bossSpawn().z() + ")")));
                return true;
            }
            case "volcano" -> {
                if (!(sender instanceof Player player) || !plugin.isManaged(player.getWorld())) {
                    Chat.send(sender, ChatColor.RED + "Run this in-game, in a world made with the SignolegisRPG generator.");
                    return true;
                }
                World world = player.getWorld();
                Location loc = player.getLocation();
                var v = plugin.publicApi().nearestVolcano(world, loc.getBlockX(), loc.getBlockZ(), 100000, x -> true);
                if (v.isEmpty()) {
                    Chat.send(sender, ChatColor.YELLOW + (plugin.genConfig().volcanoesEnabled
                            ? "No volcano found within 100000 blocks." : "Volcanoes are disabled in worldgen.yml."));
                    return true;
                }
                var vi = v.get();
                boolean below = args.length > 1 && args[1].equalsIgnoreCase("chamber");
                Location target = (below ? vi.bossSpawn() : vi.shrine()).toLocation(world);
                target.setYaw(loc.getYaw());
                int dist = (int) vi.distance(loc.getX(), loc.getZ());
                String msg = ChatColor.GOLD + "Teleported to " + vi.name() + (below ? " (magma chamber)" : " (rim shrine)")
                        + ChatColor.GRAY + " - tier " + vi.tier() + ", " + vi.tubeEntrances().size() + " lava tubes, "
                        + dist + " blocks from where you were. Use /swg volcano chamber to go below.";
                search(player, "the nearest volcano", () -> loadThen(player, world,
                        target.getBlockX() >> 4, target.getBlockZ() >> 4, () -> arrive(player, target, msg)));
                return true;
            }
            case "here" -> {
                here(sender, args);
                return true;
            }
            case "locate", "tp" -> {
                if (!(sender instanceof Player player)) {
                    Chat.error(sender, "Run this in-game.");
                    return true;
                }
                if (sub.equals("locate") && args.length >= 2 && args[1].equalsIgnoreCase("site")) {
                    if (args.length < 3) {
                        Chat.usage(sender, "/swg locate site <building>");
                        return true;
                    }
                    findBuilding(player, args[2], false);
                    return true;
                }
                World world = player.getWorld();
                if (!SettlementChunkGenerator.isOurs(world)) {
                    Chat.send(sender, ChatColor.RED + "This world doesn't use the SignolegisRPG world generator.");
                    return true;
                }
                SettlementPlanner planner = plugin.planner(world.getSeed());
                Location loc = player.getLocation();
                String type = args.length > 1 ? args[1] : null;
                if (type != null && !knownType(type)) {
                    Chat.send(sender, ChatColor.RED + "Unknown type '" + type + "'. Types: " + typeNames());
                    return true;
                }
                HeightStore store = plugin.store(world);
                boolean flatten = plugin.genConfig().flatten;
                // Skip settlements already known to be cancelled (site mostly water / too hilly).
                java.util.Set<Long> skipped = new java.util.HashSet<>();
                java.util.function.Predicate<Settlement> ok = c -> !skipped.contains(c.id())
                        && (!flatten || store.height(c.id()) != HeightStore.CANCELLED);
                String what = type == null ? "settlement" : type;
                if (sub.equals("tp")) {
                    search(player, "the nearest " + what, () -> tpNextSettlement(player, world, loc, type, ok, skipped, 0));
                    return true;
                }
                Settlement s = planner.nearest(loc.getBlockX(), loc.getBlockZ(), type, 64, ok);
                if (s == null) {
                    Chat.send(sender, ChatColor.YELLOW + "No " + what + " found nearby.");
                    return true;
                }
                Chat.send(sender, ChatColor.GREEN + "Nearest: " + describe(world, s, loc) + status(world, s));
                return true;
            }
            default -> {
                Chat.block(sender,
                        Chat.title("World generator"),
                        Chat.cmd("/swg reload", "Reload worldgen.yml."),
                        Chat.cmd("/swg locate [type]", "Show the nearest settlement."),
                        Chat.cmd("/swg tp [type]", "Teleport to the nearest settlement."),
                        Chat.cmd("/swg city", "Teleport to the nearest city. Also /city."),
                        Chat.cmd("/swg dungeon", "Teleport into the nearest dungeon."),
                        Chat.cmd("/swg volcano [chamber]", "Teleport to the nearest volcano's rim shrine, or its magma chamber."),
                        Chat.cmd("/swg find <type>", "Teleport to the nearest of any type."),
                        Chat.cmd("/swg find site <building>", "Teleport to the nearest building (tanner, inn...). /swg locate site shows it."),
                        Chat.cmd("/swg randomtp <type|any> <distance> [tolerance]", "Random settlement about that far from 0,0."),
                        Chat.cmd("/swg here [x y z [world]]", "Everything generated you're in or near."),
                        Chat.cmd("/swg mapexport", "Write swg-markers.json for MC Map Viewer."),
                        ChatColor.GRAY + "Settlement types: " + typeNames(),
                        ChatColor.GRAY + "Find types: " + String.join(", ", allFindTypes()));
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
                Chat.send(sender, ChatColor.RED + "Unknown world '" + args[4] + "'.");
                return;
            }
            try {
                at = new Location(w, Integer.parseInt(args[1]), Integer.parseInt(args[2]), Integer.parseInt(args[3]));
            } catch (NumberFormatException e) {
                Chat.usage(sender, "/swg here [<x> <y> <z> [world]]");
                return;
            }
        } else if (sender instanceof Player p) {
            at = p.getLocation();
        } else {
            Chat.usage(sender, "/swg here <x> <y> <z> [world]" + ChatColor.GRAY + " (coordinates are needed from the console)");
            return;
        }
        if (!SettlementChunkGenerator.isOurs(at.getWorld())) {
            Chat.send(sender, ChatColor.RED + "This world doesn't use the SignolegisRPG world generator.");
            return;
        }
        new HereReport(plugin, sender, at).send();
    }

    /**
     * /swg tp: survey candidates nearest-first (up to 8) until one turns out buildable, then go
     * there. {@code skipped} collects the ones that didn't.
     */
    private void tpNextSettlement(Player player, World world, Location from, String type,
                                  java.util.function.Predicate<Settlement> ok, Set<Long> skipped, int attempt) {
        Settlement s = attempt < 8
                ? plugin.planner(world.getSeed()).nearest(from.getBlockX(), from.getBlockZ(), type, 64, ok) : null;
        if (s == null) {
            fail(player, ChatColor.YELLOW + "No " + (type == null ? "settlement" : type) + " found nearby.");
            return;
        }
        if (!plugin.genConfig().flatten) {
            teleportTo(player, world, from, s, ChatColor.GREEN + "Teleported to " + describe(world, s, null));
            return;
        }
        surveyThen(player, world, s, h -> {
            if (h == HeightStore.CANCELLED) {
                skipped.add(s.id());
                tpNextSettlement(player, world, from, type, ok, skipped, attempt + 1);
            } else {
                teleportTo(player, world, from, s, ChatColor.GREEN + "Teleported to " + describe(world, s, null));
            }
        });
    }

    /** Load the plaza chunk off the main thread, then stand on top of it. */
    private void teleportTo(Player player, World world, Location from, Settlement s, String message) {
        int x = s.centerBlockX(), z = s.centerBlockZ();
        loadThen(player, world, x >> 4, z >> 4, () -> {
            int y = world.getHighestBlockYAt(x, z) + 1;
            arrive(player, new Location(world, x + 0.5, y, z + 0.5, from.getYaw(), from.getPitch()), message);
        });
    }

    private List<String> allFindTypes() {
        List<String> out = new ArrayList<>(GenConfig.COUNTRYSIDE_TYPES);
        out.add("dungeon");
        out.add("volcano");
        out.add("world_tree");
        out.addAll(settlementTypeNames());
        return out;
    }

    /** Teleport to the doorway of the nearest world tree. */
    private void findWorldTree(Player player) {
        World world = player.getWorld();
        Location loc = player.getLocation();
        if (!plugin.genConfig().worldTreesEnabled) {
            Chat.send(player, ChatColor.YELLOW + "World trees are disabled in worldgen.yml.");
            return;
        }
        var t = plugin.planner(world.getSeed()).worldTrees().nearest(loc.getBlockX(), loc.getBlockZ(), 60000, x -> true);
        if (t == null) {
            Chat.send(player, ChatColor.YELLOW + "No world tree found within 60000 blocks.");
            return;
        }
        int dist = (int) Math.hypot(t.x() - loc.getX(), t.z() - loc.getZ());
        java.util.function.Consumer<Location> go = target -> {
            // Face the doorway.
            target.setYaw((float) Math.toDegrees(Math.atan2(-(t.x() + 0.5 - target.getX()), t.z() + 0.5 - target.getZ())));
            arrive(player, target, ChatColor.GREEN + "Teleported to " + t.name() + ChatColor.GRAY + " (world tree, "
                    + (t.topY() - (int) target.getY()) + " blocks tall, " + dist + " blocks from where you were)");
        };
        // Generating the trunk chunk records the tree's point of interest (its doorway).
        search(player, "the nearest world tree", () -> loadThen(player, world, t.x() >> 4, t.z() >> 4, () -> {
            List<PoiInfo> pois = plugin.pois(world).forSite(t.id());
            if (!pois.isEmpty()) {
                Location target = pois.get(0).entrance().toLocation(world);
                loadThen(player, world, target.getBlockX() >> 4, target.getBlockZ() >> 4, () -> go.accept(target));
                return;
            }
            int ex = (int) Math.floor(t.x() + 0.5 + Math.cos(t.facing()) * (t.radius() + 8));
            int ez = (int) Math.floor(t.z() + 0.5 + Math.sin(t.facing()) * (t.radius() + 8));
            loadThen(player, world, ex >> 4, ez >> 4,
                    () -> go.accept(new Location(world, ex + 0.5, world.getHighestBlockYAt(ex, ez) + 1, ez + 0.5)));
        }));
    }

    /** Teleport to the nearest countryside site of a type, skipping sites that couldn't be built. */
    /**
     * /swg find site <building> (teleport) and /swg locate site <building> (show where): the nearest
     * settlement that plans a building of this kind, and the nearest such building in it. Uses the plan,
     * so a building may be missing in the rare case its site was cancelled (water, steep ground).
     */
    private void findBuilding(Player player, String kindName, boolean teleport) {
        PoiKind kind;
        try {
            kind = PoiKind.valueOf(kindName.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            Chat.send(player, ChatColor.RED + "Unknown building '" + kindName + "'. Try tab completion.");
            return;
        }
        World world = player.getWorld();
        if (!plugin.isManaged(world)) {
            Chat.send(player, ChatColor.RED + "Run this in a world made with the SignolegisRPG generator.");
            return;
        }
        Location from = player.getLocation();
        int x = from.getBlockX(), z = from.getBlockZ(), checked = 0;
        for (var s : plugin.api().settlementsNear(world, x, z, 20000)) {
            if (++checked > 80) break;
            io.github.willywonka125.SignolegisRPG.worldgen.api.PlannedBuilding best = null;
            double bestD = Double.MAX_VALUE;
            for (var b : plugin.api().plannedBuildings(world, s.id())) {
                if (b.kind() != kind) continue;
                double d = Math.hypot(b.x() - x, b.z() - z);
                if (d < bestD) {
                    bestD = d;
                    best = b;
                }
            }
            if (best == null) continue;
            String label = (best.name().isEmpty() ? kindName.toLowerCase(Locale.ROOT) : best.name()) + " in " + s.name();
            if (!teleport) {
                Chat.send(player, ChatColor.GREEN + "Nearest " + kindName.toLowerCase(Locale.ROOT) + ": " + label
                        + ChatColor.GRAY + " at " + best.x() + ", " + best.z() + " (" + (int) bestD + " blocks)");
                return;
            }
            final int bx = best.x(), bz = best.z();
            final int dist = (int) bestD;
            search(player, "the nearest " + kindName.toLowerCase(Locale.ROOT), () -> loadThen(player, world, bx >> 4, bz >> 4, () -> {
                Location target = new Location(world, bx + 0.5, world.getHighestBlockYAt(bx, bz) + 1, bz + 0.5, from.getYaw(), 0);
                arrive(player, target, ChatColor.GREEN + "Teleported to " + label + ChatColor.GRAY + " (" + dist + " blocks away)");
            }));
            return;
        }
        Chat.send(player, ChatColor.YELLOW + "No " + kindName.toLowerCase(Locale.ROOT) + " planned within 20000 blocks.");
    }

    private void findCountryside(Player player, String type) {
        World world = player.getWorld();
        Location loc = player.getLocation();
        int maxBlocks = type.equals("wizard_tower") ? 60000 : 20000;
        search(player, "the nearest " + type, () -> findNextCountryside(player, world, loc, type, maxBlocks, new HashSet<>(), 0));
    }

    /**
     * Try sites nearest-first (up to 10): generate each one's chunk off the main thread and skip
     * it if no point of interest got recorded (ground unsuitable, or generated by an older version).
     */
    private void findNextCountryside(Player player, World world, Location from, String type, int maxBlocks,
                                     Set<Long> failed, int attempt) {
        CountrysidePlanner.Site s = attempt < 10 ? plugin.countryside(world.getSeed()).nearest(
                from.getBlockX(), from.getBlockZ(), type, maxBlocks, c -> !failed.contains(c.id())) : null;
        if (s == null) {
            fail(player, ChatColor.YELLOW + "No " + type + " found within " + maxBlocks + " blocks.");
            return;
        }
        loadThen(player, world, s.cx(), s.cz(), () -> {
            List<PoiInfo> pois = plugin.pois(world).forSite(s.id());
            if (pois.isEmpty()) {
                failed.add(s.id());
                findNextCountryside(player, world, from, type, maxBlocks, failed, attempt + 1);
                return;
            }
            PoiInfo main = pois.stream().filter(p -> p.kind() != PoiKind.FARM_FIELD).findFirst().orElse(pois.get(0));
            Location target = main.entrance().toLocation(world);
            target.setYaw(from.getYaw());
            int dist = (int) Math.hypot(s.centerX() - from.getX(), s.centerZ() - from.getZ());
            loadThen(player, world, target.getBlockX() >> 4, target.getBlockZ() >> 4, () -> arrive(player, target,
                    ChatColor.GREEN + "Teleported to " + s.name() + ChatColor.GRAY + " (" + type + ", "
                    + dist + " blocks from where you were)"));
        });
    }

    /** /swg randomtp <type|any> <distance> [tolerance] */
    private void randomTeleport(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player) || !plugin.isManaged(player.getWorld())) {
            Chat.send(sender, ChatColor.RED + "Run this in-game, in a world made with the SignolegisRPG generator.");
            return;
        }
        if (args.length < 3) {
            Chat.usage(sender, "/swg randomtp <" + typeNames().replace(", ", "|") + "|any> <distance> [tolerance]");
            return;
        }
        String type = args[1].toLowerCase(Locale.ROOT);
        if (!type.equals("any") && !knownType(type)) {
            Chat.send(sender, ChatColor.RED + "Unknown settlement type '" + type + "'. Types: " + typeNames() + ", any");
            return;
        }
        int dist, tol;
        try {
            dist = Math.abs(Integer.parseInt(args[2]));
            tol = args.length > 3 ? Math.abs(Integer.parseInt(args[3])) : Math.max(300, dist / 10);
        } catch (NumberFormatException e) {
            Chat.send(sender, ChatColor.RED + "Distance and tolerance must be whole numbers of blocks.");
            return;
        }
        World world = player.getWorld();
        SettlementPlanner planner = plugin.planner(world.getSeed());
        HeightStore store = plugin.store(world);
        boolean flatten = plugin.genConfig().flatten;
        int R = plugin.genConfig().regionSize * 16;
        int outer = dist + tol, inner = Math.max(0, dist - tol);
        // Sample random points in the ring rather than walking every region in it: at large
        // distances the ring holds millions of regions, and each one looked up stays cached
        // (that ran the server out of memory). A few hundred lookups, whatever the distance.
        java.util.Random rnd = new java.util.Random();
        List<Settlement> cands = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        double in2 = (double) inner * inner, out2 = (double) outer * outer;
        if (type.equals("capitol")) { // only sixteen of them: check each
            for (var c : planner.capitols().all()) {
                Settlement s = planner.settlementInRegion(c.regionX(), c.regionZ());
                if (s == null) continue;
                double d = Math.hypot(s.centerBlockX(), s.centerBlockZ());
                if (d < inner || d > outer || (flatten && store.height(s.id()) == HeightStore.CANCELLED)) continue;
                cands.add(s);
            }
            java.util.Collections.shuffle(cands, rnd);
        }
        for (int tries = 0; tries < 400 && cands.size() < 8 && !type.equals("capitol"); tries++) {
            double ang = rnd.nextDouble() * 2 * Math.PI;
            double r = Math.sqrt(in2 + rnd.nextDouble() * (out2 - in2)); // even spread over the ring's area
            int bx = (int) Math.round(Math.cos(ang) * r), bz = (int) Math.round(Math.sin(ang) * r);
            Settlement s = planner.settlementInRegion(Math.floorDiv(bx, R), Math.floorDiv(bz, R));
            if (s == null || !seen.add(s.id())) continue;
            if (!type.equals("any") && !s.type().name().equalsIgnoreCase(type)) continue;
            double d = Math.hypot(s.centerBlockX(), s.centerBlockZ());
            if (d < inner || d > outer) continue;
            if (flatten && store.height(s.id()) == HeightStore.CANCELLED) continue;
            cands.add(s);
        }
        String what = type.equals("any") ? "settlement" : type;
        String range = inner + " and " + outer;
        Location from = player.getLocation();
        search(player, "a " + what + " between " + range + " blocks from 0,0",
                () -> randomTpNext(player, world, from, cands, 0, what, range));
    }

    /** /swg randomtp: try shuffled candidates in turn (up to 8), skipping ones the survey cancels. */
    private void randomTpNext(Player player, World world, Location from, List<Settlement> cands, int i,
                              String what, String range) {
        if (i >= Math.min(8, cands.size())) {
            fail(player, ChatColor.YELLOW + "No " + what + " found between " + range
                    + " blocks from 0,0. Try a larger tolerance.");
            return;
        }
        Settlement s = cands.get(i);
        int d = (int) Math.hypot(s.centerBlockX(), s.centerBlockZ());
        String msg = ChatColor.GREEN + "Teleported to " + describe(world, s, null) + ChatColor.GRAY + " - " + d
                + " blocks from 0,0 (picked at random between " + range + ")";
        if (!plugin.genConfig().flatten) {
            teleportTo(player, world, from, s, msg);
            return;
        }
        surveyThen(player, world, s, h -> {
            if (h == HeightStore.CANCELLED) randomTpNext(player, world, from, cands, i + 1, what, range);
            else teleportTo(player, world, from, s, msg);
        });
    }

    private String describe(World world, Settlement s, Location from) {
        String txt = plugin.planner(world.getSeed()).name(s)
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
        return String.join(", ", settlementTypeNames());
    }

    /** Settlement type names, capitol included when capitols are on. */
    private List<String> settlementTypeNames() {
        List<String> out = new ArrayList<>();
        for (SettlementType t : plugin.genConfig().types) out.add(t.name());
        if (plugin.genConfig().capitolsEnabled) out.add("capitol");
        return out;
    }

    private boolean knownType(String type) {
        return settlementTypeNames().stream().anyMatch(n -> n.equalsIgnoreCase(type));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            if (command.getName().equalsIgnoreCase("city")) return out;
            for (String s : List.of("reload", "locate", "tp", "city", "dungeon", "volcano", "find", "randomtp", "here", "mapexport", "building")) {
                if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(s);
            }
        } else if (args.length == 2) {
            String a0 = args[0].toLowerCase(Locale.ROOT), pre = args[1].toLowerCase(Locale.ROOT);
            List<String> opts = new ArrayList<>();
            if (a0.equals("locate") || a0.equals("tp") || a0.equals("randomtp")) {
                opts.addAll(settlementTypeNames());
                if (a0.equals("locate")) opts.add("site");
                if (a0.equals("randomtp")) opts.add("any");
            } else if (a0.equals("find")) {
                opts.addAll(allFindTypes());
                opts.add("site");
            } else if (a0.equals("building")) {
                opts.addAll(List.of("list", "check", "reload"));
            } else if (a0.equals("volcano")) {
                opts.add("chamber");
            }
            for (String o : opts) if (o.startsWith(pre)) out.add(o);
        } else if (args.length == 3 && args[1].equalsIgnoreCase("site")
                && (args[0].equalsIgnoreCase("find") || args[0].equalsIgnoreCase("locate"))) {
            for (PoiKind k : PoiKind.values()) {
                String n = k.name().toLowerCase(Locale.ROOT);
                if (n.startsWith(args[2].toLowerCase(Locale.ROOT))) out.add(n);
            }
        } else if (args.length == 3 && args[0].equalsIgnoreCase("randomtp")) {
            out.addAll(List.of("1000", "2500", "5000", "10000"));
        }
        return out;
    }
}
