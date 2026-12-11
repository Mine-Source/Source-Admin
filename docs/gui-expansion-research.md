# SourceAdmin GUI expansion research and implementation contract

Status: research baseline for the `work/sourceadmin-gui-expansion` branch.
Target remains Paper 1.21.11 / Java 21. This document deliberately separates verified integrations from candidates that still need official API and runtime validation.

## 1. Permission management: provider strategy

### Recommended supported provider
- **LuckPerms 5.x** is the primary and currently implemented provider. Its public API supports user/group managers, inheritance nodes, contextual nodes, tracks, weights, metadata, prefixes/suffixes and asynchronous user loading/modification. SourceAdmin must continue to use the public API, never edit LuckPerms storage files or SQL tables.
- LuckPerms supports server/world contexts and network contexts. Every mutation must make the target context explicit. The default GUI action should be global only when the operator deliberately selects Global; a world/server-scoped action must construct a context-specific node.
- Group inheritance must be cycle-checked. Track promotion/demotion must use LuckPerms Track API. Group deletion must be blocked while inherited by other groups or assigned to users unless the GUI presents an explicit impact report and confirmation.
- Temporary nodes should be displayed with expiry and context. Do not silently turn a temporary/contextual node into a permanent global node.

### GUI capabilities to expose through LuckPerms
1. Group list, create, rename (implemented as create + safe migration + delete only after validation), delete with dependency report.
2. Display name, weight, prefix, suffix, metadata, and inheritance parents.
3. Permission-node search, add, deny, unset, context editor (world, server, and supported contexts), temporary duration, and effective-permission preview.
4. User lookup by online player and known UUID; group membership add/remove; primary group display; parent inheritance.
5. Tracks: list/create/delete, ordered groups, promote/demote, and preview next/previous rank.
6. Group/user info: direct nodes vs inherited/effective nodes, context, expiry, origin and value.
7. Safe bulk operations only after a preview of affected users/groups, with bounded execution and audit.
8. Import/export should use LuckPerms-supported formats or API operations; never manipulate its private database.
9. Permission templates/presets may be offered as SourceAdmin-owned templates, but applying them must still write through LuckPerms API and show a diff first.
10. Audit actor, target, provider, operation, context, before/after values, and result.

### Security invariants
- Separate `sourceadmin.permissions.view`, `manage`, `groups.create`, `groups.delete`, `tracks.manage`, `bulk`, `contexts.manage`, and `escalate` capabilities.
- Preserve existing no-self-edit and no-escalation controls. Add explicit checks against granting wildcard or SourceAdmin administrative nodes unless a dedicated escalation capability is held.
- Recheck authorization at click, confirmation and service execution. All user/group mutation calls remain asynchronous and are serialized per subject.
- Never infer provider compatibility from a plugin name alone. A provider is enabled only after its API and version are positively detected.

### Other permission plugins researched
- **UltraPermissions** is a GUI-oriented alternative. SourceAdmin detects it and offers a direct handoff to its native `/uperms` GUI; its own SuperAdmin authorization, data and persistence remain authoritative. SourceAdmin does not shell out to `/upc` or claim a full write adapter. Version 5.6.8 advertises Paper 1.21.11 support, but its release notice says the maintainer's February 2026 update would be their final contribution, so it should not be treated as a guaranteed long-term API dependency.
- **PermissionsEx, GroupManager and PowerRanks** are legacy choices and should not be new supported adapters for this Paper 1.21.11 product. If a server still has them installed, show a detected/unsupported diagnostic and do not write their files.
- Other newer permission managers may be detected later through a provider SPI. Do not add adapters based only on third-party comparison lists.

## 2. Punishment GUI: provider-specific adapters

SourceAdmin must remain a GUI client of exactly one authoritative sanction provider, not a second punishment database. Existing documented providers are LiteBans, AdvancedBan 2.3.0 and LibertyBans 1.1.4. The existing exact-version acceptance and one-provider-only guard remain mandatory until official JAR/API compatibility tests pass.

Provider-specific screens should expose only capabilities the adapter explicitly reports:
- Ban / temporary ban / unban.
- Mute / temporary mute / unmute.
- Kick (online target only).
- Warn and warning history when the provider supports it.
- Active and historical sanctions, expiry, issuer, reason, revocation state and source server when the API supplies those fields.
- Optional IP/alternate-account features only when the provider API and SourceAdmin privacy/security review explicitly support them; never make IP data a default GUI field.

The adapter contract should report granular capabilities (read history, create ban, revoke ban, create mute, revoke mute, kick, warn, lookup by UUID, lookup by name, temporary duration, issuer metadata). Each provider GUI should be built from those capabilities, not from assumptions that all plugins implement identical semantics.

Never write provider SQL, infer private table layouts, or invoke unnamespaced ambiguous `/ban` commands. If a provider API does not expose an operation, show it as unavailable. Mutations must preserve the original actor/permission semantics and verify the result by querying the provider API after execution. Audit failures and do not silently fall back to another provider.

## 3. Maintenance countdown UX

Desired configurable sequence:
- GUI asks for delay (default 30 seconds; allow 0 for immediate) and optional reminder interval.
- Broadcast a localized MiniMessage announcement when scheduled.
- Display a BossBar countdown with configurable color/style/title and optional ActionBar/title/chat reminders. Sound cues are configurable and disabled or subtle by default.
- At zero, persist maintenance state atomically, activate the join gate, then kick non-bypass online players with the configured localized message.
- Cancellation clears the task and BossBar for every viewer and broadcasts cancellation.
- Re-check bypass permissions at execution time. A countdown must not enable maintenance if the task was cancelled or the plugin is shutting down.
- On restart, do not resume an in-memory countdown unless a separately persisted deadline and recovery policy are explicitly configured.
- The maintenance gate must continue to block new joins while enabled; notification is not a substitute for enforcement.

## 4. Per-world settings

The existing ServerMenu currently calls `setTimeAll`, `setWeatherAll`, `cycleDifficultyAll` and `togglePvpAll`. This is a global action, not a world editor. The intended GUI should first select a loaded world and then expose settings scoped to that exact world:
- Time, weather, difficulty and PvP.
- Game rules with per-world values.
- Spawn limits clearly marked as runtime-only if they are not persisted.
- Current world name, environment, loaded chunks, players and entity counts.
- Confirmation for destructive or broad operations.

No setting should silently affect all worlds from a screen that appears to be editing one world. Keep global actions separate and label them explicitly. World protection, regions and spawn ownership remain outside SourceAdmin (SourceCore/SourceWarp own those domains).

## 5. Module controls and diagnostics

- Diagnostics must have complete translations in both bundled locales. The main-menu references `diagnostics.gui.button` and `diagnostics.gui.button-lore`; these keys are now supplied in es_ES.yml and en_US.yml.
- Module GUI should distinguish view-only integration status from module enable/disable controls. Runtime toggles are allowed only for modules whose lifecycle is safe to stop/start; otherwise the GUI must state that a restart is required.
- Persist module changes to modules.yml atomically, apply only after successful persistence, and audit the actor and previous/new state. Never toggle integrations by merely hiding their menu.
- Failed module startup must remain visibly failed and must not be represented as enabled.

## 6. Research references

- LuckPerms project and supported platform overview: https://modrinth.com/plugin/luckperms/
- LuckPerms source/API project: https://github.com/LuckPerms/LuckPerms
- 2026 permissions comparison (secondary source; useful for identifying candidates, not proof of API compatibility): https://www.itechguides.com/best/minecraft-permissions-plugins-for-your-server-in-2026/
- UltraPermissions/legacy alternatives context (secondary source): https://www.millida.net/en/docs/hosting/plugins-permissions-plugins
- LibertyBans punishment types, command semantics and UUID behavior: https://github.com/A248/LibertyBans/blob/master/docs/Getting-Started.md
- LibertyBans migration/provider comparison: https://github.com/A248/LibertyBans/blob/master/docs/Importing-from-Other-Plugins.md
- Paper Maintenance reference for countdowns, configurable messages, timers and bypass behavior: https://hangar.papermc.io/kennytv/Maintenance
- Adventure BossBar/ActionBar patterns: https://docs.advntr.dev/

## 7. Production acceptance gates

Do not mark the expanded GUI complete until:
- LuckPerms group CRUD, inheritance, tracks, contextual and temporary nodes are tested against the exact supported API version on Paper 1.21.11.
- Every permission mutation has escalation tests, cycle tests, context-preservation tests and audit assertions.
- Official LiteBans, AdvancedBan and LibertyBans JARs are tested independently; provider-specific capability matrices match actual behavior.
- Maintenance countdown cancellation, restart, bypass, persistence failure and concurrent toggles are integration-tested.
- Per-world actions are tested with at least two worlds and prove no unintended cross-world mutation.
- Every registered game-rule type is exercised on Paper 1.21.11, including default restoration, invalid input, unavailable feature-gated rules and world isolation.
- GUI interactions, translations, click cooldown, permission rechecks, and menu reopen behavior are covered by tests.
- Build/test runs on Java 21 and a real Paper 1.21.11 staging server are green.


## Implementation progress on `work/sourceadmin-gui-expansion`

The branch now includes:
- Interactive module enable/disable controls with confirmation, a dedicated `sourceadmin.modules.manage` permission (separate from read-only `sourceadmin.modules.view`), atomic `modules.yml` replacement, lifecycle application, audit, and rollback on startup failure.
- A cancellable maintenance countdown with configurable delay (30 seconds by default; 0 is immediate), localized broadcast, BossBar, late-join handling, and module-stop cleanup. The existing persisted maintenance state and connection enforcement remain authoritative.
- LuckPerms GUI group creation, weight and display-name controls, plus temporary permission assignments with optional context. Group metadata changes and group creation require the dedicated escalation permission and are audited.
- A punishment-provider information screen that displays only the active adapter's declared capabilities. Provider APIs remain responsible for enforcement; SourceAdmin does not issue guessed commands or touch provider databases.
- Spanish and English strings and icon definitions for these controls.

The per-world selector and detail menu provide world-specific time, weather, difficulty and PvP controls. The world detail menu now opens a paginated editor backed by Paper 1.21.11's `Registry.GAME_RULE`, listing every registered rule and editing Boolean/Integer values for that world only (including `playersSleepingPercentage`, with 0–100 validation). `default` restores that world's default value; changes use the typed `World#setGameRule` API and are audited. Global server operations remain explicitly separate.

Still required before production: a fresh successful CI run on the final head, integration tests against supported LuckPerms/provider versions, and Paper 1.21.11 staging validation. Group lifecycle actions are now exposed through a guarded API workflow. Renaming migrates known user, child-group and track references before deleting the old group; deletion is blocked while references remain.


## Safe LuckPerms group lifecycle controls

The GUI now exposes group rename and deletion behind the existing permission-escalation gate and a two-step confirmation.

- The bridge uses only the official LuckPerms API. It never reads or edits LuckPerms storage files or SQL tables.
- Before either operation, it loads all groups and tracks, then checks persisted user and group inheritance-node references through LuckPerms `searchAll`, plus track membership.
- The built-in `default` group is protected from rename and deletion.
- Rename creates a replacement and copies the source group's own nodes, then migrates all known user memberships (including stored primary-group selection), child-group inheritance nodes, and track positions through the official API. The old group is deleted only after every migration save succeeds.
- If any migration step fails, the old group is retained, so no references point to a deleted group. LuckPerms does not expose a cross-holder transaction: a failed migration can leave both groups present with a partially migrated set of references. This is safer than deleting the source group and losing access; operators must inspect and reconcile both groups before retrying or deleting either.
- Deletion remains restricted while the group is referenced by a user, another group, or a track. The built-in `default` group is always protected.

## Permission provider market update (December 2026)

- **LuckPerms 5.5.x** remains the primary adapter for Paper. Its official public API explicitly exposes users, groups, tracks, node types, contexts, expiry, prefixes, suffixes, metadata, and async persistence. SourceAdmin now exposes group creation, guarded rename/delete, weight/display name, prefix/suffix/metadata, ordered track membership, promotion/demotion, contextual/temporary permission nodes, and audit events through that API. It never edits provider storage directly.
- **UltraPermissions 5.6.8** advertises Paper 1.21.11 compatibility and GUI-first management, temporary ranks/permissions, scoping, and network synchronization. Its official update history says its API was reworked, but the public developer/API contract still does not provide enough stable, versioned detail to safely implement every read/write operation from SourceAdmin. SourceAdmin therefore opens its native GUI instead of running administrative commands as console or manipulating its storage. Its release notice also says the February 1, 2026 update was the maintainer's final contribution.
- **PowerRanks** is not a target adapter: its listing is old and the project announcement says development was discontinued. **PermissionsEx** and **GroupManager** are legacy migration sources, not new supported providers. A server running one of these should migrate to LuckPerms rather than have SourceAdmin write its files.
- **Vault** is an abstraction for registered economy/permission/chat services, not a complete rank-management API. SourceAdmin reports the individual Vault services detected; it does not treat Vault alone as a provider capable of group CRUD, contexts, tracks, or expiry.

Sources:
- LuckPerms official API usage: https://github.com/LuckPerms/wiki/blob/master/pages/Developer-API-Usage.md
- LuckPerms API 5.5 TrackManager: https://javadoc.io/static/net.luckperms/api/5.5/net/luckperms/api/track/TrackManager.html
- LuckPerms API 5.5 Track: https://javadoc.io/static/net.luckperms/api/5.5/net/luckperms/api/track/Track.html
- UltraPermissions official feature overview: https://ultrapermissions.com/
- UltraPermissions release history (5.6.8 / Paper 1.21.11): https://ultrapermissions.com/updates
- UltraPermissions documented commands and scopes: https://ultrapermissions.com/wiki/overview/commands
- PowerRanks release and discontinuation notice: https://www.spigotmc.org/resources/powerranks.64696/

The Integration Hub deliberately distinguishes **detected** from **available**. A plugin is only AVAILABLE when SourceAdmin has an active adapter and positively verified capabilities; name/version detection alone never enables mutations.
## Moderation evidence attachments

The moderation case detail GUI can attach and list HTTPS screenshot/evidence links. Bukkit/Paper servers cannot read or capture a player's local desktop screenshot; therefore this workflow stores a user-supplied HTTPS URL and label, never pretends to upload a local file. The server does not fetch the URL. Links are shown only to staff with the moderation-case view permission, are persisted in SQLite, and are included in the case timeline via their attachment records.
## Additional implementation work on the current GUI branch

- ServerMenu no longer exposes the all-world time/weather/difficulty/PvP/game-rule shortcuts. It opens the world selector; all these controls are scoped to the selected world in WorldDetailMenu.
- Diagnostics now has an explicit configured title and bundled es_ES/en_US button/title translations.
- Maintenance activation accepts a per-operation delay from the GUI (0–3600 seconds, configured default shown), with validation, double confirmation, BossBar/chat countdown and configurable sound cues for countdown/start/cancel.
- The LuckPerms GUI now also exposes group and user prefix/suffix/metadata, group weight and display name, permanent contextual permission nodes, temporary rank inheritance, and a dedicated track administration browser for create/delete and ordered group membership. All mutations use the LuckPerms public API, granular permissions, confirmation and audit.
- The punishment configuration now exposes per-provider command aliases under punishments.yml/provider-commands. Namespaced command tokens are validated; the active provider GUI displays the resolved aliases. Provider APIs and permission checks remain authoritative.
- Moderation cases can store HTTPS screenshot/evidence links with labels and show them as clickable links to authorized staff. This is a URL-reference workflow: Paper cannot capture a player's local screen or upload a file from the client without a client-side component.