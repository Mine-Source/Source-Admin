package com.sourceadmin.integrations.worldguard;

import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Region backend used by the GUI. Plain Java types only, so menus never touch WorldGuard/WorldEdit classes. */
public interface RegionBridge {

    record RegionInfo(String id, String type, int minX, int minY, int minZ, int maxX, int maxY, int maxZ,
                      int priority, int owners, int members, int flags) {
        public long volume() {
            return (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
        }
    }

    record Member(UUID uuid, String name) {
    }

    record FlagInfo(String name, String state) {
    }

    record FlagChange(boolean ok, String before, String after) {
    }

    enum CreateResult { OK, NO_SELECTION, INVALID_ID, EXISTS, ERROR }

    List<RegionInfo> regions(World world);

    Optional<RegionInfo> region(World world, String id);

    List<Member> domain(World world, String id, boolean owners);

    boolean changeDomain(World world, String id, boolean owners, UUID uuid, boolean add);

    List<FlagInfo> flags(World world, String id, List<String> names);

    FlagChange setFlag(World world, String id, String flag, String state);

    int clearFlags(World world, String id);

    boolean delete(World world, String id);

    /** Creates a cuboid region from the player's WorldEdit selection (its bounding box). */
    CreateResult create(World world, Player player, String id);
}
