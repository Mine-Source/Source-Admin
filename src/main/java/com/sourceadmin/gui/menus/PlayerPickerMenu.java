package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.gui.Heads;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuClick;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Paginated list of online players. The selected player is handed to the callback. */
public final class PlayerPickerMenu extends PaginatedMenu<Player> {

    private final String titleKey;
    private final Predicate<Player> filter;
    private final Consumer<Player> onPick;

    public PlayerPickerMenu(SourceAdmin plugin, Player viewer, Menu parent, String titleKey,
                            Predicate<Player> filter, Consumer<Player> onPick) {
        super(plugin, viewer, "player-picker", parent);
        this.titleKey = titleKey;
        this.filter = filter;
        this.onPick = onPick;
    }

    @Override
    protected Component title() {
        return plugin.languages().component(viewer, titleKey, Placeholders.EMPTY);
    }

    @Override
    protected List<Player> entries() {
        List<Player> players = new ArrayList<>();
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (filter.test(player) && plugin.staff().map(s -> s.canSee(viewer, player)).orElse(true)) {
                players.add(player);
            }
        }
        players.sort(Comparator.comparing(Player::getName, String.CASE_INSENSITIVE_ORDER));
        return players;
    }

    @Override
    protected ItemStack icon(Player player) {
        Placeholders placeholders = Placeholders.of("player", player.getName(),
                "world", player.getWorld().getName());
        return Heads.of(plugin, player, plugin.languages().component(viewer, "gui.picker.entry-name", placeholders),
                plugin.languages().components(viewer, "gui.picker.entry-lore", placeholders));
    }

    @Override
    protected boolean clickable() {
        return true;
    }

    @Override
    protected void onEntryClick(Player player, MenuClick click) {
        if (!player.isOnline()) {
            plugin.languages().send(viewer, "messages.player-offline");
            return;
        }
        onPick.accept(player);
    }
}
