# Server rankings deployment (2026-11-03 JST)

Installed server-rankings-1.0.0.jar on Forge 1.20.1-47.4.10 after a clean stop with zero online players. The JAR SHA-256 matches the locally tested release:

    a544434def25d19cd80195ba2b48028396c5f2388613ad5478eb82da59535202

Full stopped data and configuration backup:

    backups/rankings-20261103-Nxd6Ol/

There were no existing scoreboard objectives before deployment. No player/stat/world file was manually edited or removed. The original modpack ZIP and verification settings are unchanged. A locally managed additional JAR is placed in data/mods; its source is in server-mods/server-rankings and installation metadata is in modpack/server/local-server-rankings.json. Keep the source and metadata under version control. No commit/push was performed.

## Display and counters

- Mob kills -> mined blocks -> distance (metres), rotating every 600 ticks.
- Kills and distance update every 20 ticks; mining every 100 ticks and login/logout.
- Historical/offline player statistics are imported once on startup.
- Vanilla sidebar, up to 15 entries, highest scores first; clients need no new mod.
- Counts use the player's Minecraft statistics, so machine mining, explosions, teleportation and events that do not increment those statistics are excluded.
- Distance includes walking, sprinting, swimming, climbing, airborne/elytra and vehicles; falling distance is excluded.
- Only the private srv_mob/srv_mine/srv_dist objectives and sidebar selection are managed. No periodic file reads, forced saves, world/entity scans or custom network channel.

## Validation

Local unit tests and a same-version standalone Forge integration test passed before deployment. In production, the Mod startup imported 5 players and cached 3404 block statistics. All 15 historical values (5 players x 3 objectives) matched the saved Minecraft stats at verification time. RCON and the 3 objectives are operational.

Production three-page rotation passed. runharu logged in using the existing client, and the user confirmed the sidebar is visible and its values update. RCON observed mob kills 3529 -> 3530 and distance 224869 -> 225461 metres. At one online player, sampling/publishing averaged approximately 0.326 ms per invocation, with a 2.588 ms observed maximum including warm-up. These are measured observations, not a guarantee for all player counts.

All 72 prior Mod JARs were hash-verified unchanged; only this one custom JAR was added. Both full backup archives passed SHA-256 verification. RCON save-all flush succeeded after deployment. Original stats and player data were not manually modified. Client confirmation and these checks complete the initial deployment verification; check again after the next scheduled restart and if player counts increase.

## Administration

    sudo docker exec minecraft_infra-minecraft-1 rcon-cli 'serverrank status'
    sudo docker exec minecraft_infra-minecraft-1 rcon-cli 'serverrank hide'
    sudo docker exec minecraft_infra-minecraft-1 rcon-cli 'serverrank show'

status reports the mean/max elapsed time in milliseconds of sampling and publishing since startup. Rotation is tick-based: 30 seconds at normal 20 TPS.

For rollback, hide the sidebar, arrange a clean stop, and move only this custom JAR outside data/mods. Restart, and remove only the three srv_* objectives if desired. No whole-world rollback is needed to remove rankings. Original statistics are always the source of truth. If a different sidebar existed later, restore its selection after removing this Mod.

Detailed source, build instructions and edge cases: server-mods/server-rankings/README.md.
