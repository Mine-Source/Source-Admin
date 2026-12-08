# SourceAdmin — pre-production validation

This checklist is the required gate before installing SourceAdmin on a live server. A successful CI build proves compilation and automated tests; it does not replace testing on the exact Paper build and plugin combination used by the server.

## Public addon API

- [ ] Verify the Bukkit service is available only after SourceAdmin bootstrap.
- [ ] Verify the standalone API JAR contains only public API classes and matches the plugin version.
- [ ] Verify `punishmentCapabilities()` accurately reflects native versus LiteBans mode and returns empty when the punishment module is unavailable.
- [ ] Verify duplicate IDs and built-in module ID collisions fail without replacing an existing addon.
- [ ] Verify owner-scoped unregister, automatic cleanup on owner disable, and cleanup on SourceAdmin shutdown.
- [ ] Confirm lifecycle callbacks run on the primary thread and immutable module/addon snapshots cannot be modified.

## Test environment

- Paper **1.21.11**, Java **21**.
- Use a copy of the server and a copy of its data directory. Do not test first on the production world.
- Keep a full server backup and a separate copy of `plugins/SourceAdmin/`.
- Install the same Source plugins planned for production, especially SourceChat, SourceWarp and SourceCore.
- LuckPerms and PlaceholderAPI are optional. Test both with and without them if the deployment may omit either.

## Obtain the build

1. Open the repository's **Actions** tab.
2. Select the latest successful **Build** run for the commit being tested.
3. Download its `SourceAdmin-<commit>` artifact.
4. Do not use artifacts from cancelled or failed runs.
5. For a tagged release, the release workflow independently runs `mvn clean verify` and checks the tag against `pom.xml`.

## Validation checklist

### Startup, storage and modules

- [ ] Fresh install creates the SQLite database, default YAML files and backups without console errors.
- [ ] Existing databases upgrade transactionally to schema version 5 and retain player, punishment, report, HelpOP, suggestion and staff-recovery data. A v4 staff recovery row remains readable after the v5 armor/extra-slot migration.
- [ ] Restart the server twice; migrations remain idempotent and no duplicate rows appear.
- [ ] Check `/admin modules`: core modules start; LuckPerms and PlaceholderAPI modules report unavailable cleanly when dependencies are absent.
- [ ] Confirm the `world` module is disabled by default.
- [ ] Reload configuration and modules repeatedly; no duplicate listeners, tasks or service registrations remain.

### Permissions and privilege boundaries

- [ ] An operator with `sourceadmin.admin` can use ordinary administration but does **not** receive `sourceadmin.permissions.escalate` or `sourceadmin.permissions.self`.
- [ ] Permission assignment rejects wildcard nodes and `sourceadmin.*` without the explicit escalation permission.
- [ ] Test player/group editing, self-edit denial, group membership restrictions and track promotion with LuckPerms installed.
- [ ] Without LuckPerms, the permission module is unavailable and other SourceAdmin modules continue working.

### Staff mode and recovery

- [ ] Enter and exit staff mode with a non-empty inventory, armor, offhand, a non-default game mode, flight permission, active flight and a non-default location.
- [ ] Verify every original item and state is restored exactly once.
- [ ] Enter staff mode and disconnect; reconnect and verify automatic recovery.
- [ ] Disconnect during the asynchronous staff-mode entry save, and disable/reload while that save is pending; no stale snapshot may overwrite the player's later inventory or delete an older recovery record.
- [ ] Enter staff mode and stop the test server abruptly; restart and verify recovery before the player can move, interact, consume items, open inventories, chat or run commands.
- [ ] Verify storage, all four armor slots and every extra slot (including offhand) are restored. Test both legacy combined snapshots and schema-v5 separated blobs.
- [ ] Repeat while the player was already vanished; the original vanish state must be preserved.
- [ ] Simulate a storage failure during entry/exit/recovery. The plugin must not overwrite an unresolved recovery row; affected players must be disconnected safely rather than allowed to continue with an uncertain inventory.
- [ ] Toggle staff mode and reload/disable the module while players are online; no staff tools or recovery rows are left behind. Confirm exit/recovery does not block the main thread on SQLite; the player stays locked until the async recovery-row deletion succeeds.

### Inventory snapshots and player tools

- [ ] Clear a player's inventory; verify a durable snapshot is created before anything is removed.
- [ ] Make the snapshot database write fail; verify the clear operation is aborted.
- [ ] Restore a snapshot; verify the current inventory is backed up first and the selected snapshot can only be consumed once.
- [ ] Double-click restore, try restoring to a different player and test a corrupt snapshot row; no snapshot should be silently consumed or applied to the wrong UUID.
- [ ] Test invsee/endersee read-only and edit permissions separately.
- [ ] Verify entity removal excludes named mobs, villagers, tamed animals, entities with passengers, item frames, armor stands, dropped items and other non-mob entities.
- [ ] Test mob spawn limits and entity-radius caps.

### Punishments and player lookup

- [ ] With no external provider installed, confirm SourceAdmin's native punishment module and commands work.
- [ ] Install LiteBans, AdvancedBan and LibertyBans one at a time: SourceAdmin must load after the provider and log the detected provider. With LiteBans, verify the public API adapter is selected and LiteBans remains the sole data authority. With AdvancedBan or LibertyBans, verify native sanctions are disabled and the external provider remains authoritative.
- [ ] Verify only an **enabled** external provider disables native sanctions. A provider that is present but disabled or failed to enable must not suppress SourceAdmin's native module or commands.
- [ ] With LiteBans, verify SourceAdmin punishment GUI/history reads the LiteBans API-backed data and that no LiteBans SQL table is written by SourceAdmin. With AdvancedBan/LibertyBans, confirm the guard is prevention only: their data is not yet exposed in SourceAdmin's punishment GUI/history.
- [ ] If multiple external providers are enabled, verify SourceAdmin disables native sanctions and logs all detected providers; resolve the external-provider conflict separately.
- [ ] With LiteBans, exercise ban/tempban/mute/tempmute/unban/unmute/kick/warn, history/counts, duplicate prevention and expiry using the exact production LiteBans build. Verify provider feedback is not duplicated and SourceChat receives the global mute marker.

- [ ] Test permanent and temporary bans, unban, permanent and temporary mute, unmute, kick, warn and history.
- [ ] Test valid combined durations and malformed/overflowing durations; invalid input must not turn into a permanent punishment.
- [ ] Test global mute against public chat, `/msg`, `/r`, `/conv`, `/mail`, SourceMail GUI/API sends and namespaced command labels used by SourceChat; add any custom communication command aliases to `punishments.yml`.
- [ ] Verify the internal `sourceadmin.muted` marker is attached on login/apply, removed on unmute/expiry/quit/module shutdown, and never granted through staff wildcard permissions. Reconnect and reload the module while a mute is active.
- [ ] Confirm staff chat and private support/report commands behave according to the server's moderation policy.
- [ ] Test expiry after restart and revoke of active punishments.
- [ ] Simulate an unavailable/corrupt punishment database during login; login verification must fail closed rather than bypass an active ban.

### Reports, HelpOP and suggestions

- [ ] Submit a report, claim it, add staff notes, change status and notify the reporter.
- [ ] Submit HelpOP requests, claim/reply/close them, and verify private replies reach only the intended participants.
- [ ] Submit suggestions, vote, comment, change status and verify author notifications after reconnect.
- [ ] Verify cooldowns, duplicate prevention, text limits and permission checks.

### Server administration and audit

- [ ] Test whitelist, operator management, maintenance mode, announcements, configured command center and world time/weather/difficulty/PvP controls.
- [ ] Enable maintenance, restart, and confirm it remains enabled; disable it and restart to confirm it remains disabled.
- [ ] With maintenance enabled, reload the module while ordinary players are online; they must be disconnected, while bypass-permission staff remain online.
- [ ] On a staging copy only, make `state.yml` malformed/unreadable and reload: maintenance must fail closed. Restore a valid file afterward.
- [ ] On a staging copy only, simulate an unwritable plugin data directory; a maintenance toggle must report failure and leave the previous runtime state unchanged.
- [ ] Test shutdown countdown and restart with the actual panel/process supervisor. Paper's restart API may stop the server if no restart script is configured.
- [ ] Search audit entries by actor, target, action and date.
- [ ] Export CSV and verify spreadsheet formula-like text is neutralized.
- [ ] Verify audit and database backup files are created, retained and readable.

### GUI, language and integrations

- [ ] Confirm `discord.yml` is disabled by default and no network request occurs without explicit opt-in.
- [ ] Verify only HTTPS `discord.com/api/webhooks/...` URLs are accepted; test foreign hosts, HTTP, user-info, query strings and custom ports.
- [ ] Verify `@everyone`, `@here` and role mentions cannot ping Discord users.
- [ ] Confirm webhook requests never block the server thread and no webhook URL/token appears in logs.
- [ ] Keep staff-chat mirroring disabled unless the destination channel is private and access-controlled.

- [ ] Click every visible menu item with the correct permission and with the permission removed; no visible item should be inert.
- [ ] Test Spanish and English messages, menu names, sounds, confirmations and chat prompts.
- [ ] Test PlaceholderAPI expansion with PAPI installed and clean absence without it.
- [ ] Test LuckPerms group, permission and track operations with the exact LuckPerms version used by the server.

### Ecosystem separation

- [ ] SourceChat remains the owner of chat formatting, public channels, filters and local chat-only mute (`/chatmute`). SourceAdmin owns global punishments, HelpOP, reports and staff chat. Verify global mutes also block SourceChat private-message and mail commands, and staff messages never enter the public chat pipeline.
- [ ] SourceWarp remains the owner of warps, homes, RTP and spawn. SourceAdmin has no spawn teleport or spawn editor.
- [ ] SourceCore remains the owner of Essentials, Protection and Performance. SourceAdmin has no region protection, spawn limits or performance profiler.
- [ ] SourceEconomy, SourceCosmetic and SourceGames retain their own domains; SourceAdmin must not add economy/Vault, pets/cosmetics or minigames.

## Load and soak validation

Run this on a disposable copy of the exact production stack; never point a stress test at the live world or live database.

### Controlled baseline

- [ ] Record Paper build, Java 21 patch version, CPU/RAM limits, plugin versions, view/simulation distance, online player count and commit SHA.
- [ ] Start with an empty server log and a clean copy of the staging database. Keep timings and logs for the whole run.
- [ ] Warm up for 5 minutes, then run a 30-minute steady-state session with representative player activity and SourceAdmin features enabled.
- [ ] During the session, have staff open/close the main GUI, inspect players, use staff chat, and process HelpOP/report/suggestion tickets while ordinary players remain online.
- [ ] Repeat the session with optional integrations absent, then with the exact LuckPerms/PlaceholderAPI versions used by production.

### Stress and recovery

- [ ] Generate concurrent HelpOP, report and suggestion submissions from multiple accounts, including duplicate submissions and maximum-length input. Verify limits/cooldowns hold and every accepted record is persisted exactly once.
- [ ] Exercise staff-mode entry/exit and recovery while the database is busy. No inventory, armor, offhand or recovery row may be lost or duplicated.
- [ ] Run repeated login/logout cycles while temporary mutes expire and maintenance is toggled/reloaded on staging. No stale permission marker, task, listener or online-player state may remain.
- [ ] Keep the session running for at least 2 hours before production approval; inspect for growing task counts, repeating exceptions, unbounded queues, SQLite lock errors, memory growth and delayed player actions.
- [ ] Stop/restart Paper normally after the soak. Verify SQLite integrity with `PRAGMA integrity_check`, migration version, recovery rows and punishment expiry state.
- [ ] Compare timings and memory against the same server with SourceAdmin disabled. Investigate any repeatable main-thread stall or material regression; do not set arbitrary universal TPS/RAM thresholds across different hosts.

### Evidence to retain

- [ ] Attach the complete server log, timings/spark report, database integrity result, plugin/version manifest, test duration, peak concurrent players and tested commit SHA to the acceptance record.
- [ ] Record every failure with reproduction steps and resolve it before approval. A CI player smoke test is a regression guard, not a substitute for this soak test.

## Acceptance criteria

Do not promote the build to production until all applicable checks pass on the real server stack, no data-loss issue is found, no unresolved permission escalation exists, and the console is free of unexpected exceptions. Record the Paper build, Java version, plugin versions and test results with the tested commit SHA.

## Known scope limits

- SQLite only; no MySQL/MariaDB backend.
- Offline player inventories are not edited.
- No region protection, spawn management, performance profiling, chat filtering, economy, warps/homes/RTP, cosmetics/pets or minigames.
- Restart depends on the server's configured restart script or external process supervisor.
