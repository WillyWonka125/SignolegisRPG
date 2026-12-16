# Economy changes

Every change made to the CrownEconomy plugin's settings, newest first: what changed and why.

## 16 December 2026: closed the free-money recipes

**File:** `plugins/CrownEconomy/shop.yml` on the server.
**Undo:** stop the server and rename `shop.yml.backup-2026-12-16-before-loop-fix` (same folder) back to `shop.yml`.

**Why:** 41 items sold to the shop for more than it cost to buy their ingredients and craft them. For example, cut copper stairs could be made for 6.75 coins and sold for 12.15. Anyone could repeat that forever for unlimited coins.

**What changed:** only the sell prices of those 41 items, each lowered to 90% of the cheapest way to get the item (buying it, or buying something and crafting or smelting it). No buy prices changed and no items were added or removed. After the change, `/sg shopcheck` finds 0 free-money items.

| Item | Cheapest way to get one | Old sell price | New sell price |
|---|---|---|---|
| Chiseled copper | 6.75 | 8.10 | 6.07 |
| Copper grate | 6.75 | 8.10 | 6.07 |
| Cut copper slab | 3.38 | 4.05 | 3.03 |
| Cut copper stairs | 6.75 | 12.15 | 6.07 |
| Cut copper | 6.75 | 8.10 | 6.07 |
| Exposed chiseled copper | 7.25 | 8.70 | 6.52 |
| Exposed copper grate | 7.25 | 8.70 | 6.52 |
| Exposed cut copper slab | 3.63 | 4.35 | 3.26 |
| Exposed cut copper stairs | 7.25 | 13.05 | 6.52 |
| Exposed cut copper | 7.25 | 8.70 | 6.52 |
| Magenta dye | 1.00 | 1.20 | 0.90 |
| Oxidized chiseled copper | 8.00 | 9.60 | 7.20 |
| Oxidized copper grate | 8.00 | 9.60 | 7.20 |
| Oxidized cut copper slab | 4.00 | 4.80 | 3.60 |
| Oxidized cut copper stairs | 8.00 | 14.40 | 7.20 |
| Oxidized cut copper | 8.00 | 9.60 | 7.20 |
| Waxed chiseled copper | 7.25 | 8.70 | 6.52 |
| Waxed copper grate | 7.25 | 8.70 | 6.52 |
| Waxed cut copper slab | 3.63 | 4.65 | 3.26 |
| Waxed cut copper stairs | 7.25 | 12.75 | 6.52 |
| Waxed cut copper | 7.25 | 8.70 | 6.52 |
| Waxed exposed chiseled copper | 7.75 | 9.30 | 6.97 |
| Waxed exposed copper grate | 7.75 | 9.30 | 6.97 |
| Waxed exposed cut copper slab | 3.88 | 4.95 | 3.48 |
| Waxed exposed cut copper stairs | 7.75 | 13.65 | 6.97 |
| Waxed exposed cut copper | 7.75 | 9.30 | 6.97 |
| Waxed oxidized chiseled copper | 8.50 | 10.20 | 7.65 |
| Waxed oxidized copper grate | 8.50 | 10.20 | 7.65 |
| Waxed oxidized cut copper slab | 4.25 | 5.40 | 3.82 |
| Waxed oxidized cut copper stairs | 8.50 | 15.00 | 7.65 |
| Waxed oxidized cut copper | 8.50 | 10.20 | 7.65 |
| Waxed weathered chiseled copper | 8.00 | 9.60 | 7.20 |
| Waxed weathered copper grate | 8.00 | 9.60 | 7.20 |
| Waxed weathered cut copper slab | 4.00 | 5.10 | 3.60 |
| Waxed weathered cut copper stairs | 8.00 | 14.10 | 7.20 |
| Waxed weathered cut copper | 8.00 | 9.60 | 7.20 |
| Weathered chiseled copper | 7.50 | 9.00 | 6.75 |
| Weathered copper grate | 7.50 | 9.00 | 6.75 |
| Weathered cut copper slab | 3.75 | 4.50 | 3.37 |
| Weathered cut copper stairs | 7.50 | 13.50 | 6.75 |
| Weathered cut copper | 7.50 | 9.00 | 6.75 |

## 2026-12-16: new ways to earn and spend coins (Phase 5)

These are in SignolegisRPG, on the new branch, so they only take effect once that version is installed. Nothing in CrownEconomy's files was changed. CrownEconomy's own config has a 5% auction tax. The plan's other fees (a 2% trade tax, a 5% `/pay` tax and a 1% listing fee) have not been set up or confirmed to exist.

| Change | Amount | Why | How to change it |
|---|---|---|---|
| World events pay the players who each did at least 5% of the fighting | They split 1,500 coins, up to 500 each. An event is planned 90 minutes after the last one ended, so usually one every 100 to 125 minutes. | A reason to show up together. The floor and the shared pot stop idle alt accounts from multiplying the payout. | `events.coins`, `events.pot` and `events.every_minutes` in the plugin's `config.yml` |
| Bounties pay when the wanted monster dies | 200 coins + 8 per monster level, 3 a day | A steady earner for solo players. The daily cap limits how much it can add. | `bounties.per_day` in `config.yml` |
| Boss keys are sold for coins | 750, 2,500 or 6,000 coins | A place for rich players' coins to go. Bosses drop gear and no coins. | `boss_keys.prices` in `config.yml` |

## 2026-12-16: fixes from the review

| Change | Before | After | Why | How to change it |
|---|---|---|---|---|
| Weekly contracts | Any number, one per town | 4 a week | Collecting weeklies from 20 towns paid about 12,000 coins a week in starter zones and 62,000 far out. | `cities.contracts.weekly_limit` |
| Contract kills | One kill counted for every open contract | One kill counts for one contract | Same reason. | Not configurable |
| Contract pay | Based on the town's zone | Based on the town's zone, but no more than your level + 10 | A new player shouldn't earn endgame pay by walking far out. | Not configurable |
| Open contracts | No limit | 12 at a time | Keeps the list, and the work done on every kill, small. | `cities.contracts.open_limit` |
| Dungeon XP | A third of a level at your level, every clear | A third of a level at the dungeon tier's level at most, and a quarter of that after 5 clears in a day | Tier I was an endless level farm, and levels pay coins. | `dungeons.full_pay_clears_per_day` |
| Dungeon rewards in a party | Paid to every member | Paid to members who did at least 5% of the damage | Idle alt accounts were paid in full. | Not configurable |
| Auction house for new players | Open to everyone | Opens at level 5, like `/pay` and `/trade` | New alt accounts could funnel coins through it. | `exploit_guards.transfer_min_level` |
