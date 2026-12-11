# SignolegisRPG world generator (formerly SettlementsWorldGen)

Since SignolegisRPG 0.5 the world generator is part of SignolegisRPG (package `worldgen`); it used to be the
separate SettlementsWorldGen plugin (0.10.0). **Vanilla terrain** (biomes, caves, ores, vanilla structures, mobs)
plus procedurally generated **hamlets, villages, towns, cities, ruins, roads, bridges, countryside sites,
underground dungeons, volcanoes and world trees**. The quest system reads them through the `worldgen.api` package.

Settings: `plugins/SignolegisRPG/worldgen.yml`. Data: `plugins/SignolegisRPG/worldgen/`.

## Build

Built with SignolegisRPG (`mvn package`; the tests in `src/test` run too). The jar runs on **Spigot 26.3 and
Paper 26.3**. It is compiled against Spigot's API; `mvn -Ppaper package` compiles against Paper's API
(`paper.version` in `pom.xml`) to check that nothing Spigot-only has crept in. Both servers generate the same
terrain and the same settlements from a seed.

## Moving from the SettlementsWorldGen plugin

1. Stop the server. Remove `SettlementsWorldGen-*.jar` from `plugins/` and add the SignolegisRPG jar.
2. In `plugins/Multiverse-Core/worlds.yml`, change `generator: SettlementsWorldGen` to `generator: SignolegisRPG`
   for each generated world. **If a world loads with the old name, its new chunks are plain vanilla.**
3. Start the server. On the first start SignolegisRPG copies `plugins/SettlementsWorldGen/data` to
   `plugins/SignolegisRPG/worldgen/data` and `config.yml` to `worldgen.yml` (only if those don't exist yet).
4. Once everything works, delete `plugins/SettlementsWorldGen/`.

The generator can't be the main world's generator in `bukkit.yml`: SignolegisRPG needs Citizens, so it starts
after the main world. Worlds loaded by Multiverse are fine (SignolegisRPG starts before Multiverse).

## Create a world (Multiverse)

```
/mv create settlements normal -g SignolegisRPG
```

(Multiverse 5 also accepts `--generator SignolegisRPG`.) Then:

| Command | What it does |
|---|---|
| `/swg tp [type]` | Teleport to the nearest settlement (optionally `hamlet`, `village`, `town`, `city`, `ruins`), skipping cancelled sites |
| `/swg city` or `/city` | Teleport to the nearest city (permission `swg.city`) |
| `/swg dungeon` | Teleport into the nearest dungeon's entrance room |
| `/swg volcano [chamber]` | Teleport to the nearest volcano's rim shrine (or onto the magma chamber island) |
| `/swg find <type>` | Teleport to the nearest of any type: countryside sites (`inn`, `farmstead`, `windmill`, `cottage`, `wizard_tower`, `shrine`, `lookout`, `stone_circle`, `graveyard`, `mine`, `bandit_camp`, `ruin`), `dungeon`, `volcano`, `world_tree`, or a settlement type. Skips sites whose ground turned out unbuildable |
| `/swg randomtp <settlement type\|any> <distance> [tolerance]` | Teleport to a random settlement of that type whose centre is about `distance` blocks from 0,0 (default tolerance Â±10%, at least 300) |
| `/swg locate [type]` | Print the nearest settlement's name and coordinates |
| `/swg here [x y z [world]]` | Everything generated you're in or near: settlement, the building you're inside, countryside sites, dungeons (also ones below you), volcanoes, world trees, roads, nearby buildings, quest anchors and loot chests. With coordinates it also works from the console |
| `/swg reload` | Reload `worldgen.yml` (affects newly generated chunks only) |
| `/swg mapexport` | Write `swg-markers.json` for MC Map Viewer now (it's also written automatically, see below) |

Permission: `swg.admin` (ops by default).

## How it works

- **Layout from the seed only.** The world is split into regions (`layout.region-size-chunks`). Each region
  holds at most one settlement whose position, type, size, name and full plan are computed from the seed.
- **Organic street plans**: main streets wander out from a round market square (fountain or well, stalls,
  lamps, **notice board**, church on its edge) to gates; towns and cities add ring roads; lanes and alleys
  branch off and join other streets. Buildings line the streets facing them: terraced wall-to-wall in
  cities, looser with back gardens in towns and villages, farms and barns on village outskirts; city blocks
  are filled in with back houses. Buildings may straddle chunk borders (each chunk builds its share from the
  same plan). At most **3 storeys**.
- **Cities** are built around a **castle** on a raised mound (curtain wall, round towers, gatehouse with
  portcullis, keep with throne hall, lord's chamber, armoury and battlements, barracks, stables, well) and
  enclosed by a **stone town wall** with towers and gate arches; suburbs may grow outside it. About half of
  towns get a **log palisade** (`fortifications.*`).
- **Level ground** (`terrain.*`): when a player approaches an unsurveyed settlement the server samples real
  ground heights across it (a chunk or two per tick) and picks a base height. Settlement chunks are levelled
  (hills cut, brooks filled, shallow caves sealed, trees cleared) and the surroundings slope back to nature.
  Mostly-water or very hilly sites are skipped. Chunks generated before the survey finished are built right
  after. Survey data is saved in `plugins/SignolegisRPG/worldgen/data/<world>.yml`, points of interest in
  `data/<world>/`. That data is tagged with the world's UID and seed (`data/<world>/world.yml`): if a world is
  deleted and recreated under the same name, the old data is moved aside to `data/<world>.stale-<date>`.
- **Gentle height variation** (`terrain.variation.*`): the surface follows a smoothed copy of the original
  landscape plus soft rolling noise; each building still gets a level site.
- **Roads** bridge rivers and lakes; they stop at ocean shores and aren't built to skipped settlements.
  Over steep ground they're **graded** (`roads.grading`): they follow a moving average of the natural
  ground along the road, so they cut through crests, cross dips on embankments (railings where the drop is
  3+) and ramp up cliffs instead of climbing them block by block. Where a road would run 5+ blocks below the
  surface it goes through a **tunnel** (`roads.tunnels`): timber frames every 6 blocks, hanging lanterns,
  lined walls where caves break in, stone portals. Grading reads the world-generation heightmap (natural
  terrain before trees and before any of this plugin's changes), so both sides of a chunk border agree.
- **Greenery** (`greenery.*`): open land between buildings, streets and fields gets trees, bushes, shrubs
  and flowers in species that suit the climate (oak/birch, spruce cones in the north, acacia on savannas,
  palms in deserts, cherry, pale oak...), with dense undergrowth. A share of the trees are **full-grown**
  (`greenery.big-trees`): great branching oaks, broad 2x2 dark oaks, giant spruces, jungle giants, tall
  birches and big acacias. Ruins are overgrown. Planting never blocks a doorway or street.
- **Fields around hamlets** (`settlement-types.<type>.fields`): the outer ring becomes crop strips with
  irrigation ditches and scarecrows, pumpkin/melon patches, fenced pastures with sheep, cows, pigs or goats,
  orchards (some in blossom) and hay meadows with haystacks, behind hedges, fences or headland paths.
- **Townsfolk** (`villagers.*`): villagers in homes (more in cities), a second one at some doors, villagers
  out walking in the streets (one per 40 blocks of street in cities), more around the market square, some
  children, and a **bell** in the square so they gather there in the afternoon.
- **Medieval buildings**: half-timbered daub walls (dark oak / spruce frames) over rubble or dressed-stone
  ground floors, jettied upper storeys on corbels, steep wood-shingle / slate / clay-tile roofs with timbered
  gables, chimneys and shutters. Cottages, jettied townhouses, gable-fronted terraced row houses, tall
  tenements, inns, libraries, shops, forges, barns, stone storehouses, market halls (open arcade with a guild
  room above), watchtowers, churches with spires, farms, parks and market crosses. Frame wood follows the
  biome; deserts keep sandstone and flat roofs; ruins reuse the same builders with decay. Ruins are
  **ancient**: wood, cloth, straw and glass have rotted away, leaving stone, brick, clay, metal and earth
  where wooden floors were. What was stored on the ground floor lies buried as **suspicious gravel or sand**
  (brush it for the old chest's loot). Wooden palisades are gone and ruined bridges keep only stone rubble.
- **Dungeons** (`dungeons.*`): grids of 8x8 rooms (3x3 to 5x5) at Y −40..10: an entrance room, corridors,
  spawner rooms, treasure rooms and a boss room furthest from the entrance with pillars, a dais, spawners and
  the best loot. Caves that run into a dungeon wall often break through, so caving leads into dungeons; some
  dungeons also have a spiral stairway up to a small crypt on the surface. Below Y 0 they're deepslate.
  **Tier** 1–5 grows with depth and distance from 0,0 and scales mobs and loot tables.
- **Countryside** (`countryside.*`): between settlements, a grid of optional sites, each with a generated name:
  farmsteads (farmhouse, garden, chicken run, beehives, well, plus 2–4 field chunks of irrigated crop strips
  with scarecrows, fenced pastures with animals, or a barn), woodcutter's log cabins, windmills with cloth
  sails, wayside shrines, wooden lookout towers, stone circles, chapels with graveyards, mines (headframe,
  ladder shaft, timbered ore chamber), bandit camps (tents, campfire, prisoner cage, stash), ruins, and
  **exceedingly rare wizard's towers** (octagonal deepslate tower: alchemy lab, library, enchanting room and
  study under a slate spire). **Roadside inns** ("The Gilded Stag") sit beside the roads between settlements
  with a stable paddock and a path to the road. Sites never overlap settlements, roads or dungeon entrances,
  and keep a few blocks clear of vanilla cave entrances (narrow trenches noise caves cut into hillsides), so
  a building never sits on a cave mouth with the trench running out from under it.
- **Volcanoes** (`volcanoes.*`, about one per 3,000–4,000 blocks): a 60–90 block cone (radius 85–120) of
  basalt, blackstone and tuff with lava gullies, magma streaks, lava pools and smoking vents, and a **lava lake**
  in the crater. A small blackstone **shrine on the rim** (soul-fire altar, lanterns) overlooks it. **Lava tubes**
  open on the flanks and wind down, lit by shroomlights, past alcove chests and magma cube spawners into a
  **magma chamber** under the crater: a lava lake with basalt columns, bridges to a central blackstone island
  with a boss dais, blaze and magma cube spawners and bastion-treasure loot. Around the cone the land is
  scorched (coarse dirt, tuff, dead bushes, leafless charred trees). The cone is painted `basalt_deltas` by
  default (falling ash, grey fog, magma cubes, the odd ghast); set `volcanoes.biome: none` to keep the
  original biome. Over the sea a volcano becomes an island. A volcano takes a whole settlement region: no
  settlement is planned there and no road crosses it. Tier 4–5 (endgame).
- **World trees** (`world-trees.*`, about one per 2,000 blocks: slightly more common than wizard's
  towers): a colossal hollow tree reaching 85–100 blocks above sea level, with a 16–20 block trunk flaring
  into huge surface roots, great branches and a canopy about 70 blocks across, lit by shroomlights and hung
  with glowing vines. Walk in through the doorway: the hollow has a glowing heart, and a **spiral stair**
  climbs the inside to a **balcony** around the trunk with a chest. The ground beneath is moss and azaleas.
  Quest anchors: `QUEST_GIVER` at the heart, `NPC` (keeper), `LOOKOUT` on the balcony; its POI is
  `PoiKind.WORLD_TREE`. A tree takes a settlement region that has no settlement, so no settlement is lost;
  roads and countryside sites keep clear of it.
- Entering a settlement, dungeon or volcano shows its name as a title (`messages.*`).

## Map viewer

MC Map Viewer (`map-viewer/dist/MCMapViewer.exe`, still in the old SettlementsWorldGen project folder; a web
map is planned) is a top-down viewer for any Java world, opened from a folder or a zip. For worlds made with this generator, the plugin writes
`swg-markers.json` into the world's folder (`map-markers.*` in `worldgen.yml`). On Paper 26.x that's the dimension folder,
`world/dimensions/minecraft/overworld/`. The viewer then draws settlements (footprint, name, survey state),
roads, countryside sites, dungeons (room layout, underground), volcanoes, world trees, every generated
building, quest anchors and loot chests, with hover details and a *Go to* list. The file is rewritten at most
once a minute when something changed, on world save, on shutdown and with `/swg mapexport`. Press **Reload**
(F5) in the viewer to pick up the latest file and newly explored regions. It covers the explored area plus
`map-markers.margin-regions` regions around it; markers that haven't generated yet are hidden unless
*Markers > Not generated yet* is ticked.

## Tweaking

Edit `plugins/SignolegisRPG/worldgen/config.yml`, run `/swg reload`, then explore **new** chunks (or a fresh
test world). Don't change `layout`, `settlement-types`, `terrain.variation`, dungeon layout, `volcanoes` or `world-trees`
settings in a world you're keeping: structures would be cut off at the border between old and new chunks.

## API

The full integration guide (data model, threading, lifecycle gotchas, anchor hints, recipes, known gaps) is
[worldgen-api.md](worldgen-api.md). The API lives in `io.github.willywonka125.SignolegisRPG.worldgen.api`;
inside SignolegisRPG, `integration/swg` uses it. Other plugins can still get it with
`Bukkit.getServicesManager().load(SettlementsAPI.class)` and `depend: [SignolegisRPG]`.

### What's available

| Data | When it exists | Methods |
|---|---|---|
| **Settlements** (name, type, style, centre, bounds, survey state, base height) | Planned from the seed: known everywhere, even unexplored | `settlementAt`, `settlement`, `settlementsNear`, `nearestSettlement`, `ensureSurveyed` |
| **Dungeons** (name, theme, tier, rooms, chests, spawners, boss spawn, entrance room) | Planned from the seed | `dungeonAt`, `dungeon`, `dungeonsNear`, `nearestDungeon` |
| **Roads** (polyline between two settlement ids, `pointAt(distance)`) | Planned from the seed | `roadsNear`, `roadsOf` |
| **Countryside sites** (type, name, centre; built / failed) | Planned from the seed; build state once generated | `countrysideNear`, `nearestCountryside`, `poisOfSite`, `siteState`, `siteAt` |
| **World trees** (name, trunk, canopy, entrance, heart, keeper, balcony) | Planned from the seed (Y exact once generated) | `worldTreeAt`, `worldTreesNear`, `nearestWorldTree` |
| **Planned buildings** of a settlement (kind, door x/z) | Planned from the seed (likely, not certain) | `plannedBuildings`, `plannedBuildingKinds` |
| **Volcanoes** (name, tier, crater centre, radius, lava level, rim shrine, tube entrances, boss spawn, chests, spawners) | Planned from the seed | `volcanoAt`, `volcanoesNear`, `nearestVolcano`; its `PoiKind.VOLCANO` POI appears once the crater-centre chunk generates (`poisOfSite(volcanoId)`) |
| **Points of interest**: every generated building, countryside site, ruin, dungeon entrance, volcano and world tree, with bounds, entrance, **quest anchors** and **loot chests** | Once its chunk generates (persisted) | `pois`, `poisNear`, `poi`, `anchorsNear`, `lootChestsNear` |

**Quest anchors** (`AnchorRole`) are standing spots designed for quest content:
`NPC` with a hint (`innkeeper`, `blacksmith`, `priest`, `librarian`, `merchant`, `farmer`, `guard`, `miller`,
`woodcutter`, `wizard`, `watchman`, `gravedigger`, `miner`, `bandit`, `prisoner`),
`QUEST_GIVER` (market square, tavern, market, guildhall, market cross, castle great hall), `NOTICE_BOARD` (in front of the plaza board; hint gives its
facing for item frames/signs), `BED`, `INTERIOR`, `ENTRANCE`, `LOOKOUT` (tower tops), `HIDING_SPOT`
(rubble, crates, hay, ruined towers, offering pots, open graves, bandit stashes, mine bottoms) and `BOSS_SPAWN`
(dungeon boss dais, bandit chief's tent, summoning circle, restless dead in graveyards, something in the mine,
volcano chamber island). Volcanoes add `QUEST_GIVER` / `LOOKOUT` at the rim shrine, an `ENTRANCE` per lava
tube and `HIDING_SPOT`s at the tube alcoves.
`PoiInfo` carries `siteId` and `name` for countryside sites and named inns.

### Events (main thread)

| Event | Fired when |
|---|---|
| `PoiGeneratedEvent` | A building / ruin / dungeon entrance finished generating: attach NPCs, signs, quest items |
| `SettlementSurveyedEvent` | A settlement got its base height, or was cancelled |
| `SettlementEnterEvent` / `SettlementLeaveEvent` | A player crosses a settlement outline (checked every 0.5 s) |
| `DungeonEnterEvent` / `DungeonLeaveEvent` | A player enters / leaves a dungeon's bounds |
| `VolcanoEnterEvent` / `VolcanoLeaveEvent` | A player steps onto / off a volcano's cone |
| `SiteEnterEvent` / `SiteLeaveEvent` | A player comes onto / leaves a built countryside site |
| `WorldTreeEnterEvent` / `WorldTreeLeaveEvent` | A player comes under / leaves a world tree's canopy |

### Loot hook

`registerLootResolver(plugin, ctx -> ...)` lets you replace the loot table of chests as they generate, e.g. a
datapack table with quest items for tier-4+ boss chests. Resolvers run on **generation threads**: keep them
fast and thread-safe, and don't touch the world.

### Example

```java
SettlementsAPI api = SettlementsAPI.get();

// A "deliver a letter" quest: pick a nearby town and its innkeeper.
api.nearestSettlement(world, x, z, s -> s.exists() && s.style() == SettlementInfo.SettlementStyle.TOWN)
   .ifPresent(town -> {
       String target = town.name();                       // e.g. "Ashford"
       Location where = town.center(world);
       api.pois(world, town.id()).stream()
          .flatMap(p -> p.anchors(AnchorRole.NPC).stream())
          .filter(a -> a.hint().equals("innkeeper"))
          .findFirst()
          .ifPresent(a -> spawnQuestNpc(a.pos().toLocation(world)));
   });

// A "slay the boss" quest in the nearest tier 3+ dungeon.
api.nearestDungeon(world, x, z, d -> d.tier() >= 3).ifPresent(d ->
        questBoss(d.name(), d.bossSpawn().toLocation(world)));

// An endgame quest: the shrine keeper on the nearest volcano sends players down to the chamber.
api.nearestVolcano(world, x, z, 20000, v -> true).ifPresent(v -> {
    spawnQuestNpc(v.shrine().toLocation(world));          // on the crater rim
    questBoss(v.name(), v.bossSpawn().toLocation(world));  // chamber island dais
});

// Post quests on notice boards as towns generate.
@EventHandler
public void onPoi(PoiGeneratedEvent e) {
    e.getPoi().anchors(AnchorRole.NOTICE_BOARD).forEach(a -> postNotices(e.getWorld(), a));
}

// Put a quest item in tier 4+ boss chests (loot table from your datapack).
api.registerLootResolver(this, ctx -> ctx.source() == LootContext.Source.DUNGEON
        && "BOSS".equals(ctx.dungeonRoom()) && ctx.dungeonTier() >= 4
        ? NamespacedKey.fromString("myquests:chests/relic") : null);
```

## Benchmarks

`/swg benchmark [radius]` generates a square of chunks around the nearest city and writes
`plugins/SignolegisRPG/worldgen/benchmark-<mode>.txt`. The old test servers and benchmark script stayed in
the SettlementsWorldGen project folder.

## Code map

| Package | Purpose |
|---|---|
| `api` | Public API: `SettlementsAPI`, model records, events, loot hook |
| `plan` | Seed-only planning: settlements, streets, roads, dungeons, countryside, volcanoes, names, height field (unit tested) |
| `gen` | Populator, terrain shaping, roads/bridges, lots, dungeons, volcanoes, block placement + decay, POI recording |
| `gen.structure` | Individual builders: houses and special buildings, workshops, tower, plaza features |
| `survey` | Main-thread terrain surveys, deferred builds, player tracking; height and POI storage |
| `config` | `worldgen.yml` parsing |

## Known limitations

- Bridge ramps are computed per chunk, so a ramp can have a small step where a river bank sits exactly on a
  chunk border.
- Road grading can only look about 10 blocks ahead and behind (the area a chunk may read while it
  generates), so a road meeting a cliff much taller than ~20 blocks still climbs a steep stair, and long
  mountain tunnels aren't possible. Grading is off for roads in deferred builds and next to settlements.
- Villagers are spawned once when their chunk generates; afterwards they're ordinary vanilla villagers.
- Points of interest are recorded only for chunks generated with v0.4.0 or later.
- The server's `/reload` is supported (since v0.9.0, it used to crash chunk generation), but a restart is
  still safer: other plugins may not cope with it. To re-read only this plugin's settings, use `/swg reload`.
  On Paper the plugin reload is `/bukkit:reload confirm` (plain `/reload` there reloads data packs), and
  Paper says it will remove that command soon.
