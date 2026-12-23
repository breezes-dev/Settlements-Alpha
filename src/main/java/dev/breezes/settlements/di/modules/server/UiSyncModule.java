package dev.breezes.settlements.di.modules.server;

import dagger.Module;
import dagger.Provides;
import dagger.multibindings.IntoMap;
import dev.breezes.settlements.application.ui.book.VillagerCharacterSnapshotPublisher;
import dev.breezes.settlements.application.ui.book.day.VillagerDaySnapshotPublisher;
import dev.breezes.settlements.application.ui.book.goods.VillagerGoodsSnapshotPublisher;
import dev.breezes.settlements.application.ui.book.pets.VillagerPetsSnapshotPublisher;
import dev.breezes.settlements.application.ui.sync.UiServerChannelDefinition;
import dev.breezes.settlements.application.ui.sync.UiSessionValidator;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.di.UiChannelKey;
import dev.breezes.settlements.infrastructure.network.features.ui.sync.UiChannel;

import java.util.List;

/**
 * Server bindings for session-based UI channels. Definitions are server-scoped to share publisher instances across
 * the session lifecycle.
 */
@Module
public abstract class UiSyncModule {

    @Provides
    @IntoMap
    @ServerScope
    @UiChannelKey(UiChannel.VILLAGER_BOOK)
    static UiServerChannelDefinition villagerBook(VillagerCharacterSnapshotPublisher characterPublisher,
                                                  VillagerDaySnapshotPublisher dayPublisher,
                                                  VillagerGoodsSnapshotPublisher goodsPublisher,
                                                  VillagerPetsSnapshotPublisher petsPublisher) {
        return UiServerChannelDefinition.builder()
                .channel(UiChannel.VILLAGER_BOOK)
                .defaultUnavailableReasonKey("ui.settlements.book.unavailable")
                .validator(UiSessionValidator.ALWAYS_VALID)
                .snapshotPublishers(List.of(
                        characterPublisher,
                        dayPublisher,
                        goodsPublisher,
                        petsPublisher
                ))
                .build();
    }

}
