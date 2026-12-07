# Commands / Comandos

GUI and commands use the same internal services. Tab completion only offers subcommands the sender is permitted to use.

## /admin (alias /sourceadmin)

| Subcommand | Permission | Description |
|---|---|---|
| `/admin`, `/admin menu` | `sourceadmin.menu` | Main menu; entries require an active module and the relevant permission |
| `/admin player <player>` | `sourceadmin.player.view` | Online player management or offline profile |
| `/admin punish <player>` | `sourceadmin.menu` | Punishment menu with reasons and confirmation |
| `/admin reports` | `sourceadmin.report.manage` | Report Center |
| `/admin helpop` | `sourceadmin.helpop.manage` | HelpOP staff center |
| `/admin suggestions` | `sourceadmin.suggest.manage` | Suggestions staff center |
| `/admin staff` | `sourceadmin.staff.list` | Online staff list |
| `/admin staffmode` | `sourceadmin.staff.mode` | Enter/leave staff mode |
| `/admin tools` | `sourceadmin.menu` | Administrative tools: virtual containers, item editing, mob/entity tools and armor creator |
| `/admin moderation` | `sourceadmin.moderation.view` | Chat moderation status and recent violations |
| `/admin worlds` | `sourceadmin.world.view` | Optional world controls (disabled by default) |
| `/admin server` | `sourceadmin.menu` | Server settings, maintenance, whitelist, operators, command center and shutdown/restart |
| `/admin permissions` | `sourceadmin.permissions.manage` | LuckPerms manager (requires LuckPerms) |
| `/admin logs` | `sourceadmin.logs.view` | Audit log browser |
| `/admin language [code]` | `sourceadmin.settings.language` | Language selector |
| `/admin sounds [on\|off\|toggle]` | `sourceadmin.settings.sounds` | Interface sounds |
| `/admin modules` | `sourceadmin.modules.view` | Modules and integrations status |
| `/admin reload` | `sourceadmin.reload` | Reload configuration (console allowed) |
| `/admin help` | `sourceadmin.menu` | Help |

## Player commands

| Command | Permission (default) | Description |
|---|---|---|
| `/report [player] [reason]` | `sourceadmin.report` (true) | Opens report flow or reports an online player directly |
| `/helpop [message]` | `sourceadmin.helpop` (true) | Opens HelpOP or sends a request |
| `/helpop list` / `cancel <id>` / `reply <id> <message>` | `sourceadmin.helpop` | Manage your own requests |
| `/suggest [suggestion]` | `sourceadmin.suggest` (true) | Opens suggestions or submits one |

## Punishments

`/ban <player> [reason]`, `/tempban <player> <duration> [reason]`, `/unban <player> [reason]`,
`/mute`, `/tempmute`, `/unmute`, `/kick`, `/warn`.

Durations accept `30s`, `15m`, `12h`, `7d`, `2w`, and combinations such as `1d12h`. Values above ten years or malformed/overflowing values are rejected. Players who have never joined and have no stored UUID cannot be punished.

## Staff and inspection

`/freeze <player>`, `/vanish`, `/staffchat [message]` (alias `/sc`), `/invsee <player>`, `/endersee <player>` (online players only).

## Ecosystem boundaries

SourceAdmin does not provide economy, Vault money, warps, homes, RTP, spawn management, region protection, performance profiling, cosmetics or minigames. Those responsibilities remain with the dedicated Source plugins.
