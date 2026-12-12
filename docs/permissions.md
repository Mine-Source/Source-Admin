# Permissions / Permisos

`sourceadmin.admin` (default: op) grants the administrative menu and its operational capabilities, but deliberately does **not** grant `sourceadmin.permissions.self` or `sourceadmin.permissions.escalate`. Privilege escalation remains a separate high-impact permission.
Player-facing nodes (`report`, `helpop`, `suggest`) default to **true**. Most administrative nodes default to **false**; module management, punishment-provider configuration, moderation-case management, and advanced LuckPerms group/track/context controls default to **op**.
Wildcards `sourceadmin.player.*`, `sourceadmin.tools.*`, `sourceadmin.items.*`, `sourceadmin.punishments.*`, `sourceadmin.staff.*`, `sourceadmin.world.*`, `sourceadmin.server.*` and `sourceadmin.logs.*` are declared in `plugin.yml`.

Permissions are checked when a menu opens **and** again on every click, confirmation and command execution. The `sourceadmin.punishments.*` nodes only govern the optional LiteBans management GUI when its adapter/module is active; they do not register or override LiteBans commands.

| Node | Description |
|---|---|
| `sourceadmin.admin` | Grants every SourceAdmin administrative permission |
| `sourceadmin.menu` | Open the main menu and use /admin |
| `sourceadmin.settings.language` | Change own language |
| `sourceadmin.settings.sounds` | Toggle own interface sounds |
| `sourceadmin.modules.view` | View modules and integrations |
| `sourceadmin.modules.manage` | Enable or disable eligible SourceAdmin modules from the GUI |
| `sourceadmin.reload` | Reload configuration |
| `sourceadmin.player.view` | View player profiles and the player menu |
| `sourceadmin.player.teleport` | Teleport to players or a selected location |
| `sourceadmin.player.bring` | Bring players to you |
| `sourceadmin.player.heal` | Heal and feed players |
| `sourceadmin.player.feed` | Feed players |
| `sourceadmin.player.kill` | Kill players |
| `sourceadmin.player.gamemode` | Change gamemode |
| `sourceadmin.player.fly` | Toggle flight |
| `sourceadmin.player.god` | Toggle god mode |
| `sourceadmin.player.inventory` | Inspect online player inventories (read only) |
| `sourceadmin.player.inventory.edit` | Modify inspected inventories |
| `sourceadmin.player.enderchest` | Inspect online player ender chests (read only) |
| `sourceadmin.player.enderchest.edit` | Modify inspected ender chests |
| `sourceadmin.player.clear` | Clear player inventories |
| `sourceadmin.player.skull` | Get player skulls |
| `sourceadmin.player.xp` | Manage experience |
| `sourceadmin.player.effects` | Manage potion effects |
| `sourceadmin.player.speed` | Change walk and fly speed |
| `sourceadmin.player.health` | Change max health |
| `sourceadmin.player.attackdamage` | Change attack damage attribute |
| `sourceadmin.player.snapshots` | View and restore inventory snapshots |
| `sourceadmin.player.notes` | Manage internal player notes |
| `sourceadmin.tools.anvil` | Open a virtual anvil |
| `sourceadmin.tools.enchanting` | Open a virtual enchanting table |
| `sourceadmin.tools.workbench` | Open a virtual workbench |
| `sourceadmin.tools.enderchest` | Open your own ender chest |
| `sourceadmin.tools.mobspawn` | Spawn mobs |
| `sourceadmin.tools.entities` | Inspect and remove nearby entities |
| `sourceadmin.tools.armor` | Use the armor creator |
| `sourceadmin.items.edit` | Edit the item in hand |
| `sourceadmin.items.repair` | Repair items |
| `sourceadmin.punishments.ban` | Ban and tempban |
| `sourceadmin.punishments.unban` | Unban |
| `sourceadmin.punishments.mute` | Mute and tempmute |
| `sourceadmin.punishments.unmute` | Unmute |
| `sourceadmin.punishments.kick` | Kick |
| `sourceadmin.punishments.warn` | Warn |
| `sourceadmin.punishments.history` | View punishment history |
| `sourceadmin.punishments.configure` | Edit active provider command aliases from the GUI |
| `sourceadmin.punishments.exempt` | Cannot be punished |
| `sourceadmin.punishments.notify` | Receive punishment notifications |
| `sourceadmin.staff.mode` | Use staff mode |
| `sourceadmin.staff.chat` | Use staff chat |
| `sourceadmin.staff.vanish` | Use vanish |
| `sourceadmin.staff.vanish.see` | See vanished players |
| `sourceadmin.staff.freeze` | Freeze players |
| `sourceadmin.staff.list` | View online staff |
| `sourceadmin.staff.notify` | Is staff: receives staff notifications |
| `sourceadmin.report` | Create reports |
| `sourceadmin.report.manage` | Manage reports |
| `sourceadmin.moderation.cases.view` | View moderation case queues and investigation timelines |
| `sourceadmin.moderation.cases.manage` | Create, assign, comment on and resolve moderation cases |
| `sourceadmin.helpop` | Create HelpOP requests |
| `sourceadmin.helpop.manage` | Manage HelpOP requests |
| `sourceadmin.suggest` | Create and vote suggestions |
| `sourceadmin.suggest.manage` | Manage suggestions |
| `sourceadmin.world.view` | View worlds |
| `sourceadmin.world.manage` | Manage worlds |
| `sourceadmin.permissions.manage` | Manage permissions through the active compatible permission provider |
| `sourceadmin.permissions.self` | Edit own permissions |
| `sourceadmin.permissions.escalate` | Grant permissions you do not have; required for high-impact group and user prefix/suffix/metadata changes |
| `sourceadmin.permissions.groups.create` | Create groups in the LuckPerms adapter |
| `sourceadmin.permissions.groups.delete` | Rename or delete unreferenced groups in the LuckPerms adapter |
| `sourceadmin.permissions.tracks.manage` | Create/delete tracks, edit ordered group membership and promote/demote users |
| `sourceadmin.permissions.contexts.manage` | Assign contextual nodes in the LuckPerms adapter |
| `sourceadmin.server.manage` | Manage server settings |
| `sourceadmin.server.operators` | Manage operators |
| `sourceadmin.server.restart` | Restart and shut down the server |
| `sourceadmin.server.commands` | Use the command center |
| `sourceadmin.server.maintenance` | Manage maintenance mode |
| `sourceadmin.maintenance.bypass` | Join during maintenance |
| `sourceadmin.logs.view` | View audit logs |
| `sourceadmin.logs.export` | Export audit logs |

## Provider support

- **LuckPerms:** SourceAdmin's full public-API adapter manages users and groups, permission nodes, temporary/contextual nodes, inheritance, group creation/rename/deletion with reference checks, group weights/display names, group and user prefixes/suffixes/metadata, and ordered tracks with promotion/demotion.
- **UltraPermissions:** SourceAdmin detects the plugin and exposes a direct button to its native `/uperms` administration GUI. UltraPermissions remains responsible for SuperAdmin authorization, its data model and persistence. This is an intentional native-GUI handoff, not a claim that SourceAdmin writes its database or has a full API adapter. The plugin's documented command reference requires SuperAdmin access for administrative commands.
- **Vault:** Used as a service abstraction when a provider registers Vault services. Vault is not a full group/rank administration API, so it is not treated as a replacement for the LuckPerms manager.
- Legacy systems such as PermissionsEx and GroupManager are not advertised as actively supported write adapters.

The SourceAdmin permission hub shows the LuckPerms manager when available and an UltraPermissions native-GUI entry when UltraPermissions is installed. If the latter refuses access, grant the operator SuperAdmin inside UltraPermissions using its own documented setup procedure.
