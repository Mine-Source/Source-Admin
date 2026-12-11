package com.sourceadmin.modules.community;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.modules.community.ModerationCaseRepository.Case;
import com.sourceadmin.modules.community.ModerationCaseRepository.Status;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.UUID;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;

/** Permission-gated workflow for moderation cases; report and punishment providers remain authoritative. */
public final class ModerationCaseService {
    private final SourceAdmin plugin;
    private final ModerationCaseRepository repository;

    public ModerationCaseService(SourceAdmin plugin, ModerationCaseRepository repository) {
        this.plugin = plugin;
        this.repository = repository;
    }

    public ModerationCaseRepository repository() { return repository; }

    private boolean canView(CommandSender actor) {
        return plugin.permissions().require(actor, Permissions.MODERATION_CASES_VIEW);
    }

    private boolean canManage(CommandSender actor) {
        return canView(actor) && plugin.permissions().require(actor, Permissions.MODERATION_CASES_MANAGE);
    }

    private UUID uuid(CommandSender actor) {
        return actor instanceof Player player ? player.getUniqueId() : null;
    }

    private void complete(CommandSender actor, String action, UUID target, String detail,
                          java.util.concurrent.CompletableFuture<?> future, Runnable afterwards) {
        future.whenComplete((result, error) -> plugin.sync(() -> {
            if (error != null) {
                Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
                plugin.getLogger().warning("Moderation case operation failed (" + action + "): "
                        + cause.getClass().getSimpleName());
                plugin.languages().send(actor, "messages.internal-error");
            } else {
                boolean ok = !(result instanceof Boolean value) || value;
                if (ok) {
                    plugin.audit().ifPresent(audit -> audit.log(actor, "moderation.case." + action, target, detail));
                    plugin.languages().send(actor, "moderation.case.msg.done");
                } else {
                    plugin.languages().send(actor, "moderation.case.msg.failed");
                }
            }
            if (afterwards != null) afterwards.run();
        }));
    }

    public void createFromReport(CommandSender actor, long reportId, String title, Runnable afterwards) {
        if (!canManage(actor)) return;
        String clean = title == null ? "" : title.trim();
        if (reportId <= 0 || clean.isBlank() || clean.length() > 100) {
            plugin.languages().send(actor, "moderation.case.msg.invalid");
            return;
        }
        complete(actor, "create", null, "report #" + reportId + "; title=" + clean,
                repository.createFromReport(reportId, uuid(actor), actor.getName(), clean), afterwards);
    }

    public void linkReport(CommandSender actor, long caseId, long reportId, Runnable afterwards) {
        if (!canManage(actor)) return;
        if (caseId <= 0 || reportId <= 0) {
            plugin.languages().send(actor, "moderation.case.msg.invalid");
            return;
        }
        complete(actor, "link-report", null, "case #" + caseId + " linked report #" + reportId,
                repository.linkReport(caseId, reportId, uuid(actor), actor.getName()), afterwards);
    }

    public void assign(CommandSender actor, long caseId, Runnable afterwards) {
        if (!canManage(actor)) return;
        if (!(actor instanceof Player player)) {
            plugin.languages().send(actor, "messages.players-only");
            return;
        }
        complete(actor, "assign", null, "case #" + caseId + " assigned to " + actor.getName(),
                repository.assign(caseId, player.getUniqueId(), player.getName()), afterwards);
    }

    public void comment(CommandSender actor, long caseId, String text, Runnable afterwards) {
        if (!canManage(actor)) return;
        String clean = text == null ? "" : text.trim();
        if (clean.isBlank() || clean.length() > 2000) {
            plugin.languages().send(actor, "moderation.case.msg.invalid");
            return;
        }
        complete(actor, "comment", null, "case #" + caseId + " private investigation note",
                repository.addComment(caseId, uuid(actor), actor.getName(), clean), afterwards);
    }

    public void resolve(CommandSender actor, long caseId, Status status, String resolution, Runnable afterwards) {
        if (!canManage(actor)) return;
        if (status != Status.RESOLVED && status != Status.CLOSED && status != Status.OPEN) {
            plugin.languages().send(actor, "moderation.case.msg.invalid");
            return;
        }
        String clean = resolution == null ? "" : resolution.trim();
        if ((status == Status.RESOLVED || status == Status.CLOSED) && clean.isBlank()) {
            plugin.languages().send(actor, "moderation.case.msg.resolution-required");
            return;
        }
        complete(actor, "status", null, "case #" + caseId + " -> " + status,
                repository.setStatus(caseId, status, clean), afterwards);
    }

    public void openCase(CommandSender actor, long caseId, Consumer<Case> consumer) {
        if (!canView(actor)) return;
        repository.get(caseId).whenComplete((found, error) -> plugin.sync(() -> {
            if (error != null) {
                plugin.languages().send(actor, "messages.internal-error");
            } else if (found.isEmpty()) {
                plugin.languages().send(actor, "moderation.case.msg.not-found");
            } else {
                consumer.accept(found.get());
            }
        }));
    }
}
