# Configuration / Configuración

| File | Purpose |
|---|---|
| `config.yml` | default language, legacy colour codes, GUI click cooldown |
| `modules.yml` | enable/disable each module (apply with `/admin reload`) |
| `integrations.yml` | optional plugin detection toggles |
| `database.yml` | SQLite file, WAL, startup backups |
| `sounds.yml` | every sound: key, volume, pitch, category; category switches |
| `menus.yml` | rows, slots, permissions, titles, pagination slots, filler (optional overrides) |
| `menu-icons.yml` | material, name, lore, custom-model-data, glow per icon |
| `tools.yml` | limits for speed, health, attack damage, effects, enchants, mobs, snapshots |
| `punishments.yml` | reason labels and duration presets for the optional specialist-provider GUI |
| `staff.yml` | staff mode, vanish, staff chat format |
| `reports.yml` / `helpop.yml` / `suggestions.yml` | rules, cooldowns, limits, categories, voting |
| `server.yml` | announcements, restart countdown, game rule list, command center |
| `discord.yml` | optional outbound Discord webhook and event toggles (disabled by default) |
| `lang/es_ES.yml`, `lang/en_US.yml` | all visible text |

## Text format
MiniMessage (`<gradient:#1E90FF:#00E5FF>`), HEX, and legacy `&a` / `&#RRGGBB` (toggle in `config.yml`).
`lang:some.key` is translated per player; any other value is used as written. Placeholders are `{name}`;
their values are escaped so player text can never inject formatting.

## Adding a language
Copy `lang/en_US.yml` to `lang/fr_FR.yml`, set `language.name`, translate. It appears in the language menu after
`/admin reload`. Missing keys fall back to the default language and are reported in the console.

## Menus and icons
Menu actions are bound to internal item ids, never to names, lore or materials. `menus.yml` is optional: every menu has
built-in defaults; add an entry only to change its title, rows, item slots or permissions.
`menu-icons.yml` keeps one entry per icon id used by the code.

## Discord webhook

See [Discord webhook notifications](discord-webhooks.md) for URL validation, event toggles, mention protection and delivery limitations. The integration is outbound-only and disabled by default.

## Other data
- `sourceadmin.db` (SQLite, WAL), `backups/` (created at startup), `exports/` (audit CSV), `state.yml` (maintenance flag). Legacy native punishment rows from older builds are preserved in `legacy_punishments`; they are not used as an active backend.
