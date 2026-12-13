# Levels and Zones

**Summary:** You have one player level. It rises from quests and from killing mobs. Check it with `/level`.

## Leveling up
- XP needed to go from level L to L+1 is about `100 × L^1.5` (level 1→2 needs 100, level 10→11 about 3,162).
- There is no hard level cap.
- Vanilla XP, vanilla enchanting and anvils are separate and untouched.
- Each time you level up, you get coins: `20 + 10 × new level`, with bonuses every 5th level.

## Level bonuses
- **Health:** +1 heart every 3 levels, up to 20 hearts from levels. Gear can add more.
- **Attack and Defense** grow with level.
- Other skills are not affected by your player level.
- Past level 100, each level counts for half as much power.

## Zones
The world is split into rings around 0,0. Mob and quest difficult increase as you get farther out.

| Distance from 0,0 | Zone | Suggested player level |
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
- Some mobs have a **modifier** (like "Sluggish" or "Brutal"). Strong modifiers and modifiers in general are more common farther out.
- Rare "veteran" mobs can be several levels higher than their neighbors.
- The mob spawn rate in Zone 1 (Vanilla) is nerfed to provide an easier start.
- Mobs below ground (below y 0) tend to spawn with a higher average level.
- The damage you deal, and your targets remaining health, shows in the action bar.

## Taking damage
Damage you take is reduced by Defense: `damage × 100 / (100 + Defense)`. Damage from fire, falls and lava scale with your max health, so be careful!
