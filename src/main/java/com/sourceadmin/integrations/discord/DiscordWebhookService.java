package com.sourceadmin.integrations.discord;

import com.sourceadmin.SourceAdmin;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.scheduler.BukkitScheduler;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Optional, outbound-only Discord webhook notifications. Network work is always asynchronous.
 * Webhook URLs are never included in logs, and Discord mentions are disabled in every payload.
 */
public final class DiscordWebhookService {

    private static final Set<String> ALLOWED_HOSTS = Set.of("discord.com");
    private static final int MAX_PENDING = 100;
    private static final long SEND_INTERVAL_TICKS = 10L;
    private static final int MAX_CONTENT_LENGTH = 1900;

    private final SourceAdmin plugin;
    private final BukkitScheduler scheduler;
    private final String pluginVersion;
    private volatile boolean active = true;
    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(4))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
    private final ConcurrentLinkedQueue<String> pending = new ConcurrentLinkedQueue<>();
    private final AtomicInteger pendingCount = new AtomicInteger();
    private final AtomicBoolean draining = new AtomicBoolean();
    private final AtomicBoolean queueFullLogged = new AtomicBoolean();
    private volatile Settings settings = Settings.disabled();

    private record Settings(boolean enabled, URI webhook, String username, Map<String, Boolean> events) {
        private static Settings disabled() {
            return new Settings(false, null, "SourceAdmin", Map.of());
        }
    }

    public DiscordWebhookService(SourceAdmin plugin) {
        this.plugin = plugin;
        this.scheduler = plugin.getServer().getScheduler();
        this.pluginVersion = plugin.getDescription().getVersion();
    }

    /** Loads and validates webhook settings. Invalid URLs disable delivery rather than being attempted. */
    public void reload() {
        FileConfiguration cfg = plugin.configuration().get("discord.yml");
        boolean enabled = cfg.getBoolean("enabled", false);
        Optional<URI> webhook = validateWebhookUrl(cfg.getString("webhook-url", ""));
        if (enabled && webhook.isEmpty()) {
            settings = Settings.disabled();
            clearPending();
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
        if (!enabled) {
            clearPending();
        }
    }

    /** Enqueues one configured event without blocking the calling server thread. */
    public void send(String event, String content) {
        Settings current = settings;
        if (event == null || !current.enabled() || current.webhook() == null
                || !Boolean.TRUE.equals(current.events().get(event))
                || content == null || content.isBlank()) {
            return;
        }

        String payload = buildPayload(current.username(), content);
        if (pendingCount.incrementAndGet() > MAX_PENDING) {
            pendingCount.decrementAndGet();
            if (queueFullLogged.compareAndSet(false, true)) {
                plugin.getLogger().warning("Discord notification queue is full; new events are being skipped until it drains.");
            }
            return;
        }
        pending.add(payload);
        scheduleDrain();
    }

    private void scheduleDrain() {
        if (!active) {
            clearPending();
            return;
        }
        if (!draining.compareAndSet(false, true)) {
            return;
        }
        try {
            scheduler.runTaskAsynchronously(plugin, this::sendNext);
        } catch (RuntimeException ex) {
            clearPending();
            draining.set(false);
            plugin.getLogger().fine("Could not schedule Discord notification delivery (" + ex.getClass().getSimpleName() + ").");
        }
    }

    private void sendNext() {
        if (!active || !settings.enabled()) {
            clearPending();
            draining.set(false);
            return;
        }

        String payload = pending.poll();
        if (payload == null) {
            draining.set(false);
            if (!pending.isEmpty()) {
                scheduleDrain();
            }
            return;
        }
        pendingCount.updateAndGet(value -> Math.max(0, value - 1));
        if (pendingCount.get() < MAX_PENDING / 2) {
            queueFullLogged.set(false);
        }

        Settings current = settings;
        if (current.webhook() == null) {
            clearPending();
            draining.set(false);
            return;
        }

        try {
            HttpRequest request = HttpRequest.newBuilder(current.webhook())
                    .timeout(Duration.ofSeconds(8))
                    .header("Content-Type", "application/json; charset=utf-8")
                    .header("User-Agent", "SourceAdmin/" + pluginVersion)
                    .POST(HttpRequest.BodyPublishers.ofString(payload))
                    .build();
            client.sendAsync(request, HttpResponse.BodyHandlers.discarding()).whenComplete((response, error) -> {
                if (error != null) {
                    plugin.getLogger().fine("Discord webhook delivery failed (" + error.getClass().getSimpleName() + ").");
                } else if (response.statusCode() < 200 || response.statusCode() >= 300) {
                    plugin.getLogger().warning("Discord webhook returned HTTP " + response.statusCode()
                            + ". The webhook URL was not logged.");
                }
                scheduleNextAfterDelay();
            });
        } catch (RuntimeException ex) {
            plugin.getLogger().fine("Could not send Discord webhook (" + ex.getClass().getSimpleName() + ").");
            scheduleNextAfterDelay();
        }
    }

    private void scheduleNextAfterDelay() {
        if (!active || !settings.enabled()) {
            clearPending();
            draining.set(false);
            return;
        }
        try {
            scheduler.runTaskLaterAsynchronously(plugin, this::sendNext, SEND_INTERVAL_TICKS);
        } catch (RuntimeException ex) {
            clearPending();
            draining.set(false);
            plugin.getLogger().fine("Could not schedule the next Discord notification (" + ex.getClass().getSimpleName() + ").");
        }
    }

    private void clearPending() {
        pending.clear();
        pendingCount.set(0);
        queueFullLogged.set(false);
    }

    /** Stops new outbound requests during plugin shutdown. Already accepted requests are bounded by timeout. */
    public void disable() {
        active = false;
        settings = Settings.disabled();
        clearPending();
        client.shutdownNow();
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
