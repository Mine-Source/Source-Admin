package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuClick;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.modules.player.PlayerToolsService;
import com.sourceadmin.modules.player.SnapshotRepository.Snapshot;
import com.sourceadmin.utilities.DateUtil;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Inventory snapshots of an online player; clicking one asks to restore it. */
public final class SnapshotsMenu extends PaginatedMenu<Snapshot> {

    private final Player target;
    private final List<Snapshot> snapshots;

    private SnapshotsMenu(SourceAdmin plugin, Player viewer, Menu parent, Player target, List<Snapshot> snapshots) {
        super(plugin, viewer, "snapshots", parent);
        this.target = target;
        this.snapshots = snapshots;
    }

    public static void open(SourceAdmin plugin, Player viewer, Menu parent, Player target) {
        PlayerToolsService tools = plugin.service(PlayerToolsService.class).orElse(null);
        if (tools == null) {
            return;
        }
        CompletableFuture<Menu> future = tools.snapshots().list(target.getUniqueId())
                .<Menu>thenApply(list -> new SnapshotsMenu(plugin, viewer, parent, target, list));
        plugin.menus().openAsync(viewer, future);
    }

    @Override
    protected Component title() {
        return plugin.languages().component(viewer, "gui.snapshots.title", Placeholders.of("player", target.getName()));
    }

    @Override
    protected List<Snapshot> entries() {
        return snapshots;
    }

    @Override
    protected ItemStack icon(Snapshot snapshot) {
        Placeholders ph = Placeholders.of("id", String.valueOf(snapshot.id()), "kind", snapshot.kind(),
                "date", DateUtil.format(snapshot.createdAt()), "by", snapshot.createdBy());
        return plugin.icons().simple(snapshot.restored() ? Material.GRAY_DYE : Material.CHEST,
                plugin.languages().component(viewer, snapshot.restored() ? "gui.snapshots.used-name" : "gui.snapshots.name", ph),
                plugin.languages().components(viewer, snapshot.restored() ? "gui.snapshots.used-lore" : "gui.snapshots.lore", ph));
    }

    @Override
    protected boolean clickable() {
        return true;
    }

    @Override
    protected String entryPermission() {
        return Permissions.PLAYER_SNAPSHOTS;
    }

    @Override
    protected void onEntryClick(Snapshot snapshot, MenuClick click) {
        if (target.hasMetadata("sourcegames:active-session")) {
            plugin.languages().send(viewer, "messages.player-in-game");
            return;
        }
        if (snapshot.restored()) {
            plugin.languages().send(viewer, "player.snapshots.already-restored");
            return;
        }
        Placeholders ph = Placeholders.of("id", String.valueOf(snapshot.id()), "player", target.getName(),
                "date", DateUtil.format(snapshot.createdAt()));
        plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, parent, "restore", ph,
                Permissions.PLAYER_SNAPSHOTS, p -> plugin.service(PlayerToolsService.class)
                .ifPresent(t -> t.snapshots().restore(p, snapshot.id(), target))));
    }
}
