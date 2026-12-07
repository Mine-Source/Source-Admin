package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.modules.player.PlayerToolsService;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

public final class XpMenu extends Menu {

    private final Player target;

    public XpMenu(SourceAdmin plugin, Player viewer, Menu parent, Player target) {
        super(plugin, viewer, "xp", parent);
        this.target = target;
    }

    @Override
    protected int rows() {
        return 4;
    }

    @Override
    protected Component title() {
        return plugin.languages().component(viewer, "gui.xp.title", Placeholders.of("player", target.getName()));
    }

    private void change(java.util.function.Consumer<PlayerToolsService> action) {
        if (!target.isOnline()) {
            viewer.closeInventory();
            return;
        }
        plugin.service(PlayerToolsService.class).ifPresent(action);
        render();
    }

    @Override
    protected void build() {
        Placeholders info = Placeholders.of("player", target.getName(), "level", String.valueOf(target.getLevel()),
                "points", String.valueOf(Math.round(target.getExp() * target.getExpToLevel())));
        put(4, plugin.icons().build(viewer, "xp-info", info), null);
        int[] levels = {1, 5, 10};
        int[] slots = {10, 11, 12};
        for (int i = 0; i < levels.length; i++) {
            final int amount = levels[i];
            item("add-" + amount, "xp-add", Placeholders.of("amount", String.valueOf(amount)), slots[i], "navigate",
                    Permissions.PLAYER_XP, click -> change(t -> t.addLevels(viewer, target, amount)));
            item("remove-" + amount, "xp-remove", Placeholders.of("amount", String.valueOf(amount)), slots[i] + 9,
                    "navigate", Permissions.PLAYER_XP, click -> change(t -> t.addLevels(viewer, target, -amount)));
        }
        item("points", "xp-points", Placeholders.of("amount", "100"), 14, "navigate", Permissions.PLAYER_XP,
                click -> change(t -> t.addPoints(viewer, target, 100)));
        item("reset", "xp-reset", Placeholders.EMPTY, 16, "navigate", Permissions.PLAYER_XP,
                click -> change(t -> t.resetXp(viewer, target)));
        back(31);
    }
}
