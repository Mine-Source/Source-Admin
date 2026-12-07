package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuClick;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.modules.player.PlayerToolsService;
import com.sourceadmin.utilities.Placeholders;
import com.sourceadmin.utilities.TextUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.List;

/** Click an effect to add it with the configured defaults, or to remove it if active. */
public final class EffectsMenu extends PaginatedMenu<PotionEffectType> {

    private final Player target;

    public EffectsMenu(SourceAdmin plugin, Player viewer, Menu parent, Player target) {
        super(plugin, viewer, "effects", parent);
        this.target = target;
    }

    @Override
    protected Component title() {
        return plugin.languages().component(viewer, "gui.effects.title", Placeholders.of("player", target.getName()));
    }

    @Override
    protected List<PotionEffectType> entries() {
        return plugin.service(PlayerToolsService.class).map(PlayerToolsService::effectTypes).orElse(List.of());
    }

    @Override
    protected ItemStack icon(PotionEffectType type) {
        PotionEffect active = target.getPotionEffect(type);
        String name = TextUtil.pretty(type.getKey().getKey());
        Placeholders ph = Placeholders.of("effect", name,
                "level", active == null ? "-" : String.valueOf(active.getAmplifier() + 1),
                "seconds", active == null ? "-" : String.valueOf(active.getDuration() / 20));
        ItemStack item = plugin.icons().simple(active == null ? Material.GLASS_BOTTLE : Material.POTION,
                plugin.languages().component(viewer, active == null ? "gui.effects.inactive-name" : "gui.effects.active-name", ph),
                plugin.languages().components(viewer, active == null ? "gui.effects.inactive-lore" : "gui.effects.active-lore", ph));
        return item;
    }

    @Override
    protected boolean clickable() {
        return true;
    }

    @Override
    protected String entryPermission() {
        return Permissions.PLAYER_EFFECTS;
    }

    @Override
    protected void onEntryClick(PotionEffectType type, MenuClick click) {
        if (!target.isOnline()) {
            viewer.closeInventory();
            return;
        }
        int amplifier = click.type().isRightClick() ? 1 : 0;
        plugin.service(PlayerToolsService.class).ifPresent(t -> t.toggleEffect(viewer, target, type, amplifier));
        render();
    }
}
