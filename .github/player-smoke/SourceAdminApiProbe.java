package smoke.api;

import com.sourceadmin.api.SourceAdminAddon;
import com.sourceadmin.api.SourceAdminApi;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.concurrent.atomic.AtomicInteger;

/** CI-only black-box test of SourceAdmin's public addon lifecycle API. */
public final class SourceAdminApiProbe extends JavaPlugin {

    @Override
    public void onEnable() {
        Plugin sourceAdmin = Bukkit.getPluginManager().getPlugin("SourceAdmin");
        RegisteredServiceProvider<SourceAdminApi> service =
                Bukkit.getServicesManager().getRegistration(SourceAdminApi.class);
        if (sourceAdmin == null || service == null) {
            throw new IllegalStateException("SourceAdmin API service is unavailable");
        }
        SourceAdminApi api = service.getProvider();
        if (api.apiVersion() != SourceAdminApi.API_VERSION || !api.isModuleEnabled("staff")
                || !api.enabledModules().contains("staff")) {
            throw new IllegalStateException("SourceAdmin API version/module snapshot mismatch");
        }
        var capabilities = api.punishmentCapabilities()
                .orElseThrow(() -> new IllegalStateException("Punishment capabilities should be available"));
        boolean liteBansInstalled = Bukkit.getPluginManager().getPlugin("LiteBans") != null;
        if (!capabilities.uuidPunishments() || capabilities.ipPunishments() || capabilities.altDetection()
                || capabilities.networkSynchronization()
                || capabilities.providerOwnsEnforcement() != liteBansInstalled) {
            throw new IllegalStateException("Punishment capability declaration does not match active provider");
        }
        try {
            api.enabledModules().add("should-fail");
            throw new IllegalStateException("Module snapshot must be immutable");
        } catch (UnsupportedOperationException expected) {
            // expected
        }

        AtomicInteger disabled = new AtomicInteger();
        api.registerAddon(this, addon("ci-api-probe", api, disabled));
        if (!api.registeredAddons().contains("ci-api-probe")) {
            throw new IllegalStateException("Addon registration was not visible");
        }
        boolean duplicateRejected = false;
        try {
            api.registerAddon(this, addon("ci-api-probe", api, disabled));
        } catch (IllegalStateException expected) {
            duplicateRejected = true;
        }
        if (!duplicateRejected) {
            throw new IllegalStateException("Duplicate addon ID was accepted");
        }
        if (!api.unregisterAddon(this, "ci-api-probe") || disabled.get() != 1) {
            throw new IllegalStateException("Owner-scoped unregister did not invoke addon shutdown");
        }
        if (api.unregisterAddon(sourceAdmin, "ci-api-probe")) {
            throw new IllegalStateException("Non-owner was allowed to unregister addon");
        }

        api.registerAddon(this, addon("ci-api-probe", api, disabled));
        Bukkit.getScheduler().runTask(sourceAdmin, () -> {
            Bukkit.getPluginManager().disablePlugin(this);
            if (api.registeredAddons().contains("ci-api-probe") || disabled.get() != 2) {
                throw new IllegalStateException("Owner disable did not clean up its registered addon");
            }
            sourceAdmin.getLogger().info("SOURCEADMIN_API_PROBE_OK: registration, ownership, immutable snapshots and automatic cleanup");
        });
    }

    private SourceAdminAddon addon(String id, SourceAdminApi expectedApi, AtomicInteger disabled) {
        return new SourceAdminAddon() {
            @Override public String id() { return id; }
            @Override public void onEnable(SourceAdminApi api) {
                if (api != expectedApi) throw new IllegalStateException("Unexpected API instance");
            }
            @Override public void onDisable() { disabled.incrementAndGet(); }
        };
    }
}
