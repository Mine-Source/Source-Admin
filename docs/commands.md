# Commands / Comandos

GUI and commands use the same internal services. Tab completion only offers what you may use.

## /admin (alias /sourceadmin)

| Subcommand | Permission | Description |
|---|---|---|
| `/admin`, `/admin menu` | `sourceadmin.menu` | Main menu (entries appear only for active modules you may use) |
| `/admin player <player>` | `sourceadmin.player.view` | Player management menu (online) or profile (offline) |
| `/admin punish <player>` | `sourceadmin.menu` | Punishment menu (types, preset reasons, confirmation) |
| `/admin reports` | `sourceadmin.report.manage` | Report Center |
| `/admin helpop` | `sourceadmin.helpop.manage` | HelpOP staff center |
| `/admin suggestions` | `sourceadmin.suggest.manage` | Suggestions staff center |
| `/admin staff` | `sourceadmin.staff.list` | Online staff |
| `/admin staffmode` | `sourceadmin.staff.mode` | Enter/leave staff mode |
| `/admin tools` | `sourceadmin.menu` | Personal tools (anvil, enchanting table, workbench, ender chest, top, spawn, items, mobs, entities, armor) |
| `/admin moderation` | `sourceadmin.moderation.view` | Chat moderation status and recent violations |
| `/admin worlds` | `sourceadmin.world.view` | Worlds |
| `/admin server` | `sourceadmin.menu` | Server control, maintenance, restarts, performance, command center |
| `/admin regions` | `sourceadmin.regions.manage` | WorldGuard regions (needs WorldGuard + WorldEdit) |
| `/admin permissions` | `sourceadmin.permissions.manage` | LuckPerms manager (needs LuckPerms) |
| `/admin logs` | `sourceadmin.logs.view` | Audit log browser |
| `/admin language [code]` | `sourceadmin.settings.language` | Language selector / set your language |
| `/admin sounds [on\|off\|toggle]` | `sourceadmin.settings.sounds` | Your interface sounds |
| `/admin modules` | `sourceadmin.modules.view` | Modules and integrations status |
| `/admin reload` | `sourceadmin.reload` | Reload configuration (console allowed) |
| `/admin help` | `sourceadmin.menu` | Help |

## Player commands

| Command | Permission (default) | Description |
|---|---|---|
| `/report [player] [reason]` | `sourceadmin.report` (true) | Opens the report flow, or reports directly |
| `/helpop [message]` | `sourceadmin.helpop` (true) | Opens HelpOP, or sends a request |
| `/helpop list` / `cancel <id>` / `reply <id> <message>` | `sourceadmin.helpop` | Your own requests only |
| `/suggest [suggestion]` | `sourceadmin.suggest` (true) | Opens suggestions, or sends one |

## Punishments

`/ban <player> [reason]`, `/tempban <player> <duration> [reason]`, `/unban <player> [reason]`,
`/mute`, `/tempmute`, `/unmute`, `/kick`, `/warn`. Durations: `30s 15m 12h 7d 2w` and combinations (`1d12h`).
Players that never joined the server cannot be punished (their UUID is unknown).

## Staff and inspection

`/freeze <player>`, `/vanish`, `/staffchat [message]` (alias `/sc`), `/invsee <player>`, `/endersee <player>` (online players only).
