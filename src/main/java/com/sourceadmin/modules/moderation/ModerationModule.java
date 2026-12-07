package com.sourceadmin.modules.moderation;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.BaseModule;

public final class ModerationModule extends BaseModule {

    public ModerationModule(SourceAdmin plugin) {
        super(plugin);
    }

    @Override
    public String id() {
        return "moderation";
    }

    @Override
    protected void start() {
        ModerationService service = provide(ModerationService.class, new ModerationService(plugin));
        listen(new ModerationListener(plugin, service));
    }
}
