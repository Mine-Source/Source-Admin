package com.sourceadmin.integrations.worldguard;

import com.sk89q.worldedit.LocalSession;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.bukkit.WorldEditPlugin;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.domains.DefaultDomain;
import com.sk89q.worldguard.protection.flags.Flag;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.managers.RegionManager;
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import com.sk89q.worldguard.protection.regions.RegionContainer;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Logger;

/**
 * The only class that talks to the official WorldGuard and WorldEdit APIs. Region data is stored by
 * WorldGuard itself (RegionManager); files are never edited directly. Call on the main thread.
 */
public final class WorldGuardBridge implements RegionBridge {

    private final Logger logger;

    public WorldGuardBridge(Logger logger) {
        this.logger = logger;
    }

    private RegionManager manager(World world) {
        RegionContainer container = WorldGuard.getInstance().getPlatform().getRegionContainer();
        return container.get(BukkitAdapter.adapt(world));
    }

    private void save(RegionManager manager) {
        try {
            manager.save();
        } catch (Exception ex) {
            logger.warning("Could not save WorldGuard regions: " + ex.getMessage());
        }
    }

    private static RegionInfo info(ProtectedRegion r) {
        return new RegionInfo(r.getId(), r.getType().getName(),
                r.getMinimumPoint().getBlockX(), r.getMinimumPoint().getBlockY(), r.getMinimumPoint().getBlockZ(),
                r.getMaximumPoint().getBlockX(), r.getMaximumPoint().getBlockY(), r.getMaximumPoint().getBlockZ(),
                r.getPriority(), r.getOwners().getUniqueIds().size(), r.getMembers().getUniqueIds().size(),
                r.getFlags().size());
    }

    @Override
    public List<RegionInfo> regions(World world) {
        RegionManager manager = manager(world);
        List<RegionInfo> list = new ArrayList<>();
        if (manager != null) {
            for (ProtectedRegion region : manager.getRegions().values()) {
                list.add(info(region));
            }
        }
        return list;
    }

    @Override
    public Optional<RegionInfo> region(World world, String id) {
        RegionManager manager = manager(world);
        ProtectedRegion region = manager == null ? null : manager.getRegion(id);
        return region == null ? Optional.empty() : Optional.of(info(region));
    }

    @Override
    public List<Member> domain(World world, String id, boolean owners) {
        RegionManager manager = manager(world);
        ProtectedRegion region = manager == null ? null : manager.getRegion(id);
        List<Member> list = new ArrayList<>();
        if (region == null) {
            return list;
        }
        DefaultDomain domain = owners ? region.getOwners() : region.getMembers();
        for (UUID uuid : domain.getUniqueIds()) {
            String name = Bukkit.getOfflinePlayer(uuid).getName();
            list.add(new Member(uuid, name == null ? uuid.toString() : name));
        }
        list.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));
        return list;
    }

    @Override
    public boolean changeDomain(World world, String id, boolean owners, UUID uuid, boolean add) {
        RegionManager manager = manager(world);
        ProtectedRegion region = manager == null ? null : manager.getRegion(id);
        if (region == null) {
            return false;
        }
        DefaultDomain domain = owners ? region.getOwners() : region.getMembers();
        if (add) {
            domain.addPlayer(uuid);
        } else {
            domain.removePlayer(uuid);
        }
        save(manager);
        return true;
    }

    private static StateFlag stateFlag(String name) {
        Flag<?> flag = WorldGuard.getInstance().getFlagRegistry().get(name);
        return flag instanceof StateFlag state ? state : null;
    }

    @Override
    public List<FlagInfo> flags(World world, String id, List<String> names) {
        RegionManager manager = manager(world);
        ProtectedRegion region = manager == null ? null : manager.getRegion(id);
        List<FlagInfo> list = new ArrayList<>();
        if (region == null) {
            return list;
        }
        for (String name : names) {
            StateFlag flag = stateFlag(name);
            if (flag != null) {
                StateFlag.State state = region.getFlag(flag);
                list.add(new FlagInfo(name, state == null ? "UNSET" : state.name()));
            }
        }
        return list;
    }

    @Override
    public FlagChange setFlag(World world, String id, String flagName, String state) {
        RegionManager manager = manager(world);
        ProtectedRegion region = manager == null ? null : manager.getRegion(id);
        StateFlag flag = stateFlag(flagName);
        if (region == null || flag == null) {
            return new FlagChange(false, "UNSET", "UNSET");
        }
        StateFlag.State before = region.getFlag(flag);
        StateFlag.State after = null;
        if (state != null && !state.equalsIgnoreCase("UNSET")) {
            after = StateFlag.State.valueOf(state.toUpperCase(Locale.ROOT));
        }
        region.setFlag(flag, after);
        save(manager);
        return new FlagChange(true, before == null ? "UNSET" : before.name(), after == null ? "UNSET" : after.name());
    }

    @Override
    public int clearFlags(World world, String id) {
        RegionManager manager = manager(world);
        ProtectedRegion region = manager == null ? null : manager.getRegion(id);
        if (region == null) {
            return 0;
        }
        int count = region.getFlags().size();
        region.setFlags(new HashMap<Flag<?>, Object>());
        save(manager);
        return count;
    }

    @Override
    public boolean delete(World world, String id) {
        RegionManager manager = manager(world);
        if (manager == null || !manager.hasRegion(id)) {
            return false;
        }
        manager.removeRegion(id);
        save(manager);
        return true;
    }

    @Override
    public CreateResult create(World world, Player player, String id) {
        RegionManager manager = manager(world);
        if (manager == null) {
            return CreateResult.ERROR;
        }
        String key = id.toLowerCase(Locale.ROOT);
        if (!ProtectedRegion.isValidId(key)) {
            return CreateResult.INVALID_ID;
        }
        if (manager.hasRegion(key)) {
            return CreateResult.EXISTS;
        }
        Plugin worldEdit = Bukkit.getPluginManager().getPlugin("WorldEdit");
        if (!(worldEdit instanceof WorldEditPlugin plugin)) {
            return CreateResult.NO_SELECTION;
        }
        Region selection;
        try {
            LocalSession session = plugin.getSession(player);
            selection = session.getSelection(BukkitAdapter.adapt(world));
        } catch (Exception ex) {
            return CreateResult.NO_SELECTION;
        }
        if (selection == null) {
            return CreateResult.NO_SELECTION;
        }
        manager.addRegion(new ProtectedCuboidRegion(key, selection.getMinimumPoint(), selection.getMaximumPoint()));
        save(manager);
        return CreateResult.OK;
    }
}
