# Changelog

## 1.0.0 — pre-production candidate

This version is a development baseline for controlled server testing. It is **not yet certified for production**; real-server compatibility, GUI flows, recovery after abrupt termination, and multi-plugin interaction still require validation.

- **Foundation:** modular core, safe configuration reload, Spanish/English language files, sound settings, reusable GUI framework, SQLite migrations, WAL and startup backups.
- **Player administration:** profiles, online inventory inspection, snapshots, internal notes, player state tools, item editing/repair, mob tools and armor creator. Inventory destructive actions require a successful durable backup.
- **Punishments:** ban/tempban/unban, mute/tempmute/unmute, kick, warn, history and persistent expiry. Login checks fail closed if punishment storage cannot be verified.
- **Staff:** staff mode with persisted recovery state, vanish, freeze and staff chat.
- **Moderation:** advertising, word, flood, caps, repeated-message and spam checks with staff alerts.
- **Community:** reports, HelpOP conversations and suggestions with persistence.
- **Server administration:** whitelist, operators, announcements, maintenance, configured command center and shutdown/restart countdown.
- **Optional integrations:** LuckPerms and PlaceholderAPI.
- **Audit:** administrative action history with search and CSV export.
- **Ecosystem boundaries:** no economy/Vault money, warps/homes/RTP/spawn ownership, region protection, performance profiling, cosmetics or minigames.
- **CI:** Java 21 build and verification; tagged releases are published only when the tag matches the Maven version and verification succeeds.

