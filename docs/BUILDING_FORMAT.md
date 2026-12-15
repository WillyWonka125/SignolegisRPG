# Building files (buildings/*.yml)

One YAML file per building type. Files in `src/main/resources/buildings/` ship in the jar (list each in `index.txt`).
For testing, drop a file in `plugins/SignolegisRPG/buildings/` and run `/swg building reload`
(it overrides a bundled file with the same id). `/swg building check` reports every problem.
Buildings appear in **newly generated** settlements only.

## Example (small)
```yaml
id: tanner                 # lower case, same as the file name
name: Tanner
kind: TANNER               # building kind quests use (see list below)
sign:                      # hanging-sign names; leave out for no sign. {words} come from words.yml
  - "{family_name}'s Tannery"
  - "The {adjective} Hide"
size: {w: 7, d: 8}         # fixed footprint, 4..25. w = across the front, d = depth
appears: {village: 0.0, town: 0.03, city: 0.04}   # chance an ordinary house lot becomes this (0..0.5)
zone: edge                 # any | core (near centre) | mid | edge
max: 1                     # most per settlement (default 2)
roof: {type: gable}        # none | gable | hip; optional steep: true, ridge: width|depth, top: <y>
legend:                    # ALWAYS put the single-character keys in quotes
  "_": $floor
  "D": {block: "$door[half=lower]", facing: back}
  "N": {block: air, npc: tanner}
layers:                    # y: 0 is the floor; walls start at y: 1. A range [1, 3] repeats the rows
  - y: 0
    rows: ["_______", ...]
```

## Reading a layer
Each layer is a top-down plan, one string per row. **The first row is the back wall, the last row is the
front wall (the street side).** Characters run left to right *as seen from the street*. There must be
exactly `d` rows of exactly `w` characters. `.` is air (needs no legend entry); a space leaves whatever
is already there. The front door goes in the **middle column of the last row** (`(w-1) - w/2` from the
left; the exact middle for odd `w`), because the path to the street is cleared there.
Layers at the same `y` can't repeat; use a range for identical layers.

## Legend values
* A block name: `cobblestone`, `oak_planks`, `barrel[facing=up]`.
* A palette word, so the building matches its town's materials and climate: `$planks $log $stone
  $stone_block $stone_stairs $stone_wall $wall_lower $wall_upper $corner $foundation $floor $roof_block
  $roof_stairs $flat_roof $fence $gate $door $slab $stairs $window $leaves $path $trapdoor`.
  `$stone` varies block to block. Block properties go in brackets: `$stairs[half=top]`.
* Facing is relative to the street: `facing: front` (toward the street), `back`, `left`, `right`
  (left/right as seen from the street). Works in a map entry or inside brackets
  (`stairs[facing=front]`). Also: `axis=u` (along the width) / `axis=v` (along the depth) for logs;
  `front=true`, `left=true`... for fence/pane/wall connections.
* A map for extras: `{block: chest, facing: front, loot: VILLAGE_TOOLSMITH}`,
  `{block: air, npc: tanner}` (a quest NPC spot + villager), `{block: air, anchor: INTERIOR:main room}`,
  `{block: air, spawn: COW}`.
* **Doors** need two entries, lower and upper, and a front door uses `facing: back`:
  `"D": {block: "$door[half=lower]", facing: back}` and `"d": {block: "$door[half=upper]", facing: back}`.

## Roof
`gable` or `hip` is built over the walls automatically, starting at the top wall layer (or `roof.top`).
So make the top wall layer a flat beam ring, and don't draw the roof in the layers.

## Kinds
`TAVERN ALEHOUSE GENERAL_STORE BUTCHER FISHMONGER ARMORER WEAPONSMITH TAILOR COBBLER JEWELER CHANDLER COOPER
TANNER DYER CLOTH_MERCHANT TOWN_HALL GUILDHALL COURTHOUSE TREASURY CUSTOMS_HOUSE PRISON TOLLHOUSE CHAPEL
MONASTERY ABBEY CONVENT SCRIPTORIUM SCHOOLHOUSE MERCHANTS_HOUSE BOARDING_HOUSE BATHHOUSE DORMITORY
NOBLE_ESTATE SERVANTS_QUARTERS KEEP BARRACKS ARMORY ARSENAL TRAINING_GROUNDS SIEGE_WORKSHOP WATERMILL MILL
GRANARY BREWERY WINERY SMOKEHOUSE SLAUGHTERHOUSE POTTERY GLASSWORKS FOUNDRY LUMBER_MILL QUARRY HOSPITAL
LEPER_HOUSE ALMONRY WELL LAUNDRY HOSPICE FIRE_WATCH LATRINE PESTHOUSE BARBER_SURGEON`
(plus the existing INN, BAKERY, APOTHECARY, LIBRARY, SHOP, BLACKSMITH, BARN, STABLE, GUARDHOUSE, WAREHOUSE,
CHURCH, CATHEDRAL, MANOR, TOWER, SHRINE...). Quests refer to a building by this kind in lower case
("tanner"), and the template editor lists them automatically.

## How buildings are picked
When a settlement plans an ordinary house lot, each building whose `appears` chance for the settlement size
and whose `zone` fit may take it (at most `max` per settlement; the total chance is capped at 50%).
The same world seed always plans the same way. Adding or removing building files changes the plan of
settlements generated afterwards.

## Testing one building
In `worldgen.yml` set `buildings.force: tanner`, `/swg reload`, then explore a newly generated settlement
(half the ordinary houses become that building). Clear it afterwards.
