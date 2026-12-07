package com.sourceadmin.modules.player;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.core.PlayerLookupService.Target;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Internal staff notes about players (author, date, edits). Never shown to the player. */
public final class NoteService {

    private static final int MAX_LENGTH = 300;

    private final SourceAdmin plugin;
    private final NoteRepository repository;

    public NoteService(SourceAdmin plugin, NoteRepository repository) {
        this.plugin = plugin;
        this.repository = repository;
    }

    private static String clean(String text) {
        String trimmed = text.trim();
        return trimmed.length() > MAX_LENGTH ? trimmed.substring(0, MAX_LENGTH) : trimmed;
    }

    public CompletableFuture<List<NoteRepository.Note>> list(UUID uuid) {
        return repository.list(uuid, 200);
    }

    public void add(CommandSender actor, Target target, String text, Runnable afterwards) {
        if (!plugin.permissions().require(actor, Permissions.PLAYER_NOTES)) {
            return;
        }
        String cleaned = clean(text);
        UUID author = actor instanceof Player p ? p.getUniqueId() : null;
        repository.add(target.uuid(), cleaned, author, actor.getName()).whenComplete((v, error) -> plugin.sync(() -> {
            if (error == null) {
                plugin.languages().send(actor, "player.notes.added", Placeholders.of("player", target.name()));
                plugin.audit().ifPresent(a -> a.log(actor, "player.note.add", target.uuid(), cleaned));
            } else {
                plugin.languages().send(actor, "messages.internal-error");
            }
            afterwards.run();
        }));
    }

    public void edit(CommandSender actor, Target target, long id, String text, Runnable afterwards) {
        if (!plugin.permissions().require(actor, Permissions.PLAYER_NOTES)) {
            return;
        }
        String cleaned = clean(text);
        repository.edit(id, cleaned, actor.getName()).whenComplete((changed, error) -> plugin.sync(() -> {
            if (error == null && changed) {
                plugin.languages().send(actor, "player.notes.edited");
                plugin.audit().ifPresent(a -> a.log(actor, "player.note.edit", target.uuid(), "#" + id + " " + cleaned));
            } else {
                plugin.languages().send(actor, "messages.internal-error");
            }
            afterwards.run();
        }));
    }

    public void delete(CommandSender actor, Target target, long id) {
        if (!plugin.permissions().require(actor, Permissions.PLAYER_NOTES)) {
            return;
        }
        repository.delete(id).whenComplete((changed, error) -> plugin.sync(() -> {
            if (error == null && changed) {
                plugin.languages().send(actor, "player.notes.deleted");
                plugin.audit().ifPresent(a -> a.log(actor, "player.note.delete", target.uuid(), "#" + id));
            } else {
                plugin.languages().send(actor, "messages.internal-error");
            }
        }));
    }
}
