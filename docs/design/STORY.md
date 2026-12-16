# Signolegis: Story Bible and Main Questline

The canon and the main questline for the server. Companion to [NEXT_LEVEL_DESIGN.md](NEXT_LEVEL_DESIGN.md); where the two disagree about systems, that document wins. All names, numbers and rewards are starting values.

## Contents

1. [Premise and tone](#1-premise-and-tone)
2. [World and history](#2-world-and-history)
3. [Factions](#3-factions)
4. [The villain, the mystery, the payoff](#4-the-villain-the-mystery-the-payoff)
5. [Acts and chapters](#5-acts-and-chapters)
6. [Key NPCs](#6-key-npcs)
7. [Multiplayer rules](#7-multiplayer-rules)
8. [Collections and environmental lore](#8-collections-and-environmental-lore)
9. [Implementation order](#9-implementation-order)

---

## 1. Premise and tone

In Signolegis, the law is literal: a thing is not finished until it is written down and sealed, and the oldest law of all says **no subject may be laid to rest before their king.** King Osric the Second died sixty-one years ago and nobody wrote it down. His Chancellor hid the body to stop a civil war, and has governed in his name ever since, so every person who has died in the sixty-one years since is still waiting in line behind him. That is why the dead walk at night. The player is an ordinary newcomer who takes a gravedigger's job, discovers that graves here do not work, and follows that problem outward, capitol by capitol, until they are the one carrying a king to his own funeral.

**Central thematic question:** what do we owe the people who came before us, and how long may a good lie be kept for them?

**Emotional arc:** curiosity (something is odd) to sympathy (the monsters are somebody's family) to anger (someone did this) to doubt (he had a reason) to relief (we can let them go).

### Tone rules

1. **Dry, warm, a little grim.** Gallows humour from working people. Never gore, never nihilism.
2. **Bureaucracy is the horror and the joke.** The scariest sentence in the game is "Your form is in order."
3. **The dead are people.** Story text never calls them monsters after Chapter 1. Killing them is described as "putting them down to sleep for a while". They get up again. This also explains respawning mobs.
4. **Small before large.** Every chapter opens on one person's problem and only then shows the kingdom's.
5. **Say it in two lines.** Story NPC lines are at most ~140 characters, since they are read in chat. No conversation runs past 8 lines without a choice or an objective.
6. **No chosen one.** The player matters because they keep turning up. No prophecies about them.
7. **Plain words.** Medieval, not faux-medieval. No "thee", no apostrophe names, no invented nouns where an English one works.

### Narrative pillars against design pillars

| Game pillar (design doc) | Story pillar |
|---|---|
| Cities are where you become someone | Every act asks a city to trust you with a little more paperwork |
| Distance is where you prove it | The truth is further out; the lie is thickest at home and thins with distance |
| Buildings do things | Every chapter is solved inside a building type that already generates |
| Reputation remembers you | Factions disagree about the ending, and tell you so |

---

## 2. World and history

Dates are counted in **SL** (Sealed Law), from the first charter. The game opens in **SL 412**.

| Year | Event |
|---|---|
| SL 1 | **Ysolde the Notary**, first queen, writes the First Charter. The land accepts it: in Signolegis a properly sealed law is true. Name: *signum legis*, the sign of the law. |
| SL 1 to 90 | The kingdom grows outward in rings. Each ring is a **zone**, chartered in turn and governed from four **capitols**, one for each road. |
| SL 188 | The **Order of Precedence** is sealed: among other things, the line of burial follows the line of rank. A harmless ceremonial law for 163 years, because kings got buried promptly. |
| SL 290 to 351 | The outermost ring is surveyed and never chartered. No law holds there. It is called **the Unwritten**. |
| SL 351, Midwinter | King Osric II dies in his sleep with two heirs and two armies. Chancellor **Aurel Vane** seals the bedchamber and announces that the king is unwell. |
| SL 351, spring | The first man to get up out of his coffin is a cooper named Hobb. It is recorded as a clerical error. |
| SL 360 to 405 | The Long Indisposition. The dead accumulate. Villages wall up, outer towns are abandoned (the generated ruins), crypts fill and lock from the inside (the generated dungeons). |
| SL 405 | Vane begins quietly closing roads between zones so nobody compares notes. |
| SL 412 | A newcomer answers a notice: *Gravedigger wanted. Previous experience of persistence an advantage.* |

### Rules of the world

- A sealed law is true. An unsealed or falsely sealed one is just paper.
- A law can only be changed by the sovereign, or by all sixteen capitol seals pressed together.
- The dead return at night, in the dark, or underground. They remember in fragments and grow less themselves with time. The oldest are bones.
- Animals are unaffected. Illagers and bandits are living people. Nether and End creatures are outside the law entirely and nobody has a good explanation.
- **Players get up again because they are subjects too.** Death and respawn are canon. NPCs find it rude to mention.
- Volcanoes are where the old kingdom burned its cancelled laws. They are still warm.

### Banned retcons

1. Osric died naturally. Vane did not kill him.
2. Vane never profited personally. He lives in one room.
3. The dead cannot be cured or brought back to life. The only good ending for them is rest.
4. No living character knew the whole truth except Vane before Act IV.

### The sixteen capitols

The generator places one capitol north, east, south and west in each of zones 2 to 5. Coordinates and current display names are procedural, so story content keys every capitol by **zone + direction** (`z2_north` ... `z5_west`) and never by position. The names below are canon and replace the generated name (needs new: fixed name per capitol, see section 9).

Each zone ring has a theme, and each capitol keeps one of the sixteen seals.

**Zone 2, the Working Ring.** What the kingdom makes.

| Key | Capitol | Identity | Story hook |
|---|---|---|---|
| `z2_north` | **Aldmere** | Grain and granaries | Harvest records list 300 more workers than the town has living people. They still clock in at night. |
| `z2_east` | **Candlemark** | Chandlers and churches | Sells vigil candles by the thousand. Sales tripled in SL 351 and never came down. |
| `z2_south` | **Saltgate** | Fishing and docks | Boats come back crewed by one man more than left. The crews have agreed not to count. |
| `z2_west` | **Oxenholt** | Timber and coopering | Hobb the cooper's home. His shop still opens after dark and his barrels are excellent. |

**Zone 3, the Lettered Ring.** What the kingdom remembers.

| Key | Capitol | Identity | Story hook |
|---|---|---|---|
| `z3_north` | **Quillminster** | Scriptoria and schools | Every book printed after SL 351 is missing the same page. |
| `z3_east` | **Verity** | Courts and notaries | A judge has adjourned one inheritance case 61 times, on the grounds that nobody is legally dead. |
| `z3_south` | **Mercy's Reach** | Hospitals and hospices | The physicians keep a secret ward for patients who died and are embarrassed about it. |
| `z3_west` | **Gildenport** | Glass and jewellery | A portrait painter is paid each year to paint the king slightly older. He has never met him. |

**Zone 4, the Iron Ring.** What the kingdom defends.

| Key | Capitol | Identity | Story hook |
|---|---|---|---|
| `z4_north` | **Frosthold** | Keeps and barracks | The garrison lost a battle in SL 362 and has re-fought it, both sides dead, every winter since. |
| `z4_east` | **Cinderchester** | Foundries under a volcano | Cast the royal seal matrices. Has an order on file for a second Great Seal, placed by Vane. |
| `z4_south` | **Gallowshaven** | Prisons and tolls | A prisoner serving life died in SL 370. The warden cannot release him, on a technicality. |
| `z4_west` | **Bellcastle** | Bell founders | Holds the mourning bell, the only bell that must be rung for a king. Its clapper is missing. |

**Zone 5, the Crowned Ring.** What the kingdom was.

| Key | Capitol | Identity | Story hook |
|---|---|---|---|
| `z5_north` | **Osricstead** | The king's birthplace | His midwife's register has a second entry that night. He had a twin. |
| `z5_east` | **Abbeymouth** | Abbeys and monasteries | The monks wrote the funeral rite from memory every year for 61 years, so it would be ready. |
| `z5_south` | **Treasuremere** | Treasury and customs | Has paid the king's household expenses for six decades. The largest line item is salt and ice. |
| `z5_west` | **Lastminster** | Cathedral city on the edge of the Unwritten | Has an empty royal tomb, dusted daily. |

---

## 3. Factions

The design doc calls for 4 to 6 factions plus per-city standing. There are five. Each has a home building type (where its rank services live), a theory of the ending, and a reason to distrust the others.

| Faction | Who they are | Wants | Ending they argue for | Home buildings | Rank unlocks |
|---|---|---|---|---|---|
| **The Chancery** | Clerks and officials | Order. No civil war | Keep the lie until a safe heir exists | Town hall, courthouse, treasury, scriptorium | Travel discounts, houses, fee reductions |
| **The Lantern Order** | Priests, gravediggers, nurses | Rest for the dead | Bury him now, whatever it costs | Church, chapel, abbey, hospice, cathedral | Curse removal, buffs, healing services |
| **The Free Charters** | Guilds and merchants | Trade and open roads | End the monarchy, govern by council | Guildhall, market hall, inn, warehouse | Contract slots, shop tiers, auction perks |
| **The Marchwardens** | Frontier watch and soldiers | Survivable nights | Bury him, but crown someone the same hour | Guardhouse, barracks, keep, training grounds | Bounties, weapon tiers, combat titles |
| **The Unlisted** | Bandits, exiles, deserters, people struck off the rolls | To be counted | Burn all sixteen seals and be done with sealed law | Bandit camps, ruins, the Unwritten | Smuggler wares, relic leads, cosmetic trails |

Every settlement's own standing is separate and apolitical: it measures whether *that town* likes you. Faction standing comes from story choices and contracts. No faction is ever locked out permanently; a choice against a faction costs standing that contracts can earn back.

---

## 4. The villain, the mystery, the payoff

### Aurel Vane, Lord Chancellor

Ninety-four years old, kept upright by stubbornness and a law he sealed in the king's name deferring his own death. He is polite, exhausted and almost always right in the short term. In SL 351 he had one night to prevent a war that would have killed a third of the kingdom, and he prevented it. Every year since, ending the lie has been slightly more catastrophic than continuing it, so he has continued it.

He never fights the player with contempt. He fights them with delay: closed roads, lost forms, reasonable men sent to ask them to stop. His actual military arm is **the Bailiffs**, dead soldiers bound by forged warrants to serve until relieved.

### The mystery, in layers

| Question | Raised | False answer | Answered |
|---|---|---|---|
| Why won't the dead stay buried? | Prologue | A curse on this town | Act I: it is kingdom-wide and it is legal |
| What law does it? | Act I | A necromancer's forgery | Act II: the Order of Precedence, a real law |
| Who are they waiting for? | Act II | A missing saint | Act III: the king |
| How can the king be dead if he signs things? | Act III | The king is one of the walking dead | Act IV: he never signed anything. Vane does |
| Why would Vane do it? | Act IV | Power | Act V: the twin, the two armies, the war that didn't happen |

### The payoff

In Act V the player finds Osric where he has always been: in his own bed, in a sealed room, packed in sixty-one years of ice from Treasuremere. He does not rise, because he is first in line and there is nobody ahead of him to wait for. He is the only peaceful corpse in the kingdom.

The climax is a boss fight with Vane, then a funeral. When the earth goes over the king, every dead person in the chapter's cast sits down, says one last line, and stops. Hobb the cooper, whom the player met in the first ten minutes, asks whether anyone will mind the shop.

**The last choice** is what gets written on the headstone, under the name:

- *"He was the last of them."* (Free Charters: council)
- *"His line endures."* (Marchwardens: the twin's granddaughter is crowned)
- *"He kept them waiting."* (Unlisted: the seals are broken)
- *"Rest."* (Lantern Order: the question is left to the living)

It grants a permanent title and changes what that player's story NPCs say. It does not change the shared world.

### Why mobs still exist afterwards

The burial releases those with a name on the rolls. Sixty-one years of the unrecorded, the misfiled and the Unwritten remain, and finding them is the endgame (Act VI). The fiction gets better, and no system has to be switched off.

---

## 5. Acts and chapters

One act per zone. Level bands follow `quest_level` in `config.yml` (5, 20, 40, 60, 85, 110).

**Objective vocabulary.** Every step below uses one of the eleven existing types: `TALK`, `DELIVER`, `COLLECT`, `KILL`, `FIND`, `BOSS`, `ENTER`, `LOCATION`, `PAY`, `WAIT`, `LEVEL`. Branching uses existing conversation `choices`, `set`, `if` and `goto`. "resolved" means the place or person is picked from generated settlements and anchors when the chapter starts, as quest templates already do. Anything beyond that is marked **needs new:**.

**Chapter ids** are `story_p`, `story_1_1` and so on, chained with `QUEST_COMPLETED` prerequisites.

### Branch map

Choices inside a chapter change method and always converge before the chapter ends. Only two choices persist across chapters.

```
P -> I.1 -> I.2 -> I.3 -> II.1 -> II.2 -> III.1 -> III.2
                            [A]
         -> IV.1 -> IV.2 -> V.1 -> V.2 -> VI (repeatable)
              [B]                  [epitaph]

[A] II.1  Return Hobb's confession to his widow, or file it with the court.
          Seen at: II.2 (who helps you in), V.2 (who speaks at the funeral).
[B] IV.1  Publish the forged warrants now, or hold them for proof.
          Seen at: IV.2 (towns cheer or riot in dialogue), V.1 (Vane's opening line).
```

### Prologue: Previous Experience of Persistence

- **Level band:** 1 to 5. About 20 minutes.
- **Giver:** Maud Ferrier, sexton (starter settlement, church or chapel).
- **Summary:** You are hired to rebury the same man for the third time this week. He is very apologetic about it.
- **Steps:**
  1. `TALK` Maud at the church. She hands over the job and tells you where the night will come from.
  2. `COLLECT` 8 logs for a coffin lid. (First gathering, first skill XP.)
  3. `DELIVER` the logs to the resolved blacksmith or cooper. Reward mid-quest: a first weapon. (First gear upgrade inside 5 minutes.)
  4. `KILL` 6 zombies at a resolved graveyard site outside town. Maud: "Gently, if you can."
  5. `BOSS` **Hobb, Again**, a zombie with `slam`, low health multiplier. He drops a quest item: a cooper's mark from Oxenholt, dated SL 351.
  6. `TALK` Hobb, sitting up in the church afterwards, who says he was told there would be a wait.
- **Uses:** town or city, church/chapel, blacksmith or cooper, graveyard site.
- **Reward/unlock:** story XP, starter armour (`GEAR`), main menu Story tab, title *Gravedigger*.
- **Leads to:** D1 The Bellfounder's Undercroft.
- **Onboarding note:** every mechanic is taught because Maud needs something done. No line in the prologue mentions a menu or a key.

### Act I: The Quiet Parish (zone 1)

#### I.1 Head Count

- **Level band:** 5 to 10. **Giver:** Maud.
- **Summary:** If it is only Hobb, it is a haunting. Maud wants to know if it is only Hobb.
- **Steps:**
  1. `ENTER` any village.
  2. `FIND` the burial register, hidden at a resolved `HIDING_SPOT`.
  3. `ENTER` a ruined settlement.
  4. `KILL` 15 skeletons there.
  5. `DELIVER` the register to Maud. The living population and the buried do not add up, in the wrong direction.
- **Uses:** village, ruins. **Reward:** standard gear, first waystone free.
- **Leads to:** D1.

#### I.2 Proper Channels

- **Level band:** 10 to 15. **Giver:** Tobin Ashe, junior clerk (town hall).
- **Summary:** Maud files a complaint. The Chancery has a form for reporting the dead walking, pre-printed, which is the first really frightening thing that has happened.
- **Steps:**
  1. `TALK` Tobin at a resolved town hall.
  2. `PAY` the filing fee. He is very sorry about the fee.
  3. `WAIT` 120 seconds "for processing". Tobin talks to you while you wait, and lets slip how old the form is.
  4. `FIND` the form's print order in a resolved scriptorium or library. It is dated SL 352.
  5. `TALK` Tobin, with a choice of how to confront him (accuse, ask, joke). All three converge on him giving you a name: a crypt the Chancery pays to keep locked.
- **Uses:** town hall, scriptorium/library. **Reward:** coins, first faction introduction (Chancery and Lantern standing).
- **Leads to:** D1.

#### I.3 The Locked Crypt

- **Level band:** 15 to 20. **Giver:** Maud. **Act boss.**
- **Summary:** The crypt is locked from the inside. The people inside locked it, out of consideration for their families.
- **Steps:**
  1. `LEVEL` 15.
  2. `ENTER` a dungeon of tier 1 or higher.
  3. `KILL` 20 mobs of any kind.
  4. `BOSS` **The Considerate Man**, a skeleton at the dungeon's `BOSS_SPAWN` anchor, abilities `summon`, `slam`. Drops a tablet: a fragment of a sealed law.
  5. `DELIVER` the tablet to Maud. It is signed by the king, and it is real. Nobody cursed anyone.
- **Uses:** crypt dungeon. **Reward:** story XP, rare gear, title *Sexton's Hand*, zone 2 unlock quest complete.
- **Leads to:** D1 The Bellfounder's Undercroft, the first instanced dungeon.

### Act II: Night Shift (zone 2)

#### II.1 A Cooper of Good Character

- **Level band:** 20 to 30. **Giver:** Hobb (now walking with you as a story contact).
- **Summary:** Hobb remembers he had a wife in Oxenholt. He would like to see whether she is all right, and would like someone to go in first and check that she wants to see him.
- **Steps:**
  1. `ENTER` capitol Oxenholt (`z2_west`). **needs new:** ENTER by capitol key; until then, any capitol.
  2. `TALK` Edith, his widow, at a resolved cooper. She is 88.
  3. `COLLECT` what she asks for: bread, a candle, a bottle for two.
  4. `FIND` Hobb's sealed confession under his old workbench: he witnessed a royal servant buying ice by the cartload the week he died.
  5. `TALK` Edith, with persistent choice **[A]**: give her the confession to keep, or file it in court. **needs new:** story flags that persist between quests (until then, two mutually exclusive follow-up quests gated on completion).
  6. `WAIT` 60 seconds while they sit together. This step has no other purpose and must not be cut.
- **Uses:** capitol, cooper, house. **Reward:** long XP, gear, Collections tab: *Last Words*.
- **Leads to:** D2 The Drowned Assize.

#### II.2 The Order of Precedence

- **Level band:** 30 to 40. **Giver:** Sister Agnes Vey, Lantern Order. **Act boss.**
- **Summary:** The tablet cites a parent law. A copy went down with a court barge off Saltgate, crew and all. They are still in session.
- **Steps:**
  1. `TALK` Agnes at a resolved abbey or church.
  2. `ENTER` a dock or settlement by water. Story text names Saltgate.
  3. `DELIVER` candles from a resolved chandler to Agnes, for the walk down.
  4. `ENTER` a dungeon of tier 2 or higher.
  5. `BOSS` **Justice Merrick, Presiding**, a drowned with `summon`, `teleport`. Drops the Order of Precedence.
  6. `TALK` Agnes, who reads the relevant clause aloud. They are not cursed. They are queueing.
- **Uses:** abbey, chandler, dock, dungeon. **Reward:** story XP, rare gear, title *Friend of the Court*, zone 3 unlock.
- **Leads to:** D2 The Drowned Assize.

### Act III: The Missing Page (zone 3)

#### III.1 Errata

- **Level band:** 40 to 50. **Giver:** Percival Dunn, proofreader (scriptorium).
- **Summary:** Percival has spent nineteen years trying to find the page missing from every book since SL 351, and would like to be told he is not mad.
- **Steps:**
  1. `TALK` Percival at a resolved scriptorium. Story text names Quillminster.
  2. `FIND` a first piece in a library.
  3. `FIND` a second piece in a schoolhouse.
  4. `KILL` 25 pillagers at a resolved bandit camp, the Unlisted having stolen the third piece for resale.
  5. `TALK` Rook at the camp. Choice: threaten, buy, or ask nicely. All three get the piece.
  6. `DELIVER` the page to Percival. It is the almanac page for royal obituaries. It has been left blank by order.
- **Uses:** scriptorium, library, schoolhouse, bandit camp. **Reward:** long XP, gear, Unlisted standing opens.
- **Leads to:** D3 The Long Archive.

#### III.2 First in Line

- **Level band:** 50 to 60. **Giver:** Rook, of the Unlisted. **Act boss.**
- **Summary:** If the dead are queueing, someone is at the front. The Unlisted know where the Chancery stores what it cannot destroy.
- **Steps:**
  1. `LEVEL` 50.
  2. `ENTER` a wizard tower site, to have the page's erased ink read.
  3. `COLLECT` materials for the reading (ink sacs, glass, amethyst).
  4. `ENTER` a dungeon of tier 3 or higher.
  5. `BOSS` **The Archivist**, an evoker with `teleport`, `summon`, `fire`. Drops a death notice, drafted and never sealed: *Osric, second of that name.*
  6. `DELIVER` it to Percival. He is not mad. He asks to sit down.
- **Uses:** wizard tower, deep dungeon. **Reward:** story XP, epic gear, title *Reader*, zone 4 unlock.
- **Leads to:** D3 The Long Archive.

### Act IV: Serve Until Relieved (zone 4)

#### IV.1 The Warden's Technicality

- **Level band:** 60 to 72. **Giver:** Captain Brenna Holt, Marchwardens (guardhouse).
- **Summary:** Holt's own father is a Bailiff. She wants to see the warrant that keeps him on duty, and the signature on it.
- **Steps:**
  1. `TALK` Holt at a resolved guardhouse or keep.
  2. `ENTER` a prison. Story text names Gallowshaven.
  3. `KILL` 30 wither skeletons or skeletons (the Bailiffs) at a resolved site.
  4. `FIND` three years of warrants in a treasury or courthouse. The king's signature is identical on all of them, to the hair.
  5. `TALK` Holt, with persistent choice **[B]**: publish the forgeries now, or hold them until there is a body. (Same **needs new:** as [A].)
- **Uses:** guardhouse, prison, treasury. **Reward:** long XP, epic gear, bounty board unlock flavour.
- **Leads to:** D4 The Cinder Mint.

#### IV.2 Second Seal

- **Level band:** 72 to 85. **Giver:** Holt. **Act boss.**
- **Summary:** A forger needs a die. It was cast at Cinderchester, and the founder kept the mould.
- **Steps:**
  1. `ENTER` a foundry.
  2. `DELIVER` metal and fuel to the founder, Fenwick, who will only talk business with a customer.
  3. `ENTER` a volcano.
  4. `FIND` the mould in a lava tube alcove (`HIDING_SPOT`), among cancelled laws that never finished burning.
  5. `BOSS` **Sergeant Holt, Unrelieved**, at the volcano's `BOSS_SPAWN`, abilities `slam`, `fire`, `summon`. At zero health he asks the player one question: "Am I relieved?"
  6. `TALK` Captain Holt. She answers him.
- **Uses:** foundry, volcano. **Reward:** story XP, legendary-track gear, title *Relief*, zone 5 unlock.
- **Leads to:** D4 The Cinder Mint.

### Act V: Long Live (zone 5)

#### V.1 Salt and Ice

- **Level band:** 85 to 98. **Giver:** Aurel Vane, by letter, then in person.
- **Summary:** The Chancellor invites the player to tea. He tells them everything, truthfully, and then asks them to go home. It is a good argument.
- **Steps:**
  1. `ENTER` a capitol, then `TALK` Vane in the palace. His first line depends on [B].
  2. `FIND` the midwife's register: the twin.
  3. `ENTER` an abbey, and `TALK` Abbot Cedric, who has the funeral rite ready and has had it ready for 61 years.
  4. `COLLECT` what a king's burial needs: gold, candles, white wool, a named shovel from Maud's prologue line of work.
  5. `KILL` 40 mobs of any kind holding the road to Lastminster.
- **Uses:** palace, abbey. **Reward:** long XP, epic gear, Maud returns as a character.
- **Leads to:** D5 The Siege Below.

#### V.2 The Funeral

- **Level band:** 98 to 110. **Giver:** Maud. **Final boss.**
- **Summary:** Carry the king from his bed to his tomb. The man who loved him most will try to stop you.
- **Steps:**
  1. `ENTER` a dungeon of tier 5 or higher: the sealed apartments.
  2. `FIND` King Osric. He is represented by the quest item *The King*, stack size one. **needs new (optional):** an escort or carry objective with a visible bier.
  3. `BOSS` **Aurel Vane, For the King**, abilities `teleport`, `summon`, `slam`, `fire`.
  4. `ENTER` a cathedral. Story text names Lastminster.
  5. `TALK` Abbot Cedric for the rite. The released cast each get one line, with variants by [A]. The conversation ends on the epitaph choice.
  6. `WAIT` 45 seconds. Bells. Nobody speaks. **needs new (optional):** a per-player cutscene (title text, sound, time-of-day change).
- **Uses:** tier 5 dungeon, cathedral. **Reward:** story XP, relic (unique accessory *Osric's Ring* once accessories ship; named gear until then), epitaph title, Endless unlock.
- **Leads to:** D6 The King's Bed, the endgame dungeon.

### Act VI: The Unwritten (Endless)

#### VI.1 Names

- **Level band:** 110+, repeatable weekly. **Giver:** Hobb's replacement: Edith's granddaughter, who kept the shop open.
- **Summary:** Out past the last charter are the dead nobody wrote down. They cannot rest until somebody finds out who they were.
- **Steps (generated from a pool each week):**
  1. `ENTER` a ruin, site or dungeon far out.
  2. `FIND` an object with a name on it.
  3. `KILL` or `BOSS` whatever is guarding the person it belonged to.
  4. `DELIVER` the object to the granddaughter, who writes the name in the book.
- **Uses:** ruins, stone circles, graveyards, deep dungeons, world trees. **Reward:** standard endgame payout, Names collection progress, cosmetic milestones at 10, 50 and 200 names.
- **Leads to:** every instanced dungeon on its higher difficulty tiers.

### Dungeon ladder

| Dungeon | From | Theme | Signature boss mechanic for Phase 4 |
|---|---|---|---|
| D1 The Bellfounder's Undercroft | Act I | Crypt | Ring bells to make sleeping adds lie back down |
| D2 The Drowned Assize | Act II | Flooded court | Objections: interrupt a telegraphed cast or take the sentence |
| D3 The Long Archive | Act III | Stacks and vaults | Lights out: keep lanterns lit or the boss teleports freely |
| D4 The Cinder Mint | Act IV | Volcano foundry | Warrants: a marked player must be relieved by a teammate |
| D5 The Siege Below | Act V | Buried battlefield | Both armies are dead and can be turned on each other |
| D6 The King's Bed | Act V, endgame | Ice palace | Precedence: adds must be put down in order of rank |

---

## 6. Key NPCs

### Maud Ferrier, sexton
- **Role:** mentor. **Wound:** buried her husband nine times. **Wants:** a quiet parish. **Needs:** permission to grieve.
- **Voice:** short sentences, imperatives, practical nouns. Never says "dead"; says "ours". Deflects feeling into chores.
- **Would never say:** "I fear some dark magic is at work." (Too abstract, too fantasy.)
- **Lines:**
  - Offer: "Can you dig? Good. Can you dig the same hole twice without making a remark?"
  - In progress: "Gently with them. That one used to bring me eggs."
  - After V.2: "I put him in this morning. He stayed. Sorry. Give me a minute."

### Hobb, cooper, deceased
- **Role:** comic heart, first face of the dead. **Wound:** died with a job half finished. **Wants:** not to be a bother. **Needs:** to be allowed to stop.
- **Voice:** apologetic, run-on, loses the end of thoughts. Talks about barrels when frightened. Never describes being dead.
- **Would never say:** "Avenge me."
- **Lines:**
  - "Sorry. I know. I did try staying down this time."
  - "Is it still, what's his name, on the throne? Only they said there'd be a short wait."
  - "You'll want to oil the hoops on that last one. If nobody's. If I'm not."

### Tobin Ashe, junior clerk
- **Role:** the system with a face. **Wound:** none yet, which is his problem. **Wants:** to not get in trouble. **Needs:** to get in trouble once.
- **Voice:** passive constructions, hedges, procedural vocabulary. Says the true thing last, quietly.
- **Would never say:** "I don't care about the rules."
- **Lines:**
  - "There is a form for that. I'd ask you not to think about the fact that there is a form for that."
  - "It would be my understanding that that crypt is not of interest."
  - "My mother comes home most nights. I haven't filed her."

### Sister Agnes Vey, Lantern Order
- **Role:** conscience. **Wound:** faith without any funerals that work. **Wants:** to finish a single rite. **Needs:** allies who aren't holy.
- **Voice:** blunt, funny, mild profanity of the "saints' teeth" kind. Asks questions she knows the answer to.
- **Lines:**
  - "Saints' teeth. They aren't haunting you, child. They're queueing."
  - "I have said the words over four thousand people. I'd like them to take, once."

### Rook, of the Unlisted
- **Role:** rogue ally. **Wound:** declared dead by mistake at 19, and therefore owns nothing, is married to nobody and cannot legally be arrested. **Wants:** a name. **Needs:** to decide what it's for.
- **Voice:** fast, mocking, prices everything. Never gives a straight yes.
- **Lines:**
  - "You can't threaten me. I checked. I'm not here."
  - "Forty coins for the page, or you say please and mean it. Most people find the coins easier."

### Captain Brenna Holt, Marchwardens
- **Role:** the soldier. **Wound:** her father still stands his post, dead. **Wants:** to know who signed. **Needs:** to give one order herself.
- **Voice:** clipped, military, no adjectives. Ranks and times. Cracks only in second-person lines.
- **Lines:**
  - "He's been on that gate since I was six. Somebody signs for that. Find me who."
  - "Yes, Da. You're relieved. Go on in, it's warm."

### Aurel Vane, Lord Chancellor
- **Role:** antagonist. **Wound:** he loved the king and was alone with him when he died. **Wants:** one more year of peace, every year. **Needs:** someone to take it from him.
- **Voice:** long, balanced sentences, precise, hospitable. Concedes your best point before answering it. Never raises his voice, never lies to the player in person.
- **Would never say:** "Fool! You cannot stop me."
- **Lines:**
  - "You are entirely right. I would ask only how many of the living you are willing to spend on being right."
  - "I thought it would be a week. You must understand that. I bought ice for a week."
  - Defeated: "Mind the stairs with him. He never liked being jolted."

### Exemplar scene (engine format)

```yaml
# I.2, final TALK. Function: reveal + establish relationship.
conversation:
  - "You went and read the date."
  - "I did hope you wouldn't read the date."
  - text: "Well. You've read it."
    choices:
      - { text: "You knew.", reply: "I suspected, in a junior capacity.", set: tobin=accused }
      - { text: "Are you all right?", reply: "No one has put that to me on the record.", set: tobin=asked }
      - { text: "Is there a form for this?", reply: "...Seventeen-C.", set: tobin=joked }
  - { text: "There's a crypt we pay a man not to open. I didn't say which.", if: tobin=accused }
  - { text: "There's a crypt we pay to keep shut. I think you should be the one who asks why.", if: tobin=asked }
  - { text: "Seventeen-C is for crypts. There is only ever one address on it. Here.", if: tobin=joked }
```

---

## 7. Multiplayer rules

1. **Story state is per player, the world is shared.** Nothing a player does in the story changes blocks, settlements or what another player can do.
2. **No shared NPC ever dies, leaves or is replaced.** Story deaths happen only to quest-spawned actors (bosses, per-quest NPCs). A released character stays in place for players who haven't reached that point; for players who have, they show their *after* dialogue (Hobb: "Don't mind me. I'm somebody else's chapter.").
3. **Dialogue keys off the listener.** One NPC, many players, each hearing the lines for their own chapter. The existing per-player quest dialogue covers offer, in-progress, complete and after.
4. **Spoiler line.** No NPC ambient line, building name, title or server announcement may reveal that the king is dead. Act titles shown to others stay vague (*"Alex finished Act III"*). Epitaph titles are hidden from players who haven't finished V.2.
5. **Helping is always allowed, skipping never happens.** A veteran can fight a newcomer's boss with them (bosses already split XP by damage). Credit for the chapter goes only to players who are on it. With parties (Phase 4), members on the *same step* share credit.
6. **Every story boss is personal.** `BOSS` already spawns for the quest holder and gives the drop to the holder only. Story bosses must never be a shared, claim-once template (`shared` stays false on all story content).
7. **Contention-safe places.** Story `FIND` and `BOSS` steps resolve per player and prefer an anchor no other active story player is using. If a fight is already running at the anchor, the next player waits or gets another one.
8. **Choices are personal and never split a party.** Persistent choices [A], [B] and the epitaph alter dialogue, standing and titles only. Friends who chose differently can still play everything together.
9. **Catch-up.** Story XP scales to the lower of quest and player level already. Players far above a chapter's band can play it for story rewards without farming it; chapters are `max_completions: 1`.
10. **Stuck protection.** Any resolved place that no longer exists or can't be reached can be re-resolved by talking to the chapter giver ("I can't find it"). **needs new:** re-resolve action.

---

## 8. Collections and environmental lore

All of this is optional. The critical path above is complete without any of it.

### Lore tiers

| Tier | Audience | Content |
|---|---|---|
| 1 Surface | Everyone | Chapter dialogue, act bosses, capitol names, the funeral |
| 2 Engaged | Explorers | Capitol hooks as side quests, building notes, bestiary entries, rumors at taverns |
| 3 Deep | Lore hunters | Inference props, the ice trail, the twin's line, names in Act VI |

### Collections

| Collection | Source | Unlocks | Payoff text |
|---|---|---|---|
| **Last Words** (40 notes) | Loot chests in houses and crypts | Stat bonus per 10 | Letters written by the dead at night to the living. The 40th is Hobb's, to Edith. |
| **Bestiary: the Queue** | Kill counts per undead type | Lore line at each milestone | Each tier says more about who they were: "Most were wearing their good shoes." |
| **Cancelled Laws** (16) | Volcano alcoves | Cosmetic titles | Repealed laws, mostly absurd. The sixteenth is Vane's resignation, sealed SL 360 and then cancelled by him. |
| **The Ice Ledger** (12) | Warehouses, tollhouses, customs houses | Relic lead | Delivery receipts for ice that, put in order, form a route to the king. |
| **Royal Portraits** (8) | Manors, noble estates, town halls | House trophy (Phase 6) | The same king painted slightly older each decade, by men who never saw him. |
| **Seals of the Capitols** (16) | Visit every capitol | Waystone discount, title *Well Travelled* | A line of history from each. All sixteen together spell out the First Charter. |

### Environmental beats by building type

These ride on existing building kinds, so they appear wherever the generator puts them.

| Building | What is there | What the player infers | Left unanswered | Tier |
|---|---|---|---|---|
| House | Table laid for one more than there are beds | Someone comes home at night | Whether they eat | 2 |
| Church / chapel | Door barred from the outside, cushion placed inside the bar | They are kept out, kindly | Who sits with them | 1 |
| Graveyard site | Ladder left leaning in an open grave | It is for getting out | Who keeps replacing it | 1 |
| Tavern / inn | One stool, always clean, a full mug in front of it | A regular who died | Who drinks it by morning | 2 |
| Prison | Tally marks that continue past the space on the wall and onto the ceiling | A sentence that outlived the man | What he did | 2 |
| Cathedral | One niche with a name plate and no date | A tomb is waiting for somebody important | (Answered in V.2) | 3 |
| Treasury | A ledger open at "Household, H.M.", largest line: ice | The king needs ice | (Answered in V.1) | 3 |
| Ruins | Table and chairs carried neatly outside and stacked | The town left calmly, leaving room for its dead to stay | Where the living went | 2 |
| Bandit camp | A board of names, each crossed out and rewritten by hand | These people were struck off and put themselves back | The one name not rewritten | 3 |
| Stone circle | No inscription anywhere | This predates writing, so it predates the law | What kept the dead down before Ysolde | 3 |

Lighting convention for builders and future story passes: soul fire marks places where the dead are welcome, ordinary fire marks places kept for the living, and no building has both until after the funeral.

### Tavern rumors (Phase 2 service, story-safe)

Safe for any player at any chapter:
- "Cousin of mine says it's the same out east. Then they closed the road."
- "Don't lock your door at night. It's rude."
- "Cooper over Oxenholt way does lovely work. Only takes orders after dark."
- "King's poorly. King's been poorly since my gran was a girl."

---

## 9. Implementation order

### Buildable in Phase 3 now, with existing objective types

1. **Story templates.** Prologue and Act I as quest content, reusing the template resolver for buildings, targets, people and anchors. The one piece of real engineering here is item 1 in the new-tech list.
2. **Prologue** (`story_p`), playtested alone against the 30-second, 5-minute and 20-minute standards.
3. **Act I** (`story_1_1` to `story_1_3`), with the act boss at a generated crypt's `BOSS_SPAWN` anchor standing in for D1.
4. **Lore books and tavern rumors** for Act I, then the Last Words and Bestiary collections alongside the Phase 3 collections system.
5. **Acts II and III**, once reputation exists for the faction rewards. Both work against worldgen dungeons.

### Waits for later tech

| Content | Waits for |
|---|---|
| D1 to D6 as keyed runs, with their signature mechanics | Phase 4 instanced dungeons and elite mob mechanics |
| Shared step credit for groups | Phase 4 parties |
| *Osric's Ring* and relic leads | Phase 4 accessories and relics |
| Acts IV and V final tuning | Phase 4 (difficulty assumes perks and the Forge) |
| Act VI weekly names | Phase 4 dungeon tiers; can ship earlier as a contract pool |
| Story-flavoured sieges (Bailiffs attack a capitol) | Phase 5 world events |
| Portrait trophies, epitaph plaques in houses | Phase 6 housing |

### New tech, in priority order

1. **needs new: story quests resolved from templates.** Today templates feed daily generated offers, and hand-made quests need fixed coordinates or NPC ids. Chapters need an authored, fixed-id quest whose places, people and anchors are resolved per player when the chapter starts and then saved. Blocks everything except pure `TALK`/`KILL`/`COLLECT` chapters on a hand-placed server.
2. **needs new: persistent story flags.** Conversation `set` flags last one quest. Choices [A], [B] and the epitaph must survive across chapters, with a condition type to read them. Not needed until Act II.
3. **needs new: fixed capitol names and capitol keys.** Override the generated name by zone + direction, and allow `ENTER` to target one capitol by key. Workaround: `ENTER` subtype `capitol` and generated names.
4. **needs new: re-resolve a broken step** from the chapter giver.
5. **needs new: per-player NPC dialogue outside quests** (after-states for released characters, spoiler-safe ambient lines). Workaround: keep it all in quest `after` dialogue.
6. **needs new (optional): escort/carry objective** for the king. Workaround: `FIND` with a quest item.
7. **needs new (optional): per-player cutscene** for the funeral. Workaround: `WAIT` plus dialogue and a `COMMAND` reward for titles and sound.

### Narrative debt tracker

Promises made to the player. Each must be paid or deliberately retired before the story is called finished.

| Setup | Planted | Payoff |
|---|---|---|
| Hobb was told there would be a wait | Prologue | V.2, his last line |
| Tobin has not filed his mother | I.2 | V.2, he files her |
| Holt's father on the gate | IV.1 | IV.2, "You're relieved" |
| Maud's husband | NPC bio, house prop in the starter town | V.2 after-dialogue |
| The twin | Zone 5 capitol hook | V.1 reveal, epitaph option |
| Ice purchases | II.1 confession, Ice Ledger | V.1, V.2 |
| What kept the dead down before Ysolde | Stone circles | Deliberately retired: never answered |
