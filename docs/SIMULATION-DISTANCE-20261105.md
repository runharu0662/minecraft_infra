# Simulation distance change: 2026-11-05 JST

User approved simulation-distance=6 and later approved an immediate restart.
Changed only data/server.properties: simulation-distance 10 -> 6.
view-distance=10 and Java heap 8G were preserved.
Byte comparison confirmed no other server.properties content changed.
Private backup: backups/simulation-distance-20261105-193525/server.properties.
Normal stop completed in approximately 5 seconds; started with scripts/compose-vps.sh.

To reproduce: after backing up server.properties, set its single simulation-distance entry to 6 and retain view-distance=10, then stop/start Minecraft normally using the VPS Compose wrapper.
SKIP_SERVER_PROPERTIES=true preserves this file on startup; retain it with operational data backups.
To undo: back up the current file and change only simulation-distance from 6 to 10, then restart normally. Avoid restoring the whole old server.properties if other settings have changed since.

Gameplay effect: simulation range for mobs and other ticked objects is reduced.
Mod-specific chunk loaders and tick behavior can differ.
No world/playerdata reset, mod change, or entity cleanup was performed.
Performance improvement requires equivalent player/activity measurements after restart.
