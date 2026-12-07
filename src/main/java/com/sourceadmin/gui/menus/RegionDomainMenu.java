package com.sourceadmin.gui.menus;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.gui.Heads;
import com.sourceadmin.gui.Menu;
import com.sourceadmin.gui.MenuClick;
import com.sourceadmin.gui.PaginatedMenu;
import com.sourceadmin.integrations.worldguard.RegionBridge.Member;
import com.sourceadmin.modules.regions.RegionService;
import com.sourceadmin.utilities.Placeholders;
import net.kyori.adventure.text.Component;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** Owners or members of a region. Click removes (with confirmation); the add button asks for a player name. */
public final class RegionDomainMenu extends PaginatedMenu<Member> {

    private final World world;
    private final String id;
    private final boolean owners;

    public RegionDomainMenu(SourceAdmin plugin, Player viewer, Menu parent, World world, String id, boolean owners) {
        super(plugin, viewer, "region-domain", parent);
        this.world = world;
        this.id = id;
        this.owners = owners;
    }

    @Override
    protected Component title() {
        return plugin.languages().component(viewer, owners ? "gui.region-domain.title-owners" : "gui.region-domain.title-members",
                Placeholders.of("region", id));
    }

    @Override
    protected List<Member> entries() {
        return plugin.service(RegionService.class).map(s -> s.bridge().domain(world, id, owners)).orElse(List.of());
    }

    @Override
    protected ItemStack icon(Member member) {
        Placeholders ph = Placeholders.of("player", member.name(), "region", id);
        return Heads.of(plugin, plugin.getServer().getOfflinePlayer(member.uuid()),
                plugin.languages().component(viewer, "gui.region-domain.name", ph),
                plugin.languages().components(viewer, "gui.region-domain.lore", ph));
    }

    @Override
    protected boolean clickable() {
        return true;
    }

    @Override
    protected String entryPermission() {
        return Permissions.REGIONS_MANAGE;
    }

    @Override
    protected void onEntryClick(Member member, MenuClick click) {
        plugin.service(RegionService.class).ifPresent(service ->
                plugin.menus().open(viewer, new ConfirmationMenu(plugin, viewer, this, "region-domain-remove",
                        Placeholders.of("player", member.name(), "region", id), Permissions.REGIONS_MANAGE,
                        p -> service.changeDomain(p, world, id, owners, member.uuid(), member.name(), false))));
    }

    @Override
    protected void decorate() {
        putIcon(46, "region-domain-add", Placeholders.EMPTY, Permissions.REGIONS_MANAGE, "navigate", click ->
                plugin.prompts().ask(viewer, "prompts.player-name", Placeholders.EMPTY, text ->
                        plugin.lookup().resolve(text).whenComplete((target, error) -> plugin.sync(() -> {
                            if (error != null || target.isEmpty()) {
                                plugin.languages().send(viewer, "punish.msg.unknown-player", Placeholders.of("player", text));
                                return;
                            }
                            plugin.service(RegionService.class).ifPresent(s -> s.changeDomain(viewer, world, id, owners,
                                    target.get().uuid(), target.get().name(), true));
                            plugin.menus().open(viewer, new RegionDomainMenu(plugin, viewer, parent, world, id, owners));
                        }))));
    }
}
