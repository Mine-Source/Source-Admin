package com.sourceadmin;

import com.sourceadmin.commands.AdminCommand;
import com.sourceadmin.core.ConfigurationManager;
import com.sourceadmin.core.LanguageManager;
import com.sourceadmin.core.ModuleManager;
import com.sourceadmin.core.NotificationManager;
import com.sourceadmin.core.PermissionManager;
import com.sourceadmin.core.PlayerSettingsService;
import com.sourceadmin.core.PreferenceService;
import com.sourceadmin.core.ReloadService;
import com.sourceadmin.core.ServiceRegistry;
import com.sourceadmin.core.SoundManager;
import com.sourceadmin.database.DatabaseManager;
import com.sourceadmin.database.MigrationManager;
import com.sourceadmin.utilities.InventoryDataMigration;
import com.sourceadmin.database.repository.AuditRepository;
import com.sourceadmin.database.repository.PlayerRepository;
import com.sourceadmin.database.repository.PreferenceRepository;
import com.sourceadmin.gui.IconFactory;
import com.sourceadmin.gui.MenuLayout;
import com.sourceadmin.gui.MenuManager;
import com.sourceadmin.integrations.IntegrationManager;
import com.sourceadmin.integrations.discord.DiscordWebhookService;
import com.sourceadmin.listeners.PlayerConnectionListener;
import com.sourceadmin.modules.audit.AuditModule;
import com.sourceadmin.modules.audit.AuditService;
import com.sourceadmin.modules.coreprotect.CoreProtectModule;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.Optional;
import java.util.Arrays;
import java.util.List;
import com.sourceadmin.core.ChatPromptService;
import com.sourceadmin.core.PlayerLookupService;
import com.sourceadmin.commands.CommunityCommands;
import com.sourceadmin.commands.InspectCommands;
import com.sourceadmin.commands.StaffCommands;
import com.sourceadmin.modules.PlaceholderModule;
import com.sourceadmin.modules.community.CommunityModules;
import com.sourceadmin.modules.permissions.PermissionsModule;
import com.sourceadmin.modules.player.PlayerToolsModule;
import com.sourceadmin.modules.punishments.PunishmentModule;
import com.sourceadmin.modules.punishments.PunishmentProviderGuard;
import com.sourceadmin.modules.server.ServerModule;
import com.sourceadmin.modules.staff.StaffModule;
import com.sourceadmin.modules.staff.StaffService;
import com.sourceadmin.modules.world.WorldModule;
import org.bukkit.command.TabExecutor;
import java.util.logging.Level;

/** SourceAdmin entry point: wires the core services together and shuts them down cleanly. */
public final class SourceAdmin extends JavaPlugin {

    private final ServiceRegistry services = new ServiceRegistry();

    private ConfigurationManager configuration;
    private DatabaseManager database;
    private PlayerRepository playerRepository;
    private PreferenceService preferences;
    private LanguageManager languages;
    private SoundManager sounds;
    private PermissionManager permissions;
    private NotificationManager notifications;
    private MenuLayout layout;
    private IconFactory icons;
    private MenuManager menus;
    private PlayerSettingsService settings;
    private ReloadService reloader;
    private IntegrationManager integrations;
    private DiscordWebhookService discord;
    private ModuleManager modules;
    private ChatPromptService prompts;
    private PlayerLookupService lookup;
    private List<String> externalPunishmentProviders = List.of();
    private boolean punishmentAdapterAvailable;
    private String activePunishmentProvider;

    @Override
    public void onEnable() {
        try {
            bootstrap();
            getLogger().info("SourceAdmin " + getDescription().getVersion() + " enabled.");
        } catch (Exception ex) {
            getLogger().log(Level.SEVERE, "SourceAdmin could not start and will be disabled.", ex);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    private void bootstrap() throws Exception {
        configuration = new ConfigurationManager(this);
        configuration.reload();
        discord = new DiscordWebhookService(this);
        discord.reload();

        database = openDatabase();
        new MigrationManager(database, getLogger()).migrate();
        InventoryDataMigration.migrate(database, getLogger());

        playerRepository = new PlayerRepository(database);
        preferences = new PreferenceService(this, new PreferenceRepository(database));
        languages = new LanguageManager(this);
        languages.reload();
        sounds = new SoundManager(this);
        sounds.reload();
        permissions = new PermissionManager(this);
        notifications = new NotificationManager(this);
        layout = new MenuLayout(this);
        icons = new IconFactory(this);
        menus = new MenuManager(this);
        settings = new PlayerSettingsService(this);
        reloader = new ReloadService(this);
        integrations = new IntegrationManager(this);
        integrations.refresh();
        prompts = new ChatPromptService(this);
        lookup = new PlayerLookupService(this);

        modules = new ModuleManager(this);
        modules.register(new AuditModule(this, new AuditRepository(database)));
        modules.register(new PlayerToolsModule(this));
        externalPunishmentProviders = PunishmentProviderGuard.detect(Arrays.stream(getServer().getPluginManager().getPlugins())
                .map(plugin -> new PunishmentProviderGuard.ProviderPlugin(plugin.getName(), plugin.isEnabled()))
                .toList());
        activePunishmentProvider = null;
        punishmentAdapterAvailable = false;
        if (externalPunishmentProviders.size() == 1) {
            String providerName = externalPunishmentProviders.getFirst();
            Plugin provider = getServer().getPluginManager().getPlugin(providerName);
            String installedVersion = provider == null ? "" : provider.getDescription().getVersion();
            String acceptedVersion = configuration.get("punishments.yml")
                    .getString("provider-acceptance." + providerName.toLowerCase(java.util.Locale.ROOT) + "-version", "").trim();
            boolean apiPresent = switch (providerName) {
                case "LiteBans" -> PunishmentProviderGuard.hasLiteBansApi(getClass().getClassLoader());
                case "AdvancedBan" -> PunishmentProviderGuard.hasAdvancedBanApi(provider);
                case "LibertyBans" -> PunishmentProviderGuard.hasLibertyBansApi(provider);
                default -> false;
            };
            if (apiPresent && PunishmentProviderGuard.isExactVersionAccepted(installedVersion, acceptedVersion)) {
                activePunishmentProvider = providerName;
                punishmentAdapterAvailable = true;
            }
        }
        if (punishmentAdapterAvailable) {
            modules.register(new PunishmentModule(this));
            getLogger().info(activePunishmentProvider + " adapter enabled after exact version acceptance. "
                    + activePunishmentProvider + " remains the sole sanction authority.");
        } else if (externalPunishmentProviders.isEmpty()) {
            getLogger().info("No specialist punishment provider detected. Punishment management is unavailable; "
                    + "all other SourceAdmin modules continue normally.");
        } else {
            getLogger().warning("Specialist punishment provider(s) detected: "
                    + String.join(", ", externalPunishmentProviders)
                    + ". Punishment integration remains unavailable until a compatible public-API adapter is installed "
                    + "and its exact version is accepted in punishments.yml. No native fallback or provider auto-selection is performed.");
        }
        integrations.refresh(); // Refresh after punishment-provider selection so the hub reports the real adapter state.
        modules.register(new StaffModule(this));
        modules.register(new CommunityModules.Reports(this));
        modules.register(new CommunityModules.Helpop(this));
        modules.register(new CommunityModules.Suggestions(this));
        modules.register(new WorldModule(this));
        modules.register(new ServerModule(this));
        modules.register(new PermissionsModule(this));
        if (integrations.isAvailable("CoreProtect")) {
            modules.register(new CoreProtectModule(this));
        }
        modules.register(new PlaceholderModule(this));
        modules.applyConfiguration();

        getServer().getPluginManager().registerEvents(menus, this);
        getServer().getPluginManager().registerEvents(prompts, this);
        getServer().getPluginManager().registerEvents(new PlayerConnectionListener(this), this);
        registerCommands();

        getServer().getScheduler().runTaskTimer(this, preferences::cleanup, 6000L, 6000L);
        for (Player player : getServer().getOnlinePlayers()) {
            preferences.ensureLoaded(player.getUniqueId());
        }
    }

    private DatabaseManager openDatabase() throws SQLException, IOException {
        FileConfiguration cfg = configuration.get("database.yml");
        String type = cfg.getString("type", "sqlite");
        if (!"sqlite".equalsIgnoreCase(type)) {
            throw new IllegalStateException("Unsupported database type '" + type
                    + "'. Only 'sqlite' is supported in this version.");
        }
        String fileName = Path.of(cfg.getString("sqlite.file", "sourceadmin.db")).getFileName().toString();
        Path file = getDataFolder().toPath().resolve(fileName);
        boolean existed = Files.exists(file) && Files.size(file) > 0;

        DatabaseManager db = new DatabaseManager(file, cfg.getBoolean("sqlite.wal", true), getLogger());
        db.open();

        if (existed && cfg.getBoolean("backup.enabled", true) && cfg.getBoolean("backup.on-startup", true)) {
            try {
                String folderName = Path.of(cfg.getString("backup.folder", "backups")).getFileName().toString();
                Path backup = db.backup(getDataFolder().toPath().resolve(folderName), cfg.getInt("backup.keep", 5));
                getLogger().info("Database backup created: " + backup.getFileName());
            } catch (SQLException | IOException ex) {
                getLogger().log(Level.WARNING, "Could not create the startup database backup", ex);
            }
        }
        return db;
    }

    private void registerCommands() {
        PluginCommand command = getCommand("admin");
        if (command == null) {
            throw new IllegalStateException("Command 'admin' is missing from plugin.yml");
        }
        AdminCommand executor = new AdminCommand(this);
        command.setExecutor(executor);
        command.setTabCompleter(executor);

        bind("report", new CommunityCommands.Report(this));
        bind("helpop", new CommunityCommands.Helpop(this));
        bind("suggest", new CommunityCommands.Suggest(this));
        bind("freeze", new StaffCommands.Freeze(this));
        bind("vanish", new StaffCommands.Vanish(this));
        bind("staffchat", new StaffCommands.Chat(this));
        bind("invsee", new InspectCommands.InvSee(this));
        bind("endersee", new InspectCommands.EnderSee(this));
    }

    private void bind(String name, TabExecutor executor) {
        PluginCommand command = getCommand(name);
        if (command == null) {
            throw new IllegalStateException("Command '" + name + "' is missing from plugin.yml");
        }
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }

    @Override
    public void onDisable() {
        if (menus != null) {
            menus.closeAll();
        }
        if (discord != null) {
            discord.disable();
        }
        if (modules != null) {
            modules.disableAll();
        }
        if (database != null) {
            database.close();
        }
    }

    // ------------------------------------------------------------------ accessors

    public ServiceRegistry services() {
        return services;
    }

    public ConfigurationManager configuration() {
        return configuration;
    }

    public DatabaseManager database() {
        return database;
    }

    public PlayerRepository players() {
        return playerRepository;
    }

    public PreferenceService preferences() {
        return preferences;
    }

    public LanguageManager languages() {
        return languages;
    }

    public SoundManager sounds() {
        return sounds;
    }

    public PermissionManager permissions() {
        return permissions;
    }

    public NotificationManager notifications() {
        return notifications;
    }

    public MenuLayout layout() {
        return layout;
    }

    public IconFactory icons() {
        return icons;
    }

    public MenuManager menus() {
        return menus;
    }

    public PlayerSettingsService settings() {
        return settings;
    }

    public ReloadService reloader() {
        return reloader;
    }

    public IntegrationManager integrations() {
        return integrations;
    }

    public DiscordWebhookService discord() {
        return discord;
    }

    public ModuleManager modules() {
        return modules;
    }

    public ChatPromptService prompts() {
        return prompts;
    }

    public PlayerLookupService lookup() {
        return lookup;
    }

    /** Runs a task on the main thread (safe to call from any thread). */
    public void sync(Runnable task) {
        if (isEnabled()) {
            getServer().getScheduler().runTask(this, task);
        }
    }

    /** A module's service, empty while the module is disabled or unavailable. */
    public <T> Optional<T> service(Class<T> type) {
        return services.get(type);
    }

    /** Installed specialist sanction providers, in stable detection order. */
    public List<String> externalPunishmentProviders() {
        return externalPunishmentProviders;
    }

    /** True only when a verified optional specialist-provider adapter can be offered. */
    public boolean punishmentAdapterAvailable() {
        return punishmentAdapterAvailable;
    }

    /** Provider selected at startup after exact version and API checks; null when unavailable. */
    public String activePunishmentProvider() {
        return activePunishmentProvider;
    }

    public Optional<StaffService> staff() {
        return services.get(StaffService.class);
    }

    /** The audit service, absent when the audit module is disabled. */
    public Optional<AuditService> audit() {
        return services.get(AuditService.class);
    }
}
