package com.sourceadmin.modules.community;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.BaseModule;

/** The three community systems are independent modules sharing infrastructure (database, notifications, GUI). */
public final class CommunityModules {

    private CommunityModules() {
    }

    public static final class Reports extends BaseModule {
        public Reports(SourceAdmin plugin) {
            super(plugin);
        }

        @Override
        public String id() {
            return "reports";
        }

        @Override
        protected void start() {
            ReportService service = provide(ReportService.class,
                    new ReportService(plugin, new ReportRepository(plugin.database())));
            provide(ModerationCaseService.class,
                    new ModerationCaseService(plugin, new ModerationCaseRepository(plugin.database())));
            listen(new CommunityListener(plugin, service::onJoin, service::forget));
        }
    }

    public static final class Helpop extends BaseModule {
        public Helpop(SourceAdmin plugin) {
            super(plugin);
        }

        @Override
        public String id() {
            return "helpop";
        }

        @Override
        protected void start() {
            HelpopService service = provide(HelpopService.class,
                    new HelpopService(plugin, new HelpopRepository(plugin.database())));
            listen(new CommunityListener(plugin, service::onJoin, service::forget));
        }
    }

    public static final class Suggestions extends BaseModule {
        public Suggestions(SourceAdmin plugin) {
            super(plugin);
        }

        @Override
        public String id() {
            return "suggestions";
        }

        @Override
        protected void start() {
            SuggestionService service = provide(SuggestionService.class,
                    new SuggestionService(plugin, new SuggestionRepository(plugin.database())));
            listen(new CommunityListener(plugin, service::onJoin, service::forget));
        }
    }
}
