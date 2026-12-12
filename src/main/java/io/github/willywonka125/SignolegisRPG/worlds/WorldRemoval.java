package io.github.willywonka125.SignolegisRPG.worlds;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.BlockCommandSender;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.server.ServerCommandEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.plugin.Plugin;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.givers.AnchorNpc;
import io.github.willywonka125.SignolegisRPG.quests.Quest;
import io.github.willywonka125.SignolegisRPG.quests.generated.GeneratedInfo;
import io.github.willywonka125.SignolegisRPG.quests.generated.GeneratedQuests;
import io.github.willywonka125.SignolegisRPG.quests.generated.Giver;
import io.github.willywonka125.SignolegisRPG.quests.progress.ActiveQuest;
import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.util.Locations;
import io.github.willywonka125.SignolegisRPG.util.QuestNPC;
import net.citizensnpcs.api.CitizensAPI;
import net.citizensnpcs.api.npc.NPC;

/**
 * Worlds going away.
 * <ul>
 * <li>/mv delete and /mv remove of a world with plugin data are held back until /sg confirm. The data is
 * removed only when Multiverse has really removed the world (it asks for its own /mv confirm first, and
 * fails if players are still inside).</li>
 * <li>Any world unloading, however it happens: fights and markers there are dropped.</li>
 * </ul>
 */
public class WorldRemoval implements Listener {

	/** How long after /sg confirm Multiverse's removal still counts (covers its own /mv confirm). */
	private static final long APPROVAL_MS = 2 * 60_000L;
	private static final String MV_REMOVED_EVENT = "org.mvplugins.multiverse.core.event.world.MVWorldRemovedEvent";
	private static final String MV_API = "org.mvplugins.multiverse.core.MultiverseCoreApi";
	private static final String MESSAGE = "its world has been deleted.";

	/** What a world holds. npcs = every NPC there; givers = the quest givers among them. */
	private record Contents(Set<Integer> npcs, Set<Integer> givers, List<String> chests, int players, int generated) {
		boolean worthWarning(boolean delete) {
			return !givers.isEmpty() || players > 0 || generated > 0 || (delete && !chests.isEmpty());
		}
	}

	/** A confirmed removal, waiting for Multiverse to do it. */
	private record Approval(boolean delete, Contents contents, CommandSender sender, long expires) { }

	private final Signolegis si;
	/** By lower-case world name. */
	private final Map<String, Approval> approvals = new HashMap<>();
	private boolean watching = false;

	public WorldRemoval(Signolegis instance) {
		si = instance;
	}

	// -- Commands -----------------------------------

	@EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
	public void onPlayerCommand(PlayerCommandPreprocessEvent e) {
		WorldCommand command = WorldCommand.parse(e.getMessage());
		// Without Multiverse's permission it refuses the command itself.
		if (command != null && e.getPlayer().hasPermission("multiverse.core." + (command.delete() ? "delete" : "remove"))
				&& holdBack(e.getPlayer(), command, e.getMessage().substring(1))) {
			e.setCancelled(true);
		}
	}

	@EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
	public void onServerCommand(ServerCommandEvent e) {
		WorldCommand command = WorldCommand.parse(e.getCommand());
		if (command != null && holdBack(e.getSender(), command, e.getCommand().replaceFirst("^/", ""))) {
			e.setCancelled(true);
		}
	}

	/** @return true if the command must not run now (the sender has been told why). */
	private boolean holdBack(CommandSender sender, WorldCommand command, String line) {
		String world = worldName(command.world());
		Contents contents;
		try {
			contents = contentsOf(world);
		} catch (RuntimeException ex) {
			si.getLogger().log(Level.SEVERE, "Could not check world '" + world + "' before it's removed", ex);
			Chat.error(sender, "Couldn't check what's in this world, so nothing was done. See the console.");
			return true;
		}
		if (!contents.worthWarning(command.delete())) {
			return false;
		}
		if (sender instanceof BlockCommandSender) {
			si.getLogger().warning("A command block tried '" + line + "', but the world has quest data. Run it yourself.");
			return true;
		}
		if (sender instanceof Player && !sender.hasPermission("signolegis.admin")) {
			Chat.error(sender, "This world has quest data. Ask a Signolegis admin to do this.");
			return true;
		}
		String verb = command.delete() ? "delete" : "remove";
		si.queueConfirm(sender, () -> run(sender, command.delete(), world, line), verb + " world " + world,
				warning(world, command.delete(), contents));
		return true;
	}

	private static String warning(String world, boolean delete, Contents c) {
		List<String> lost = new ArrayList<>();
		if (!c.givers().isEmpty()) {
			lost.add(count(c.givers().size(), "quest giver NPC") + " will be deleted");
		}
		if (c.players() > 0) {
			lost.add(count(c.players(), "player") + " will lose a quest they're doing");
		}
		if (c.generated() > 0) {
			lost.add(count(c.generated(), "generated quest") + " will be dropped");
		}
		if (delete && !c.chests().isEmpty()) {
			lost.add(count(c.chests().size(), "registered chest") + " will be forgotten");
		}
		return "World '" + world + "' has quest data: " + String.join(", ", lost) + ". This can't be undone.";
	}

	private static String count(int n, String thing) {
		return n + " " + thing + (n == 1 ? "" : "s");
	}

	/** After /sg confirm: runs the Multiverse command; the data goes when Multiverse removes the world. */
	private void run(CommandSender sender, boolean delete, String world, String line) {
		Contents contents = contentsOf(world);
		String key = world.toLowerCase(Locale.ROOT);
		if (watchMultiverse()) {
			approvals.put(key, new Approval(delete, contents, sender, System.currentTimeMillis() + APPROVAL_MS));
			Bukkit.dispatchCommand(sender, line);
			if (approvals.containsKey(key)) {
				Chat.info(sender, "If Multiverse asks, run its /mv confirm. Quest data is removed with the world.");
			}
		} else {
			// Can't tell when it happens: clean up first.
			cleanUp(world, new Approval(delete, contents, sender, 0));
			Bukkit.dispatchCommand(sender, line);
		}
	}

	/** Listens for Multiverse's "world removed" event (looked up by name: it isn't a build dependency). */
	private boolean watchMultiverse() {
		if (watching) {
			return true;
		}
		Plugin mv = Bukkit.getPluginManager().getPlugin("Multiverse-Core");
		if (mv == null) {
			return false;
		}
		try {
			Class<? extends Event> type = Class.forName(MV_REMOVED_EVENT, true, mv.getClass().getClassLoader()).asSubclass(Event.class);
			Bukkit.getPluginManager().registerEvent(type, this, EventPriority.MONITOR, (listener, event) -> {
				if (type.isInstance(event)) {
					onRemoved(event);
				}
			}, si);
			watching = true;
		} catch (ClassNotFoundException | RuntimeException ex) {
			si.getLogger().log(Level.WARNING, "Can't follow Multiverse's world removals", ex);
		}
		return watching;
	}

	private void onRemoved(Event event) {
		String world;
		try {
			world = (String) call(call(event, "getWorld"), "getName");
		} catch (ReflectiveOperationException | RuntimeException ex) {
			si.getLogger().log(Level.WARNING, "Couldn't read Multiverse's world removal", ex);
			return;
		}
		Approval approval = approvals.remove(world.toLowerCase(Locale.ROOT));
		if (approval != null && System.currentTimeMillis() <= approval.expires()) {
			cleanUp(world, approval);
		}
	}

	private static Object call(Object target, String method) throws ReflectiveOperationException {
		return target.getClass().getMethod(method).invoke(target);
	}

	/** @return The real name of the world the sender typed (a loaded world, or a Multiverse name or alias). */
	private String worldName(String typed) {
		World loaded = Bukkit.getWorld(typed);
		if (loaded != null) {
			return loaded.getName();
		}
		Plugin mv = Bukkit.getPluginManager().getPlugin("Multiverse-Core");
		if (mv != null) {
			try {
				Object api = Class.forName(MV_API, true, mv.getClass().getClassLoader()).getMethod("get").invoke(null);
				Object manager = call(api, "getWorldManager");
				Object option = manager.getClass().getMethod("getWorldByNameOrAlias", String.class).invoke(manager, typed);
				Object world = call(option, "getOrNull");
				if (world != null) {
					return (String) call(world, "getName");
				}
			} catch (ReflectiveOperationException | RuntimeException ex) {
				si.getLogger().log(Level.FINE, "Couldn't ask Multiverse about " + typed, ex);
			}
		}
		return typed;
	}

	// -- What's in a world --------------------------

	private Contents contentsOf(String world) {
		Set<Integer> npcs = new HashSet<>();
		Set<Integer> givers = new HashSet<>();
		for (NPC npc : CitizensAPI.getNPCRegistry()) {
			if (!world.equalsIgnoreCase(worldOf(npc))) {
				continue;
			}
			npcs.add(npc.getId());
			if (npc.getTraitNullable(QuestNPC.class) != null || npc.getTraitNullable(AnchorNpc.class) != null) {
				givers.add(npc.getId());
			}
		}
		List<String> chests = si.getChestRegister().getChests().stream().map(c -> c.getKey())
				.filter(key -> key.regionMatches(true, 0, world + ",", 0, world.length() + 1)).toList();
		Set<UUID> players = new HashSet<>();
		si.getQuestManager().allActive().forEach((uuid, quests) -> {
			if (quests.stream().anyMatch(aq -> isTied(aq, world, npcs))) {
				players.add(uuid);
			}
		});
		return new Contents(npcs, givers, chests, players.size(), si.getGeneratedQuests().idsInWorld(world).size());
	}

	private static String worldOf(NPC npc) {
		if (npc.isSpawned() && npc.getEntity() != null) {
			return npc.getEntity().getWorld().getName();
		}
		String name = Locations.worldName(npc.getStoredLocation());
		if (name != null) {
			return name;
		}
		AnchorNpc anchor = npc.getTraitNullable(AnchorNpc.class);
		return anchor != null ? anchor.getWorld() : null;
	}

	private boolean isTied(ActiveQuest aq, String world, Set<Integer> npcs) {
		GeneratedInfo info = si.getGeneratedQuests().getInfo(aq.getQuestId());
		if (info != null && info.world().equalsIgnoreCase(world)) {
			return true;
		}
		Quest quest = si.getQuestRegister().getQuest(aq.getQuestId());
		return quest != null && WorldTies.needs(quest, aq.getStage(), world, npcs);
	}

	// -- Removing -----------------------------------

	private void cleanUp(String world, Approval approval) {
		Set<Integer> npcs = new HashSet<>(approval.contents().npcs());
		Set<Integer> givers = new HashSet<>(approval.contents().givers());
		Contents now = contentsOf(world); // anything added since the warning
		npcs.addAll(now.npcs());
		givers.addAll(now.givers());

		// Quests first, while their NPCs still exist.
		GeneratedQuests generated = si.getGeneratedQuests();
		step("generated quests", () -> generated.removeWorld(world, MESSAGE));
		step("quests", () -> si.getQuestManager().allActive().forEach((uuid, quests) -> {
			for (ActiveQuest aq : quests) {
				if (generated.getEnded(aq.getQuestId()) == null && isTied(aq, world, npcs)) {
					si.getQuestManager().end(uuid, aq.getQuestId(), MESSAGE);
				}
			}
		}));
		int removed = 0;
		for (int id : givers) {
			NPC npc = CitizensAPI.getNPCRegistry().getById(id);
			if (npc != null) {
				step("NPC " + id, npc::destroy);
				removed++;
			}
			step("offers of NPC " + id, () -> generated.clearOffers(Giver.npcKey(id)));
		}
		step("giver places", () -> si.getAnchorGivers().forgetWorld(world));
		if (approval.delete()) {
			// The world's files go too, so its chests and survey data are of no more use.
			for (String chest : now.chests()) {
				step("chest " + chest, () -> si.getChestRegister().deleteChestByKey(chest));
			}
			// Two ticks later: after the unloaded world's survey data has been saved for the last time.
			Bukkit.getScheduler().runTaskLater(si, () -> si.getWorldGen().deleteWorldData(world), 2L);
		}
		si.getLogger().info("World '" + world + "' removed: " + removed + " quest giver(s) deleted.");
		if (!(approval.sender() instanceof Player p) || p.isOnline()) {
			Chat.ok(approval.sender(), "Cleaned up world '" + world + "': " + count(removed, "quest giver NPC") + " deleted.");
		}
	}

	/** One broken thing must not stop the rest of the cleanup. */
	private void step(String what, Runnable action) {
		try {
			action.run();
		} catch (RuntimeException ex) {
			si.getLogger().log(Level.SEVERE, "World cleanup failed at " + what, ex);
		}
	}

	// -- Unloading ----------------------------------

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onWorldUnload(WorldUnloadEvent e) {
		World world = e.getWorld();
		step("kill encounters", () -> si.getKillEncounters().endInWorld(world));
		step("boss fights", () -> si.getBossFights().endInWorld(world));
		step("quest markers", () -> si.getQuestMarkers().removeInWorld(world));
		UUID uid = world.getUID();
		if (si.isEnabled()) {
			Bukkit.getScheduler().runTask(si, () -> {
				if (Bukkit.getWorld(uid) == null) {
					si.getWorldGen().forgetWorld(uid);
				}
			});
		}
	}
}
