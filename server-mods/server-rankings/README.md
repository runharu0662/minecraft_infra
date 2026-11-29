# Runharu Server Rankings

Server-only Forge 1.20.1 / 47.4.10 mod. Java 17. Clients do not install this JAR.

Version 1.1.0 also appends a subdued grey `TPS 20.0 · MSPT 12.4 ms` line
to the Tab-list header, refreshed every 20 ticks while players are online.
TPS uses real elapsed intervals over the latest 100 ticks (capped at 20),
and MSPT averages the server's latest 100 completed tick-work durations.
This separates slow ticks from the normal 50ms tick scheduling interval.
Existing Forge-managed header text is retained above the metrics; the footer
is preserved. Other mods that directly replace packets may still compete.
No boss bar, actionbar, additional client files, or world scans are used.

## Behavior

- Four vanilla sidebar objectives: `srv_mob`, `srv_mine`, `srv_dist`, `srv_deaths`.
- Rotates mob kills -> blocks mined -> distance in whole metres -> deaths every 600 ticks
  (30 seconds at 20 TPS). Vanilla shows at most 15 entries, highest scores first.
- Reads live online-player statistics every 20 ticks; sums block statistics every
  100 ticks and on login/logout. Only changed scores are published.
- Deaths use Minecraft's lifetime minecraft:deaths counter, including saved offline players.
- Mob kills use Minecraft's `mob_kills`: non-player mobs, including passive mobs.
- Mining includes every block registered by Minecraft and installed mods, using
  Minecraft's mining statistics. Machines, explosions, commands, and actions that
  do not increment the player's own statistics are not counted.
- Distance sums walking, crouching, sprinting, swimming, climbing, airborne/elytra
  travel and boat/minecart/horse/pig/strider travel. Falling distance, teleportation,
  and damage counters are excluded. Display rounds down to whole metres.
- On startup, reads existing world `stats/*.json` once, including offline players.
  Online players then use their in-memory counters, preserving historical totals.
  Name resolution uses UUIDs in the local profile cache, never remote name lookup.
  A player absent from that cache displays their full UUID until their next login.
- Never modifies player files, inventories, XP, movement, or original statistics.
  Only the four `srv_*` objectives and sidebar selection are written. Existing
  teams and other objectives are retained. The sidebar slot is reserved for this
  feature; it cannot simultaneously show another scoreboard sidebar.
- No entity/chunk scanning, polling files, timers off-thread, or forced saves.
- Exposes no custom networking channel and advertises server-only compatibility.
- Scores use vanilla signed 32-bit limits; sums use long and clamp at output.

## Operator commands

`/serverrank status`: active state, imported players, cached blocks, current page,
mean/max elapsed sampling milliseconds (includes publishing). Performance depends
on player/block counts and must be measured in the actual pack.

`/serverrank hide` and `/serverrank show`: temporary global sidebar toggle.
Hide lasts until show or restart. Counters continue to update while hidden.

## Build

`gradlew.bat --gradle-user-home ../gradle-cache build --console=plain`

The deployable JAR is the reobfuscated `build/libs/server-rankings-1.2.0.jar`.
Unit tests cover historical/modded counts, distance selection, malformed optional
counters, and sums exceeding the scoreboard integer range.

## Safe deployment and rollback

1. Inspect existing objectives and confirm `srv_mob`, `srv_mine`, `srv_dist`, `srv_deaths` are
   unused or belong to this mod. Record the current sidebar objective and teams.
2. Arrange downtime if players are online; stop normally and back up the whole
   world, configs and existing mods inventory. Never overwrite player statistics.
3. Copy only this JAR into data/mods. Keep source here under version control; do
   not change the upstream CurseForge pack archive or disable pack verification.
4. Start with the existing VPS Compose wrapper. Verify Forge loads this mod,
   serverrank status, history totals, page rotation, RCON and a client's login
   without the mod. Check actual sampling cost with online players.
5. Verify a single kill, a mined vanilla/modded block and at least 1m movement
   increase the appropriate counters. Confirm persistence after reconnect/restart.
6. For rollback, hide the sidebar, stop, and move only this JAR out of mods. Restart;
   remove only these objectives if desired, and restore the prior sidebar. Do not
   roll back the world merely to remove the feature. Original stats are untouched.

Any existing full scoreboard backup is recovery-only: restoring it may roll back
other objectives. Never replace a running world's scoreboard.dat.
