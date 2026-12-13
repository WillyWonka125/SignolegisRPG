package io.github.willywonka125.SignolegisRPG.integration.swg;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

import io.github.willywonka125.SignolegisRPG.worldgen.api.AnchorInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.AnchorRole;
import io.github.willywonka125.SignolegisRPG.worldgen.api.CountrysideInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.DungeonInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.PlannedBuilding;
import io.github.willywonka125.SignolegisRPG.worldgen.api.PoiInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.PoiKind;
import io.github.willywonka125.SignolegisRPG.worldgen.api.SettlementInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.SettlementsAPI;
import io.github.willywonka125.SignolegisRPG.worldgen.api.SiteState;
import io.github.willywonka125.SignolegisRPG.worldgen.api.VolcanoInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.WorldTreeInfo;
import io.github.willywonka125.SignolegisRPG.integration.places.AnchorRef;
import io.github.willywonka125.SignolegisRPG.integration.places.BuildingRef;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceKind;
import io.github.willywonka125.SignolegisRPG.integration.places.PlaceRef;
import io.github.willywonka125.SignolegisRPG.integration.places.Places;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * {@link Places} on top of the SettlementsWorldGen API. The only class (with {@link SwgEvents}) that
 * uses the worldgen package's types.
 */
class SwgPlaces implements Places {

	/** How far to look for a volcano, site or world tree around a remembered centre in {@link #find}. */
	private static final int FIND_RADIUS = 512;
	/** Buildings whose door is this close are checked in {@link #buildingAt}; enough for the biggest (castles). */
	private static final int BUILDING_SEARCH = 80;

	private final SettlementsAPI api;
	private final String version;
	/** Lower-case world names from swg.worlds in config.yml; empty = every generated world. */
	private final Set<String> worlds;

	SwgPlaces(SettlementsAPI api, String version, Set<String> worlds) {
		this.api = api;
		this.version = version;
		this.worlds = worlds;
	}

	@Override
	public boolean isAvailable() {
		return true;
	}

	@Override
	public String describe() {
		return "world generator" + (worlds.isEmpty() ? ", all of its worlds" : ", worlds " + String.join(", ", worlds));
	}

	@Override
	public boolean isActive(World world) {
		return world != null && api.isManagedWorld(world)
				&& (worlds.isEmpty() || worlds.contains(world.getName().toLowerCase(Locale.ROOT)));
	}

	/** Same as {@link #isActive(World)}, for the world ids in swg's records. */
	boolean isActive(UUID worldId) {
		return isActive(Bukkit.getWorld(worldId));
	}

	@Override
	public List<PlaceRef> placesAt(Location loc) {
		World w = loc.getWorld();
		if (!isActive(w)) {
			return List.of();
		}
		int x = loc.getBlockX(), y = loc.getBlockY(), z = loc.getBlockZ();
		List<PlaceRef> out = new ArrayList<>();
		api.settlementAt(w, x, z).filter(SettlementInfo::exists).ifPresent(s -> out.add(ref(s)));
		api.dungeonAt(w, x, y, z).ifPresent(d -> out.add(ref(d)));
		api.volcanoAt(w, x, z).filter(v -> v.onCone(x, z)).ifPresent(v -> out.add(ref(v)));
		api.siteAt(w, x, z).ifPresent(s -> out.add(ref(s)));
		api.worldTreeAt(w, x, z).ifPresent(t -> out.add(ref(t)));
		return out;
	}

	@Override
	public Optional<PlaceRef> buildingAt(Location loc) {
		World w = loc.getWorld();
		if (!isActive(w)) {
			return Optional.empty();
		}
		int x = loc.getBlockX(), y = loc.getBlockY(), z = loc.getBlockZ();
		PoiInfo best = null;
		long bestVolume = Long.MAX_VALUE;
		for (PoiInfo p : api.poisNear(w, x, y, z, BUILDING_SEARCH)) {
			if (!p.contains(x, y, z)) {
				continue;
			}
			long volume = (long) (p.max().x() - p.min().x() + 1) * (p.max().y() - p.min().y() + 1) * (p.max().z() - p.min().z() + 1);
			if (volume < bestVolume) {
				best = p;
				bestVolume = volume;
			}
		}
		return best == null ? Optional.empty() : Optional.of(ref(w, best));
	}

	@Override
	public Optional<PlaceRef> find(World w, PlaceKind kind, long id, int nearX, int nearZ) {
		if (!isActive(w)) {
			return Optional.empty();
		}
		return switch (kind) {
		case SETTLEMENT -> api.settlement(w, id, nearX, nearZ).filter(SettlementInfo::exists).map(this::ref);
		case DUNGEON -> api.dungeon(w, id, nearX, nearZ).map(this::ref);
		case VOLCANO -> api.volcanoesNear(w, nearX, nearZ, FIND_RADIUS).stream().filter(v -> v.id() == id).findFirst().map(this::ref);
		case SITE -> api.countrysideNear(w, nearX, nearZ, FIND_RADIUS).stream().filter(s -> s.id() == id).findFirst().map(this::ref);
		case WORLD_TREE -> api.worldTreesNear(w, nearX, nearZ, FIND_RADIUS).stream().filter(t -> t.id() == id).findFirst().map(this::ref);
		case BUILDING -> api.poi(w, id).map(p -> ref(w, p));
		};
	}

	@Override
	public List<PlaceRef> near(World w, PlaceKind kind, int x, int z, int radius) {
		if (!isActive(w) || radius <= 0) {
			return List.of();
		}
		return switch (kind) {
		case SETTLEMENT -> api.settlementsNear(w, x, z, radius).stream().filter(SettlementInfo::exists).map(this::ref).toList();
		case DUNGEON -> api.dungeonsNear(w, x, z, radius).stream().map(this::ref).toList();
		// Sites, volcanoes and trees that failed to build (bad ground) are left out.
		case VOLCANO -> api.volcanoesNear(w, x, z, radius).stream().filter(v -> notFailed(w, v.id())).map(this::ref).toList();
		case SITE -> api.countrysideNear(w, x, z, radius).stream().filter(c -> notFailed(w, c.id())).map(this::ref).toList();
		case WORLD_TREE -> api.worldTreesNear(w, x, z, radius).stream().filter(t -> notFailed(w, t.id())).map(this::ref).toList();
		case BUILDING -> List.of();
		};
	}

	/** Settlements being surveyed for quests right now; each loads a few dozen chunks. */
	private final Set<Long> surveying = new java.util.HashSet<>();
	private static final int SURVEYS_AT_ONCE = 3;

	@Override
	public boolean isSurveyed(PlaceRef place) {
		World w = Bukkit.getWorld(place.world());
		return place.kind() != PlaceKind.SETTLEMENT || w != null && api.settlement(w, place.id(), place.x(), place.z())
				.map(s -> s.state() == SettlementInfo.SurveyState.SURVEYED).orElse(false);
	}

	@Override
	public void survey(PlaceRef place) {
		World w = Bukkit.getWorld(place.world());
		if (w == null || place.kind() != PlaceKind.SETTLEMENT || surveying.size() >= SURVEYS_AT_ONCE || !surveying.add(place.id())) {
			return;
		}
		api.ensureSurveyed(w, place.id()).whenComplete((s, failed) -> surveying.remove(place.id()));
	}

	private boolean notFailed(World w, long siteId) {
		return api.siteState(w, siteId) != SiteState.FAILED;
	}

	@Override
	public List<AnchorRef> anchorsNear(Location loc, int radius, String role) {
		World w = loc.getWorld();
		if (!isActive(w)) {
			return List.of();
		}
		Optional<AnchorRole> r = role(role);
		if (role != null && r.isEmpty()) {
			return List.of(); // a role this version of the generator doesn't have
		}
		List<AnchorRef> out = new ArrayList<>();
		for (AnchorInfo a : api.anchorsNear(w, loc.getBlockX(), loc.getBlockY(), loc.getBlockZ(), radius, r.orElse(null))) {
			out.add(ref(w, a));
		}
		return out;
	}

	@Override
	public List<AnchorRef> anchorsOf(World w, PlaceKind kind, long id, String role) {
		if (!isActive(w)) {
			return List.of();
		}
		Optional<AnchorRole> r = role(role);
		if (role != null && r.isEmpty()) {
			return List.of();
		}
		List<PoiInfo> pois = switch (kind) {
			case SETTLEMENT -> api.pois(w, id);
			case SITE, VOLCANO, WORLD_TREE -> api.poisOfSite(w, id);
			case DUNGEON, BUILDING -> List.of();
		};
		List<AnchorRef> out = new ArrayList<>();
		for (PoiInfo p : pois) {
			for (AnchorInfo a : r.isPresent() ? p.anchors(r.get()) : p.anchors()) {
				out.add(ref(w, a));
			}
		}
		return out;
	}

	@Override
	public List<AnchorRef> spotsOf(PlaceRef place, String role) {
		World w = Bukkit.getWorld(place.world());
		if (w == null || !isActive(w)) {
			return List.of();
		}
		List<AnchorRef> out = new ArrayList<>();
		boolean boss = "BOSS_SPAWN".equalsIgnoreCase(role);
		boolean hide = "HIDING_SPOT".equalsIgnoreCase(role);
		if (place.kind() == PlaceKind.DUNGEON) {
			api.dungeon(w, place.id(), place.x(), place.z()).ifPresent(d -> {
				if (boss) {
					out.add(spot("BOSS_SPAWN", "boss dais", w, d.bossSpawn().x(), d.bossSpawn().y(), d.bossSpawn().z()));
				}
				if (hide) {
					d.chests().forEach(c -> out.add(spot("HIDING_SPOT", "loot chest", w, c.pos().x(), c.pos().y() + 1, c.pos().z())));
				}
			});
			return out;
		}
		if (place.kind() == PlaceKind.VOLCANO) {
			api.volcanoesNear(w, place.x(), place.z(), FIND_RADIUS).stream().filter(v -> v.id() == place.id()).findFirst().ifPresent(v -> {
				if (boss) {
					out.add(spot("BOSS_SPAWN", "boss dais", w, v.bossSpawn().x(), v.bossSpawn().y(), v.bossSpawn().z()));
				}
				if (hide) {
					v.chests().forEach(c -> out.add(spot("HIDING_SPOT", "loot chest", w, c.pos().x(), c.pos().y() + 1, c.pos().z())));
				}
			});
		}
		out.addAll(anchorsOf(w, place.kind(), place.id(), role));
		return out;
	}

	private static AnchorRef spot(String role, String hint, World w, int x, int y, int z) {
		return new AnchorRef(role, hint, w.getName(), x, y, z, 0);
	}

	private static Optional<AnchorRole> role(String role) {
		if (role == null) {
			return Optional.empty();
		}
		try {
			return Optional.of(AnchorRole.valueOf(role.toUpperCase(Locale.ROOT)));
		} catch (IllegalArgumentException ex) {
			return Optional.empty();
		}
	}

	private static AnchorRef ref(World w, AnchorInfo a) {
		return new AnchorRef(a.role().name(), a.hint(), w.getName(), a.pos().x(), a.pos().y(), a.pos().z(), a.poiId());
	}

	@Override
	public Map<String, Integer> plannedBuildings(World w, long settlementId) {
		if (!isActive(w)) {
			return Map.of();
		}
		Map<String, Integer> counts = new TreeMap<>();
		for (PlannedBuilding b : api.plannedBuildings(w, settlementId)) {
			counts.merge(b.kind().name(), 1, Integer::sum);
		}
		return counts;
	}

	@Override
	public List<BuildingRef> buildingsOf(World w, long settlementId) {
		if (!isActive(w)) {
			return List.of();
		}
		return api.plannedBuildings(w, settlementId).stream()
				.map(b -> new BuildingRef(b.kind().name().toLowerCase(Locale.ROOT), b.name(), b.feature(), b.x(), b.z()))
				.toList();
	}

	// -- Conversions to SignolegisRPG's records ------

	private static String worldName(UUID worldId) {
		World w = Bukkit.getWorld(worldId);
		return w != null ? w.getName() : worldId.toString();
	}

	PlaceRef ref(SettlementInfo s) {
		return new PlaceRef(PlaceKind.SETTLEMENT, s.id(), worldName(s.worldId()), s.name(), s.type(), s.centerX(), s.centerZ(), 0,
				s.ruined());
	}

	PlaceRef ref(DungeonInfo d) {
		return new PlaceRef(PlaceKind.DUNGEON, d.id(), worldName(d.worldId()), d.name(), d.theme(),
				(d.min().x() + d.max().x()) / 2, (d.min().z() + d.max().z()) / 2, d.tier(), false);
	}

	PlaceRef ref(VolcanoInfo v) {
		return new PlaceRef(PlaceKind.VOLCANO, v.id(), worldName(v.worldId()), v.name(), "volcano", v.center().x(), v.center().z(),
				v.tier(), false);
	}

	PlaceRef ref(CountrysideInfo s) {
		return new PlaceRef(PlaceKind.SITE, s.id(), worldName(s.worldId()), s.name(), s.type(), s.centerX(), s.centerZ(), 0, false);
	}

	/** A building; ruined if it belongs to a ruined settlement (or is a lone ruin). */
	PlaceRef ref(World w, PoiInfo p) {
		boolean ruined = p.kind() == PoiKind.RUIN || (p.settlementId() != 0
				&& api.settlement(w, p.settlementId(), p.entrance().x(), p.entrance().z()).map(SettlementInfo::ruined).orElse(false));
		String name = p.name().isEmpty() ? Text.pretty(p.kind().name()) : p.name();
		return new PlaceRef(PlaceKind.BUILDING, p.id(), w.getName(), name, p.kind().name().toLowerCase(Locale.ROOT),
				p.entrance().x(), p.entrance().z(), 0, ruined, p.feature());
	}

	PlaceRef ref(WorldTreeInfo t) {
		return new PlaceRef(PlaceKind.WORLD_TREE, t.id(), worldName(t.worldId()), t.name(), "world_tree", t.center().x(),
				t.center().z(), 0, false);
	}
	@Override
	public List<Location> buildingChests(World w, long poiId) {
		if (poiId == 0 || !isActive(w)) {
			return List.of();
		}
		List<Location> out = new ArrayList<>();
		api.poi(w, poiId).ifPresent(p -> p.chests().forEach(c -> out.add(new Location(w, c.pos().x(), c.pos().y(), c.pos().z()))));
		return out;
	}
}
