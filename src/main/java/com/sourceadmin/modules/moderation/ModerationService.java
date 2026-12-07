package com.sourceadmin.modules.moderation;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chat checks. Thresholds are configurable and conservative to avoid false positives. check() may be
 * called from the async chat thread; everything it touches is thread-safe.
 */
public final class ModerationService {

    public enum Kind { ADVERTISING, WORD, FLOOD, CAPS, REPEATED, SPAM }

    public record Result(Kind kind, boolean block, String replacement) {
    }

    public record Violation(long time, UUID uuid, String player, Kind kind, String message) {
    }

    private static final Pattern IPV4 = Pattern.compile("\\b(?:\\d{1,3}[.,]){3}\\d{1,3}\\b");

    private static final class PlayerState {
        private final Deque<Long> times = new ArrayDeque<>();
        private String lastMessage = "";
        private long lastTime;
    }

    private final SourceAdmin plugin;
    private final Map<UUID, PlayerState> states = new ConcurrentHashMap<>();
    private final Deque<Violation> recent = new ConcurrentLinkedDeque<>();
    private volatile List<Pattern> wordPatterns = List.of();
    private volatile Pattern domainPattern;

    public ModerationService(SourceAdmin plugin) {
        this.plugin = plugin;
        reload();
    }

    private FileConfiguration cfg() {
        return plugin.configuration().get("moderation.yml");
    }

    public void reload() {
        List<Pattern> patterns = new ArrayList<>();
        for (String word : cfg().getStringList("word-filter.words")) {
            if (!word.isBlank()) {
                patterns.add(Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(word.trim()) + "(?![\\p{L}\\p{N}])",
                        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE));
            }
        }
        this.wordPatterns = List.copyOf(patterns);
        StringBuilder tlds = new StringBuilder();
        for (String tld : cfg().getStringList("anti-advertising.tlds")) {
            if (tld.matches("[a-zA-Z0-9]{2,10}")) {
                if (tlds.length() > 0) {
                    tlds.append('|');
                }
                tlds.append(tld);
            }
        }
        this.domainPattern = tlds.length() == 0 ? null
                : Pattern.compile("\\b[a-z0-9-]{2,}(?:\\.[a-z0-9-]+)*\\.(?:" + tlds + ")\\b", Pattern.CASE_INSENSITIVE);
    }

    private static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    /** @return the first violation found, or empty if the message is fine */
    public Optional<Result> check(Player player, String message) {
        if (player.hasPermission(Permissions.MODERATION_BYPASS)) {
            return Optional.empty();
        }
        FileConfiguration cfg = cfg();
        long now = System.currentTimeMillis();

        if (cfg.getBoolean("anti-advertising.enabled", true) && advertising(message)) {
            return Optional.of(new Result(Kind.ADVERTISING, true, null));
        }
        if (cfg.getBoolean("word-filter.enabled", true)) {
            for (Pattern pattern : wordPatterns) {
                if (pattern.matcher(message).find()) {
                    return Optional.of(new Result(Kind.WORD, true, null));
                }
            }
        }
        if (cfg.getBoolean("anti-flood.enabled", true)) {
            int max = Math.max(3, cfg.getInt("anti-flood.max-repeated-chars", 6));
            if (Pattern.compile("(.)\\1{" + max + ",}", Pattern.DOTALL).matcher(message).find()) {
                return Optional.of(new Result(Kind.FLOOD, true, null));
            }
        }
        if (cfg.getBoolean("anti-caps.enabled", true)) {
            int letters = 0;
            int upper = 0;
            for (char c : message.toCharArray()) {
                if (Character.isLetter(c)) {
                    letters++;
                    if (Character.isUpperCase(c)) {
                        upper++;
                    }
                }
            }
            if (letters >= cfg.getInt("anti-caps.min-letters", 8)
                    && (double) upper / letters > cfg.getDouble("anti-caps.max-ratio", 0.7)) {
                boolean block = !"lowercase".equalsIgnoreCase(cfg.getString("anti-caps.action", "lowercase"));
                return Optional.of(new Result(Kind.CAPS, block, block ? null : message.toLowerCase(Locale.ROOT)));
            }
        }

        PlayerState state = states.computeIfAbsent(player.getUniqueId(), id -> new PlayerState());
        synchronized (state) {
            String normalized = normalize(message);
            if (cfg.getBoolean("repeated-messages.enabled", true) && !state.lastMessage.isEmpty()
                    && state.lastMessage.equals(normalized)
                    && now - state.lastTime < cfg.getLong("repeated-messages.window-seconds", 15L) * 1000L) {
                return Optional.of(new Result(Kind.REPEATED, true, null));
            }
            if (cfg.getBoolean("anti-spam.enabled", true)) {
                long window = cfg.getLong("anti-spam.window-seconds", 6L) * 1000L;
                while (!state.times.isEmpty() && now - state.times.peekFirst() > window) {
                    state.times.pollFirst();
                }
                boolean tooFast = !state.times.isEmpty() && now - state.times.peekLast() < cfg.getLong("anti-spam.min-interval-ms", 700L);
                boolean tooMany = state.times.size() >= cfg.getInt("anti-spam.max-messages", 5);
                if (tooFast || tooMany) {
                    return Optional.of(new Result(Kind.SPAM, true, null));
                }
                state.times.addLast(now);
            }
            state.lastMessage = normalized;
            state.lastTime = now;
        }
        return Optional.empty();
    }

    private boolean advertising(String message) {
        FileConfiguration cfg = cfg();
        String lower = message.toLowerCase(Locale.ROOT);
        for (String allowed : cfg.getStringList("anti-advertising.allowed-domains")) {
            if (!allowed.isBlank()) {
                lower = lower.replace(allowed.toLowerCase(Locale.ROOT), "");
            }
        }
        if (cfg.getBoolean("anti-advertising.block-ips", true)) {
            Matcher matcher = IPV4.matcher(lower);
            while (matcher.find()) {
                if (validIp(matcher.group().replace(',', '.'))) {
                    return true;
                }
            }
        }
        Pattern domains = domainPattern;
        return cfg.getBoolean("anti-advertising.block-domains", true) && domains != null && domains.matcher(lower).find();
    }

    private static boolean validIp(String text) {
        String[] parts = text.split("\\.");
        if (parts.length != 4) {
            return false;
        }
        for (String part : parts) {
            try {
                int value = Integer.parseInt(part);
                if (value < 0 || value > 255) {
                    return false;
                }
            } catch (NumberFormatException ex) {
                return false;
            }
        }
        return true;
    }

    /** Records the violation, alerts staff and audits it. Call on the main thread. */
    public void report(Player player, Result result, String message) {
        int max = Math.max(1, cfg().getInt("alerts.max-length", 80));
        String shown = message.length() > max ? message.substring(0, max) + "..." : message;
        recent.addFirst(new Violation(System.currentTimeMillis(), player.getUniqueId(), player.getName(), result.kind(), shown));
        int keep = Math.max(10, cfg().getInt("history-size", 100));
        while (recent.size() > keep) {
            recent.pollLast();
        }
        if (cfg().getBoolean("alerts.enabled", true)) {
            plugin.notifications().notifyStaff(Permissions.MODERATION_ALERTS, null, "moderation.alert",
                    Placeholders.of("player", player.getName(), "message", shown).withRaw("type",
                            plugin.languages().template(player, "moderation.kind." + result.kind().name().toLowerCase(Locale.ROOT))));
        }
        plugin.audit().ifPresent(a -> a.log(player, "moderation.violation", player.getUniqueId(),
                result.kind().name() + ": " + shown));
    }

    public List<Violation> recentViolations() {
        return new ArrayList<>(recent);
    }

    public Map<String, Boolean> filterStatus() {
        FileConfiguration cfg = cfg();
        Map<String, Boolean> status = new java.util.LinkedHashMap<>();
        for (String key : new String[]{"anti-advertising", "word-filter", "anti-flood", "anti-caps", "repeated-messages", "anti-spam"}) {
            status.put(key, cfg.getBoolean(key + ".enabled", true));
        }
        return status;
    }

    public void forget(UUID uuid) {
        states.remove(uuid);
    }
}
