package io.github.willywonka125.SignolegisRPG.integration.places;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.bukkit.Location;
import org.bukkit.World;

/**
 * Used when no generated places are available (SettlementsWorldGen missing, too old or switched off):
 * every question gets an empty answer, so quests that need places simply aren't possible.
 */
public class NoPlaces implements Places {

	private final String reason;

	/** @param reason Why there are no places, shown to admins (e.g. "SettlementsWorldGen is not installed"). */
	public NoPlaces(String reason) {
		this.reason = reason;
	}

	@Override
	public boolean isAvailable() {
		return false;
	}

	@Override
	public String describe() {
		return "off: " + reason;
	}

	@Override
	public boolean isActive(World world) {
		return false;
	}

	@Override
	public List<PlaceRef> placesAt(Location loc) {
		return List.of();
	}

	@Override
	public Optional<PlaceRef> buildingAt(Location loc) {
		return Optional.empty();
	}

	@Override
	public Optional<PlaceRef> find(World world, PlaceKind kind, long id, int nearX, int nearZ) {
		return Optional.empty();
	}

	@Override
	public List<PlaceRef> near(World world, PlaceKind kind, int x, int z, int radius) {
		return List.of();
	}

	@Override
	public List<AnchorRef> anchorsOf(World world, PlaceKind kind, long id, String role) {
		return List.of();
	}

	@Override
	public List<AnchorRef> anchorsNear(Location loc, int radius, String role) {
		return List.of();
	}

	@Override
	public Map<String, Integer> plannedBuildings(World world, long settlementId) {
		return Map.of();
	}
}
