package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.core.PlayerLookupService.Target;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuClick;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.modules.player.NoteRepository.Note;
import com.sourceadmin.modules.player.NoteService;
import com.sourceadmin.utilities.DateUtil;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Internal notes: left click edits, right click deletes (with confirmation). */
public final class NotesMenu extends PaginatedMenu<Note> {

    private final Target target;
    private final List<Note> notes;

    private NotesMenu(SourceAdmin plugin, Player viewer, Menu parent, Target target, List<Note> notes) {
        super(plugin, viewer, "notes", parent);
        this.target = target;
        this.notes = notes;
    }

    public static void open(SourceAdmin plugin, Player viewer, Menu parent, Target target) {
        NoteService service = plugin.service(NoteService.class).orElse(null);
        if (service == null) {
            plugin.languages().send(viewer, "messages.module-disabled");
            return;
        }
        if (!plugin.permissions().require(viewer, Permissions.PLAYER_NOTES)) {
            return;
        }
        CompletableFuture<Menu> future = service.list(target.uuid())
                .<Menu>thenApply(list -> new NotesMenu(plugin, viewer, parent, target, list));
        plugin.menus().openAsync(viewer, future);
    }

    @Override
    protected Component title() {
        return plugin.languages().component(viewer, "gui.notes.title", Placeholders.of("player", target.name()));
    }

    @Override
    protected List<Note> entries() {
        return notes;
    }

    @Override
    protected ItemStack icon(Note note) {
        Placeholders ph = Placeholders.of("text", note.text(), "by", note.authorName(),
                "date", DateUtil.format(note.createdAt()), "id", String.valueOf(note.id()),
                "edited", note.editedAt() == null ? "-" : DateUtil.format(note.editedAt()) + " (" + note.editedBy() + ")");
        return plugin.icons().simple(Material.WRITABLE_BOOK,
                plugin.languages().component(viewer, "gui.notes.name", ph),
                plugin.languages().components(viewer, "gui.notes.lore", ph));
    }

    @Override
    protected boolean clickable() {
        return true;
    }

    @Override
    protected String entryPermission() {
        return Permissions.PLAYER_NOTES;
    }

    @Override
    protected void onEntryClick(Note note, MenuClick click) {
        if (click.type().isRightClick()) {
            plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "note-delete",
                    Placeholders.of("player", target.name()), Permissions.PLAYER_NOTES, p -> {
                        plugin.service(NoteService.class).ifPresent(s -> s.delete(p, target, note.id()));
                    }));
            return;
        }
        plugin.prompts().ask(viewer, "prompts.note-edit", Placeholders.of("text", note.text()), text ->
                plugin.service(NoteService.class).ifPresent(s ->
                        s.edit(viewer, target, note.id(), text, () -> open(plugin, viewer, parent, target))));
    }

    @Override
    protected void decorate() {
        putIcon(46, "notes-add", Placeholders.of("player", target.name()), Permissions.PLAYER_NOTES, "navigate",
                click -> plugin.prompts().ask(viewer, "prompts.note-add", Placeholders.EMPTY, text ->
                        plugin.service(NoteService.class).ifPresent(s ->
                                s.add(viewer, target, text, () -> open(plugin, viewer, parent, target)))));
    }
}
