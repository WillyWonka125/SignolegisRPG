# Quest templates: one file per template, <template id>.yml (a-z, 0-9 and _ only).
# Bundled templates the server doesn't have yet: /sg gen install (never overwrites yours).
# Reload with /sg quest reload. Check them with /sg gen templates (problems are in the console).
#
# NPCs with a pool (/sg npcquest pool <name>) offer quests made from the templates in that pool.
# Each NPC has a few offers a day (config.yml: quests.generated), the same for everyone.
# Try one out with /sg gen generate <template>, standing where the giver would be.
#
# Quest givers created at generated towns and sites (config.yml: swg.givers) have two pools:
# their job (innkeeper, priest, blacksmith, merchant, librarian, steward, guard, watchman, wizard,
# farmer, miller, herder, woodcutter, miner, gravedigger, elder, baker, apothecary, watch_captain, stablehand,
# fisherman, bishop, chancellor, master, servant; spaces become _) and default.
# So pools: [innkeeper] makes a template only innkeepers offer; [default] is offered by everyone.
#
# A template is an ordinary quest (name, description, stages, rewards, dialogue; see
# quests/README.txt) with {placeholders}, plus a template: section. Stage dialogue (start, in_progress,
# complete), conversations with choices on TALK / DELIVER objectives, stage ids with goto / next / end,
# and if: on rewards all work in templates too (see blacksmith_coal_for_forge.yml and
# blacksmith_bandit_shipment.yml). Placeholders work inside conversation lines.
#
#
# template:
#   creator: Human            # who wrote it: Human (default) or Claude. config.yml quests.generated.creators
#                             # can leave out one kind. Shown in /sg gen templates.
#   pools: [default]          # which givers offer it (default: [default])
#   weight: 10                # how often it's picked compared to the pool's other templates
#   shared: false             # true = one quest for everyone: the first to finish claims it,
#                             #        and it ends for everyone else
#   cooldown: 1d              # per player: wait this long after finishing one of these (default 0)
#   max_completions: 0        # per player: how many of these they can ever finish (0 = no limit)
#   target:                   # optional: the generated place the quest is about
#     place: settlement       # settlement, dungeon, volcano, site or world_tree
#     subtype: [town, city]   # optional: settlement type, dungeon theme or site type
#     min_tier: 1             # optional (dungeons, volcanoes); max_tier too (0 = no limit)
#     min_distance: 150       # blocks from the giver (default 0)
#     max_distance: 1200      # default 1000, at most 4000
#     ruined: never           # never (default), only or any
#     skip_giver_place: true  # don't pick the place the giver is in (default true)
#   reward_amounts:           # named amounts, scaled: base + per_tier x tier + per_100_blocks x distance/100
#     xp: { base: 30, per_tier: 10, per_100_blocks: 5 }
#     money: 20               # just a base amount
#
# Placeholders (PUT THEM IN QUOTES: amount: "{reward.xp}", not amount: {reward.xp}):
#   {giver.name}  {giver.place} (the town the giver is in, or "these parts")  {giver.npc} (NPC id, -1 if none)
#   {place.name} {place.id} {place.world} {place.x} {place.z} {place.kind} {place.type} ("town", "wizard tower") {place.tier}
#   {place.distance} (blocks, rounded) {place.direction} (north, north-east, ...)   - needs a target
#   {reward.<name>} for each reward amount
#   {<building>.name} .desc .feature .kind .x .z .world   - for each entry of template.buildings (below)
#   {zone.level} the suggested quest level of the zone the target (or giver) is in
#   {boss.name} a random boss name ("Morvath the Hollow")   {relic.name} a random relic name ("Ember Chalice")
#   {place.boss_x} {place.boss_y} {place.boss_z}  the boss dais of a dungeon or volcano, else the place's middle
#                                                (y "surface")                                - needs a target
#   {place.hide_x} {place.hide_y} {place.hide_z}  a hiding spot (on a loot chest, or a building's hiding spot),
#                                                else near the place's middle (y "surface")    - needs a target
#
# Named buildings, so quest text can point at places players can pick out by eye:
#   buildings:                # under template:
#     tavern: { kind: inn }   # in the target settlement, or without a target the town the giver is in
#     spot: { kind: [manor, castle, inn] }   # the first of these the settlement has
#     home: { kind: home, in: giver }        # in: giver or target
#   The name (a-z) is the placeholder's first part. Kinds: home (any home), house, apartment, inn, bakery,
#   apothecary, shop, library, blacksmith, warehouse, market_hall, church, cathedral, manor, castle, palace,
#   stable, guardhouse, dock, barn, tower, gatehouse, plaza. A settlement without them isn't picked as
#   target; a giver whose town lacks them doesn't offer the quest (so give lists of kinds where you can).
#   manor is only in towns and cities; cathedral and palace only in a capitol.
#     {tavern.name}  "The Gilded Goose", "Chateau Ashby", "Ashby house"
#     {home.desc}    mid-sentence: "the house with the red door" (or "the Ashby house, with the red door" when
#                    other homes look the same); for other buildings the same as .name
#     {home.feature} "red door", "blue banner", "flower boxes", "ivy-covered walls", "smoking chimney",
#                    "lanterns by the door" ("" for non-homes)
#   Send players to the door with a LOCATION objective (no y):
#     { type: LOCATION, world: "{tavern.world}", x: "{tavern.x}", z: "{tavern.z}", radius: 4,
#       description: "Go to {tavern.name}" }
#   Buildings come from the town's plan, so on bad ground one can be missing once it generates.
#
# Deep quests: bosses, hidden items, quest items and gear (see priest_deep_ember_chalice.yml and
# librarian_deep_lost_ledger.yml):
#   quest_items:              # items made for this quest only; can't be dropped, stored or faked; kept on death,
#     relic: { material: GOLDEN_APPLE, name: "&6{relic.name}", lore: ["&7..."] }   # removed when the quest ends
#   { type: BOSS, entity: WITHER_SKELETON, name: "&4{boss.name}", world: "{place.world}", x: "{place.boss_x}",
#     y: "{place.boss_y}", z: "{place.boss_z}", minions: SKELETON, abilities: [slam, summon, fire, teleport],
#     drop: relic }           # optional: health (x normal, default 6), damage (default 1.5), radius, arena
#   { type: FIND, item: relic, world: "{place.world}", x: "{place.hide_x}", y: "{place.hide_y}", z: "{place.hide_z}" }
#   { type: KILL, entity: PILLAGER, amount: 6, world: "{place.world}", x: "{place.x}", z: "{place.z}" }
#                             # with a spot, the quest spawns these mobs when the player comes near (radius,
#                             # default 24) and only they count; without one, kills anywhere count
#   { type: DELIVER, npc: "{giver.npc}", items: [ { quest_item: relic } ] }
#   { type: GEAR, slot: weapon }   # reward: weapon, armor, tool or any; level = quest level, stronger for harder quests.
#                                  # What it is suits the giver's job (farmers give hoes). Quests with a BOSS always
#                                  # give good gear; others roll for it (config.yml gear_rewards), so GEAR is fine on
#                                  # shallow templates too. Optional name: "&6{giver.name}'s Old Hoe" (always used).
#   { type: XP, size: auto }       # XP from how much work the quest is (its complexity)
# Templates without a BOSS or FIND are "shallow": offered less often, and less again far from 0,0
# (config.yml quests.generated.shallow_weight).
#
# Each generated quest's level (which XP rewards scale with) is that zone level, unless the template sets
# level: itself. Give XP by size: { type: XP, size: quick } (quick, standard, long or story).
# A value that is only a placeholder keeps its type: id: "{place.id}" becomes a number.
#
# Generated quests can be done once each (max_completions and cooldown at the top level are
# ignored; use the template's own). MONEY rewards are left out while Vault isn't installed.
# Rewards can use any reward type, so a future skill-XP reward can take e.g. "{reward.mining_xp}".
