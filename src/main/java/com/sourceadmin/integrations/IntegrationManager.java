package com.sourceadmin.integrations;

import com.sourceadmin.SourceAdmin;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.Plugin;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class IntegrationManager {
    public enum Status { AVAILABLE, DETECTED, DISABLED, NOT_INSTALLED, INCOMPATIBLE }
    public record Integration(String name, Status status, String version, String detail, List<String> capabilities) {
        public Integration { capabilities = List.copyOf(capabilities); }
    }
    private static final Set<String> PUNISHMENT_PROVIDERS = Set.of("LiteBans", "AdvancedBan", "LibertyBans");
    private final SourceAdmin plugin;
    private volatile List<Integration> integrations = List.of();

    public IntegrationManager(SourceAdmin plugin) { this.plugin = plugin; }

    public synchronized void refresh() {
        FileConfiguration cfg = plugin.configuration().get("integrations.yml");
        List<Integration> result = new ArrayList<>();
        for (String name : plugin.configuration().childKeys("integrations.yml", "integrations")) {
            boolean enabled = cfg.getBoolean("integrations." + name + ".enabled", true);
            Plugin target = Bukkit.getPluginManager().getPlugin(name);
            if (!enabled) result.add(new Integration(name, Status.DISABLED, "", "Disabled in integrations.yml", List.of()));
            else if (target == null || !target.isEnabled())
                result.add(new Integration(name, Status.NOT_INSTALLED, "", "Not installed or not enabled", List.of()));
            else result.add(inspect(name, target));
        }
        integrations = List.copyOf(result);
    }

    private Integration inspect(String name, Plugin target) {
        String version = target.getPluginMeta().getVersion();
        if (PUNISHMENT_PROVIDERS.stream().anyMatch(p -> p.equalsIgnoreCase(name))) {
            if (plugin.punishmentAdapterAvailable() && name.equalsIgnoreCase(plugin.activePunishmentProvider())) {
                return new Integration(name, Status.AVAILABLE, version,
                        "Selected provider adapter; exact version accepted",
                        List.of("provider-native-enforcement", "provider-history", "provider-expiration"));
            }
            return new Integration(name, Status.INCOMPATIBLE, version,
                    "Adapter inactive: verify exclusive provider selection, public API and exact version acceptance",
                    List.of());
        }
        if (name.equalsIgnoreCase("CoreProtect")) {
            try {
                ClassLoader loader = target.getClass().getClassLoader();
                Class<?> apiType = Class.forName("net.coreprotect.CoreProtectAPI", true, loader);
                Object api = target.getClass().getMethod("getAPI").invoke(target);
                boolean enabled = (boolean) apiType.getMethod("isEnabled").invoke(api);
                int apiVersion = (int) apiType.getMethod("APIVersion").invoke(api);
                if (!enabled || apiVersion < 13)
                    return incompatible(name, version, "Requires enabled CoreProtect API v13 (25.0+)");
                return new Integration(name, Status.AVAILABLE, version, "Public API v" + apiVersion,
                        List.of("block-history", "entity-history", "container-history", "item-history", "username-history"));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                return incompatible(name, version, "CoreProtect public API unavailable or incompatible");
            }
        }
        if (name.equalsIgnoreCase("LuckPerms")) {
            try {
                Class<?> provider = Class.forName("net.luckperms.api.LuckPermsProvider", true, target.getClass().getClassLoader());
                Object api = provider.getMethod("get").invoke(null);
                if (api == null) return incompatible(name, version, "LuckPerms API provider unavailable");
                return new Integration(name, Status.AVAILABLE, version, "Official LuckPerms API",
                        List.of("user-nodes", "group-nodes", "inheritance", "tracks", "primary-group"));
            } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
                return incompatible(name, version, "LuckPerms public API unavailable or incompatible");
            }
        }
        if (name.equalsIgnoreCase("PlaceholderAPI"))
            return new Integration(name, Status.AVAILABLE, version, "Placeholder expansion API", List.of("placeholder-expansion"));
        return new Integration(name, Status.DETECTED, version,
                "Plugin detected; no SourceAdmin adapter registered", List.of());
    }

    private static Integration incompatible(String name, String version, String detail) {
        return new Integration(name, Status.INCOMPATIBLE, version, detail, List.of());
    }
    public List<Integration> list() { return integrations; }
    public boolean isAvailable(String name) {
        return integrations.stream().anyMatch(i -> i.name().equalsIgnoreCase(name) && i.status() == Status.AVAILABLE);
    }
    public Integration find(String name) {
        return integrations.stream().filter(i -> i.name().equalsIgnoreCase(name)).findFirst().orElse(null);
    }
}