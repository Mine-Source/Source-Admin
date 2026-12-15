package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.PlayerLookupService;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Heads;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuAction;
import com.sourceadmin.modules.player.PlayerToolsService;
import com.sourceadmin.modules.staff.StaffService;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.Material;
import com.sourceadmin.gui.MenuButton;

import java.util.function.Consumer;

/** Management menu for an online player. Every action re-validates permission in the service. */
public final class PlayerMenu extends Menu {

    private final Player target;

    public PlayerMenu(SourceAdmin plugin, Player viewer, Menu parent, Player target) {
        super(plugin, viewer, "player", parent);
        this.target = target;
    }

    @Override
    protected int rows() {
        return 6;
    }

    @Override
    protected Component title() {
        return plugin.languages().component(viewer, "gui.player.title", Placeholders.of("player", target.getName()));
    }

    private MenuAction act(Consumer<PlayerToolsService> action) {
        return click -> {
            if (!target.isOnline()) {
                plugin.languages().send(viewer, "messages.player-offline");
                viewer.closeInventory();
                return;
            }
            plugin.service(PlayerToolsService.class).ifPresent(action);
            render();
        };
    }

    private String state(boolean on) {
        return plugin.languages().template(viewer, on ? "gui.state.on" : "gui.state.off");
    }

    @Override
    protected void build() {
        PlayerToolsService tools = plugin.service(PlayerToolsService.class).orElse(null);
        if (tools == null || !target.isOnline()) {
            back(49);
            return;
        }
        Placeholders who = Placeholders.of("player", target.getName());

        ItemStack info = plugin.icons().build(viewer, "player-info", Placeholders.of(
                "player", target.getName(), "uuid", target.getUniqueId().toString(),
                "world", target.getWorld().getName(),
                "x", String.valueOf(target.getLocation().getBlockX()),
                "y", String.valueOf(target.getLocation().getBlockY()),
                "z", String.valueOf(target.getLocation().getBlockZ()),
                "health", String.format("%.1f", target.getHealth()),
                "food", String.valueOf(target.getFoodLevel()),
                "level", String.valueOf(target.getLevel()),
                "mode", target.getGameMode().name()));
        put(4, Heads.withOwner(info, target), null);

        item("heal", "player-heal", who, 10, "navigate", Permissions.PLAYER_HEAL,
                act(t -> t.heal(viewer, target)));
        item("feed", "player-feed", who, 11, "navigate", Permissions.PLAYER_FEED,
                act(t -> t.feed(viewer, target)));
        item("kill", "player-kill", who, 12, "navigate", Permissions.PLAYER_KILL,
                click -> plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "kill", who,
                        Permissions.PLAYER_KILL, p -> plugin.service(PlayerToolsService.class)
                        .ifPresent(t -> t.kill(p, target)))));
        item("clear", "player-clear", who, 13, "navigate", Permissions.PLAYER_CLEAR,
                click -> plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "clear", who,
                        Permissions.PLAYER_CLEAR, p -> plugin.service(PlayerToolsService.class)
                        .ifPresent(t -> t.clearInventory(p, target)))));
        item("gamemode", "player-gamemode", who.with("mode", target.getGameMode().name()), 14, "navigate",
                Permissions.PLAYER_GAMEMODE, act(t -> t.cycleGameMode(viewer, target)));
        item("fly", "player-fly", who.withRaw("state", state(target.getAllowFlight())), 15, "toggle",
                Permissions.PLAYER_FLY, act(t -> t.toggleFly(viewer, target)));
        item("god", "player-god", who.withRaw("state", state(tools.isGod(target.getUniqueId()))), 16, "toggle",
                Permissions.PLAYER_GOD, act(t -> t.toggleGod(viewer, target)));

        item("teleport", "player-teleport", who, 19, "navigate", Permissions.PLAYER_TELEPORT,
                act(t -> t.teleportTo(viewer, target)));
        item("bring", "player-bring", who, 20, "navigate", Permissions.PLAYER_BRING,
                act(t -> t.bring(viewer, target)));
        item("invsee", "player-invsee", who, 21, "navigate", Permissions.PLAYER_INVENTORY,
                act(t -> t.invsee(viewer, target)));
        item("endersee", "player-endersee", who, 22, "navigate", Permissions.PLAYER_ENDERCHEST,
                act(t -> t.endersee(viewer, target)));
        item("skull", "player-skull", who, 23, "navigate", Permissions.PLAYER_SKULL,
                act(t -> t.giveSkull(viewer, target)));
        item("xp", "player-xp", who, 24, "navigate", Permissions.PLAYER_XP,
                click -> plugin.menus().open(viewer, new XpMenu(plugin, viewer, this, target)));
        item("effects", "player-effects", who, 25, "navigate", Permissions.PLAYER_EFFECTS,
                click -> plugin.menus().open(viewer, new EffectsMenu(plugin, viewer, this, target)));

        item("attributes", "player-attributes", who, 28, "navigate", Permissions.PLAYER_SPEED,
                click -> plugin.menus().open(viewer, new AttributesMenu(plugin, viewer, this, target)));
        item("snapshots", "player-snapshots", who, 29, "navigate", Permissions.PLAYER_SNAPSHOTS,
                click -> SnapshotsMenu.open(plugin, viewer, this, target));

        PlayerLookupService.Target lookup = new PlayerLookupService.Target(target.getUniqueId(), target.getName(), true);
        if (module("punishments")) {
            item("punish", "player-punish", who, 30, "navigate", Permissions.PUNISH_WARN,
                    click -> plugin.menus().open(viewer, new PunishMenu(plugin, viewer, this, lookup)));
            item("history", "player-history", who, 31, "navigate", Permissions.PUNISH_HISTORY,
                    click -> PunishmentHistoryMenu.open(plugin, viewer, this, lookup));
        }
        if (module("player-tools")) {
            item("notes", "player-notes", who, 32, "navigate", Permissions.PLAYER_NOTES,
                    click -> NotesMenu.open(plugin, viewer, this, lookup));
        }
        if (module("staff")) {
            StaffService staff = plugin.service(StaffService.class).orElse(null);
            if (staff != null) {
                item("freeze", "player-freeze", who.withRaw("state", state(staff.isFrozen(target.getUniqueId()))),
                        33, "toggle", Permissions.STAFF_FREEZE, click -> {
                            staff.toggleFreeze(viewer, target);
                            render();
                        });
                item("vanish", "player-vanish", who.withRaw("state", state(staff.isVanished(target.getUniqueId()))),
                        34, "toggle", Permissions.STAFF_VANISH, click -> {
                            staff.toggleVanish(viewer, target);
                            render();
                        });
            }
        }
        if (module("reports") && plugin.permissions().has(viewer, Permissions.REPORT_MANAGE)) {
            ItemStack reports = plugin.icons().simple(Material.WRITABLE_BOOK,
                    plugin.languages().component(viewer, "profile.gui.reports"),
                    plugin.languages().components(viewer, "profile.gui.reports-lore", Placeholders.EMPTY));
            put(36, reports, new MenuButton(click ->
                    ReportCenterMenu.open(plugin, viewer, this, null, false, target.getName()),
                    Permissions.REPORT_MANAGE, "navigate"));
        }
        if (module("coreprotect") && plugin.permissions().has(viewer, Permissions.COREPROTECT_LOOKUP)) {
            ItemStack history = plugin.icons().simple(Material.OBSERVER,
                    plugin.languages().component(viewer, "coreprotect.gui.button"),
                    plugin.languages().components(viewer, "coreprotect.gui.button-lore", Placeholders.EMPTY));
            put(35, history, new MenuButton(click ->
                    CoreProtectHistoryMenu.open(plugin, viewer, this, lookup),
                    Permissions.COREPROTECT_LOOKUP, "navigate"));
        }
        back(49);
    }
}
