package com.sourceadmin.integrations;

import com.sourceadmin.SourceAdmin;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.Plugin;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/** Read-only integration inventory. Installation alone never proves adapter usability. */
public final class IntegrationManager {
    public enum Status { AVAILABLE, DETECTED, DISABLED, NOT_INSTALLED, INCOMPATIBLE }

    public record Integration(String name, Status status, String version, String detail,
                              List<String> capabilities, String adapterId, Instant checkedAt) {
        public Integration {
            if (name == null || name.isBlank()) throw new IllegalArgumentException("Integration name is required");
            Objects.requireNonNull(status, "status");
            version = version == null ? "" : version;
            detail = detail == null ? "" : detail;
            capabilities = List.copyOf(Objects.requireNonNull(capabilities, "capabilities"));
            adapterId = adapterId == null ? "" : adapterId;
            checkedAt = checkedAt == null ? Instant.now() : checkedAt;
            if (capabilities.stream().anyMatch(value -> value == null || value.isBlank())
                    || capabilities.stream().distinct().count() != capabilities.size()) {
                throw new IllegalArgumentException("Capabilities must be non-blank and unique");
            }
            if (status == Status.AVAILABLE) {
                if (adapterId.isBlank() || capabilities.isEmpty()) {
                    throw new IllegalArgumentException("Available integrations require an adapter and capabilities");
                }
            } else if (!adapterId.isBlank() || !capabilities.isEmpty()) {
                throw new IllegalArgumentException("Unavailable integrations cannot advertise adapters or capabilities");
            }
        }

        /** Compatibility constructor for callers that do not need to choose an adapter id. */
        public Integration(String name, Status status, String version, String detail, List<String> capabilities) {
            this(name, status, version, detail, capabilities,
                    status == Status.AVAILABLE ? "sourceadmin:" + slug(name) : "", Instant.now());
        }

        private static String slug(String value) {
            return value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        }
    }

    private static final Set<String> PUNISHMENT_PROVIDERS = Set.of("LiteBans", "AdvancedBan", "LibertyBans");
    private final SourceAdmin plugin;
    private volatile List<Integration> integrations = List.of();
    private volatile Instant refreshedAt = Instant.EPOCH;

    public IntegrationManager(SourceAdmin plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
    }

    /** A broken optional plugin must not hide the remaining integration inventory. */
    public synchronized void refresh() {
        FileConfiguration cfg = plugin.configuration().get("integrations.yml");
        List<Integration> result = new ArrayList<>();
        for (String name : plugin.configuration().childKeys("integrations.yml", "integrations")) {
            try {
                boolean enabled = cfg.getBoolean("integrations." + name + ".enabled", true);
                Plugin target = findPlugin(name);
                if (!enabled) {
                    result.add(unavailable(name, Status.DISABLED, "", "Disabled in integrations.yml"));
                } else if (target == null || !target.isEnabled()) {
                    result.add(unavailable(name, Status.NOT_INSTALLED, "", "Not installed or not enabled"));
                } else {
                    result.add(inspect(name, target));
                }
            } catch (RuntimeException | LinkageError ex) {
                String failure = ex.getClass().getSimpleName();
                plugin.getLogger().warning("Integration probe failed safely for '" + name + "' (" + failure + ").");
                result.add(unavailable(name, Status.INCOMPATIBLE, "", "Probe failed safely (" + failure + ")"));
            }
        }
        integrations = List.copyOf(result);
        refreshedAt = Instant.now();
    }

    private static Plugin findPlugin(String name) {
        for (Plugin candidate : Bukkit.getPluginManager().getPlugins()) {
            if (candidate.getName().equalsIgnoreCase(name)) return candidate;
        }
        return null;
    }

    private Integration inspect(String name, Plugin target) {
        String version = target.getPluginMeta().getVersion();
        if (PUNISHMENT_PROVIDERS.stream().anyMatch(p -> p.equalsIgnoreCase(name))) {
            if (plugin.punishmentAdapterAvailable() && name.equalsIgnoreCase(plugin.activePunishmentProvider())) {
                return available(name, version, "Selected provider adapter; exact version accepted",
                        List.of("provider-native-enforcement", "provider-history", "provider-expiration"),
                        "sourceadmin:punishments:" + name.toLowerCase(Locale.ROOT));
            }
            return unavailable(name, Status.INCOMPATIBLE, version,
                    "Adapter inactive: verify exclusive provider selection, public API and exact version acceptance");
        }
        if (name.equalsIgnoreCase("CoreProtect")) {
            try {
                ClassLoader loader = target.getClass().getClassLoader();
                Class<?> apiType = Class.forName("net.coreprotect.CoreProtectAPI", true, loader);
                Object api = target.getClass().getMethod("getAPI").invoke(target);
                boolean enabled = (boolean) apiType.getMethod("isEnabled").invoke(api);
                int apiVersion = (int) apiType.getMethod("APIVersion").invoke(api);
                if (!enabled || apiVersion < 13)
                    return unavailable(name, Status.INCOMPATIBLE, version,
                            "Requires enabled CoreProtect API v13 (25.0+)");
                return available(name, version, "Public API v" + apiVersion,
                        List.of("block-history", "entity-history", "container-history", "item-history", "username-history"),
                        "sourceadmin:coreprotect-api-v13");
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                return unavailable(name, Status.INCOMPATIBLE, version,
                        "CoreProtect public API unavailable or incompatible");
            }
        }
        if (name.equalsIgnoreCase("LuckPerms")) {
            try {
                Class<?> provider = Class.forName("net.luckperms.api.LuckPermsProvider", true,
                        target.getClass().getClassLoader());
                Object api = provider.getMethod("get").invoke(null);
                if (api == null) return unavailable(name, Status.INCOMPATIBLE, version,
                        "LuckPerms API provider unavailable");
                return available(name, version, "Official LuckPerms API",
                        List.of("user-nodes", "group-nodes", "inheritance", "tracks", "primary-group"),
                        "sourceadmin:luckperms-api");
            } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
                return unavailable(name, Status.INCOMPATIBLE, version,
                        "LuckPerms public API unavailable or incompatible");
            }
        }
        if (name.equalsIgnoreCase("UltraPermissions")) {
            return unavailable(name, Status.DETECTED, version,
                    "Paper-compatible release detected; SourceAdmin adapter is not enabled because the current public API contract is not sufficiently documented for safe mutations");
        }
        if (name.equalsIgnoreCase("Vault")) {
            try {
                ClassLoader loader = target.getClass().getClassLoader();
                List<String> capabilities = new ArrayList<>();
                var services = Bukkit.getServicesManager();
                for (String typeName : List.of(
                        "net.milkbowl.vault.economy.Economy",
                        "net.milkbowl.vault.permission.Permission",
                        "net.milkbowl.vault.chat.Chat")) {
                    Class<?> serviceType = Class.forName(typeName, false, loader);
                    Object registration = services.getClass()
                            .getMethod("getRegistration", Class.class).invoke(services, serviceType);
                    if (registration != null) {
                        String simple = serviceType.getSimpleName().toLowerCase(Locale.ROOT);
                        capabilities.add("vault-" + simple);
                    }
                }
                if (capabilities.isEmpty()) {
                    return unavailable(name, Status.DETECTED, version,
                            "Vault API detected; no Economy, Permission or Chat service is registered");
                }
                return available(name, version, "Vault ServicesManager registrations", capabilities,
                        "sourceadmin:vault-services-api");
            } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
                return unavailable(name, Status.INCOMPATIBLE, version,
                        "Vault public API or service registry unavailable");
            }
        }
        if (name.equalsIgnoreCase("WorldGuard")) {
            try {
                ClassLoader loader = target.getClass().getClassLoader();
                Class<?> worldGuardType = Class.forName("com.sk89q.worldguard.WorldGuard", true, loader);
                Object worldGuard = worldGuardType.getMethod("getInstance").invoke(null);
                Object platform = worldGuardType.getMethod("getPlatform").invoke(worldGuard);
                Object regions = platform.getClass().getMethod("getRegionContainer").invoke(platform);
                if (regions == null) {
                    return unavailable(name, Status.INCOMPATIBLE, version,
                            "WorldGuard region container is unavailable");
                }
                return available(name, version, "WorldGuard public region API",
                        List.of("region-container", "region-query"), "sourceadmin:worldguard-region-api");
            } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
                return unavailable(name, Status.INCOMPATIBLE, version,
                        "WorldGuard public region API unavailable or incompatible");
            }
        }
        if (name.equalsIgnoreCase("PlaceholderAPI")) {
            return available(name, version, "Placeholder expansion API",
                    List.of("placeholder-expansion"), "sourceadmin:placeholderapi-expansion");
        }
        return unavailable(name, Status.DETECTED, version,
                "Plugin detected; no SourceAdmin adapter registered");
    }

    private static Integration available(String name, String version, String detail,
                                         List<String> capabilities, String adapterId) {
        return new Integration(name, Status.AVAILABLE, version, detail, capabilities, adapterId, Instant.now());
    }

    private static Integration unavailable(String name, Status status, String version, String detail) {
        return new Integration(name, status, version, detail, List.of(), "", Instant.now());
    }

    public List<Integration> list() { return integrations; }
    public Instant refreshedAt() { return refreshedAt; }

    public boolean isAvailable(String name) {
        return integrations.stream().anyMatch(i -> i.name().equalsIgnoreCase(name) && i.status() == Status.AVAILABLE);
    }

    public Integration find(String name) {
        return integrations.stream().filter(i -> i.name().equalsIgnoreCase(name)).findFirst().orElse(null);
    }
}
