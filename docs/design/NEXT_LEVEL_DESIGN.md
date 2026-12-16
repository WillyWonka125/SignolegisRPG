# Signolegis: Next-Level Design

The plan for turning SignolegisRPG from a strong RPG plugin into a full, Hypixel-quality RPG server.

Decided on 16 December 2026 by three agents (Game Designer, Economy Designer, Software Architect), each given a summary of what the plugin already does, and merged into one plan. **Nothing in this document is built yet.** All numbers are starting values, to be tuned in playtesting.

## Contents

1. [Vision](#1-vision)
2. [What we already have](#2-what-we-already-have)
3. [New systems](#3-new-systems)
4. [Existing systems to overhaul](#4-existing-systems-to-overhaul)
5. [Economy](#5-economy)
6. [The whole server: what we use, what we build](#6-the-whole-server-what-we-use-what-we-build)
7. [Technical decisions](#7-technical-decisions)
8. [Player experience standards](#8-player-experience-standards)
9. [Performance standards](#9-performance-standards)
10. [Build roadmap](#10-build-roadmap)
11. [What we will not build](#11-what-we-will-not-build)

## 1. Vision

Signolegis is a medieval frontier MMO: **cities are where you become someone, and distance is where you prove it.** Every generated settlement is a usable place with services, work and a reputation that remembers you. Every journey outward raises the danger, the rewards and the story.

The test for any new feature: *does it give the player a reason to walk into a building, or past the next zone line?*

### Core loops

| Time scale | What the player is doing |
|---|---|
| **A minute** | Fight or gather. Get a drop, skill XP, and visible progress on a quest, contract or collection. |
| **An hour** | Take contracts in a city, run a dungeon or site, come back to sell, craft, upgrade and turn in. At least one real step up per session. |
| **A week** | Gain faction rank, clear the weekly dungeon rewards, finish a story chapter, climb a leaderboard. |
| **A month** | Unlock the next zone, finish a gear set or relic, upgrade your house, push your guild's standing. |

## 2. What we already have

This is more than most servers start with. The plan builds on it and replaces very little.

- Player levels, distance-based zones, leveled mobs with modifiers and veterans
- Combat stats, gear with 8 rarities, armor sets, upgrades, reforging, custom enchanting
- 14 skills with passives, rare perks and active abilities
- A full quest engine: hand-made and generated quests, bosses, branching dialogue, in-game editor, NPCs with personalities
- A custom world generator with cities, villages, dungeons, volcanoes and 62+ data-driven buildings (included on this branch)
- Registered loot chests with refill timers, coins through Vault, a shop through CrownEconomy

The biggest gap: **the world is beautiful but mostly decorative.** A player can walk into a bathhouse or a courthouse and there is nothing to do there. Fixing that is the highest-value work in this plan.

## 3. New systems

In priority order. The phase column points to the [roadmap](#10-build-roadmap).

| # | System | What the player gets | Builds on | Phase |
|---|---|---|---|---|
| 1 | **Main menu + Codex** | A compass in the hotbar that opens everything: stats, skills, quests, collections, travel, party, settings. No commands to memorize. | Existing menu helpers, `/stats`, `/skills`, `/quests` | 1 |
| 2 | **Building services** | Buildings do things. Tavern: rest buff, rumors, party finder. Guildhall: contracts. Abbey: curse removal. Bathhouse: buffs. Prison: bounties. Keep: rank. Each building file gets a `service:` line. | Data-driven buildings, Places & People | 2 |
| 3 | **Waystones** | Discover a city's waystone, then fast travel to it for coins scaled by distance. | Worldgen, place enter events | 2 |
| 4 | **Contract board** | 3 daily and 2 weekly jobs per city, so there is always an answer to "what now?". Missed dailies bank for up to 3 days. | Quest templates and generator | 2 |
| 5 | **Onboarding + main story** | A 20-minute prologue in a starter city, then one story act per zone, each ending in a dungeon boss. | Quest engine, zones | 3 |
| 6 | **Collections + bestiary** | Lifetime counts for every material and mob, unlocking recipes, small permanent stats and lore. | Skills, mob levels | 3 |
| 7 | **Reputation + factions** | 4 to 6 factions plus standing with each city. Unlocks shops, titles, housing and story branches. | Quests, contracts | 3 |
| 8 | **Parties** | Shared kill and quest credit, personal loot, a party display, party finder at taverns. | Quests, combat | 4 |
| 9 | **Instanced dungeons** | Keyed runs for 1 to 4 players: assembled rooms, a boss, a score, difficulty tiers, weekly boosted rewards. The backbone of the endgame. | Bosses, worldgen dungeons, FAWE | 4 |
| 10 | **Accessories + relics** | A virtual accessory bag filled from collections, bosses and exploration. A long chase that doesn't make gear obsolete. | Stats, collections | 4 |
| 11 | **Player trading + auction house** | A safe trade window, then a buy-it-now auction house at city markets. | Economy ledger, gear | 5 |
| 12 | **World events** | City sieges, warlord hunts, volcano eruptions. Announced 10 minutes ahead, rewards by contribution. | Worldgen, mobs, bosses | 5 |
| 13 | **Housing** | Buy a real house in a generated city and upgrade it with crafting stations, storage and trophies. | Worldgen, reputation, WorldGuard | 6 |
| 14 | **Mounts + companions** | Stables sell mounts. Companions are earned through bestiary mastery and level up with you. | Bestiary, building services | 6 |
| 15 | **Guilds, achievements, leaderboards** | Guild halls in real guildhalls, titles, seasonal leaderboards. Built last, once there is plenty to brag about. | Everything above | 6 |

## 4. Existing systems to overhaul

1. **Gear crafting becomes one Forge.** Upgrade stones, smithing-table upgrades and reforging merge into a single screen with a before/after preview and the price shown up front. Enchant failures may eat materials, but top gear is never destroyed or permanently cursed without a way to recover it (the abbey).
2. **Skills get choices.** At levels 25, 50, 75 and 100 the player picks one of two perks. This gives players builds without adding classes. Crafting skills get exclusive items that fighters want.
3. **Zones get identities.** Each zone gets its own signature mobs, materials, faction, boss and architecture. Zone 3 and beyond have an unlock quest. Content far below your level pays much less.
4. **Quests get clearer.** Every quest is labeled Story, Contract or Side, shows its reward before you accept, and there is a cap on how many you track. Generated quests prefer real nearby buildings and people.
5. **Elite mobs get mechanics.** Strong mobs get telegraphed abilities you can read and dodge, in place of just more health.
6. **The economy gets one rulebook.** RPG rewards and the CrownEconomy shop are balanced together. See below.

## 5. Economy

### Currency

One spendable currency: **coins**. Arcane Essence stays a bound crafting material. No gems, no per-city currencies, no bank interest, no premium currency.

### Where coins come from and go

| Sources (new) | Sinks (new) |
|---|---|
| City delivery contracts that consume items | Waystone travel |
| Daily bounties per zone, capped | Upgrade protection scrolls |
| World bosses, paid by contribution | Socket and rune rerolls |
| One-time discovery and bestiary milestones | Boss summoning keys |
| | Storage pages, pet upgrades |
| | Houses and furniture |
| | Cosmetic titles and trails |

Target ratio of coins created to coins removed: about 1.10 early game, 1.00 mid, 0.95 late. No coin loss on death and no general gear repair costs, since both feel punishing.

### Exploits to close before the server goes public

| Risk | Fix |
|---|---|
| Vanilla farms sold to the shop | Farmable items can't be sold. Everything else has a daily per-player sell cap and falling prices. |
| Buy, craft, sell for profit | Sell price at most 20% of buy price, checked against recipes (including smelting and stonecutting). |
| Item duplication | Unique ID on rare gear, alerts on repeated IDs, escrow for every trade. |
| Infinite loot chests | Per-player loot and a daily cap on chests that pay coins. |
| Mob grinders and AFK farms | No custom drops from spawner kills; drops decay for repeated kills in one spot. |
| Alt accounts funneling money | Level and playtime requirements on `/pay` and trading. |
| EssentialsX back doors | Turn off Essentials `/sell`, `/worth`, economy kits and economy signs. |

### Trading rules

- **Trade window:** both players confirm, any change resets both confirmations. 2% tax on coins, 5% on `/pay`.
- **Auction house:** buy-it-now only at launch. 1% listing fee (minimum 10 coins), 5% sale tax, 48-hour listings, 10 slots per player. Best opened once about 20 players are regularly online.
- **Bound items:** quest items, Essence and top-rarity boss gear can't be traded.

### What we measure

Coins in and out per source and sink per day, median and top-10% wealth by level, hours to reach each zone, and prices of 20 common auction items. If creation outpaces removal by more than 15% for a week, we retune.

## 6. The whole server: what we use, what we build

| Need | Decision |
|---|---|
| NPCs | **Use** Citizens (installed) |
| Economy balances | **Use** Vault / VaultUnlocked (installed), with exactly one economy provider |
| Basic admin shop | **Use** CrownEconomy (installed) |
| Homes, warps, basic commands | **Use** EssentialsX (installed), with its economy shortcuts turned off |
| Region protection | **Use** WorldGuard (installed) |
| Multiple worlds | **Use** Multiverse-Core (installed) |
| Building pastes | **Use** FastAsyncWorldEdit (installed) |
| Ranks and permissions | **Add** LuckPerms |
| Performance profiling | **Add** spark |
| Griefing logs and rollback | **Add** CoreProtect |
| Pre-generating the world | **Add** Chunky |
| Sharing stats with other plugins | **Add** PlaceholderAPI |
| Cheating | **Add** an anticheat before public launch, once one supports 26.3 |
| Menu, quests, parties, dungeons, auction house, pets, collections, events, housing | **Build ourselves.** They are too tied to our levels, gear and world to outsource. |

Each plugin to add needs to be checked for 26.3 support, and Will is asked before anything is downloaded.

## 7. Technical decisions

- **One plugin, one jar**, organized into `core`, `features`, `worldgen` and `integration`. Existing code moves over only when we are already working on it. No big-bang rewrite.
- **Every new feature has an on/off switch** in the config, so a broken feature can be turned off without removing the plugin.
- **One place grants rewards** (XP, coins, items) and **one place owns a player's data**. Every coin change is logged with a reason.
- **Content stays in YAML** (quests, buildings, loot, dungeon layouts) so it remains easy to read and edit. **Player data moves to SQLite**, a single-file database, because YAML can't safely handle things like an auction house. Migration is one feature at a time, with a backup first and the old files kept.
- **Trades and auctions use escrow and a claim box**, so a crash can't duplicate or swallow items. Anything unclear after a crash is frozen for an admin to look at.
- **Dungeons run in one permanent void world** with a pool of reusable slots spaced far apart (6 to start). Creating a new world per run freezes a Spigot server.
- **Spigot API only.** No Paper-only code, which keeps a later switch to Paper possible.
- **Testing:** automated tests where bugs are silent and expensive (money, rewards, loot math, data migration). A `/signo selftest` command that prints PASS or FAIL. Every feature ships with a 10-minute in-game checklist for Will.
- **Releases:** one script that stops the server, backs up, keeps the old jar and installs the new one, plus one script that rolls it back. A jar is never swapped while the server is running.

## 8. Player experience standards

Every feature has to meet these before it counts as done.

- No command is ever required. Everything is reachable from the main menu or an NPC.
- First real action within 30 seconds of joining, first gear upgrade within 5 minutes, first boss within 20.
- The player always knows the next step: one objective line and a waypoint.
- Anything locked says exactly how to unlock it.
- All menus share one layout: back bottom-left, close bottom-center, same colors, same click behavior.
- Anything costly or irreversible shows the cost, the odds and the result before a confirm click.
- Messages have fixed homes: action bar for combat, big title for milestones, chat for social messages and receipts, boss bar for events.
- One server resource pack owns rarity frames, icons, menu backgrounds and UI sounds.

## 9. Performance standards

Designed for 40 players online and 6 dungeon runs at once. A Minecraft tick has 50 ms before the server lags.

| Measure | Limit |
|---|---|
| Time per tick, 95% of the time | under 35 ms |
| Time per tick spent in our code, average | under 10 ms |
| Any single scheduled job, per tick | under 2 ms |
| Mobs in one dungeon run | 40 |
| Custom mobs on the whole server | 400 |
| Sidebar / HUD refresh | twice a second, only values that changed |
| Leaderboard updates | every 5 minutes, in the background |

Rules: no file or database work on the main thread, no world access off it, no per-tick scans of all entities or inventories, no forced chunk loads during gameplay. Every feature is profiled with spark before release.

## 10. Build roadmap

Each phase ends with something Will can play, and each feature is its own focused piece of work. We don't start a phase until the previous one has been playtested.

| Phase | Name | Contents | Done when |
|---|---|---|---|
| **1** | **Foundation + front door** | Backup and rollback scripts (with one restore actually tested), feature switches, SQLite player data, the single reward service and coin log, spark, and the main menu + Codex | Will joins, clicks the compass and reaches every existing system, and no one has lost any progress |
| **2** | **Living cities** | Building services, waystones, contract board, closing the shop and farm exploits | Walking into a new city gives you several things to do |
| **3** | **A reason to keep going** | Prologue and main story (Act 1 first), collections and bestiary, reputation, zone identities, clearer quests | A new player plays two hours without asking what to do |
| **4** | **Endgame** | Parties, instanced dungeons (one dungeon first, then more), accessories, elite mob mechanics, skill perk choices, the Forge | A group of friends wants to run the same dungeon again |
| **5** | **A shared world** | Trade window, auction house, world events, bounties and boss keys | Players make each other's game better by being online |
| **6** | **Status and polish** | Housing, mounts and companions, guilds, achievements, leaderboards, resource pack pass, anticheat, public launch checklist | Ready to open to the public |

### Phase 1, in order

1. Automated backup of worlds and plugin data, proven by restoring it once.
2. Release and rollback scripts.
3. `core` skeleton with feature switches, and `/signo selftest`.
4. SQLite storage, then move existing player levels, skills and quest progress into it.
5. Single reward service and coin log, with tests.
6. Main menu + Codex over the systems that already exist.

### Related work already in flight

A few older local branches touch systems in this plan (gear level lore, level-up rewards, Vanilla zone spawns, world-delete cleanup). Each should be checked and either merged into this branch or closed before the phase that touches the same code.

## 11. What we will not build

- **Classes or mana.** Skills, perk choices and gear already give players builds.
- **A bazaar or SkyBlock-style minions.** They need a large population, and passive income would wreck a small economy.
- **Open-world PvP or land-claim warfare.** It doubles the balancing work. Consensual duels at most.
- **Pay-to-win, gacha or loot boxes.** Cosmetics only, if anything is ever sold.
- **More skills or more building types** until the existing 14 and 62 all have a gameplay use.
- **Seasonal wipes or punishing login streaks.** Seasons reset leaderboards only.
