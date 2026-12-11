package io.github.willywonka125.SignolegisRPG.handlers;

import java.util.List;
import java.util.Optional;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceKind;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceRef;
import io.github.willywonka125.SignolegisRPG.integration.places.Places;
import io.github.willywonka125.SignolegisRPG.quests.QuestManager;
import io.github.willywonka125.SignolegisRPG.quests.objectives.EnterObjective;

/**
 * ENTER objectives: once a second, checks which generated places each player is in, for players whose
 * current stage has an unfinished ENTER objective. Checking (rather than waiting for "entered" events)
 * also counts players who are already in the place when the stage starts.
 */
public class PlaceProgressTracker {

	private static final long PERIOD_TICKS = 20L;

	private final Signolegis si;

	public PlaceProgressTracker(Signolegis instance) {
		si = instance;
	}

	/** Starts the repeating check (does nothing if no generated places are available). */
	public void start() {
		if (!si.getPlaces().isAvailable()) {
			return;
		}
		Bukkit.getScheduler().runTaskTimer(si, () -> {
			for (Player p : Bukkit.getOnlinePlayers()) {
				check(p);
			}
		}, PERIOD_TICKS, PERIOD_TICKS);
	}

	private void check(Player player) {
		Places places = si.getPlaces();
		if (!places.isActive(player.getWorld())) {
			return;
		}
		QuestManager qm = si.getQuestManager();
		Lookup lookup = new Lookup(places, player);
		qm.addProgress(player, EnterObjective.class, o -> {
			if (o.getPlace() == PlaceKind.BUILDING) {
				Optional<PlaceRef> building = lookup.building();
				return building.isPresent() && o.matches(building.get()) ? 1 : 0;
			}
			return o.matchesAny(lookup.places()) ? 1 : 0;
		});
	}

	/**
	 * Where one player is, looked up only if an unfinished ENTER objective asks (addProgress doesn't call
	 * the function otherwise), and at most once per check. The building lookup is the slower one, so it
	 * is separate from the other places.
	 */
	private static final class Lookup {
		private final Places places;
		private final Player player;
		private List<PlaceRef> here;
		private Optional<PlaceRef> building;

		Lookup(Places places, Player player) {
			this.places = places;
			this.player = player;
		}

		List<PlaceRef> places() {
			if (here == null) {
				here = places.placesAt(player.getLocation());
			}
			return here;
		}

		Optional<PlaceRef> building() {
			if (building == null) {
				building = places.buildingAt(player.getLocation());
			}
			return building;
		}
	}
}
