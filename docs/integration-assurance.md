# Integration assurance and fault model

SourceAdmin is an orchestration/UI layer, not a replacement authority for specialist plugins. An installed plugin is not considered integrated until its public API is present, compatible and explicitly represented by an adapter. Capabilities are claims about implemented operations, not a list of features the provider happens to offer.

## Runtime contract

- Each configured integration is probed independently. A broken optional plugin must not prevent other integrations from appearing in the hub.
- Only AVAILABLE entries may expose an adapter identifier or capabilities.
- DETECTED means the plugin exists but SourceAdmin has no adapter. It must never be rendered as usable.
- DISABLED, NOT_INSTALLED and INCOMPATIBLE entries expose no capabilities.
- Probe failures are isolated, reduced to a safe diagnostic class, and fail closed.
- The integration snapshot is immutable and records when the last refresh completed.
- Provider-owned data and policy remain authoritative. SourceAdmin must not write directly to provider databases or bypass provider permission/exemption checks.

## Fault-injection matrix

| Scenario | Expected result |
| --- | --- |
| Optional provider absent | SourceAdmin starts; unrelated modules remain available |
| Provider disabled in integrations.yml | Display disabled; no adapter or capabilities |
| Provider installed without a SourceAdmin adapter | Display detected; no capability claims |
| Provider API missing or linkage-incompatible | Display incompatible; no fallback adapter |
| Two specialist punishment providers enabled | Punishment adapter remains unavailable |
| One punishment provider with unaccepted or mismatched exact version | Punishment adapter remains unavailable |
| Provider throws during capability inspection | That provider becomes incompatible; other probes continue |
| Provider is upgraded after version acceptance | Exact-version guard rejects the stale acceptance |
| Permission revoked before a confirmed action | Revalidate and reject at execution time |
| Duplicate click or retry of a critical action | One-shot operation guard prevents a second execution |
| CoreProtect API is slow or unavailable | Query remains bounded/asynchronous; other SourceAdmin workflows continue |
| SQLite health check fails | Diagnostics report database failure; no destructive recovery guess |

## Capability rules

- LuckPerms capabilities describe the adapter's implemented user/group node, inheritance, track and primary-group operations. Contextual and temporary data remains preserved and read-only in the global editor.
- CoreProtect is read-only, API v13+, bounded to the supported activity types and time window. No chat/command history or rollback/restore is exposed.
- Punishment adapters delegate mutations to the provider's native execution path and preserve provider enforcement, exemptions, duration limits and storage.
- PlaceholderAPI is an expansion integration, not a permission or moderation provider.
- Unknown plugins remain detected-only until a real adapter and API-specific validation exist.

## Validation boundary

Automated contract tests and CI simulations verify SourceAdmin's own fail-closed rules. They do not prove compatibility with every third-party JAR. Official AdvancedBan, LibertyBans, LiteBans, LuckPerms and CoreProtect artifacts still require staging validation against the exact versions listed in the preproduction checklist. Never promote a simulated provider to a production compatibility claim.
