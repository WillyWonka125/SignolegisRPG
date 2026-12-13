# Levels and Zones

**Summary:** You have one player level. It rises from quests and from killing mobs. Check it with `/level`.

## Leveling up
- XP needed to go from level L to L+1 is about `100 × L^1.5` (level 1→2 needs 100, level 10→11 about 3,162).
- There is no level cap.
- Vanilla XP, vanilla enchanting and anvils are separate and untouched.
- Each level pays coins: `20 + 10 × new level`. Every 5th level pays an extra 250.

## What levels give you
- **Health:** +1 heart every 3 levels, up to 20 hearts from levels. Gear can add more.
- **Attack and Defense** grow with level.
- Past level 100, each level counts for half as much power.

## Zones
The world is split into rings around 0,0. Mobs and quests get harder farther out.

| Distance from 0,0 | Zone | Suggested quest level |
|---|---|---|
| 0 - 10,000 | Vanilla (first ring) | 5 |
| 10,000 - 20,000 | Zone 2 | 20 |
| 20,000 - 40,000 | Zone 3 | 40 |
| 40,000 - 80,000 | Zone 4 | 60 |
| 80,000 - 170,000 | Zone 5 | 85 |
| 170,000+ | Endless | 110 and rising |

In the Nether, distance counts 8 times. The End is a flat level 60.

## Mobs
- Hostile mobs show their level and a health bar: `[5] Zombie ▮▮▮▮▮▮▮▮▮▮`.
- Some mobs have a **modifier** (like "Sluggish" or "Brutal") with its own particle look. They are more common farther out.
- Rare "veteran" mobs can be several levels higher than their neighbors.
- Hostile mob spawns in the first ring are halved, so the starting area is calmer.
- Mobs below ground (below y 0) are a bit higher level.
- The damage you deal shows in the action bar.

## Taking damage
Damage you take is reduced by Defense: `damage × 100 / (100 + Defense)`. Fire, falls and lava scale with your max health so they stay dangerous.
