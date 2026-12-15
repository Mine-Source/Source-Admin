package com.sourceadmin.modules.player;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.BaseModule;

public final class PlayerToolsModule extends BaseModule {

    public PlayerToolsModule(SourceAdmin plugin) {
        super(plugin);
    }

    @Override
    public String id() {
        return "player-tools";
    }

    @Override
    protected void start() {
        SnapshotService snapshots = provide(SnapshotService.class,
                new SnapshotService(plugin, new SnapshotRepository(plugin.database())));
        PlayerToolsService tools = provide(PlayerToolsService.class, new PlayerToolsService(plugin, snapshots));
        provide(NoteService.class, new NoteService(plugin, new NoteRepository(plugin.database())));
        listen(new PlayerListeners(plugin, tools));
        listen(new ActiveGameInventoryGuard(plugin));
    }
}
