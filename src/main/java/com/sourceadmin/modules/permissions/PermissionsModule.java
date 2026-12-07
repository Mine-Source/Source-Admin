package com.sourceadmin.modules.permissions;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.BaseModule;
import com.sourceadmin.integrations.luckperms.LuckPermsBridge;

/** LuckPerms manager. Only available while LuckPerms is installed and enabled in integrations.yml. */
public final class PermissionsModule extends BaseModule {

    public PermissionsModule(SourceAdmin plugin) {
        super(plugin);
    }

    @Override
    public String id() {
        return "permissions";
    }

    @Override
    public boolean available() {
        return plugin.integrations().isAvailable("LuckPerms");
    }

    @Override
    protected void start() {
        provide(PermissionService.class, new PermissionService(plugin, new LuckPermsBridge()));
    }
}
