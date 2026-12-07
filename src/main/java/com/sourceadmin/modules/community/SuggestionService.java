package com.sourceadmin.modules.community;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.modules.community.SuggestionRepository.Status;
import com.sourceadmin.modules.community.SuggestionRepository.Suggestion;
import com.sourceadmin.utilities.Placeholders;
import com.sourceadmin.utilities.RateLimiter;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class SuggestionService {

    private static final long LIMIT = -1L;
    private static final long DUPLICATE = -2L;

    private final SourceAdmin plugin;
    private final SuggestionRepository repository;
    private final RateLimiter<UUID> cooldown = new RateLimiter<>(120_000L);

    public SuggestionService(SourceAdmin plugin, SuggestionRepository repository) {
        this.plugin = plugin;
        this.repository = repository;
        reload();
    }

    public SuggestionRepository repository() {
        return repository;
    }

    private FileConfiguration cfg() {
        return plugin.configuration().get("suggestions.yml");
    }

    public void reload() {
        long seconds = Math.max(0L, Math.min(3600L, cfg().getLong("cooldown-seconds", 120L)));
        cooldown.setCooldownMillis(seconds * 1000L);
    }

    public void forget(UUID uuid) {
        // Retain active cooldowns across reconnects; only discard expired entries.
        cooldown.cleanup();
    }

    public boolean votingEnabled() {
        return cfg().getBoolean("voting.enabled", true);
    }

    public boolean publicListEnabled() {
        return cfg().getBoolean("public-list.enabled", true);
    }

    public List<Status> publicStatuses() {
        List<Status> result = new ArrayList<>();
        for (String name : cfg().getStringList("public-list.statuses")) {
            try {
                result.add(Status.valueOf(name.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ignored) {
                plugin.getLogger().warning("Unknown suggestion status in suggestions.yml: " + name);
            }
        }
        return result;
    }

    public int maxLength() {
        return Math.max(10, Math.min(2000, cfg().getInt("max-length", 300)));
    }

    public void submit(Player player, String category, String text) {
        if (!plugin.permissions().require(player, Permissions.SUGGEST)) {
            return;
        }
        String cleaned = CommunityText.limit(text, maxLength());
        int minLength = Math.max(1, Math.min(maxLength(), cfg().getInt("min-length", 10)));
        if (cleaned.length() < minLength) {
            plugin.languages().send(player, "suggest.msg.too-short", Placeholders.of("min", String.valueOf(minLength)));
            return;
        }
        cooldown.cleanup();
        if (!cooldown.tryAcquire(player.getUniqueId())) {
            plugin.languages().send(player, "suggest.msg.cooldown");
            return;
        }
        java.util.Set<String> categories = plugin.configuration().childKeys("suggestions.yml", "categories");
        String safeCategory = category == null ? "" : category.trim().toLowerCase(Locale.ROOT);
        if (!safeCategory.matches("[a-z0-9_-]{1,24}") || !categories.contains(safeCategory)) {
            safeCategory = categories.stream().findFirst().orElse("other");
        }
        String normalized = CommunityText.normalize(cleaned);
        int max = Math.max(1, Math.min(50, cfg().getInt("max-pending-per-player", 5)));
        CompletableFuture<Long> chain = repository.createIfAllowed(player.getUniqueId(), player.getName(),
                safeCategory, cleaned, normalized, max);
        chain.whenComplete((id, error) -> plugin.sync(() -> {
            if (error != null) {
                cooldown.remove(player.getUniqueId());
                if (player.isOnline()) plugin.languages().send(player, "messages.internal-error");
                return;
            }
            if (id == LIMIT || id == DUPLICATE) {
                cooldown.remove(player.getUniqueId());
                if (player.isOnline()) {
                    plugin.languages().send(player, id == LIMIT ? "suggest.msg.limit" : "suggest.msg.duplicate");
                    plugin.sounds().play(player, "error");
                }
                return;
            }
            if (player.isOnline()) {
                plugin.languages().send(player, "suggest.msg.sent", Placeholders.of("id", String.valueOf(id)));
                plugin.sounds().play(player, "success");
            }
            plugin.notifications().notifyStaff(Permissions.SUGGEST_MANAGE, player.getUniqueId(), "suggest.notify.new",
                    Placeholders.of("id", String.valueOf(id), "player", player.getName(), "text", cleaned));
            plugin.audit().ifPresent(a -> a.log(player, "suggestion.create", player.getUniqueId(), "#" + id));
            plugin.discord().send("suggestions", "New suggestion #" + id + " from **" + player.getName() + "**: " + cleaned);
        }));
    }

    public void vote(Player player, long id, Runnable afterwards) {
        if (!plugin.permissions().require(player, Permissions.SUGGEST)) {
            afterwards.run();
            return;
        }
        if (!votingEnabled()) {
            plugin.languages().send(player, "suggest.msg.voting-disabled");
            afterwards.run();
            return;
        }
        repository.vote(id, player.getUniqueId()).whenComplete((counted, error) -> plugin.sync(() -> {
            if (error != null) {
                plugin.languages().send(player, "messages.internal-error");
            } else if (!counted) {
                plugin.languages().send(player, "suggest.msg.already-voted");
                plugin.sounds().play(player, "error");
            } else {
                plugin.languages().send(player, "suggest.msg.voted", Placeholders.of("id", String.valueOf(id)));
                plugin.sounds().play(player, "success");
            }
            afterwards.run();
        }));
    }

    public void setStatus(CommandSender actor, long id, Status status, String response, Runnable afterwards) {
        if (!plugin.permissions().require(actor, Permissions.SUGGEST_MANAGE)) {
            afterwards.run();
            return;
        }
        String cleaned = response == null ? null : CommunityText.limit(response, 200);
        repository.setStatus(id, status, cleaned).thenCompose(changed -> repository.get(id)).whenComplete((found, error) -> plugin.sync(() -> {
            if (error != null || found.isEmpty()) {
                plugin.languages().send(actor, "messages.internal-error");
            } else {
                Suggestion s = found.get();
                plugin.languages().send(actor, "suggest.msg.status", Placeholders.of("id", String.valueOf(id), "status", status.name()));
                plugin.audit().ifPresent(a -> a.log(actor, "suggestion.status", s.authorUuid(), "#" + id + " " + status));
                plugin.discord().send("suggestions", "Suggestion #" + id + " marked **" + status.name()
                        + "** by **" + actor.getName() + "**" + (cleaned == null ? "" : ". Response: " + cleaned));
                Player author = plugin.getServer().getPlayer(s.authorUuid());
                if (author != null) {
                    notifyAuthor(author, s);
                    repository.claimUpdates(author.getUniqueId());
                }
            }
            afterwards.run();
        }));
    }

    private void notifyAuthor(Player author, Suggestion s) {
        plugin.languages().send(author, "suggest.notify.update", Placeholders.of("id", String.valueOf(s.id()),
                "status", plugin.languages().raw(plugin.languages().languageOf(author), "suggest.status." + s.status().name().toLowerCase(Locale.ROOT)),
                "response", s.response() == null ? "-" : s.response()));
    }

    public void comment(CommandSender actor, long id, String text, Runnable afterwards) {
        if (!plugin.permissions().require(actor, Permissions.SUGGEST_MANAGE)) {
            afterwards.run();
            return;
        }
        UUID author = actor instanceof Player p ? p.getUniqueId() : null;
        repository.addComment(id, author, actor.getName(), CommunityText.limit(text, 300)).whenComplete((v, error) -> plugin.sync(() -> {
            plugin.languages().send(actor, error == null ? "suggest.msg.commented" : "messages.internal-error");
            plugin.audit().ifPresent(a -> a.log(actor, "suggestion.comment", null, "#" + id));
            afterwards.run();
        }));
    }

    public void onJoin(Player player) {
        repository.claimUpdates(player.getUniqueId()).thenAccept(list -> plugin.sync(() -> {
            if (!player.isOnline()) {
                return;
            }
            for (Suggestion s : list) {
                notifyAuthor(player, s);
            }
        }));
        if (player.hasPermission(Permissions.SUGGEST_MANAGE)) {
            repository.countPendingTotal().thenAccept(count -> plugin.sync(() -> {
                if (count > 0 && player.isOnline()) {
                    plugin.languages().send(player, "suggest.msg.pending-count", Placeholders.of("count", String.valueOf(count)));
                }
            }));
        }
    }
}
