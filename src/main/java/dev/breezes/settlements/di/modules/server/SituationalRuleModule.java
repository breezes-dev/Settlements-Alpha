package dev.breezes.settlements.di.modules.server;

import dagger.Binds;
import dagger.Module;
import dagger.Provides;
import dagger.multibindings.IntoSet;
import dev.breezes.settlements.application.ai.situational.BindVexesSituationalRule;
import dev.breezes.settlements.application.ai.situational.ChartRaidersSituationalRule;
import dev.breezes.settlements.application.ai.situational.CodeOwnedSituationalRule;
import dev.breezes.settlements.application.ai.situational.CollectDemandedItemSituationalRule;
import dev.breezes.settlements.application.ai.situational.CombatSituationalRule;
import dev.breezes.settlements.application.ai.situational.CourtshipAcceptSituationalRule;
import dev.breezes.settlements.application.ai.situational.CriticalHungerSituationalRule;
import dev.breezes.settlements.application.ai.situational.DonateEmeraldsIntentionRule;
import dev.breezes.settlements.application.ai.situational.IntentionSituationalRule;
import dev.breezes.settlements.application.ai.situational.MarkRaidWaveSituationalRule;
import dev.breezes.settlements.application.ai.situational.NamePetSituationalRule;
import dev.breezes.settlements.application.ai.situational.PetAnimalIntentionRule;
import dev.breezes.settlements.application.ai.situational.RepairIronGolemPeacetimeSituationalRule;
import dev.breezes.settlements.application.ai.situational.RepairIronGolemPreRaidSituationalRule;
import dev.breezes.settlements.application.ai.situational.RetrieveProjectilesSituationalRule;
import dev.breezes.settlements.application.ai.situational.SituationalRule;
import dev.breezes.settlements.application.ai.situational.ThrowPotionsIntentionRule;
import dev.breezes.settlements.application.ai.situational.TradeAcceptSituationalRule;
import dev.breezes.settlements.application.ai.situational.TradeInitiateSituationalRule;

import java.util.List;

@Module
public abstract class SituationalRuleModule {

    @Binds
    @IntoSet
    abstract IntentionSituationalRule petAnimalIntentionRule(PetAnimalIntentionRule rule);

    @Binds
    @IntoSet
    abstract IntentionSituationalRule donateEmeraldsIntentionRule(DonateEmeraldsIntentionRule rule);

    @Binds
    @IntoSet
    abstract IntentionSituationalRule throwPotionsIntentionRule(ThrowPotionsIntentionRule rule);

    /**
     * Every code-owned rule in ranked order for evaluation, highest {@link SituationalRule#tier()} first.
     * Within a tier, a rule ahead in the list is preferred over one behind it whenever both request an action.
     */
    @Provides
    static List<CodeOwnedSituationalRule> codeOwnedSituationalRules(CombatSituationalRule combat,
                                                                    ChartRaidersSituationalRule chartRaiders,
                                                                    MarkRaidWaveSituationalRule markRaidWave,
                                                                    BindVexesSituationalRule bindVexes,
                                                                    RepairIronGolemPreRaidSituationalRule repairIronGolemPreRaid,
                                                                    CourtshipAcceptSituationalRule courtshipAccept,
                                                                    TradeAcceptSituationalRule tradeAccept,
                                                                    CriticalHungerSituationalRule criticalHunger,
                                                                    CollectDemandedItemSituationalRule collectDemandedItem,
                                                                    RetrieveProjectilesSituationalRule retrieveProjectiles,
                                                                    TradeInitiateSituationalRule tradeInitiate,
                                                                    RepairIronGolemPeacetimeSituationalRule repairIronGolemPeacetime,
                                                                    NamePetSituationalRule namePet) {
        return List.of(
                combat,
                chartRaiders,
                markRaidWave,
                bindVexes,
                repairIronGolemPreRaid,
                courtshipAccept,
                tradeAccept,
                criticalHunger,
                collectDemandedItem,
                retrieveProjectiles,
                tradeInitiate,
                repairIronGolemPeacetime,
                namePet
        );
    }

}
