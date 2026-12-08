package com.sourceadmin.modules.coreprotect;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.BaseModule;
import net.coreprotect.CoreProtect;
import net.coreprotect.CoreProtectAPI;
import org.bukkit.plugin.Plugin;

public final class CoreProtectModule extends BaseModule {
    public CoreProtectModule(SourceAdmin plugin) { super(plugin); }
    @Override public String id() { return "coreprotect"; }
    @Override public boolean available() { return plugin.integrations().isAvailable("CoreProtect"); }
    @Override protected void start() {
        Plugin provider = plugin.getServer().getPluginManager().getPlugin("CoreProtect");
        if (!(provider instanceof CoreProtect coreProtect)) throw new IllegalStateException("CoreProtect API unavailable");
        CoreProtectAPI api = coreProtect.getAPI();
        if (api == null || !api.isEnabled() || api.APIVersion() < 13)
            throw new IllegalStateException("CoreProtect API v13 (25.0+) required");
        provide(CoreProtectService.class, new CoreProtectService(plugin, api));
    }
}
