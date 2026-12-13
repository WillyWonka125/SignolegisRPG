package io.github.willywonka125.SignolegisRPG.givers;

import io.github.willywonka125.SignolegisRPG.util.Locations;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.integration.places.AnchorRef;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceKind;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceRef;
import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.util.ListMenu;
import io.github.willywonka125.SignolegisRPG.util.QuestNPC;
import net.citizensnpcs.api.npc.NPC;

/**
 * /sg givers ... : quest givers at generated places, for admins. Works on the town or site you stand in.
 * <ul>
 * <li>/sg givers here - its givers, its share, and its free NPC spots</li>
 * <li>/sg givers fill [max] - try to create its missing givers now; max = one at every NPC spot, ignoring the cap</li>
 * <li>/sg givers reset - remove its givers; new ones come on the next visit</li>
 * <li>/sg givers clear - remove its givers for good</li>
 * <li>/sg givers chests - link its givers' building chests again (locked until their quests are done)</li>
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
		if (sub.isEmpty() || sub.equals("here")) {
			NPC selected = net.citizensnpcs.api.CitizensAPI.getDefaultNPCSelector().getSelected(player);
			if (selected != null && showNpc(player, givers, selected)) {
				return;
			}
		}
		if (sub.equals("list")) {
			list(player, givers);
			return;
		}
		if (!List.of("here", "fill", "reset", "clear").contains(sub)) {
			help(player);
			return;
		}
		if (!givers.isEnabled()) {
			Chat.error(player, "Quest givers in generated places are off. Check swg.givers.enabled. Places: "
					+ si.getPlaces().describe() + ".");
			return;
		}
		PlaceRef place = si.getPlaces().placesAt(player.getLocation()).stream().filter(AnchorGivers::hostsGivers).findFirst().orElse(null);
		if (place == null) {
			Chat.error(player, "You aren't in a town or countryside site that gets quest givers. Ruins don't get any.");
			return;
		}
		switch (sub) {
		case "here" -> here(player, givers, place);
		case "fill" -> {
			boolean max = args.length > 2 && args[2].equalsIgnoreCase("max");
			int made = givers.fill(player.getWorld(), place, true, max);
			if (made == 0) {
				Chat.warn(player, "Created no quest givers at " + place.name() + ". It's full, has no free NPC spots, "
						+ "or the free spots are in unloaded chunks. See /sg givers here.");
			} else {
				Chat.ok(player, "Created " + made + " quest giver(s) at " + place.name() + ".");
			}
		}
		case "reset" -> Chat.ok(player, "Removed " + givers.clear(place, true) + " quest giver(s) at " + place.name()
				+ ". New ones are created on the next visit.");
		case "clear" -> Chat.ok(player, "Removed " + givers.clear(place, false) + " quest giver(s) at " + place.name()
				+ ". It won't get new ones until you run /sg givers reset.");
		case "chests" -> {
			int n = givers.linkChests(AnchorGivers.placeKey(place), true);
			if (n == 0) {
				Chat.warn(player, "Linked no new chests at " + place.name() + ". Its givers' buildings have none, they're "
						+ "already linked, or they're in unloaded chunks.");
			} else {
				Chat.ok(player, "Linked " + n + " chest(s) to the quest givers at " + place.name() + ".");
			}
		}
		default -> help(player);
		}
	}

	/** Shows what a selected NPC is as a quest giver. @return false if it isn't one. */
	private boolean showNpc(Player player, AnchorGivers givers, NPC npc) {
		QuestNPC q = npc.getTraitNullable(QuestNPC.class);
		String place = null;
		for (Map.Entry<String, List<NPC>> e : givers.allNpcs().entrySet()) {
			if (e.getValue().stream().anyMatch(n -> n.getId() == npc.getId())) {
				place = e.getKey();
			}
		}
		if (q == null && place == null) {
			return false;
		}
		Chat.Lines lines = Chat.lines();
		lines.add(ChatColor.GOLD + npc.getName() + ChatColor.GRAY + " #" + npc.getId() + (npc.isSpawned() ? "" : ", not spawned"));
		lines.add(ChatColor.GRAY + " Place: " + ChatColor.WHITE + (place == null ? "not a generated-place giver" : place));
		if (q != null) {
			lines.add(ChatColor.GRAY + " Pools: " + ChatColor.WHITE + (q.getPools().isEmpty() ? "none" : String.join(", ", q.getPools())));
			lines.add(ChatColor.GRAY + " Fixed quests: " + ChatColor.WHITE + (q.getQuests().isEmpty() ? "none" : String.join(", ", q.getQuests())));
		}
		lines.send(player);
		return true;
	}

	private void here(Player player, AnchorGivers givers, PlaceRef place) {
		List<NPC> npcs = givers.npcsOf(AnchorGivers.placeKey(place));
		AnchorGivers.PlaceState state = givers.state(place);
		Chat.Lines lines = Chat.lines();
		lines.add(ChatColor.GOLD + place.name() + ChatColor.GRAY + " (" + place.type() + "): " + ChatColor.WHITE + npcs.size() + "/"
				+ givers.cap(place) + " quest givers" + ChatColor.GRAY
				+ (state == null ? ", nobody has been here yet" : state.done ? ", finished" : ", still filling (" + state.attempts + " tries)"));
		for (NPC npc : npcs) {
			QuestNPC q = npc.getTraitNullable(QuestNPC.class);
			lines.add(ChatColor.YELLOW + " " + npc.getName() + ChatColor.GRAY + " #" + npc.getId()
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
		lines.add(ChatColor.GRAY + " NPC spots so far (" + spots.size() + "): " + (parts.isEmpty() ? "none" : String.join(", ", parts)));
		lines.send(player);
	}

	private void list(Player player, AnchorGivers givers) {
		Map<String, List<NPC>> all = givers.allNpcs();
		if (all.isEmpty()) {
			Chat.warn(player, "No quest givers have been created in generated places yet.");
			return;
		}
		List<ListMenu.Entry> entries = new ArrayList<>();
		for (Map.Entry<String, List<NPC>> e : all.entrySet()) {
			List<String> lore = new ArrayList<>();
			Location at = null;
			for (NPC npc : e.getValue()) {
				lore.add(ChatColor.YELLOW + npc.getName() + ChatColor.DARK_GRAY + " #" + npc.getId()
						+ (npc.isSpawned() ? "" : ChatColor.GRAY + " (not spawned)"));
				if (at == null) {
					at = npc.isSpawned() ? npc.getEntity().getLocation() : npc.getStoredLocation();
				}
			}
			String title = ChatColor.GOLD + placeName(e.getKey(), at);
			ListMenu.Entry entry;
			if (at != null) {
				lore.add("");
				lore.add(ChatColor.DARK_GRAY + "Click to teleport to " + e.getValue().get(0).getName());
				Location target = at;
				entry = new ListMenu.Entry(ListMenu.icon(Material.BELL, title, lore), (p, click) -> {
					p.closeInventory();
					p.teleport(target);
				});
			} else {
				entry = new ListMenu.Entry(ListMenu.icon(Material.BELL, title, lore));
			}
			entries.add(entry);
		}
		new ListMenu("Quest giver places", entries, List.of(ChatColor.GRAY + "Click a place to teleport to its first giver.")).open(player);
	}

	/**
	 * @param key A place key, e.g. "newworld/settlement:123".
	 * @param near Where one of its givers is (to find the place again), or null.
	 * @return The place's name, type and world, e.g. "Ashford (village) - newworld", or the key if it can't be found.
	 */
	private String placeName(String key, Location near) {
		int slash = key.lastIndexOf('/');
		int colon = key.lastIndexOf(':');
		if (Locations.world(near) == null || slash < 0 || colon < slash) {
			return key;
		}
		try {
			PlaceKind kind = PlaceKind.valueOf(key.substring(slash + 1, colon).toUpperCase(Locale.ROOT));
			long id = Long.parseLong(key.substring(colon + 1));
			return si.getPlaces().find(near.getWorld(), kind, id, near.getBlockX(), near.getBlockZ())
					.map(p -> p.name() + ChatColor.GRAY + " (" + p.type() + ") - " + near.getWorld().getName()).orElse(key);
		} catch (IllegalArgumentException ex) {
			return key; // not a key we know how to read (NumberFormatException is one too)
		}
	}

	private void help(Player player) {
		Chat.block(player,
				Chat.title("Quest givers in generated places"),
				Chat.cmd("/sg givers here", "Givers of the town or site you're in."),
				Chat.cmd("/sg givers fill [max]", "Create its missing givers now. max puts one at every NPC spot in loaded chunks, ignoring the cap."),
				Chat.cmd("/sg givers reset", "Remove them. New ones come on the next visit."),
				Chat.cmd("/sg givers clear", "Remove them for good."),
				Chat.cmd("/sg givers chests", "Link their building chests (locked until their quests are done)."),
				Chat.cmd("/sg givers list", "Browse every place with givers."));
	}
}
