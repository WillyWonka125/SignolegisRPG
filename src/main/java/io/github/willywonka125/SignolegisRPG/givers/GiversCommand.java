package io.github.willywonka125.SignolegisRPG.givers;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.integration.places.AnchorRef;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceRef;
import io.github.willywonka125.SignolegisRPG.util.QuestNPC;
import net.citizensnpcs.api.npc.NPC;

/**
 * /sg givers ... : quest givers at generated places, for admins. Works on the town or site you stand in.
 * <ul>
 * <li>/sg givers here - its givers, its share, and its free NPC spots</li>
 * <li>/sg givers fill [max] - try to create its missing givers now; max = one at every NPC spot, ignoring the cap</li>
 * <li>/sg givers reset - remove its givers; new ones come on the next visit</li>
 * <li>/sg givers clear - remove its givers for good</li>
 * <li>/sg givers list - every place with givers</li>
 * </ul>
 */
public class GiversCommand {

	private final Signolegis si;

	public GiversCommand(Signolegis instance) {
		si = instance;
	}

	/** /sg givers ... (args[0] is "givers"). */
	public void handle(Player player, String[] args) {
		AnchorGivers givers = si.getAnchorGivers();
		String sub = args.length > 1 ? args[1].toLowerCase() : "";
		if (sub.equals("list")) {
			list(player, givers);
			return;
		}
		if (!List.of("here", "fill", "reset", "clear").contains(sub)) {
			help(player);
			return;
		}
		if (!givers.isEnabled()) {
			player.sendMessage(ChatColor.RED + "Quest givers at generated places are off (swg.givers.enabled, or no generated places: "
					+ si.getPlaces().describe() + ").");
			return;
		}
		PlaceRef place = si.getPlaces().placesAt(player.getLocation()).stream().filter(AnchorGivers::hostsGivers).findFirst().orElse(null);
		if (place == null) {
			player.sendMessage(ChatColor.RED + "You aren't in a town or countryside site that gets quest givers (ruins don't).");
			return;
		}
		switch (sub) {
		case "here" -> here(player, givers, place);
		case "fill" -> {
			boolean max = args.length > 2 && args[2].equalsIgnoreCase("max");
			int made = givers.fill(player.getWorld(), place, true, max);
			player.sendMessage(ChatColor.GREEN + "Created " + made + " quest giver(s) at " + place.name() + "."
					+ (made == 0 ? ChatColor.GRAY + " (Full, no free NPC spots, or the free ones are in unloaded chunks: /sg givers here)" : ""));
		}
		case "reset" -> player.sendMessage(ChatColor.GREEN + "Removed " + givers.clear(place, true) + " quest giver(s) at " + place.name()
				+ "; new ones are created on the next visit.");
		case "clear" -> player.sendMessage(ChatColor.GREEN + "Removed " + givers.clear(place, false) + " quest giver(s) at " + place.name()
				+ "; it won't get new ones (/sg givers reset to allow it again).");
		default -> help(player);
		}
	}

	private void here(Player player, AnchorGivers givers, PlaceRef place) {
		List<NPC> npcs = givers.npcsOf(AnchorGivers.placeKey(place));
		AnchorGivers.PlaceState state = givers.state(place);
		player.sendMessage(ChatColor.GOLD + place.name() + ChatColor.GRAY + " (" + place.type() + "): " + ChatColor.WHITE + npcs.size() + "/"
				+ givers.cap(place) + " quest givers" + ChatColor.GRAY
				+ (state == null ? ", nobody has been here yet" : state.done ? ", finished" : ", still filling (" + state.attempts + " tries)"));
		for (NPC npc : npcs) {
			QuestNPC q = npc.getTraitNullable(QuestNPC.class);
			player.sendMessage(ChatColor.YELLOW + " " + npc.getName() + ChatColor.GRAY + " #" + npc.getId()
					+ (q != null ? ", pools " + String.join(", ", q.getPools()) : "") + (npc.isSpawned() ? "" : ", not spawned"));
		}
		// Spots by job, most common first: "merchant x28, blacksmith x10, ..."
		List<AnchorRef> spots = si.getPlaces().anchorsOf(player.getWorld(), place.kind(), place.id(), "NPC");
		Map<String, Integer> counts = new TreeMap<>();
		for (AnchorRef a : spots) {
			counts.merge(a.hint().trim().toLowerCase(), 1, Integer::sum);
		}
		List<String> parts = new ArrayList<>();
		counts.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
				.forEach(e -> parts.add(e.getKey() + (e.getValue() > 1 ? " x" + e.getValue() : "")));
		player.sendMessage(ChatColor.GRAY + " NPC spots so far (" + spots.size() + "): " + (parts.isEmpty() ? "none" : String.join(", ", parts)));
	}

	private void list(Player player, AnchorGivers givers) {
		Map<String, List<NPC>> all = givers.allNpcs();
		if (all.isEmpty()) {
			player.sendMessage(ChatColor.YELLOW + "No quest givers have been created at generated places yet.");
			return;
		}
		player.sendMessage(ChatColor.GOLD + "Quest givers at generated places (" + all.size() + " places):");
		for (Map.Entry<String, List<NPC>> e : all.entrySet()) {
			StringBuilder names = new StringBuilder();
			for (NPC npc : e.getValue()) {
				names.append(names.length() > 0 ? ", " : "").append(npc.getName()).append(" #").append(npc.getId());
			}
			player.sendMessage(ChatColor.YELLOW + " " + e.getKey() + ChatColor.GRAY + ": " + names);
		}
	}

	private void help(Player player) {
		player.sendMessage(ChatColor.AQUA + "/sg givers here" + ChatColor.GREEN + " - Quest givers of the town/site you're in.");
		player.sendMessage(ChatColor.AQUA + "/sg givers fill [max]" + ChatColor.GREEN
				+ " - Create its missing givers now. max = one at every NPC spot (in loaded chunks), ignoring the cap.");
		player.sendMessage(ChatColor.AQUA + "/sg givers reset" + ChatColor.GREEN + " - Remove them; new ones on the next visit.");
		player.sendMessage(ChatColor.AQUA + "/sg givers clear" + ChatColor.GREEN + " - Remove them for good.");
		player.sendMessage(ChatColor.AQUA + "/sg givers list" + ChatColor.GREEN + " - Every place with givers.");
	}
}
