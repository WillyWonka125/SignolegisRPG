# Testing checklist

A running list of what to try in game. Each phase adds its own section, so this can all be done in one sitting whenever there's time.

## Install

All commands are run from the `SignolegisRPG` folder, with the server stopped.

1. `git switch claude/project-thread-n3rbdp`
2. `mvn -DskipTests clean package`
3. `.\scripts\release.ps1` (backs up the server to `Desktop\signolegis-backups`, then installs the new jar)
4. Optional: copy `plugins-to-install\spark-1.10.202-bukkit.jar` into the server's `plugins` folder. That's spark, the lag profiler. `/spark tps` shows how the server is doing.
5. Start the server with `run.bat`.

## Phase 1: menu and foundation (about 10 minutes)

- [ ] `/sg selftest` says "Everything passed."
- [ ] Your level, skills and active quests are the same as before.
- [ ] A compass called **Main menu** is in your hotbar. Right-click it.
- [ ] Open each page: your stats, Quests, Skills, Codex (and its three sub-pages), Settings. Back and Close work.
- [ ] In Settings, turn the quest display off and on. Turn the compass off, then get the menu back with `/menu`.
- [ ] Try to drop the compass or put it in a chest. You shouldn't be able to.
- [ ] Die once. You still have the compass and none dropped.
- [ ] Gain a level or reforge something, then run `/sg coins`. The coins show up with a reason.
- [ ] Restart the server. Your progress is still there.

## Phase 2: living cities (about 15 minutes)

Use a world made with the world generator.

**Fast travel**
- [ ] Walk into a village or town. You see "Waystone discovered".
- [ ] Walk away, open the menu, click **Fast travel**. The town is listed with a distance and a price.
- [ ] Click it and stand still. After 3 seconds you're back where you discovered it, and the coins are gone.
- [ ] Try again but walk during the 3 seconds. The trip is called off and nothing is charged.

**Buildings** (go inside each; a chat line with "See what's on offer" should appear)
- [ ] Inn or tavern: buy a meal (food fills, extra hearts). Ask for rumors (it names a place you haven't been).
- [ ] Bathhouse, if you can find one: buy a bath (speed and haste).
- [ ] Church: take the blessing while poisoned. Lift a curse from a cursed item in your hand.
- [ ] Guildhall, town hall or market hall: it opens the contract board.

**Contracts**
- [ ] Inside a town, open the menu and click **Contracts**. You see daily jobs on the left and two weekly jobs on the right.
- [ ] Hand in a delivery job with the items in your inventory. Items go, coins and XP arrive.
- [ ] Take a kill job, kill the mobs, come back and collect.
- [ ] Mobs from a spawn egg or spawner don't count towards it.

**Exploit guards**
- [ ] On a non-op account under level 5, `/pay` is refused. At level 5 it works.
- [ ] Kill more than 40 mobs in one spot within 10 minutes. XP per kill drops to a quarter.
- [ ] `/sg shopcheck` lists shop prices that make free money. (It changes nothing.)

## Phase 3: story, collections and factions (about 25 minutes)

These need a generated world (churches, villages, ruins, dungeons). Open `/menu` to start each one.

Collections and bestiary
- [ ] The chest icon in `/menu` opens Collections. Mine 5 coal ore and reopen it: Coal shows 5.
- [ ] Place a log yourself and break it: Timber does not go up.
- [ ] Break a half-grown wheat plant: Wheat does not go up. A full-grown one: it does.
- [ ] Kill a naturally spawned zombie: Zombies goes up in the bestiary. One from a spawn egg: it doesn't.
- [ ] Reach 25 zombies: a "Zombies I" title appears and your Attack in Stats goes up by 0.2.
- [ ] Log out and back in: the counts are still there.

Factions
- [ ] The shield icon in `/menu` shows five factions, all at Stranger.
- [ ] Discover two new waystones (walk into two new settlements): The Ordinance becomes Known, and fast travel fares drop 5%.
- [ ] Finish a "defeat" contract: your standing with the Delvers goes up.
- [ ] Finish a delivery contract: your standing with the Free Guilds goes up.

Story: Prologue
To skip the 17 minute wait, set `story: wren_after_seconds: 30` in `plugins/SignolegisRPG/config.yml` and run `/sg reload`.
- [ ] Your hotbar has a book called Your Dicta, and right-clicking it opens the menu (no more compass).
- [ ] Before Wren arrives, the menu shows blank "Obligations" paper where the story will be, and nothing prompts you.
- [ ] After the wait, Wren walks up to you. Right-click them and they talk.
- [ ] With a second player online: they can't see your Wren.
- [ ] Right-click Wren with fewer than 16 logs: nothing is taken. With 16 plain logs: they are taken.
- [ ] Bring 8 cobblestone. Your pickaxe breaks the next stone block in one hit, and only that one.
- [ ] Walk into a village: Wren's note appears and you get coins, XP and "Chapter complete".
- [ ] Log out partway through the wait and back in: the wait carries on and does not start over.

Story: Act I
- [ ] I.1 opens at level 5 from the candle icon. Each building step tells you where to go if you click it in the wrong place.
- [ ] The Misspelled (a husk) only appears when you click that step in a graveyard or ruin.
- [ ] I.2 opens at level 12. The Carter (an iron golem) appears in a dungeon and attacks you.
- [ ] Finishing with Maud at a tavern ends Act I, and the story page says "To be continued".
- [ ] Tell me if any step asks for a building you can't find in your world. Those are easy to change in `story.yml`.

## Phase 4: parties and dungeons (about 25 minutes)

Dungeons alone (you need a generated world, level 15 and 100 coins for a Tier I dungeon)
- [ ] `/dungeon` out in the open tells you to find a dungeon. There is no way to start a run from `/menu`.
- [ ] Walk into a dungeon on your map: a menu offers a run, with that dungeon's name and tier.
- [ ] Close the menu: you can explore the dungeon as before, and it doesn't pop up again for 10 minutes. `/dungeon` brings it back.
- [ ] Try a dungeon whose tier is above your level: it says what level you need and takes no coins.
- [ ] Start a run: the fee is taken and you appear in a stone room. The first time may pause for a moment while the dungeon world is made.
- [ ] A crypt's run is stone brick with bone pillars. A deep dungeon's run is deepslate.
- [ ] Walk into the next room: monsters appear. Kill them all and the iron door ahead opens.
- [ ] You can't break the walls or the doors, or place blocks.
- [ ] Die once: you keep your items and come back at the entrance of the run.
- [ ] Kill the boss: you get coins (double the first time each week), XP and a piece of gear. After 20 seconds you're back at the entrance of the dungeon on your map, and that dungeon hasn't changed.
- [ ] Run it a few more times: the order of the rooms, the monsters and the boss change.
- [ ] Start a run and type `/dungeon leave`: you're back at the dungeon on your map.
- [ ] Start a run and die 4 times: the run ends and you respawn back at the dungeon on your map.
- [ ] Start a run, log out inside and log back in: you're back at the dungeon on your map.

Parties (needs a second player)
- [ ] The head icon in `/menu` opens Party. Click the other player to invite them; they accept from the same menu or with `/party accept`.
- [ ] A bar at the top shows both of your names and health.
- [ ] Hit each other: no damage.
- [ ] Take a "defeat" contract, and have the other player kill the monster next to you: your contract count goes up.
- [ ] Stand 60 blocks apart and repeat: it doesn't.
- [ ] Walk into a dungeon together and have the leader start the run: you both go in and you each pay the entry fee.
- [ ] As the other player, try to start one: it tells you the leader has to.
- [ ] Leave the party and click "Look for a group": the other player sees your party in their Party menu and can join it.

## Phase 4, part 2: elites, accessories, perks and the Forge (about 20 minutes)

Elite monsters
- [ ] To see them quickly, set `elites: chance: 1` in the plugin's config.yml and run `/sg reload`. Monsters of level 15 or more that spawn at night have "Elite" in their name.
- [ ] Let one target you: a ring of flames appears with a warning in chat. Step out of the ring before it goes off and you take no damage.
- [ ] Stay in the ring: you take damage.
- [ ] A dungeon boss does the same thing.

Accessories
- [ ] The bundle icon in `/menu` shows 10 accessories, grayed out, each saying how to get it.
- [ ] Earn one (10 waystones, a dungeon clear drop, or a collection at tier III) and click it: it turns green and the bonus shows up in your Stats.
- [ ] Click it again: the bonus goes away.
- [ ] Below level 40, try to wear a fourth: it tells you to take one off first.

Skill perks
- [ ] Run `/skills set <your name> swords 25`. The bottle icon in `/menu` shows Swords with 1 perk to pick.
- [ ] Pick +2 Attack. Your Attack in Stats is 2 higher while you hold a sword, and not while you hold a pickaxe.
- [ ] The other option at level 25 can't be clicked anymore.
- [ ] "Pick again" takes 500 coins and lets you choose again.
- [ ] Set Mining to 25 and pick the XP perk: mining XP comes in a little faster.

The Forge
- [ ] Hold a sword and right-click a smithing table (blacksmiths in your villages have them): the Forge opens with your sword, an Upgrade button and a Reforge button, each with its price.
- [ ] Hover over Upgrade: it shows what the sword will look like afterward.
- [ ] Upgrade without the materials: it says what you're missing and takes nothing.
- [ ] Upgrade with them: the materials and coins are taken and the level goes up.
- [ ] Reforge: the rarity stays the same or goes up.
- [ ] Sneak and right-click the smithing table: the normal Minecraft screen opens.

## Phase 5: market, events, bounties and boss keys (about 25 minutes)

Market
- [ ] The gold ingot in `/menu` opens Market. "Auction house" opens the `/ah` screen and "Server shop" opens `/shop`.
- [ ] With a second player standing next to you, their head shows up. Click it: they get a trade request.

World events
- [ ] Stand within a few hundred blocks of a generated town or ruin and run `/event start` (admin). Chat announces the event with coordinates.
- [ ] Walk to it: a horn sounds, monsters appear and a red bar counts down the wave.
- [ ] After three waves a named boss appears. Kill it: you get 500 coins and XP, and chat says the event was won.
- [ ] With a second player who only watches: they get nothing.
- [ ] Start another and run `/event stop`: the bar and the monsters disappear.

Bounties
- [ ] Open "Bounties and events" (goat horn) outside and click "Take a bounty": it tells you which buildings hand them out.
- [ ] Stand inside a prison, guardhouse or town hall and take one: you get a name, a place and coordinates.
- [ ] Walk to the coordinates: the named monster appears. Kill it: you're paid.
- [ ] Take and finish two more: the fourth that day is refused.
- [ ] Take one, then "Give up this bounty": you can take a new one.

Boss keys
- [ ] The key icon in `/menu` opens Boss keys. Buy an Iron Boss Key: 750 coins are taken.
- [ ] Right-click with it in the open: it says it only works in a ruin or a dungeon, and you keep the key.
- [ ] Right-click with it inside a ruin or a dungeon: the key is used up and The Bailiff appears.
- [ ] Beat The Bailiff: you get a piece of gear.

## If something is wrong

- **Undo the new version, keep your progress:** stop the server, `.\scripts\rollback.ps1`.
- **Undo everything since the backup:** stop the server, `.\scripts\restore.ps1`.
- **Turn off one part:** set it to `false` under `features:` in `plugins\SignolegisRPG\config.yml`, then restart.

## Notes

- Levels, quest progress and skills live in `plugins\SignolegisRPG\signolegis.db`. The old YAML files are still updated as a copy, which is what makes rollback safe. A copy from before the move is in `plugins\SignolegisRPG\backups`.
- Waystones and contracts are new and live only in the database.
- Prices, rewards and which buildings do what are under `cities:` in `config.yml`.
