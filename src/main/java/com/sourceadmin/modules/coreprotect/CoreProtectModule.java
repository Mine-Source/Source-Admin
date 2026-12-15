package com.sourceadmin.modules.coreprotect;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.BaseModule;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;

public final class CoreProtectModule extends BaseModule {
    public CoreProtectModule(SourceAdmin plugin) { super(plugin); }
    @Override public String id() { return "coreprotect"; }
    @Override public boolean available() { return plugin.integrations().isAvailable("CoreProtect"); }

    @Override protected void start() {
        Plugin provider = plugin.getServer().getPluginManager().getPlugin("CoreProtect");
        if (provider == null || !provider.isEnabled()) {
            throw new IllegalStateException("CoreProtect is not enabled");
        }
        try {
            ClassLoader loader = provider.getClass().getClassLoader();
            Class<?> apiType = Class.forName("net.coreprotect.CoreProtectAPI", true, loader);
            Object api = provider.getClass().getMethod("getAPI").invoke(provider);
            boolean enabled = (boolean) apiType.getMethod("isEnabled").invoke(api);
            int apiVersion = (int) apiType.getMethod("APIVersion").invoke(api);
            if (!enabled || apiVersion < 13) {
                throw new IllegalStateException("CoreProtect API v13 (25.0+) required");
            }
            provide(CoreProtectService.class, new CoreProtectService(plugin, api, apiType, loader));
        } catch (ReflectiveOperationException | LinkageError ex) {
            throw new IllegalStateException("Could not initialize the CoreProtect public API", ex);
        }
    }
}
