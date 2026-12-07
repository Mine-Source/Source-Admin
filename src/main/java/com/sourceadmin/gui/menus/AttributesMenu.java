package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.modules.player.PlayerToolsService;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;

import java.util.Locale;
import java.util.function.Consumer;

/** Walk/fly speed, max health, jump strength and (optionally) attack damage. */
public final class AttributesMenu extends Menu {

    private final Player target;

    public AttributesMenu(SourceAdmin plugin, Player viewer, Menu parent, Player target) {
        super(plugin, viewer, "attributes", parent);
        this.target = target;
    }

    @Override
    protected int rows() {
        return 5;
    }

    @Override
    protected Component title() {
        return plugin.languages().component(viewer, "gui.attributes.title", Placeholders.of("player", target.getName()));
    }

    private void change(Consumer<PlayerToolsService> action) {
        if (!target.isOnline()) {
            viewer.closeInventory();
            return;
        }
        plugin.service(PlayerToolsService.class).ifPresent(action);
        render();
    }

    private void row(String id, String iconId, int baseSlot, String value, Consumer<PlayerToolsService> minus,
                     Consumer<PlayerToolsService> plus, Consumer<PlayerToolsService> reset, String permission) {
        Placeholders ph = Placeholders.of("value", value, "player", target.getName());
        item(id + "-minus", "attr-minus", ph, baseSlot, "navigate", permission, click -> change(minus));
        item(id, iconId, ph, baseSlot + 1, null, permission, click -> change(reset));
        item(id + "-plus", "attr-plus", ph, baseSlot + 2, "navigate", permission, click -> change(plus));
    }

    @Override
    protected void build() {
        PlayerToolsService tools = plugin.service(PlayerToolsService.class).orElse(null);
        if (tools == null) {
            back(40);
            return;
        }
        row("walk", "attr-walk", 9, String.valueOf(tools.walkLevel(target)),
                t -> t.adjustWalkSpeed(viewer, target, -1), t -> t.adjustWalkSpeed(viewer, target, 1),
                t -> t.resetSpeeds(viewer, target), Permissions.PLAYER_SPEED);
        row("fly", "attr-fly", 13, String.valueOf(tools.flyLevel(target)),
                t -> t.adjustFlySpeed(viewer, target, -1), t -> t.adjustFlySpeed(viewer, target, 1),
                t -> t.resetSpeeds(viewer, target), Permissions.PLAYER_SPEED);
        row("health", "attr-health", 18, String.format(Locale.ROOT, "%.0f", tools.attributeValue(target, Attribute.MAX_HEALTH)),
                t -> t.adjustMaxHealth(viewer, target, -1), t -> t.adjustMaxHealth(viewer, target, 1),
                t -> t.resetMaxHealth(viewer, target), Permissions.PLAYER_HEALTH);
        row("jump", "attr-jump", 22, String.format(Locale.ROOT, "%.2f", tools.attributeValue(target, Attribute.JUMP_STRENGTH)),
                t -> t.adjustJump(viewer, target, -1), t -> t.adjustJump(viewer, target, 1),
                t -> t.resetJump(viewer, target), Permissions.PLAYER_SPEED);
        if (tools.attackDamageEnabled()) {
            row("attack", "attr-attack", 27, String.format(Locale.ROOT, "%.1f", tools.attributeValue(target, Attribute.ATTACK_DAMAGE)),
                    t -> t.adjustAttackDamage(viewer, target, -1), t -> t.adjustAttackDamage(viewer, target, 1),
                    t -> t.resetAttackDamage(viewer, target), Permissions.PLAYER_ATTACK);
        }
        back(40);
    }
}
