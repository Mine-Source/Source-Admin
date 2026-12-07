package com.sourceadmin.integrations.discord;

import com.sourceadmin.SourceAdmin;
import org.bukkit.configuration.file.FileConfiguration;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;

/**
 * Optional, outbound-only Discord webhook notifications. Network work is always asynchronous.
 * Webhook URLs are never included in logs, and Discord mentions are disabled in every payload.
 */
public final class DiscordWebhookService {

    private static final Set<String> ALLOWED_HOSTS = Set.of("discord.com", "discordapp.com");
    private static final int MAX_IN_FLIGHT = 4;
    private static final int MAX_CONTENT_LENGTH = 1900;

    private final SourceAdmin plugin;
    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(4))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
    private final AtomicInteger inFlight = new AtomicInteger();
    private volatile Settings settings = Settings.disabled();

    private record Settings(boolean enabled, URI webhook, String username, Map<String, Boolean> events) {
        private static Settings disabled() {
            return new Settings(false, null, "SourceAdmin", Map.of());
        }
    }

    public DiscordWebhookService(SourceAdmin plugin) {
        this.plugin = plugin;
    }

    /** Loads and validates webhook settings. Invalid URLs disable delivery rather than being attempted. */
    public void reload() {
        FileConfiguration cfg = plugin.configuration().get("discord.yml");
        boolean enabled = cfg.getBoolean("enabled", false);
        Optional<URI> webhook = validateWebhookUrl(cfg.getString("webhook-url", ""));
        if (enabled && webhook.isEmpty()) {
            settings = Settings.disabled();
            plugin.getLogger().warning("Discord notifications are enabled but the webhook URL is invalid; delivery is disabled.");
            return;
        }
        Map<String, Boolean> events = Map.of(
                "punishments", cfg.getBoolean("events.punishments", true),
                "reports", cfg.getBoolean("events.reports", true),
                "helpop", cfg.getBoolean("events.helpop", true),
                "suggestions", cfg.getBoolean("events.suggestions", false),
                "staff-chat", cfg.getBoolean("events.staff-chat", false)
        );
        String username = cfg.getString("username", "SourceAdmin");
        if (username == null || username.isBlank()) {
            username = "SourceAdmin";
        }
        settings = new Settings(enabled, webhook.orElse(null), sanitizeUsername(username), events);
    }

    /** Sends one configured event without blocking the calling server thread. */
    public void send(String event, String content) {
        Settings current = settings;
        if (event == null || !current.enabled() || current.webhook() == null
                || !Boolean.TRUE.equals(current.events().get(event))
                || content == null || content.isBlank()) {
            return;
        }

        if (inFlight.incrementAndGet() > MAX_IN_FLIGHT) {
            inFlight.decrementAndGet();
            plugin.getLogger().fine("Discord notification skipped because the webhook request limit is busy.");
            return;
        }

        try {
            HttpRequest request = HttpRequest.newBuilder(current.webhook())
                    .timeout(Duration.ofSeconds(8))
                    .header("Content-Type", "application/json; charset=utf-8")
                    .header("User-Agent", "SourceAdmin/" + plugin.getPluginMeta().getVersion())
                    .POST(HttpRequest.BodyPublishers.ofString(buildPayload(current.username(), content)))
                    .build();
            client.sendAsync(request, HttpResponse.BodyHandlers.discarding()).whenComplete((response, error) -> {
                inFlight.decrementAndGet();
                if (error != null) {
                    plugin.getLogger().fine("Discord webhook delivery failed for event '" + event
                            + "' (" + error.getClass().getSimpleName() + ").");
                } else if (response.statusCode() < 200 || response.statusCode() >= 300) {
                    plugin.getLogger().warning("Discord webhook returned HTTP " + response.statusCode()
                            + " for event '" + event + "'. The webhook URL was not logged.");
                }
            });
        } catch (RuntimeException ex) {
            inFlight.decrementAndGet();
            plugin.getLogger().fine("Could not schedule Discord webhook delivery for event '" + event
                    + "' (" + ex.getClass().getSimpleName() + ").");
        }
    }

    /** Stops new outbound requests during plugin shutdown. Already accepted requests are bounded by timeout. */
    public void disable() {
        settings = Settings.disabled();
    }

    static Optional<URI> validateWebhookUrl(String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        try {
            URI uri = URI.create(value.trim());
            String host = uri.getHost();
            String path = uri.getRawPath();
            if (!"https".equalsIgnoreCase(uri.getScheme())
                    || host == null || !ALLOWED_HOSTS.contains(host.toLowerCase(java.util.Locale.ROOT))
                    || (uri.getPort() != -1 && uri.getPort() != 443)
                    || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null
                    || path == null || !path.matches("/api/webhooks/[0-9]{1,30}/[A-Za-z0-9._-]{1,200}")) {
                return Optional.empty();
            }
            return Optional.of(uri);
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    static String buildPayload(String username, String content) {
        return "{\"username\":\"" + escapeJson(truncate(username, 80))
                + "\",\"content\":\"" + escapeJson(sanitizeContent(content))
                + "\",\"allowed_mentions\":{\"parse\":[]}}";
    }

    static String sanitizeContent(String content) {
        if (content == null) {
            return "";
        }
        StringBuilder safe = new StringBuilder(Math.min(content.length(), MAX_CONTENT_LENGTH));
        for (int i = 0; i < content.length() && safe.length() < MAX_CONTENT_LENGTH; i++) {
            char c = content.charAt(i);
            if (c == '\n' || c == '\t' || c >= 0x20 && c != 0x7f) {
                safe.append(c);
            }
        }
        String value = safe.toString().replace("@everyone", "@\u200beveryone").replace("@here", "@\u200bhere");
        return truncate(value, MAX_CONTENT_LENGTH);
    }

    static String escapeJson(String value) {
        StringBuilder escaped = new StringBuilder(value.length() + 16);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> escaped.append("\\\"");
                case '\\' -> escaped.append("\\\\");
                case '\b' -> escaped.append("\\b");
                case '\f' -> escaped.append("\\f");
                case '\n' -> escaped.append("\\n");
                case '\r' -> escaped.append("\\r");
                case '\t' -> escaped.append("\\t");
                default -> {
                    if (c < 0x20) {
                        escaped.append(String.format("\\u%04x", (int) c));
                    } else {
                        escaped.append(c);
                    }
                }
            }
        }
        return escaped.toString();
    }

    private static String sanitizeUsername(String value) {
        StringBuilder safe = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c >= 0x20 && c != 0x7f) {
                safe.append(c);
            }
        }
        String username = truncate(safe.toString().trim(), 80);
        return username.isBlank() ? "SourceAdmin" : username;
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return "";
        }
        return value.length() <= max ? value : value.substring(0, Math.max(0, max - 3)) + "...";
    }
}
