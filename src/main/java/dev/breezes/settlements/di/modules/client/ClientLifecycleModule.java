package dev.breezes.settlements.di.modules.client;

import dagger.Binds;
import dagger.Module;
import dagger.multibindings.IntoSet;
import dev.breezes.settlements.di.ClientSessionResettable;
import dev.breezes.settlements.infrastructure.minecraft.blocks.ballista.BallistaAimController;
import dev.breezes.settlements.infrastructure.minecraft.blocks.ballista.BallistaAimGuideRenderer;
import dev.breezes.settlements.infrastructure.minecraft.data.farming.crops.CultivationSeedSetClientProjection;
import dev.breezes.settlements.infrastructure.minecraft.data.schedule.VillageDayTypeClientProjection;
import dev.breezes.settlements.infrastructure.rendering.border.SettlementBorderRenderer;
import dev.breezes.settlements.infrastructure.rendering.debug.SettlementDebugOverlayState;
import dev.breezes.settlements.infrastructure.rendering.flare.FlarePlayback;
import dev.breezes.settlements.infrastructure.rendering.highlight.FoundPetHighlightProvider;
import dev.breezes.settlements.infrastructure.rendering.highlight.TotemHighlightProvider;
import dev.breezes.settlements.infrastructure.rendering.raid.RaidWaveBeamStore;
import dev.breezes.settlements.infrastructure.rendering.toss.ItemTossFlightStore;
import dev.breezes.settlements.infrastructure.rendering.zone.CultivationLilyZoneRevealRenderer;
import dev.breezes.settlements.presentation.ui.book.VillagerBookClientState;
import dev.breezes.settlements.presentation.ui.hud.ClockHudRenderer;
import dev.breezes.settlements.presentation.ui.hud.CrosshairHudRenderer;
import dev.breezes.settlements.presentation.ui.hud.SettlementAnnouncementQueue;
import dev.breezes.settlements.presentation.ui.sync.UiClientState;

@Module
public abstract class ClientLifecycleModule {

    @Binds
    @IntoSet
    abstract ClientSessionResettable uiClientState(UiClientState implementation);

    @Binds
    @IntoSet
    abstract ClientSessionResettable settlementDebugOverlayState(SettlementDebugOverlayState implementation);

    @Binds
    @IntoSet
    abstract ClientSessionResettable totemHighlightProvider(TotemHighlightProvider implementation);

    @Binds
    @IntoSet
    abstract ClientSessionResettable foundPetHighlightProvider(FoundPetHighlightProvider implementation);

    @Binds
    @IntoSet
    abstract ClientSessionResettable crosshairHudRenderer(CrosshairHudRenderer implementation);

    @Binds
    @IntoSet
    abstract ClientSessionResettable clockHudRenderer(ClockHudRenderer implementation);

    @Binds
    @IntoSet
    abstract ClientSessionResettable villageDayTypeClientProjection(VillageDayTypeClientProjection implementation);

    @Binds
    @IntoSet
    abstract ClientSessionResettable cultivationSeedSetClientProjection(CultivationSeedSetClientProjection implementation);

    @Binds
    @IntoSet
    abstract ClientSessionResettable cultivationLilyZoneRevealRenderer(CultivationLilyZoneRevealRenderer implementation);

    @Binds
    @IntoSet
    abstract ClientSessionResettable settlementBorderRenderer(SettlementBorderRenderer implementation);

    @Binds
    @IntoSet
    abstract ClientSessionResettable ballistaAimController(BallistaAimController implementation);

    @Binds
    @IntoSet
    abstract ClientSessionResettable ballistaAimGuideRenderer(BallistaAimGuideRenderer implementation);

    @Binds
    @IntoSet
    abstract ClientSessionResettable flarePlayback(FlarePlayback implementation);

    @Binds
    @IntoSet
    abstract ClientSessionResettable raidWaveBeamStore(RaidWaveBeamStore implementation);

    @Binds
    @IntoSet
    abstract ClientSessionResettable itemTossFlightStore(ItemTossFlightStore implementation);

    @Binds
    @IntoSet
    abstract ClientSessionResettable settlementAnnouncementQueue(SettlementAnnouncementQueue implementation);

    @Binds
    @IntoSet
    abstract ClientSessionResettable villagerBookClientState(VillagerBookClientState implementation);

}
