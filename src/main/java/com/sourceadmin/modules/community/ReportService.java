package com.sourceadmin.modules.community;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.modules.community.ReportRepository.Report;
import com.sourceadmin.modules.community.ReportRepository.Status;
import com.sourceadmin.utilities.Placeholders;
import com.sourceadmin.utilities.RateLimiter;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Report rules: cooldown, open-report limit, duplicates, no self reports. A report never sanctions
 * anyone: staff review it and punish explicitly through the punishment system.
 */
public final class ReportService {

    private static final long LIMIT = -1L;
    private static final long DUPLICATE = -2L;

    private final SourceAdmin plugin;
    private final ReportRepository repository;
    private final RateLimiter<UUID> cooldown = new RateLimiter<>(60_000L);

    public ReportService(SourceAdmin plugin, ReportRepository repository) {
        this.plugin = plugin;
        this.repository = repository;
        reload();
    }

    public ReportRepository repository() {
        return repository;
    }

    private FileConfiguration cfg() {
        return plugin.configuration().get("reports.yml");
    }

    public void reload() {
        long seconds = Math.max(0L, Math.min(3600L, cfg().getLong("cooldown-seconds", 60L)));
        cooldown.setCooldownMillis(seconds * 1000L);
    }

    public void forget(UUID uuid) {
        // Retain active cooldowns across reconnects; only discard expired entries.
        cooldown.cleanup();
    }

    /** Plain-text label for a reason id from reports.yml, or the id itself for free text. */
    public String reasonText(String idOrText) {
        if (plugin.configuration().childKeys("reports.yml", "reasons").contains(idOrText)) {
            return CommunityText.plain(plugin, cfg().getString("reasons." + idOrText, idOrText));
        }
        return CommunityText.limit(idOrText, 60);
    }

    public int maxDescription() {
        return Math.max(10, Math.min(2000, cfg().getInt("max-description-length", 200)));
    }

    public void submit(Player reporter, Player target, String reason, String description) {
        if (!plugin.permissions().require(reporter, Permissions.REPORT)) {
            return;
        }
        if (target.getUniqueId().equals(reporter.getUniqueId()) && !cfg().getBoolean("allow-self-report", false)) {
            plugin.languages().send(reporter, "report.msg.self");
            return;
        }
        if (!target.isOnline()) {
            plugin.languages().send(reporter, "report.msg.offline");
            return;
        }
        cooldown.cleanup();
        if (!cooldown.tryAcquire(reporter.getUniqueId())) {
            plugin.languages().send(reporter, "report.msg.cooldown");
            return;
        }
        Location where = target.getLocation();
        long now = System.currentTimeMillis();
        String text = description == null || description.isBlank() ? null
                : CommunityText.limit(description, maxDescription());
        Report draft = new Report(0L, reporter.getUniqueId(), reporter.getName(), target.getUniqueId(),
                target.getName(), reasonText(reason), text, Status.PENDING, null, null,
                where.getWorld().getName(), true, where.getX(), where.getY(), where.getZ(), now, now, null);
        int max = Math.max(1, Math.min(50, cfg().getInt("max-pending-per-player", 3)));
        boolean detect = cfg().getBoolean("detect-duplicates", true);
        CompletableFuture<Long> chain = repository.createIfEligible(draft, max, detect);
        chain.whenComplete((id, error) -> plugin.sync(() -> {
            if (error != null) {
                cooldown.remove(reporter.getUniqueId());
                if (reporter.isOnline()) plugin.languages().send(reporter, "messages.internal-error");
                return;
            }
            if (id == LIMIT || id == DUPLICATE) {
                cooldown.remove(reporter.getUniqueId());
                if (reporter.isOnline()) {
                    plugin.languages().send(reporter, id == LIMIT ? "report.msg.limit" : "report.msg.duplicate");
                    plugin.sounds().play(reporter, "error");
                }
                return;
            }
            if (reporter.isOnline()) {
                plugin.languages().send(reporter, "report.msg.sent", Placeholders.of("id", String.valueOf(id)));
                plugin.sounds().play(reporter, "success");
            }
            plugin.notifications().notifyStaff(Permissions.REPORT_MANAGE, reporter.getUniqueId(), "report.notify.new",
                    Placeholders.of("id", String.valueOf(id), "player", reporter.getName(),
                            "target", target.getName(), "reason", draft.reason()));
            plugin.audit().ifPresent(a -> a.log(reporter, "report.create", target.getUniqueId(), "#" + id + " " + draft.reason()));
            plugin.discord().send("reports", "New report #" + id + ": **" + reporter.getName() + "** reported **"
                    + target.getName() + "**. Reason: " + draft.reason());
        }));
    }

    // ------------------------------------------------------------------ management

    public void claim(CommandSender actor, long id, Runnable afterwards) {
        if (!plugin.permissions().require(actor, Permissions.REPORT_MANAGE)) {
            afterwards.run();
            return;
        }
        UUID uuid = actor instanceof Player p ? p.getUniqueId() : new UUID(0L, 0L);
        repository.claim(id, uuid, actor.getName()).whenComplete((changed, error) -> plugin.sync(() -> {
            if (error != null) {
                plugin.languages().send(actor, "messages.internal-error");
            } else if (!changed) {
                plugin.languages().send(actor, "report.msg.not-open");
            } else {
                plugin.languages().send(actor, "report.msg.claimed", Placeholders.of("id", String.valueOf(id)));
                plugin.audit().ifPresent(a -> a.log(actor, "report.claim", null, "#" + id));
            }
            afterwards.run();
        }));
    }

    public void setStatus(CommandSender actor, long id, Status status, String resolution, Runnable afterwards) {
        if (!plugin.permissions().require(actor, Permissions.REPORT_MANAGE)) {
            afterwards.run();
            return;
        }
        String note = resolution == null ? null : CommunityText.limit(resolution, 200);
        repository.setStatus(id, status, note).thenCompose(changed -> repository.get(id))
                .whenComplete((report, error) -> plugin.sync(() -> {
                    if (error != null || report.isEmpty()) {
                        plugin.languages().send(actor, "messages.internal-error");
                        afterwards.run();
                        return;
                    }
                    Report r = report.get();
                    plugin.languages().send(actor, "report.msg.status", Placeholders.of("id", String.valueOf(id),
                            "status", status.name()));
                    plugin.audit().ifPresent(a -> a.log(actor, "report.status", r.targetUuid(), "#" + id + " " + status.name()));
                    plugin.discord().send("reports", "Report #" + id + " marked **" + status.name()
                            + "** by **" + actor.getName() + "**. Target: " + r.targetName()
                            + (note == null ? "" : ". Resolution: " + note));
                    if (status == Status.RESOLVED || status == Status.REJECTED || status == Status.DUPLICATE) {
                        notifyReporter(r);
                    }
                    afterwards.run();
                }));
    }

    private void notifyReporter(Report r) {
        Player reporter = plugin.getServer().getPlayer(r.reporterUuid());
        if (reporter != null) {
            deliverResult(reporter, r);
            repository.markNotified(r.id());
        }
    }

    private void deliverResult(Player reporter, Report r) {
        plugin.languages().send(reporter, "report.msg.result", Placeholders.of("id", String.valueOf(r.id()),
                "status", plugin.languages().raw(plugin.languages().languageOf(reporter),
                        "report.status." + r.status().name().toLowerCase(Locale.ROOT)),
                "resolution", r.resolution() == null ? "-" : r.resolution()));
        plugin.sounds().play(reporter, "success");
    }

    public void comment(CommandSender actor, long id, String text, Runnable afterwards) {
        if (!plugin.permissions().require(actor, Permissions.REPORT_MANAGE)) {
            afterwards.run();
            return;
        }
        UUID author = actor instanceof Player p ? p.getUniqueId() : null;
        repository.addComment(id, author, actor.getName(), CommunityText.limit(text, 300))
                .whenComplete((v, error) -> plugin.sync(() -> {
                    plugin.languages().send(actor, error == null ? "report.msg.commented" : "messages.internal-error");
                    plugin.audit().ifPresent(a -> a.log(actor, "report.comment", null, "#" + id));
                    afterwards.run();
                }));
    }

    /** On join: tell reporters the outcome of their reports and tell staff how many are waiting. */
    public void onJoin(Player player) {
        repository.unnotified(player.getUniqueId()).thenAccept(list -> plugin.sync(() -> {
            if (!player.isOnline()) {
                return;
            }
            for (Report r : list) {
                deliverResult(player, r);
                repository.markNotified(r.id());
            }
        }));
        if (player.hasPermission(Permissions.REPORT_MANAGE)) {
            repository.countByStatus(Status.PENDING).thenAccept(count -> plugin.sync(() -> {
                if (count > 0 && player.isOnline()) {
                    plugin.languages().send(player, "report.msg.pending-count", Placeholders.of("count", String.valueOf(count)));
                }
            }));
        }
    }
}
