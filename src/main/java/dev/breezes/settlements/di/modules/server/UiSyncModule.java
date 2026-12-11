package dev.breezes.settlements.di.modules.server;

import dagger.Module;
import dagger.Provides;
import dagger.multibindings.IntoMap;
import dev.breezes.settlements.application.ui.book.VillagerCharacterSnapshotPublisher;
import dev.breezes.settlements.application.ui.dayplan.DayPlanSessionValidator;
import dev.breezes.settlements.application.ui.dayplan.DayPlanSnapshotPublisher;
import dev.breezes.settlements.application.ui.stats.VillagerStatsSnapshotPublisher;
import dev.breezes.settlements.application.ui.sync.UiServerChannelDefinition;
import dev.breezes.settlements.application.ui.sync.UiSessionValidator;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.di.UiChannelKey;
import dev.breezes.settlements.infrastructure.network.features.ui.sync.UiChannel;

/**
 * Registers the server side of each UI channel.
 * Every definition is server-scoped, so the packet handlers that open and close a session reach the same
 * snapshot publisher the server tick drives.
 */
@Module
public abstract class UiSyncModule {

    @Provides
    @IntoMap
    @ServerScope
    @UiChannelKey(UiChannel.DAY_PLAN)
    static UiServerChannelDefinition dayPlan(DayPlanSessionValidator validator,
                                             DayPlanSnapshotPublisher publisher) {
        return UiServerChannelDefinition.builder()
                .channel(UiChannel.DAY_PLAN)
                .defaultUnavailableReasonKey("ui.settlements.dayplan.unavailable")
                .validator(validator)
                .snapshotPublisher(publisher)
                .build();
    }

    @Provides
    @IntoMap
    @ServerScope
    @UiChannelKey(UiChannel.VILLAGER_STATS)
    static UiServerChannelDefinition villagerStats(VillagerStatsSnapshotPublisher publisher) {
        return UiServerChannelDefinition.builder()
                .channel(UiChannel.VILLAGER_STATS)
                .defaultUnavailableReasonKey("ui.settlements.stats.unavailable")
                .validator(UiSessionValidator.ALWAYS_VALID)
                .snapshotPublisher(publisher)
                .build();
    }

    @Provides
    @IntoMap
    @ServerScope
    @UiChannelKey(UiChannel.VILLAGER_BOOK)
    static UiServerChannelDefinition villagerBook(VillagerCharacterSnapshotPublisher publisher) {
        return UiServerChannelDefinition.builder()
                .channel(UiChannel.VILLAGER_BOOK)
                .defaultUnavailableReasonKey("ui.settlements.book.unavailable")
                .validator(UiSessionValidator.ALWAYS_VALID)
                .snapshotPublisher(publisher)
                .build();
    }

}
