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

## If something is wrong

- **Undo the new version, keep your progress:** stop the server, `.\scripts\rollback.ps1`.
- **Undo everything since the backup:** stop the server, `.\scripts\restore.ps1`.
- **Turn off one part:** set it to `false` under `features:` in `plugins\SignolegisRPG\config.yml`, then restart.

## Notes

- Levels, quest progress and skills live in `plugins\SignolegisRPG\signolegis.db`. The old YAML files are still updated as a copy, which is what makes rollback safe. A copy from before the move is in `plugins\SignolegisRPG\backups`.
- Waystones and contracts are new and live only in the database.
- Prices, rewards and which buildings do what are under `cities:` in `config.yml`.
