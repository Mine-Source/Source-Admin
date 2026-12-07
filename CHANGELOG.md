# Changelog

## 1.0.0
First complete release (stages 1-7 of the development plan).

- **Foundation:** modular core (`ModuleManager`, `ServiceRegistry`), safe config reload with bundled defaults,
  es_ES/en_US with per-player language, central sounds, reusable GUI framework (pagination, confirmations,
  session validation, rate limiting, permission re-check on every click), SQLite with versioned migrations,
  WAL, async executor and startup backups.
- **Player management and tools:** player menu, offline profile, heal/feed/kill/clear, gamemode, fly, god, speeds,
  max health, jump, optional attack damage, experience, potion effects, teleport/bring/back, top, spawn,
  skulls, virtual anvil/enchanting table/workbench, ender chest, invsee/endersee (online), item editor and repair,
  mob spawner, entity manager, armor creator, inventory snapshots with single-use restore, internal player notes.
- **Punishments:** ban/tempban/unban, mute/tempmute/unmute, kick, warn, history, recidivism notices, persistent expiry.
- **Staff:** staff mode with persistent state recovery, vanish, freeze, staff chat, staff list.
- **Moderation:** anti-advertising, word filter, anti-flood, anti-caps, repeated messages, anti-spam, staff alerts.
- **Community:** Report Center, HelpOP with private conversation, suggestions with voting; notifications on join.
- **World and server:** worlds, time, weather, difficulty, PvP, spawn limits, game rules, whitelist, operators,
  announcements, maintenance mode, restart/shutdown countdown, performance, command center.
- **Integrations (optional):** WorldGuard/WorldEdit region manager, LuckPerms manager, PlaceholderAPI expansion.
- **Audit:** every administrative action is logged; browser with real pagination, filters and CSV export.
- GitHub Actions workflow (build and automatic release).
