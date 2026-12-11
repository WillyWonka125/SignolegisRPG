# SettlementsWorldGen API: integration guide

For plugin authors (in particular the SignolegisRPG quest plugin) who want to place quests, NPCs,
items and bosses in the places SettlementsWorldGen generates. Covers API v0.10.0, which runs on
Spigot 26.3 and Paper 26.3.

The API is read-only. You can query what exists, react to events, and choose chest loot tables. You
can't change what the generator builds.

---

## 1. Mental model

### Planned vs generated

Everything the plugin builds falls into one of two groups:

| | Planned | Generated |
|---|---|---|
| What | Settlements (and the buildings in their plan), roads, dungeons, countryside sites, volcanoes, world trees | **Points of interest (POIs)**: each building, countryside site part, ruin, dungeon entrance, volcano and world tree, with its **quest anchors** and **loot chests** |
| Source | Computed from the world seed and config | Recorded as chunks generate, then saved to disk per world (along with which countryside sites failed to build) |
| Available | Anywhere, at any time, including land no one has explored yet | Only after the chunk containing it has generated |
| Cost | Cheap, pure math | In-memory index, with region files loaded from disk on demand |
| Threads | Safe from any thread | Thread-safe store (see section 9) |

A quest can **target a place nobody has visited yet**. Example: "Bring this to the innkeeper of
Ashford", where Ashford is 2,000 blocks away. You know the town's name, centre and size now, but its
inn building, and so the innkeeper's standing spot, only exists once a player gets near enough for
the chunks to generate. Design quests so they can wait for that moment; see `PoiGeneratedEvent`
and section 8.

### Worlds

Only worlds created with the SettlementsWorldGen generator have any of this. Every method returns
empty results for other worlds. Check with `api.isManagedWorld(world)`.

Saved data lives in `plugins/SignolegisRPG/worldgen/data/<world name>/`, tagged with the world's UID
and seed (`world.yml`). If a world is deleted and recreated under the same name, the old data is
moved aside to `data/<name>.stale-<date>` on first load, and the new world starts with no POIs.
So POI ids from a deleted world never come back. Quest data tied to a world should also be
discarded when the world's UID changes.

### IDs

Every object has a stable `long` id derived from the seed and its position:

- Settlement: hash of (seed, region)
- Dungeon: hash of (seed, dungeon region)
- Countryside site: hash of (seed, grid cell)
- Volcano and world tree: from the seed and their cell
- POI: hash of (seed, chunk, sequence number). It is saved, so it survives restarts.

IDs stay the same across restarts **as long as the world's seed and the `layout`, `dungeons`,
`countryside`, `volcanoes` and `world-trees` config sections don't change**. Changing those
sections in an existing world moves everything; the README warns server owners about this. It's
safe to store IDs in your quest data, but **store the coordinates too** (see section 8,
"Re-resolving by id").

---

## 2. Setup

### Get the API jar

From the SettlementsWorldGen project folder (`C:\Users\willi\Desktop\claude stuff\MC World Generator`):

```powershell
mvn install
```

This installs `dev.worldgen:settlements-worldgen:0.10.0` into the local Maven repository
(`~/.m2`). Then add it to your plugin's `pom.xml`:

```xml
<dependency>
    <groupId>dev.worldgen</groupId>
    <artifactId>settlements-worldgen</artifactId>
    <version>0.10.0</version>
    <scope>provided</scope>
</dependency>
```

- `provided`: don't shade it. At runtime the classes come from the installed plugin.
- The jar is compiled for **Java 25** (`maven.compiler.release` 25), so your plugin must also
  compile with JDK 25 or newer.
- Only `io.github.willywonka125.SignolegisRPG.worldgen.api` and `io.github.willywonka125.SignolegisRPG.worldgen.api.event` are public API.
  Everything else (`plan`, `gen`, `survey`, ...) is internal and may change without notice.

### plugin.yml

```yaml
depend: [SignolegisRPG]      # hard dependency
# or
softdepend: [SignolegisRPG]  # optional integration; check for null at runtime
```

SettlementsWorldGen uses `load: STARTUP`, so it's enabled before worlds load and before your plugin.

### Get the service

```java
SettlementsAPI api = SettlementsAPI.get();   // null if SettlementsWorldGen isn't installed
```

Or call `Bukkit.getServicesManager().load(SettlementsAPI.class)` directly. Get it in `onEnable`.
With a softdepend, guard all calls behind a null check and keep the API types out of classes
that load when it's missing, for example by putting the integration in its own class.

---

## 3. Data model

All records live in `io.github.willywonka125.SignolegisRPG.worldgen.api`. Coordinates are block coordinates.

### `BlockPos(int x, int y, int z)`
- `toLocation(World)`: the block centre (x+0.5, y, z+0.5), a good spot to stand or spawn.
- `distanceSquared(ox, oy, oz)`

### `SettlementInfo`
| Field | Meaning |
|---|---|
| `id`, `name` | e.g. "Ashford", or "Ruins of Coldmere" for ruins |
| `type` | config type: `hamlet`, `village`, `town`, `city`, `ruins`, ... |
| `style` | `VILLAGE`, `TOWN` or `CITY`: building style and size class |
| `ruined` | true for ruined settlements: ancient, stone only, no living NPCs |
| `worldId`, `centerX`, `centerZ` | plaza centre |
| `radiusChunks`, `minX..maxZ` | bounding box. The outline is irregular, so use `settlementAt` to test membership |
| `state` | `PLANNED` (not surveyed), `SURVEYED`, or `CANCELLED` (ground unsuitable, nothing built) |
| `baseY` | surveyed ground height at the plaza (`OptionalInt`) |

- `exists()` is false when the settlement is cancelled.
- `center(World)` returns the plaza location. **If the settlement isn't surveyed yet, this calls
  `world.getHighestBlockYAt`, which loads the chunk, so call it on the main thread only.**

### `PoiInfo`: a generated structure
| Field | Meaning |
|---|---|
| `id` | stable, saved to disk |
| `kind` | `PoiKind` (see section 6) |
| `settlementId` | owning settlement, or 0 |
| `dungeonId` | for `DUNGEON_ENTRANCE`: the dungeon it leads to, or 0 |
| `siteId` | owning countryside site, **volcano or world tree**, or 0 |
| `name` | "The Gilded Stag", "Tower of Aldric the Grey", the volcano or tree name, or "" |
| `min`, `max` | bounding box (inclusive) |
| `entrance` | standing spot just outside the door |
| `floorY` | floor block Y (players stand at `floorY + 1`) |
| `anchors` | `List<AnchorInfo>`; `anchors(AnchorRole)` filters by role |
| `chests` | `List<LootChestInfo>` |

`contains(x, y, z)` tests the bounding box.

### `AnchorInfo(AnchorRole role, BlockPos pos, String hint, long poiId)`
A standing spot (an air block with a floor under it) meant for quest content. `hint` is never null
(it may be ""). `poiId` is 0 for anchors that come from dungeons. See section 7.

### `LootChestInfo(BlockPos pos, String lootTable, long poiId, long dungeonId)`
`lootTable` is a namespaced key string such as `minecraft:chests/simple_dungeon`. For generated
chests it's the table chosen after your `LootResolver`. For planned dungeon and volcano chests
it's the default table.

### `DungeonInfo`
`id`, `name`, `theme` (`CRYPT` in stone brick, or `DEEP` in deepslate below Y 0), `tier` 1–5,
`min`/`max`, `entranceRoom`, `surfaceEntrancePlanned`, `bossSpawn`, `rooms`
(`Room(type, min, max)` where type is ENTRANCE, CORRIDOR, ROOM, SPAWNER, TREASURE or BOSS),
`chests`, and `spawners` (`Spawner(pos, entityType)`). Everything is known before generation.
Tier rises with depth and distance from 0,0. `contains(x,y,z)`.

Whether the surface stairway was actually built (it's skipped over water or inside settlements)
shows up as a `DUNGEON_ENTRANCE` POI with `dungeonId` set, once it has generated.

### `CountrysideInfo(id, type, name, worldId, centerX, centerZ)`
`type` is one of `inn`, `farmstead`, `windmill`, `cottage`, `wizard_tower`, `shrine`, `lookout`,
`stone_circle`, `graveyard`, `mine`, `bandit_camp` or `ruin`. The centre is the centre of the
site's main chunk. A site can **fail to build** if its ground is too steep or wet, or too close to a
cave mouth: `siteState(id)` tells you which. Its generated parts are `poisOfSite(id)`.

### `SiteState`
`PLANNED` (its chunk hasn't generated yet), `BUILT` (it has POIs) or `FAILED` (its chunk generated
but it couldn't be built). Works for countryside site, volcano and world tree ids. Failures are
recorded from v0.10.0 on. A site whose chunk generated earlier without being built stays `PLANNED`.
To catch those, combine `PLANNED` with `world.isChunkGenerated(centerX >> 4, centerZ >> 4)`.

### `VolcanoInfo`
`id`, `name`, `center` (crater centre at peak height), `radius` (cone foot; the ash ring reaches
about 1.45× further), `lavaLevel`, `tier` 4–5 (endgame), `shrine` (rim shrine standing spot),
`tubeEntrances` (lava tube mouths), `bossSpawn` (chamber island dais), `chests`, `spawners`.
Helpers: `distance(x, z)`, `onCone(x, z)`. Its POI (`PoiKind.VOLCANO`, `siteId` = volcano id) is
recorded when the crater-centre chunk generates.

### `WorldTreeInfo`
`id` (equals the `siteId` of its `WORLD_TREE` POI), `name`, `center` (trunk centre on the hollow's
floor), `trunkRadius`, `canopyRadius` (horizontal reach of canopy and roots), `topY`, `generated`,
and four standing spots: `entrance` (outside the doorway), `heart` (by the glowing heart; the
`heart of the tree` quest giver), `keeper` (across the hollow; the `keeper of the tree` NPC) and
`balcony` (top of the stair).

**x and z are always exact. Y values are estimates until `generated` is true**, because the floor
height comes from the ground at the trunk, which is only known once the tree generates. After that
they're exact and match the POI's anchors. Helpers: `distance(x, z)`, `underCanopy(x, z)`.

### `PlannedBuilding(PoiKind kind, int x, int z)`
One building in a settlement's plan: the plaza, castle, gatehouses and every lot, with the
approximate door position (no Y). Known before the settlement generates. **A planned building can
still be skipped where the ground turns out unsuitable**, so treat it as likely, not certain.

### `RoadInfo(fromSettlementId, toSettlementId, points, length)`
A polyline of `Point(x, z)` with no Y, because roads follow the ground. `pointAt(distance)` gives the
point that far along the road. Stretches over the ocean aren't built, and roads to cancelled
settlements aren't built at all.

---

## 4. Query methods

All take the `World` first. "Planned" methods are pure math and safe from any thread.

| Method | Returns | Notes |
|---|---|---|
| `isManagedWorld(w)` | boolean | |
| `settlementAt(w, x, z)` | `Optional<SettlementInfo>` | exact outline test; **includes cancelled ones**, so check `exists()` |
| `settlement(w, id)` | `Optional<SettlementInfo>` | fast for ids seen this session; otherwise scans about 20,000 blocks around 0,0 |
| `settlement(w, id, nearX, nearZ)` | `Optional<SettlementInfo>` | **use this after a restart**: scans about 5,000 blocks around the remembered position |
| `settlementsNear(w, x, z, r)` | list sorted by distance | by centre |
| `nearestSettlement(w, x, z, filter)` | Optional | searches about 64 regions (~40,000 blocks) out |
| `ensureSurveyed(w, id)` | `CompletableFuture<SettlementInfo>` | runs the terrain survey if needed (may generate a few chunks); **completes on the main thread** |
| `plannedBuildings(w, settlementId)` / `plannedBuildingKinds(w, settlementId)` | `List<PlannedBuilding>` / `Set<PoiKind>` | the plan, before generation: likely, not certain. Builds the town's layout on first call (a few ms), cached afterwards |
| `pois(w, settlementId)` | `List<PoiInfo>` | generated buildings so far; grows as the town generates |
| `poisNear(w, x, y, z, r)` | list | by entrance distance |
| `poi(w, poiId)` | Optional | |
| `anchorsNear(w, x, y, z, r, role)` | `List<AnchorInfo>` | role null = all roles |
| `lootChestsNear(w, x, y, z, r)` | list | generated building chests plus planned dungeon and volcano chests |
| `dungeonAt(w, x, y, z)` / `dungeon(w, id)` | Optional | `dungeon(id)` scans about 15,000 blocks around 0,0 for unseen ids |
| `dungeon(w, id, nearX, nearZ)` | Optional | scans about 2,500 blocks around the remembered position |
| `dungeonsNear(w, x, z, r)` / `nearestDungeon(w, x, z, filter)` | | |
| `countrysideNear(w, x, z, r)` / `nearestCountryside(w, x, z, filter)` | | e.g. `s -> s.type().equals("inn")` |
| `poisOfSite(w, siteId)` | list | countryside site, **volcano or world tree** id |
| `siteState(w, siteId)` | `SiteState` | `PLANNED`, `BUILT` or `FAILED` |
| `siteAt(w, x, z)` | `Optional<CountrysideInfo>` | the built site the column is on: inside the horizontal footprint of one of its POIs, or within 4 blocks of it (the same rule as `SiteEnterEvent`) |
| `volcanoAt(w, x, z)` / `volcanoesNear` / `nearestVolcano(w, x, z, maxBlocks, filter)` | | |
| `worldTreeAt(w, x, z)` | `Optional<WorldTreeInfo>` | the tree whose canopy covers the column |
| `worldTreesNear(w, x, z, r)` / `nearestWorldTree(w, x, z, maxBlocks[, filter])` | | trunk within `r`, nearest first |
| `roadsNear(w, x, z, r)` / `roadsOf(w, settlementId)` | `List<RoadInfo>` | |
| `registerLootResolver(plugin, resolver)` / `unregisterLootResolvers(plugin)` | | see section 5 |

---

## 5. Events and the loot hook

All events are in `io.github.willywonka125.SignolegisRPG.worldgen.api.event` and **fire on the main thread**.

| Event | When | Getters |
|---|---|---|
| `PoiGeneratedEvent` | A POI finished generating, shortly after its chunk did | `getWorld()`, `getPoi()` |
| `SettlementSurveyedEvent` | A settlement got its base height, or was cancelled | `getWorld()`, `getSettlement()` |
| `SettlementEnterEvent` / `SettlementLeaveEvent` | Player crossed a settlement outline (checked every 0.5 s; leave also fires on teleport, world change or quit). Enter is never fired for cancelled settlements | `getPlayer()`, `getSettlement()` |
| `DungeonEnterEvent` / `DungeonLeaveEvent` | Player entered or left a dungeon's bounds | `getPlayer()`, `getDungeon()` |
| `VolcanoEnterEvent` / `VolcanoLeaveEvent` | Player stepped onto or off a volcano cone | `getPlayer()`, `getVolcano()` |
| `SiteEnterEvent` / `SiteLeaveEvent` | Player came onto or left a **built** countryside site: inside the horizontal footprint of one of its POIs (buildings, fields, camp) or within 4 blocks of it | `getPlayer()`, `getSite()` |
| `WorldTreeEnterEvent` / `WorldTreeLeaveEvent` | Player came under or left a world tree's canopy (`canopyRadius` from the trunk centre) | `getPlayer()`, `getTree()` |

All the enter and leave events are checked every 10 ticks. Leave also fires on teleport, world
change or quit.

`PoiGeneratedEvent` notes:
- It fires for every POI kind, including countryside parts, dungeon entrances, volcanoes and world
  trees. Use `poi.siteId()`, `poi.settlementId()` and `poi.kind()` to route it.
- It fires **once per POI**, and **only while your plugin is enabled**, and only for **newly
  generated** chunks. A regenerated chunk records its POIs again, but they're already known, so no
  second event. POIs that already existed must be queried (`pois`, `poisNear`, `poisOfSite`).
- The chunk is usually still loaded, but check `world.isChunkLoaded(...)` before editing blocks or
  spawning entities.
- A large building can straddle chunks. The event fires once, when it is recorded. Some of its
  blocks, such as a chest across the chunk border, may only be placed when the neighbouring chunk
  generates.

### Loot hook

```java
api.registerLootResolver(this, ctx -> ...);   // return a NamespacedKey, or null to keep the default
```

- Runs for every chest **generated from now on**, in building, ruin, dungeon and volcano chests.
  It does not change existing chests.
- Resolvers run in registration order, and the first non-null answer wins. They're removed
  automatically when your plugin disables.
- **Called on world-generation threads, possibly concurrently.** Be fast and thread-safe. Don't
  touch the world, entities, scoreboards or most of the Bukkit API. Read only immutable or
  concurrent data (for example a pre-built `ConcurrentHashMap` of "dungeon id → quest relic table").
- The returned table must exist (a datapack or vanilla table), or the default is used.
- `LootContext` fields:
  - `worldId`, `worldName`, `x`, `y`, `z`
  - `source`: `SETTLEMENT`, `RUIN`, `DUNGEON` or `VOLCANO`
  - `defaultTable`
  - `poiKind`, `settlementType`, `settlementId`
  - `dungeonId`, `dungeonTier` (also the volcano tier)
  - `dungeonRoom`: ROOM, SPAWNER, TREASURE or BOSS; for volcanoes TUBE or CHAMBER

---

## 6. POI kinds

| Group | `PoiKind` values | Owner fields |
|---|---|---|
| Settlement buildings | `HOUSE`, `INN`, `LIBRARY`, `SHOP`, `APARTMENT`, `WAREHOUSE`, `CHURCH`, `BLACKSMITH`, `BARN`, `MARKET_HALL`, `TOWER`, `MONUMENT`, `FARM`, `PARK`, `PLAZA`, `CASTLE`, `GATEHOUSE`, `GARDEN` | `settlementId` |
| Wilderness | `RUIN` (lone ruined cottage or watchtower), `DUNGEON_ENTRANCE` (surface crypt) | `RUIN` may also belong to a countryside `ruin` site; `DUNGEON_ENTRANCE` has `dungeonId` |
| Countryside | `ROADSIDE_INN`, `FARMSTEAD`, `FARM_FIELD`, `WINDMILL`, `COTTAGE`, `WIZARD_TOWER`, `SHRINE`, `LOOKOUT`, `STONE_CIRCLE`, `GRAVEYARD`, `MINE`, `BANDIT_CAMP` | `siteId` = `CountrysideInfo.id`. A farmstead has several POIs: the house plus field chunks |
| Volcano | `VOLCANO` | `siteId` = `VolcanoInfo.id` |
| World tree | `WORLD_TREE` | `siteId` = tree id, `name` = tree name ("the Whispering Hometree") |

Buildings in **ruined** settlements are recorded with their normal kinds and `settlementId`, but
everything perishable has decayed. Chests on the ground floor became brushable suspicious gravel or
sand, which keeps its loot table.

---

## 7. Quest anchors

`AnchorRole` values and the `hint` strings the generator uses today. Treat hints as descriptive
labels: new ones may be added, so match the ones you care about and handle unknown hints gracefully.

| Role | Meaning | Hints in use |
|---|---|---|
| `ENTRANCE` | just outside a door; also every lava tube mouth | "" or `lava tube N` |
| `INTERIOR` | open floor inside | various, e.g. `hollow` (world tree), `pasture` |
| `BED` | next to a bed: someone lives here | |
| `NPC` | where a person works | `innkeeper`, `blacksmith`, `priest`, `librarian`, `merchant`, `farmer`, `herder`, `guard`, `gate guard`, `watchman`, `lord`, `steward`, `miller`, `woodcutter`, `wizard`, `gravedigger`, `miner`, `bandit`, `prisoner`, `keeper of the tree` |
| `QUEST_GIVER` | natural place to hand out quests | `plaza`, `market square`, `market`, `market cross`, `tavern`, `guildhall`, `great hall`, `shrine`, `ritual circle`, `wizard's study`, `rim shrine`, `heart of the tree` |
| `NOTICE_BOARD` | in front of a physical plaza notice board | `facing:NORTH` (etc.): the board's facing, for item frames or signs |
| `BOSS_SPAWN` | boss arena | `boss dais` (dungeons, from `DungeonInfo.bossSpawn`), `bandit chief`, `summoning circle`, `restless dead`, `something in the dark`, `magma chamber` |
| `LOOKOUT` | tower top, guard post | "", `balcony`, `crater view` |
| `HIDING_SPOT` | out-of-the-way spot for a quest item | `rubble`, `behind the crates`, `haystack`, `on the hay`, `field edge`, `among the tomes`, `armoury`, `ruined tower`, `offering pot`, `open grave`, `bandit stash`, `bottom of the mine`, `lava tube alcove` |

Where to find them, roughly:
- **Towns and cities:** NPCs at their workplaces, plus `QUEST_GIVER` and `NOTICE_BOARD` on plazas.
- **Castles:** `lord`, `steward` and guards, with the `great hall` as quest giver.
- **Countryside sites:** the farmer, miller, woodcutter, wizard, gravedigger, miner, bandits and
  prisoner.
- **Volcanoes:** `rim shrine` (`QUEST_GIVER` and `LOOKOUT`), tube `ENTRANCE`s and `HIDING_SPOT`s,
  and the chamber `BOSS_SPAWN`.
- **World trees:** `heart of the tree` (`QUEST_GIVER`), `keeper of the tree` (`NPC`), `hollow`
  (`INTERIOR`) and `balcony` (`LOOKOUT`).

`anchorsNear` also returns planned anchors that have no POI: each dungeon's `BOSS_SPAWN`
(`boss dais`, `poiId` 0), plus the volcano's `rim shrine` and `magma chamber` before the volcano
has generated.

**Ruins** (ruined settlements and lone ruins) have no `NPC`, `BED` or `NOTICE_BOARD` anchors.
Nobody lives there, and beds and boards have rotted away. Ruins generated before v0.10.0 may still
list them in their saved data.

Anchors are just positions. Nothing is spawned there, except that villagers stand around in living
settlements (`villagers.*` config). Spawning an NPC at an anchor is your plugin's job; the server
runs **Citizens 2.0.44**, for example.

---

## 8. Lifecycle and gotchas

1. **Not generated yet ≠ doesn't exist.** `pois(settlementId)` is empty for a town nobody has
   visited. Pick the target from planned data (name, centre), and attach the concrete anchor when
   the POI appears (`PoiGeneratedEvent`) or when the player arrives (`SettlementEnterEvent` →
   `pois(...)`).
2. **Cancelled settlements.** A `PLANNED` settlement may turn out `CANCELLED` (mostly water, or too
   hilly). Before committing a quest to a settlement, call `ensureSurveyed(world, id)` and check
   `exists()` in the callback. Or filter for `state() == SURVEYED`. Or listen for
   `SettlementSurveyedEvent`.
3. **Countryside sites can fail.** Check `siteState(id)` before committing a quest to a site:
   `FAILED` means pick another. A planned target can be checked again in `PoiGeneratedEvent`
   (`poi.siteId()`), or when `SiteEnterEvent` fires.
4. **Re-resolving by id.** **Store the coordinates alongside the id**, and after a restart use
   `settlement(w, id, x, z)` or `dungeon(w, id, x, z)`. The single-argument versions scan outward
   from 0,0 (about 20,000 blocks for settlements, 15,000 for dungeons) and miss anything further
   out. `poi(id)` uses a saved index and works at any distance. World trees and sites are found by
   position (`worldTreeAt`, `countrysideNear`).
5. **Thread safety.**
   - Planned queries: any thread.
   - POI queries: backed by a concurrent store that may read a region file from disk the first
     time an area is touched. Avoid tight loops of them on the main thread, or cache the results.
   - `SettlementInfo.center()` (when unsurveyed) and anything that touches blocks or entities:
     main thread only.
   - Loot resolvers run on generation threads.
6. **Editing generated blocks.** Allowed, but you do it after generation like any player would, and
   the generator won't redo it. Prefer entities (NPCs, armour stands, item frames) over block edits
   so quest state can be cleaned up.
7. **Config must stay fixed in a live world** (see "IDs" in section 1).
8. **World tree heights.** `WorldTreeInfo` Y values are estimates until `generated` is true.
   Spawn things at a tree only once it has generated (`PoiGeneratedEvent` with
   `kind() == WORLD_TREE`, or `WorldTreeEnterEvent` followed by `worldTreeAt` again).
9. **Recreated worlds.** Deleting a world and creating a new one with the same name gives it fresh
   SettlementsWorldGen data (section 1, "Worlds"). Quest data keyed by world name should check
   the world's UID too.
10. **Roads have no Y.** Use `world.getHighestBlockYAt` at a road point on the main thread. Road
   blocks are dirt path, sandstone in deserts, or stone in towns.

---

## 9. Recipes

```java
SettlementsAPI api = SettlementsAPI.get();

// Delivery quest: pick a surveyed town within 1500 blocks, resolve its innkeeper when it exists.
api.settlementsNear(world, x, z, 1500).stream()
   .filter(s -> s.exists() && !s.ruined() && s.style() != SettlementInfo.SettlementStyle.VILLAGE)
   .findFirst()
   .ifPresent(town -> api.ensureSurveyed(world, town.id()).thenAccept(t -> {   // main thread
       if (!t.exists()) return;                                               // pick another
       saveQuestTarget(t.id(), t.centerX(), t.centerZ(), t.name());
       findAnchor(world, t.id(), AnchorRole.NPC, "innkeeper")                 // may be empty
               .ifPresent(a -> spawnQuestNpc(a.pos().toLocation(world)));
   }));

Optional<AnchorInfo> findAnchor(World w, long settlementId, AnchorRole role, String hint) {
    return api.pois(w, settlementId).stream()
              .flatMap(p -> p.anchors(role).stream())
              .filter(a -> a.hint().equals(hint))
              .findFirst();
}

// Fill in the target later, when the town's inn generates.
@EventHandler
public void onPoi(PoiGeneratedEvent e) {
    PoiInfo p = e.getPoi();
    if (isPendingQuestTown(p.settlementId())) {
        p.anchors(AnchorRole.NPC).stream().filter(a -> a.hint().equals("innkeeper"))
         .findFirst().ifPresent(a -> spawnQuestNpc(a.pos().toLocation(e.getWorld())));
    }
    p.anchors(AnchorRole.NOTICE_BOARD).forEach(a -> postNotices(e.getWorld(), a));
}

// Countryside: only built sites; react when a player arrives.
api.nearestCountryside(world, x, z, s -> s.type().equals("bandit_camp")
        && api.siteState(world, s.id()) != SiteState.FAILED)
   .ifPresent(camp -> saveQuestTarget(camp.id(), camp.centerX(), camp.centerZ(), camp.name()));

@EventHandler
public void onSite(SiteEnterEvent e) {
    if (isQuestTarget(e.getSite().id())) startCampAmbush(e.getPlayer(), e.getSite());
}

// World tree pilgrimage: the keeper NPC appears once the tree exists.
api.nearestWorldTree(world, x, z, 10000).ifPresent(t -> {
    saveQuestTarget(t.id(), t.center().x(), t.center().z(), t.name());
    if (t.generated()) spawnQuestNpc(t.keeper().toLocation(world));      // else wait for PoiGeneratedEvent
});

// Re-resolve a saved target after a restart.
api.settlement(world, saved.id(), saved.x(), saved.z()).ifPresent(this::resumeQuest);

// Will this town have a blacksmith? (Likely, not certain.)
boolean smith = api.plannedBuildingKinds(world, town.id()).contains(PoiKind.BLACKSMITH);

// Bounty: nearest tier 3+ dungeon, boss at its dais.
api.nearestDungeon(world, x, z, d -> d.tier() >= 3)
   .ifPresent(d -> questBoss(d.id(), d.name(), d.bossSpawn().toLocation(world)));

// Endgame: volcano shrine keeper sends players to the magma chamber.
api.nearestVolcano(world, x, z, 20000, v -> true).ifPresent(v -> {
    spawnQuestNpc(v.shrine().toLocation(world));
    questBoss(v.id(), v.name(), v.bossSpawn().toLocation(world));
});

// Escort or ambush along a road between two settlements.
api.roadsOf(world, town.id()).stream().findFirst().ifPresent(r -> {
    RoadInfo.Point mid = r.pointAt(r.length() / 2);
    int y = world.getHighestBlockYAt((int) mid.x(), (int) mid.z()) + 1;   // main thread
    spawnAmbush(new Location(world, mid.x(), y, mid.z()));
});

// Quest relic in a specific dungeon's boss chest (table from your datapack).
Map<Long, NamespacedKey> relics = new ConcurrentHashMap<>();
api.registerLootResolver(this, ctx -> ctx.source() == LootContext.Source.DUNGEON
        && "BOSS".equals(ctx.dungeonRoom()) ? relics.get(ctx.dungeonId()) : null);
// Only works if the dungeon hasn't generated yet: check world.isChunkGenerated for the boss room.
```

---

## 10. Testing and debugging

- `/swg here [x y z [world]]` lists everything at a spot: settlement, the building you're in,
  countryside sites, dungeons (including ones below), volcanoes, world trees, roads, nearby
  buildings, anchors and chests. With coordinates it works from the console.
- `/swg find <type>` teleports to the nearest countryside site type, `dungeon`, `volcano`,
  `world_tree`, or settlement type. `/swg tp`, `/swg dungeon`, `/swg volcano` and `/city` also
  exist.
- POI data is stored in `plugins/SignolegisRPG/worldgen/data/<world>/pois/`: `index.txt` plus one YAML
  file per 512-block region.
- The SettlementsWorldGen project has local Spigot and Paper 26.3 test servers in `test-server/`
  (seed 20261201). Install your quest plugin jar in `server/plugins/` to try it against a known
  world.

---

## 11. Known gaps (candidates for API additions)

- Road points and planned buildings have no Y. World tree Y values are estimates until the tree
  generates.
- Sites whose chunk generated before v0.10.0 without being built show as `PLANNED`, not `FAILED`.
- `plannedBuildings` covers the plaza, castle, gatehouses and building and field lots, but not
  parks or monuments.
- No API to reserve or claim an anchor, so two plugins (or two quests) can pick the same one. The
  quest plugin should track which anchors it uses.

If an integration needs one of these, ask for it as a SettlementsWorldGen change rather than
reaching into internal packages.
