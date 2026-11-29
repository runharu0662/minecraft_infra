# Tab performance display (2026-11-03 JST)

Updated the existing server-only ranking Mod from 1.0.0 to 1.1.0.

## Behavior

While holding Tab, the player-list header includes one grey line:

    TPS 20.0  ·  MSPT 12.4 ms

No permanent HUD, actionbar or bossbar is added. Clients need no additional mod.
The existing sidebar rankings and historical statistics are retained.

The header refreshes every 20 server ticks with online players. TPS is calculated
from actual elapsed intervals over the latest 100 ticks, capped at 20; it is not
inferred solely from MSPT. MSPT is the mean of the server's last 100 positive
tick-work durations, excluding the normal idle delay between ticks. At 20 TPS,
these windows span about five seconds. If the server lags, tick-based updates
and windows take longer in real time.

The existing Forge-managed header is retained above this line, and the current
footer is preserved. Other mods sending replacement Tab packets directly can
still compete; none was intentionally reconfigured for this update.

The rolling TPS window is a fixed 101-element array. Mean tick duration is read
from the existing 100-entry server buffer once per update. There are no world
scans, file polling, forced saves, or custom network channels.

## Build and deployment

- Java 17, Minecraft 1.20.1, Forge 47.4.10; ForgeGradle pinned to 6.0.54.
- Six unit tests passed, including rolling TPS recovery and MSPT averaging.
- Same-version isolated Forge startup and serverrank status succeeded.
- Deployed only after checking zero online players and stopping cleanly.
- Complete data and configuration/source backup:
  backups/tab-metrics-20261103-imnhqh/
- Old JAR retained in that backup; only 1.1.0 remains in data/mods.
- JAR SHA-256:
  0d74dc8020afaf18679d7c86c372e8282179e81bb1ad6b024740822330f93916
- Source: server-mods/server-rankings/
- Metadata: modpack/server/local-server-rankings.json
- No upstream modpack archive, other mods, difficulty settings, player data, or
  original player statistics were manually changed. No git commit/push.

## Verification and operation

Use `serverrank status` through RCON. The tab_tps, tab_mspt, and tab_updates
fields show values last sent to online players. With no online players,
tab_updates is zero and displayed metrics have not yet been sampled for sending.
The sampling timings now include both ranking work and Tab updates.

Confirm one client can connect without a new mod, hold Tab, and verify the grey
line and approximately one-second refresh. Check ranking rotation and log
errors after login. Record actual measurements rather than assuming a zero cost.

For rollback: stop normally, move 1.1.0 out of data/mods, restore the saved 1.0.0
JAR only, and start. Do not leave both versions installed and do not restore
the whole world just to remove this UI feature. Reconnecting clears the old
client Tab header. The unchanged original statistics remain authoritative.
