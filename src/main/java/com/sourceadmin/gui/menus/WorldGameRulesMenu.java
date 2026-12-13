package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuClick;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.modules.world.WorldService;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.GameRule;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Complete game-rule editor scoped to the rules available in a single world. */
public final class WorldGameRulesMenu extends PaginatedMenu<GameRule<?>> {

    private final World world;

    public WorldGameRulesMenu(SourceAdmin plugin, Player viewer, Menu parent, World world) {
        super(plugin, viewer, "world-gamerules", parent);
        this.world = world;
    }

    @Override
    protected net.kyori.adventure.text.Component title() {
        return plugin.layout().title(viewer, menuId, Placeholders.of("world", world.getName()));
    }

    @Override
    protected List<GameRule<?>> entries() {
        // Use the rules actually available to this world. The global registry may contain
        // entries which the world's NMS GameRules instance cannot resolve; reading those
        // through World#getGameRuleValue throws "Tried to access invalid game rule" on Paper.
        List<GameRule<?>> available = new ArrayList<>();
        for (String name : world.getGameRules()) {
            GameRule<?> rule = GameRule.getByName(name);
            if (rule != null && !available.contains(rule)) {
                available.add(rule);
            }
        }
        available.sort(Comparator.comparing(rule -> rule.getKey().asString()));
        return List.copyOf(available);
    }

    @Override
    protected ItemStack icon(GameRule<?> rule) {
        Object current = world.getGameRuleValue(rule);
        Object defaultValue = world.getGameRuleDefault(rule);
        String key = rule.getKey().asString();
        String display = rule.getKey().getKey().replace('_', ' ');
        display = display.substring(0, 1).toUpperCase(Locale.ROOT) + display.substring(1);
        Placeholders placeholders = Placeholders.of(
                "rule", display,
                "key", key,
                "value", String.valueOf(current),
                "default", String.valueOf(defaultValue),
                "type", rule.getType().getSimpleName());
        return plugin.icons().build(viewer, "world-gamerule", placeholders);
    }

    @Override
    protected boolean clickable() {
        return true;
    }

    @Override
    protected String entryPermission() {
        return Permissions.WORLD_MANAGE;
    }

    @Override
    protected void onEntryClick(GameRule<?> rule, MenuClick click) {
        Object current = world.getGameRuleValue(rule);
        String key = rule.getKey().asString();
        String display = rule.getKey().getKey().replace('_', ' ');
        display = display.substring(0, 1).toUpperCase(Locale.ROOT) + display.substring(1);
        Placeholders placeholders = Placeholders.of(
                "world", world.getName(),
                "rule", display,
                "key", key,
                "value", String.valueOf(current),
                "type", rule.getType().getSimpleName());
        plugin.prompts().ask(viewer, "prompts.world-gamerule", placeholders,
                input -> plugin.service(WorldService.class)
                        .ifPresent(service -> service.setGameRule(viewer, world, rule, input)));
    }
}
