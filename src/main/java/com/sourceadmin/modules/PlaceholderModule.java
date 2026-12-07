package com.sourceadmin.modules;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.BaseModule;
import com.sourceadmin.integrations.placeholderapi.SourceAdminExpansion;

/** Registers the PlaceholderAPI expansion when PlaceholderAPI is installed. */
public final class PlaceholderModule extends BaseModule {

    private Runnable unregister;

    public PlaceholderModule(SourceAdmin plugin) {
        super(plugin);
    }

    @Override
    public String id() {
        return "placeholders";
    }

    @Override
    public boolean available() {
        return plugin.integrations().isAvailable("PlaceholderAPI");
    }

    @Override
    protected void start() {
        SourceAdminExpansion expansion = new SourceAdminExpansion(plugin);
        expansion.register();
        unregister = expansion::unregister;
    }

    @Override
    protected void stop() {
        if (unregister != null) {
            unregister.run();
            unregister = null;
        }
    }
}
