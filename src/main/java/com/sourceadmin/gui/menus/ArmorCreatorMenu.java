package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.modules.player.PlayerToolsService;
import com.sourceadmin.utilities.Placeholders;
import com.sourceadmin.utilities.TextUtil;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Gives a full armor set of the chosen material tier (protection level capped by tools.yml). */
public final class ArmorCreatorMenu extends Menu {

    private static final String[] TIERS = {"LEATHER", "CHAINMAIL", "IRON", "GOLDEN", "DIAMOND", "NETHERITE"};

    public ArmorCreatorMenu(SourceAdmin plugin, Player viewer, Menu parent) {
        super(plugin, viewer, "armor", parent);
    }

    @Override
    protected int rows() {
        return 3;
    }

    @Override
    protected void build() {
        for (int i = 0; i < TIERS.length; i++) {
            final String tier = TIERS[i];
            Material chest = Material.matchMaterial(tier + "_CHESTPLATE");
            Placeholders ph = Placeholders.of("tier", TextUtil.pretty(tier));
            put(10 + i, plugin.icons().simple(chest == null ? Material.IRON_CHESTPLATE : chest,
                    plugin.languages().component(viewer, "gui.armor.name", ph),
                    plugin.languages().components(viewer, "gui.armor.lore", ph)),
                    new com.sourceadmin.gui.MenuButton(click -> plugin.service(PlayerToolsService.class)
                            .ifPresent(t -> t.giveArmorSet(viewer, tier)), Permissions.TOOLS_ARMOR, "success"));
        }
        back(22);
    }
}
