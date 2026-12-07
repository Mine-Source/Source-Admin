package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.function.Consumer;

/**
 * Generic confirmation for delicate actions. Texts come from the language keys
 * gui.confirm.&lt;key&gt;.title and gui.confirm.&lt;key&gt;.description. The permission is
 * checked again when the player confirms, and the action can only run once.
 */
public final class ConfirmationMenu extends Menu {

    private final String key;
    private final Placeholders placeholders;
    private final String permission;
    private final Consumer<Player> onConfirm;
    private boolean consumed;

    public ConfirmationMenu(SourceAdmin plugin, Player viewer, Menu parent, String key,
                            Placeholders placeholders, String permission, Consumer<Player> onConfirm) {
        super(plugin, viewer, "confirmation", parent);
        this.key = key;
        this.placeholders = placeholders;
        this.permission = permission;
        this.onConfirm = onConfirm;
    }

    @Override
    protected Component title() {
        return plugin.languages().component(viewer, "gui.confirm." + key + ".title", placeholders);
    }

    @Override
    protected void build() {
        item("confirm", "confirm-yes", Placeholders.EMPTY, 11, "success", click -> {
            if (consumed) {
                return;
            }
            consumed = true;
            viewer.closeInventory();
            if (permission != null && !plugin.permissions().require(viewer, permission)) {
                return;
            }
            onConfirm.accept(viewer);
        });

        Component name = plugin.languages().component(viewer, "gui.confirm." + key + ".title", placeholders);
        List<Component> lore = plugin.languages().components(viewer, "gui.confirm." + key + ".description", placeholders);
        put(13, plugin.icons().build(viewer, "confirm-info", name, lore), null);

        item("cancel", "confirm-no", Placeholders.EMPTY, 15, "navigate", click -> goBack());
    }
}
