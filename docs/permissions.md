# Permissions / Permisos

`sourceadmin.admin` (default: op) grants every administrative node below except `sourceadmin.permissions.self` and `sourceadmin.permissions.escalate`.
Player-facing nodes (`report`, `helpop`, `suggest`) default to **true**; everything else defaults to **false**.
Wildcards `sourceadmin.player.*`, `tools.*`, `items.*`, `punishments.*`, `staff.*`, `moderation.*`, `world.*`, `regions.*`, `permissions.*`, `server.*`, `logs.*` are declared in `plugin.yml`.

Permissions are checked when a menu opens **and** again on every click, confirmation and command execution.

| Node | Description |
|---|---|
| `sourceadmin.admin` | Grants every SourceAdmin administrative permission |
| `sourceadmin.menu` | Open the main menu and use /admin |
| `sourceadmin.settings.language` | Change own language |
| `sourceadmin.settings.sounds` | Toggle own interface sounds |
| `sourceadmin.modules.view` | View modules and integrations |
| `sourceadmin.reload` | Reload configuration |
| `sourceadmin.player.view` | View player profiles and the player menu |
| `sourceadmin.player.teleport` | Teleport to players and use teleport history |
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
| `sourceadmin.tools.top` | Teleport to the highest safe block |
| `sourceadmin.tools.spawn` | Teleport to spawn |
| `sourceadmin.tools.spawn.set` | Set or reset the world spawn |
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
| `sourceadmin.punishments.exempt` | Cannot be punished |
| `sourceadmin.punishments.notify` | Receive punishment notifications |
| `sourceadmin.staff.mode` | Use staff mode |
| `sourceadmin.staff.chat` | Use staff chat |
| `sourceadmin.staff.vanish` | Use vanish |
| `sourceadmin.staff.vanish.see` | See vanished players |
| `sourceadmin.staff.freeze` | Freeze players |
| `sourceadmin.staff.list` | View online staff |
| `sourceadmin.staff.notify` | Is staff: receives staff notifications |
| `sourceadmin.moderation.view` | View moderation status and violations |
| `sourceadmin.moderation.bypass` | Bypass chat moderation |
| `sourceadmin.moderation.alerts` | Receive chat moderation alerts |
| `sourceadmin.report` | Create reports |
| `sourceadmin.report.manage` | Manage reports |
| `sourceadmin.helpop` | Create HelpOP requests |
| `sourceadmin.helpop.manage` | Manage HelpOP requests |
| `sourceadmin.suggest` | Create and vote suggestions |
| `sourceadmin.suggest.manage` | Manage suggestions |
| `sourceadmin.world.view` | View worlds |
| `sourceadmin.world.manage` | Manage worlds |
| `sourceadmin.regions.manage` | Manage WorldGuard regions |
| `sourceadmin.permissions.manage` | Manage permissions through LuckPerms |
| `sourceadmin.permissions.self` | Edit own permissions |
| `sourceadmin.permissions.escalate` | Grant permissions you do not have |
| `sourceadmin.server.manage` | Manage server settings |
| `sourceadmin.server.operators` | Manage operators |
| `sourceadmin.server.restart` | Restart and shut down the server |
| `sourceadmin.server.commands` | Use the command center |
| `sourceadmin.server.maintenance` | Manage maintenance mode |
| `sourceadmin.server.performance` | View server performance |
| `sourceadmin.maintenance.bypass` | Join during maintenance |
| `sourceadmin.logs.view` | View audit logs |
| `sourceadmin.logs.export` | Export audit logs |
