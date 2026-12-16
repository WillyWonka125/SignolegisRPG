# Phase 1: how to install and try it

All commands are run from the `SignolegisRPG` folder, with the server stopped.

## Install

1. `git switch claude/project-thread-n3rbdp`
2. `mvn -DskipTests clean package`
3. `.\scripts\release.ps1` (backs up the server to `Desktop\signolegis-backups`, then installs the new jar)
4. Start the server with `run.bat`.

## Try it (about 10 minutes)

- [ ] `/sg selftest` says "Everything passed."
- [ ] Your level, skills and active quests are the same as before.
- [ ] A compass called **Main menu** is in your hotbar. Right-click it.
- [ ] Open each page: your stats, Quests, Skills, Codex (and its three sub-pages), Settings. Back and Close work.
- [ ] In Settings, turn the quest display off and on. Turn the compass off, then get the menu back with `/menu`.
- [ ] Try to drop the compass or put it in a chest. You shouldn't be able to.
- [ ] Die once. You still have the compass and none dropped.
- [ ] Gain a level or reforge something, then run `/sg coins`. The coins show up with a reason.
- [ ] Restart the server. Your progress is still there.

## If something is wrong

- **Undo the new version, keep your progress:** stop the server, `.\scripts\rollback.ps1`.
- **Undo everything since the backup:** stop the server, `.\scripts\restore.ps1`.
- **Turn off one part:** set it to `false` under `features:` in `plugins\SignolegisRPG\config.yml`.

## Notes

- Levels, quest progress and skills now live in `plugins\SignolegisRPG\signolegis.db`. The old YAML files are still updated as a copy, which is what makes rollback safe. A copy from before the move is in `plugins\SignolegisRPG\backups`.
- Other data (chests, givers, generated quests) is unchanged.
- spark (the profiler from the design doc) is not installed yet, since it needs a download.
