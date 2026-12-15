package com.sourceadmin.gui.menus;
import com.sourceadmin.SourceAdmin;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuButton;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import java.util.List;
import java.util.function.Consumer;
public final class ConfirmationMenu extends Menu {
    private final String key;
    private final Placeholders placeholders;
    private final String permission;
    private final Consumer<Player> onConfirm;
    private boolean consumed;
    private boolean armed;
    public ConfirmationMenu(SourceAdmin plugin, Player viewer, Menu parent, String key,
                            Placeholders placeholders, String permission, Consumer<Player> onConfirm) {
        super(plugin, viewer, "confirmation", parent);
        this.key = key;
        this.placeholders = placeholders;
        this.permission = permission;
        this.onConfirm = onConfirm;
    }
    @Override protected Component title() {
        return plugin.languages().component(viewer, "gui.confirm." + key + ".title", placeholders);
    }
    private boolean requiresSecondConfirmation() {
        return switch (key) {
            case "kill", "clear", "restore", "entities", "restart", "shutdown",
                    "punish", "unban", "unmute", "maintenance", "maintenance-cancel", "punish-command-config",
                    "case-create", "case-resolve", "case-close", "case-attachment",
                    "perms-group-create", "perms-group-rename", "perms-group-delete",
                    "perms-group-weight", "perms-group-display", "perms-group-prefix",
                    "perms-group-suffix", "perms-group-meta", "perms-user-prefix", "perms-user-suffix", "perms-user-meta", "perms-context-add", "perms-temp-parent", "perms-track-create",
                    "perms-track-delete", "perms-track-group-add", "perms-track-group-remove", "module-toggle" -> true;
            default -> false;
        };
    }
    @Override protected void build() {
        if (requiresSecondConfirmation() && !armed) {
            Component armName = plugin.languages().component(viewer, "gui.confirm.arm-name");
            List<Component> armLore = plugin.languages().components(viewer, "gui.confirm.arm-lore", Placeholders.EMPTY);
            put(11, plugin.icons().build(viewer, "confirm-arm", armName, armLore),
                    new MenuButton(click -> {
                        if (permission != null && !plugin.permissions().require(viewer, permission)) return;
                        armed = true;
                        render();
                    }, permission, "navigate"));
        } else {
            item("confirm", "confirm-yes", Placeholders.EMPTY, 11, "success", click -> {
                if (consumed) return;
                consumed = true;
                viewer.closeInventory();
                if (permission != null && !plugin.permissions().require(viewer, permission)) return;
                onConfirm.accept(viewer);
            });
        }
        Component name = plugin.languages().component(viewer, "gui.confirm." + key + ".title", placeholders);
        List<Component> lore = plugin.languages().components(viewer, "gui.confirm." + key + ".description", placeholders);
        put(13, plugin.icons().build(viewer, "confirm-info", name, lore), null);
        item("cancel", "confirm-no", Placeholders.EMPTY, 15, "navigate", click -> goBack());
    }
}