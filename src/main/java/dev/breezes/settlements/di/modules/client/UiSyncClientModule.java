package dev.breezes.settlements.di.modules.client;

import dagger.Module;
import dagger.Provides;
import dagger.multibindings.IntoMap;
import dev.breezes.settlements.application.ui.sync.UiClientChannelDefinition;
import dev.breezes.settlements.di.UiChannelKey;
import dev.breezes.settlements.infrastructure.network.features.ui.sync.UiChannel;
import dev.breezes.settlements.presentation.ui.book.VillagerBookSessionAttacher;
import dev.breezes.settlements.presentation.ui.dayplan.DayPlanScreenOpener;
import dev.breezes.settlements.presentation.ui.stats.VillagerStatsScreenOpener;

@Module
public abstract class UiSyncClientModule {

    @Provides
    @IntoMap
    @UiChannelKey(UiChannel.DAY_PLAN)
    static UiClientChannelDefinition dayPlan(DayPlanScreenOpener screenOpener) {
        return UiClientChannelDefinition.builder()
                .channel(UiChannel.DAY_PLAN)
                .screenOpener(screenOpener)
                .build();
    }

    @Provides
    @IntoMap
    @UiChannelKey(UiChannel.VILLAGER_STATS)
    static UiClientChannelDefinition villagerStats(VillagerStatsScreenOpener screenOpener) {
        return UiClientChannelDefinition.builder()
                .channel(UiChannel.VILLAGER_STATS)
                .screenOpener(screenOpener)
                .build();
    }

    @Provides
    @IntoMap
    @UiChannelKey(UiChannel.VILLAGER_BOOK)
    static UiClientChannelDefinition villagerBook(VillagerBookSessionAttacher sessionAttacher) {
        return UiClientChannelDefinition.builder()
                .channel(UiChannel.VILLAGER_BOOK)
                .screenOpener(sessionAttacher)
                .build();
    }

}
