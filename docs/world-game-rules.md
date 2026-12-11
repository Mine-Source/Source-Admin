# Per-world game rules

SourceAdmin's world detail GUI includes a **Game rules** browser for the selected world.

## Coverage

- Reads the live Paper 1.21.11 game-rule registry through `Registry.GAME_RULE`; it does not maintain a hand-written allowlist.
- Lists every rule registered by the running server, sorted by namespaced key. New rules registered by Paper/server extensions are picked up automatically.
- Supports the Bukkit/Paper game-rule value types: `Boolean` and `Integer`.
- Shows the current value, default value, type and namespaced key for each rule.
- Uses paginated inventory navigation, so the number of rules is not limited by one GUI page.

## Editing

Select a rule and enter its new value in the private chat prompt:
- Boolean rules accept `true` or `false`.
- Integer rules accept a signed 32-bit integer.
- Enter `default` to restore that world's default for the selected rule.

The update is applied through the typed `World#setGameRule` API to the selected world only. It does not dispatch a console command and does not change other worlds. Invalid input is rejected. If the server reports that a rule cannot be applied in the current world/configuration, SourceAdmin reports it instead of claiming success.

## Permissions and audit

The menu and setter require `sourceadmin.world.manage` (or the existing server-management permission accepted by the world service). Successful changes are sent privately to the actor and recorded in the SourceAdmin audit log with the world, namespaced rule key and resulting value.

## Compatibility

This registry-backed implementation targets the repository's Paper 1.21.11 API dependency. The server's registry is authoritative; the number of entries can change as the Minecraft/Paper version and enabled features change.
