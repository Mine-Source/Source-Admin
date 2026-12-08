# Discord webhook notifications

SourceAdmin includes optional, outbound-only Discord webhook notifications. They are disabled by default and do not require a Discord bot, token, or third-party plugin.

## Setup

1. In Discord, create a webhook in a private staff channel.
2. Copy its webhook URL.
3. Stop the server or edit `plugins/SourceAdmin/discord.yml`.
4. Set `enabled: true` and paste the URL into `webhook-url`.
5. Restart the server or run `/admin reload`.

Example:

```yaml
enabled: true
webhook-url: "https://discord.com/api/webhooks/123456789012345678/your-secret-token"
username: "SourceAdmin"

events:
  punishments: true
  reports: true
  helpop: true
  suggestions: false
  staff-chat: false
```

## Events

| Setting | Notifications |
|---|---|
| `events.punishments` | Ban, tempban, mute, tempmute, kick, warn, unban and unmute |
| `events.reports` | New reports and report status changes |
| `events.helpop` | New HelpOP tickets, replies and status changes |
| `events.suggestions` | New suggestions and moderation decisions |
| `events.staff-chat` | Mirrors staff chat messages to Discord |

Staff chat mirroring is disabled by default because staff conversations can contain sensitive information. Enable it only if the Discord channel is private and access-controlled.

## Security and reliability

- Only HTTPS webhook URLs hosted on `discord.com` are accepted (the legacy `discordapp.com` host is intentionally rejected).
- Redirects, custom ports, URL credentials, query strings and non-webhook paths are rejected.
- The webhook URL is never written to logs.
- Discord `allowed_mentions` is always empty, so user-supplied text cannot ping `@everyone`, `@here` or roles.
- Requests run asynchronously with connection/request timeouts; the Minecraft main thread never waits for Discord. Delivery is serialized with a 500 ms interval and a bounded queue of 100 messages.
- Delivery is best-effort. A network error, Discord rate limit, or a full 100-message queue can skip a notification. The authoritative event remains in SourceAdmin's local audit/database records.
- If the URL is invalid while enabled, delivery is disabled and a warning is logged. Fix the URL and reload the plugin configuration.

Treat the webhook URL like a password. Anyone who obtains it can post to that Discord channel.
