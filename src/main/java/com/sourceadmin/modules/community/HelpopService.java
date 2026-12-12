package com.sourceadmin.modules.community;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.modules.community.HelpopRepository.Priority;
import com.sourceadmin.modules.community.HelpopRepository.Status;
import com.sourceadmin.modules.community.HelpopRepository.Ticket;
import com.sourceadmin.utilities.Placeholders;
import com.sourceadmin.utilities.RateLimiter;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** HelpOP: a player opens a request, staff claim it and talk to the player until it is resolved. */
public final class HelpopService {

    private final SourceAdmin plugin;
    private final HelpopRepository repository;
    private final RateLimiter<UUID> cooldown = new RateLimiter<>(30_000L);
    private final RateLimiter<UUID> replyLimiter = new RateLimiter<>(1_000L);

    public HelpopService(SourceAdmin plugin, HelpopRepository repository) {
        this.plugin = plugin;
        this.repository = repository;
        reload();
    }

    public HelpopRepository repository() {
        return repository;
    }

    private FileConfiguration cfg() {
        return plugin.configuration().get("helpop.yml");
    }

    public void reload() {
        long seconds = Math.max(0L, Math.min(3600L, cfg().getLong("cooldown-seconds", 30L)));
        cooldown.setCooldownMillis(seconds * 1000L);
    }

    public void forget(UUID uuid) {
        // Do not reset cooldowns on disconnect: reconnecting must not bypass HelpOP throttling.
        cooldown.cleanup();
        replyLimiter.cleanup();
    }

    public int maxLength() {
        return Math.max(10, Math.min(2000, cfg().getInt("max-message-length", 300)));
    }

    public String defaultCategory() {
        return plugin.configuration().childKeys("helpop.yml", "categories").stream().findFirst().orElse("general");
    }

    public void create(Player player, String category, Priority priority, String message) {
        if (!plugin.permissions().require(player, Permissions.HELPOP)) {
            return;
        }
        if (message == null || message.isBlank()) {
            plugin.languages().send(player, "helpop.msg.empty");
            return;
        }
        cooldown.cleanup();
        if (!cooldown.tryAcquire(player.getUniqueId())) {
            plugin.languages().send(player, "helpop.msg.cooldown");
            return;
        }
        String text = CommunityText.limit(message, maxLength());
        String safeCategory = category == null ? "" : category.trim().toLowerCase(java.util.Locale.ROOT);
        if (!safeCategory.matches("[a-z0-9_-]{1,24}")
                || !plugin.configuration().childKeys("helpop.yml", "categories").contains(safeCategory)) {
            safeCategory = defaultCategory();
        }
        Priority safePriority = priority == null ? Priority.NORMAL : priority;
        int max = Math.max(1, Math.min(20, cfg().getInt("max-open-per-player", 3)));
        CompletableFuture<java.util.Optional<Long>> chain = repository.createIfBelowLimit(
                player.getUniqueId(), player.getName(), safeCategory, safePriority, text, max);
        chain.whenComplete((id, error) -> plugin.sync(() -> {
            if (error != null) {
                cooldown.remove(player.getUniqueId());
                if (player.isOnline()) plugin.languages().send(player, "messages.internal-error");
                return;
            }
            if (id == null || id.isEmpty()) {
                cooldown.remove(player.getUniqueId());
                if (player.isOnline()) {
                    plugin.languages().send(player, "helpop.msg.limit");
                    plugin.sounds().play(player, "error");
                }
                return;
            }
            long ticketId = id.get();
            if (player.isOnline()) {
                plugin.languages().send(player, "helpop.msg.sent", Placeholders.of("id", String.valueOf(ticketId)));
                plugin.sounds().play(player, "success");
            }
            plugin.notifications().notifyStaff(Permissions.HELPOP_MANAGE, player.getUniqueId(), "helpop.notify.new",
                    Placeholders.of("id", String.valueOf(ticketId), "player", player.getName(), "message", text,
                            "priority", safePriority.name()));
            plugin.audit().ifPresent(a -> a.log(player, "helpop.create", player.getUniqueId(), "#" + ticketId + " " + safePriority));
            plugin.discord().send("helpop", "New HelpOP #" + ticketId + " from **" + player.getName()
                    + "** (" + safePriority.name() + "): " + text);
        }));
    }

    /** A reply from the owner (player) or from staff with the manage permission. */
    public void reply(CommandSender sender, long ticketId, String message, Runnable afterwards) {
        String text = CommunityText.limit(message, maxLength());
        if (text.isEmpty()) {
            plugin.languages().send(sender, "helpop.msg.empty");
            afterwards.run();
            return;
        }
        repository.get(ticketId).whenComplete((found, error) -> plugin.sync(() -> {
            if (error != null || found.isEmpty()) {
                plugin.languages().send(sender, "helpop.msg.not-found");
                afterwards.run();
                return;
            }
            Ticket ticket = found.get();
            boolean staff = sender.hasPermission(Permissions.HELPOP_MANAGE);
            boolean owner = sender instanceof Player p && p.getUniqueId().equals(ticket.playerUuid());
            if (!staff && !owner) {
                plugin.languages().send(sender, "messages.no-permission");
                afterwards.run();
                return;
            }
            if (!ticket.open() && !staff) {
                plugin.languages().send(sender, "helpop.msg.closed");
                afterwards.run();
                return;
            }
            if (sender instanceof Player p) {
                replyLimiter.cleanup();
                if (!replyLimiter.tryAcquire(p.getUniqueId())) {
                    plugin.languages().send(sender, "helpop.msg.cooldown");
                    afterwards.run();
                    return;
                }
            }
            boolean asStaff = staff && !owner;
            UUID author = sender instanceof Player p ? p.getUniqueId() : null;
            repository.addMessage(ticketId, author, sender.getName(), asStaff, text).whenComplete((v, err) -> plugin.sync(() -> {
                if (err != null) {
                    if (sender instanceof Player p) replyLimiter.remove(p.getUniqueId());
                    plugin.languages().send(sender, "messages.internal-error");
                    afterwards.run();
                    return;
                }
                Placeholders ph = Placeholders.of("id", String.valueOf(ticketId), "player", sender.getName(), "message", text);
                if (asStaff) {
                    Player target = plugin.getServer().getPlayer(ticket.playerUuid());
                    if (target != null) {
                        plugin.languages().send(target, "helpop.notify.reply", ph);
                        plugin.sounds().play(target, "success");
                        repository.markSeen(ticketId);
                    }
                    if (ticket.status() == Status.PENDING) {
                        repository.setStatus(ticketId, Status.IN_PROGRESS);
                    }
                } else {
                    Player assigned = ticket.assignedUuid() == null ? null : plugin.getServer().getPlayer(ticket.assignedUuid());
                    if (assigned != null) {
                        plugin.languages().send(assigned, "helpop.notify.player-reply", ph);
                    } else {
                        plugin.notifications().notifyStaff(Permissions.HELPOP_MANAGE, author, "helpop.notify.player-reply", ph);
                    }
                }
                plugin.languages().send(sender, "helpop.msg.replied", ph);
                plugin.audit().ifPresent(a -> a.log(sender, "helpop.reply", ticket.playerUuid(), "#" + ticketId));
                plugin.discord().send("helpop", "HelpOP #" + ticketId + " reply by **" + sender.getName() + "**: " + text);
                afterwards.run();
            }));
        }));
    }

    public void claim(CommandSender actor, long id, Runnable afterwards) {
        if (!plugin.permissions().require(actor, Permissions.HELPOP_MANAGE)) {
            afterwards.run();
            return;
        }
        UUID uuid = actor instanceof Player p ? p.getUniqueId() : new UUID(0L, 0L);
        repository.claim(id, uuid, actor.getName()).whenComplete((changed, error) -> plugin.sync(() -> {
            if (error != null) {
                plugin.languages().send(actor, "messages.internal-error");
            } else if (!changed) {
                plugin.languages().send(actor, "helpop.msg.not-open");
            } else {
                plugin.languages().send(actor, "helpop.msg.claimed", Placeholders.of("id", String.valueOf(id)));
                plugin.audit().ifPresent(a -> a.log(actor, "helpop.claim", null, "#" + id));
            }
            afterwards.run();
        }));
    }

    public void setStatus(CommandSender actor, long id, Status status, Runnable afterwards) {
        if (!plugin.permissions().require(actor, Permissions.HELPOP_MANAGE)) {
            afterwards.run();
            return;
        }
        repository.setStatus(id, status).thenCompose(changed -> repository.get(id)).whenComplete((ticket, error) -> plugin.sync(() -> {
            if (error != null || ticket.isEmpty()) {
                plugin.languages().send(actor, "messages.internal-error");
            } else {
                plugin.languages().send(actor, "helpop.msg.status", Placeholders.of("id", String.valueOf(id), "status", status.name()));
                plugin.audit().ifPresent(a -> a.log(actor, "helpop.status", ticket.get().playerUuid(), "#" + id + " " + status));
                plugin.discord().send("helpop", "HelpOP #" + id + " marked **" + status.name()
                        + "** by **" + actor.getName() + "**.");
                Player owner = plugin.getServer().getPlayer(ticket.get().playerUuid());
                if (owner != null && (status == Status.RESOLVED || status == Status.CLOSED)) {
                    plugin.languages().send(owner, "helpop.notify.status", Placeholders.of("id", String.valueOf(id), "status", status.name()));
                }
            }
            afterwards.run();
        }));
    }

    /** Owner cancels a request that has not been claimed yet. */
    public void cancel(Player player, long id, Runnable afterwards) {
        repository.cancel(id, player.getUniqueId()).whenComplete((changed, error) -> plugin.sync(() -> {
            if (error != null) {
                plugin.languages().send(player, "messages.internal-error");
            } else if (!changed) {
                plugin.languages().send(player, "helpop.msg.cannot-cancel");
            } else {
                plugin.languages().send(player, "helpop.msg.cancelled", Placeholders.of("id", String.valueOf(id)));
                plugin.audit().ifPresent(a -> a.log(player, "helpop.cancel", player.getUniqueId(), "#" + id));
            }
            afterwards.run();
        }));
    }

    public void onJoin(Player player) {
        repository.claimUnseenReplies(player.getUniqueId()).thenAccept(count -> plugin.sync(() -> {
            if (count > 0 && player.isOnline()) {
                plugin.languages().send(player, "helpop.msg.unseen", Placeholders.of("count", String.valueOf(count)));
                plugin.sounds().play(player, "success");
            }
        }));
        if (player.hasPermission(Permissions.HELPOP_MANAGE)) {
            repository.countPending().thenAccept(count -> plugin.sync(() -> {
                if (count > 0 && player.isOnline()) {
                    plugin.languages().send(player, "helpop.msg.pending-count", Placeholders.of("count", String.valueOf(count)));
                }
            }));
        }
    }
}
