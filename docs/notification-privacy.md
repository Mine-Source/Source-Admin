# SourceAdmin notification privacy and routing

SourceAdmin uses three separate delivery scopes. A message must never be promoted to a wider scope merely because a webhook or console is available.

## Delivery scopes

| Scope | Recipients | Examples |
| --- | --- | --- |
| Player-private | The initiating player, affected player, or request owner only | Usage errors, confirmations, report submission receipts, HelpOP replies, suggestion decisions, punishment command feedback |
| Staff-private | Online players with the matching management/notification permission; staff chat also appears in the trusted server console | New report/HelpOP/suggestion alerts, sanction alerts, internal staff chat |
| Public | All online players, only for an explicitly public server announcement | Maintenance announcements and other configured global notices |

A staff-only alert must use `NotificationManager.notifyStaff` with the feature's dedicated permission. It must not use Bukkit's global broadcast APIs.

## Console and external integrations

- The console is an administrative channel, not the public game chat. Staff chat is intentionally visible there for server operators.
- Private staff conversations are never forwarded to Discord/webhooks.
- Discord/webhook event messages are metadata-only. They contain an event identifier and status, not report reasons/descriptions, HelpOP message bodies or replies, suggestion text/responses, punishment reasons, player identities, or staff chat.
- Full details remain in the in-game management screens and permission-gated audit/history views.
- Webhook delivery remains disabled by default. Enabling a webhook does not change in-game visibility or make a private message public.

## Feature routing

- Reports: receipt/result to reporter; new-item alert to `sourceadmin.report.manage`; public chat receives nothing.
- HelpOP: receipt and conversation to the owner/assigned staff; new-item alert to `sourceadmin.helpop.manage`; public chat receives nothing.
- Suggestions: receipt and decision to author; moderation alerts to `sourceadmin.suggest.manage`; public lists are separately controlled by `suggestions.yml` and only expose the configured public statuses.
- Punishments: command feedback to actor, enforcement feedback to target through the active specialist provider, staff alerts to `sourceadmin.punishments.notify`; no public punishment broadcast.
- Staff chat: only `sourceadmin.staff.chat` holders and the trusted console; no Discord forwarding.
- Freeze/vanish: feedback is sent privately to the actor and, when different, the affected player. No global announcement is sent.

## Review rule

Before adding a notification, identify its recipient and permission first. Do not put message bodies, reasons, IPs, coordinates, private notes, report descriptions, HelpOP conversations, or moderation responses into console broadcasts, public chat, or external webhooks. Use the audit store for authorized internal review and keep external event payloads metadata-only.
