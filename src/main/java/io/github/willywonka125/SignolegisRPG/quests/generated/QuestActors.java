package io.github.willywonka125.SignolegisRPG.quests.generated;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.givers.AnchorGivers;
import io.github.willywonka125.SignolegisRPG.givers.AnchorNpc;
import io.github.willywonka125.SignolegisRPG.integration.places.AnchorRef;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceKind;
import io.github.willywonka125.SignolegisRPG.util.QuestNPC;
import net.citizensnpcs.api.CitizensAPI;
import net.citizensnpcs.api.npc.NPC;

/**
 * The NPCs a generated quest uses for its people: finding one that already lives there, or making one. A made
 * NPC gets its id at once but only appears when someone doing the quest comes near (its spot may not have
 * generated yet). It's removed once the quest is deleted.
 */
final class QuestActors {

	/** NPC data: the id of the quest it was made for. */
	private static final String QUEST = "sg-quest-actor";
	private static final String PLACED = "sg-quest-placed";
	private static final int APPEAR_WITHIN = 64;

	/**
	 * A made NPC and where it belongs.
	 *
	 * @param x the building's door, or the town's middle
	 * @param place the town's place id, or 0
	 * @param building true = stand at (x, z); false = anywhere in the town
	 */
	record Actor(int npc, int x, int z, long place, boolean building) {

		void write(ConfigurationSection s) {
			s.set("npc", npc);
			s.set("x", x);
			s.set("z", z);
			s.set("place", place);
			s.set("building", building);
		}

		static List<Actor> load(ConfigurationSection s) {
			List<Actor> out = new ArrayList<>();
			if (s != null) {
				for (String key : s.getKeys(false)) {
					out.add(new Actor(s.getInt(key + ".npc", -1), s.getInt(key + ".x"), s.getInt(key + ".z"), s.getLong(key + ".place"),
							s.getBoolean(key + ".building")));
				}
			}
			return out;
		}
	}

	private QuestActors() { }

	/** @return An NPC with a fitting job within radius of (x, z) (and, if key isn't null, in that place), or null. */
	static NPC existing(Signolegis si, PersonSpec spec, World world, int x, int z, int radius, String key, Set<Integer> taken,
			Random random) {
		List<NPC> found = new ArrayList<>();
		for (NPC npc : CitizensAPI.getNPCRegistry()) {
			QuestNPC giver = npc.getTraitNullable(QuestNPC.class);
			AnchorNpc resident = npc.getTraitNullable(AnchorNpc.class);
			if (taken.contains(npc.getId()) || (resident == null && (giver == null || giver.isEmpty()))) {
				continue;
			}
			Location at = npc.isSpawned() ? npc.getEntity().getLocation() : npc.getStoredLocation();
			if (at == null || !world.equals(at.getWorld()) || Math.hypot(at.getX() - x, at.getZ() - z) > radius) {
				continue;
			}
			if (!spec.pools().isEmpty()) {
				boolean fits = giver != null && giver.getPools().stream().anyMatch(p -> spec.pools().contains(p.toLowerCase(Locale.ROOT)));
				fits |= resident != null && spec.pools().contains(resident.getJob().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_"));
				if (!fits) {
					continue;
				}
			}
			if (key != null && si.getPlaces().placesAt(at).stream().noneMatch(p -> p.key().equals(key))) {
				continue;
			}
			found.add(npc);
		}
		return found.isEmpty() ? null : found.get(random.nextInt(found.size()));
	}

	/** @return A new NPC, not yet standing anywhere, or null if Citizens refused. */
	static NPC create(Signolegis si, PersonSpec spec, World world, int x, int z) {
		String job = spec.pools().isEmpty() ? spec.id() : spec.pools().get(0);
		NPC npc = si.getAnchorGivers().createActor(job, new Location(world, x + 0.5, 64, z + 0.5));
		if (npc != null) {
			npc.data().setPersistent(QUEST, "new");
		}
		return npc;
	}

	static void assign(List<Actor> actors, String questId) {
		for (Actor a : actors) {
			NPC npc = CitizensAPI.getNPCRegistry().getById(a.npc());
			if (npc != null) {
				npc.data().setPersistent(QUEST, questId);
			}
		}
	}

	/** Puts the actors of a quest into the world where a player doing it is close. */
	static void appear(Signolegis si, World world, List<Actor> actors, List<Player> near) {
		for (Actor a : actors) {
			NPC npc = CitizensAPI.getNPCRegistry().getById(a.npc());
			if (npc == null || npc.data().get(PLACED, false) || npc.data().get(QUEST) == null
					|| !world.isChunkLoaded(a.x() >> 4, a.z() >> 4)
					|| near.stream().noneMatch(p -> p.getWorld().equals(world)
							&& Math.hypot(p.getLocation().getX() - a.x(), p.getLocation().getZ() - a.z()) <= (a.building() ? APPEAR_WITHIN : 2 * APPEAR_WITHIN))) {
				continue;
			}
			Location spot = spot(si, world, a);
			if (spot != null && npc.spawn(spot)) {
				npc.data().setPersistent(PLACED, true);
			}
		}
	}

	/** A spot inside the building or town the world generator marked for NPCs, else one on the ground. */
	private static Location spot(Signolegis si, World world, Actor a) {
		if (a.place() > 0) {
			List<AnchorRef> all = si.getPlaces().anchorsOf(world, PlaceKind.SETTLEMENT, a.place(), null);
			if (all.isEmpty()) {
				// A countryside site, volcano or world tree rather than a town.
				all = si.getPlaces().anchorsOf(world, PlaceKind.SITE, a.place(), null);
			}
			List<AnchorRef> anchors = all.stream()
					.filter(r -> !a.building() || Math.hypot(r.x() - a.x(), r.z() - a.z()) <= 10).toList();
			// Indoor spots first, then a doorway; never a roof if the place has either.
			java.util.Comparator<AnchorRef> order = java.util.Comparator.<AnchorRef>comparingInt(r -> r.role().equals("ENTRANCE") ? 1 : 0)
					.thenComparingDouble(r -> Math.hypot(r.x() - a.x(), r.z() - a.z()));
			for (AnchorRef r : anchors.stream()
					.filter(r -> r.role().equals("NPC") || r.role().equals("INTERIOR") || r.role().equals("ENTRANCE"))
					.sorted(order).toList()) {
				if (!world.isChunkLoaded(r.x() >> 4, r.z() >> 4)) {
					continue;
				}
				Location safe = AnchorGivers.safeSpot(new Location(world, r.x() + 0.5, r.y(), r.z() + 0.5));
				if (safe != null) {
					return safe;
				}
			}
		}
		for (int r = 0; r <= 3; r++) {
			for (int dx = -r; dx <= r; dx++) {
				for (int dz = -r; dz <= r; dz++) {
					int x = a.x() + dx, z = a.z() + dz;
					if (!world.isChunkLoaded(x >> 4, z >> 4)) {
						continue;
					}
					int y = world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES) + 1;
					Location safe = AnchorGivers.safeSpot(new Location(world, x + 0.5, y, z + 0.5));
					if (safe != null) {
						return safe;
					}
				}
			}
		}
		return null;
	}

	/** Removes a made NPC (never any other NPC, even if it now has the same id). */
	static void destroy(Actor a) {
		NPC npc = CitizensAPI.getNPCRegistry().getById(a.npc());
		if (npc != null && npc.data().get(QUEST) != null) {
			npc.destroy();
		}
	}

	/** Removes made NPCs whose quest is gone (e.g. the server stopped before they were removed). */
	static void removeOrphans(Set<String> questIds) {
		List<NPC> gone = new ArrayList<>();
		for (NPC npc : CitizensAPI.getNPCRegistry()) {
			Object quest = npc.data().get(QUEST);
			if (quest != null && !questIds.contains(quest.toString())) {
				gone.add(npc);
			}
		}
		gone.forEach(NPC::destroy);
	}
}
