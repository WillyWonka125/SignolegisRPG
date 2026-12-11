# Quest templates: one file per template, <template id>.yml (a-z, 0-9 and _ only).
# Reload with /sg quest reload. Check them with /sg gen templates (problems are in the console).
#
# NPCs with a pool (/sg npcquest pool <name>) offer quests made from the templates in that pool.
# Each NPC has a few offers a day (config.yml: quests.generated), the same for everyone.
# Try one out with /sg gen generate <template>, standing where the giver would be.
#
# Quest givers created at generated towns and sites (config.yml: swg.givers) have two pools:
# their job (innkeeper, priest, blacksmith, merchant, librarian, steward, guard, watchman, wizard,
# farmer, miller, herder, woodcutter, miner, gravedigger, elder; spaces become _) and default.
# So pools: [innkeeper] makes a template only innkeepers offer; [default] is offered by everyone.
#
# A template is an ordinary quest (name, description, stages, rewards, dialogue; see
# quests/README.txt) with {placeholders}, plus a template: section:
#
# template:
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
#   {zone.level} the suggested quest level of the zone the target (or giver) is in
#
# Each generated quest's level (which XP rewards scale with) is that zone level, unless the template sets
# level: itself. Give XP by size: { type: XP, size: quick } (quick, standard, long or story).
# A value that is only a placeholder keeps its type: id: "{place.id}" becomes a number.
#
# Generated quests can be done once each (max_completions and cooldown at the top level are
# ignored; use the template's own). MONEY rewards are left out while Vault isn't installed.
# Rewards can use any reward type, so a future skill-XP reward can take e.g. "{reward.mining_xp}".
