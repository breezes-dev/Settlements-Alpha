package dev.breezes.settlements.application.ai.trading;

import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.infrastructure.config.annotations.BehaviorConfig;
import dev.breezes.settlements.infrastructure.config.annotations.ConfigurationType;
import dev.breezes.settlements.infrastructure.config.annotations.integers.IntegerConfig;

/**
 * Timing and negotiation settings for villager trades.
 */
@BehaviorConfig(name = "trading", type = ConfigurationType.BEHAVIOR)
public record TradingConfig(

        @IntegerConfig(type = ConfigurationType.BEHAVIOR,
                identifier = "seller_scan_interval_seconds",
                description = "How often, in seconds, a villager looks for a nearby villager who sells an item it wants.",
                defaultValue = 30,
                min = 10)
        int sellerScanIntervalSeconds,

        @IntegerConfig(type = ConfigurationType.BEHAVIOR,
                identifier = "max_negotiation_rounds",
                description = "Maximum number of negotiation rounds before villagers walk away.",
                defaultValue = 10,
                min = 1)
        int maxNegotiationRounds,

        @IntegerConfig(type = ConfigurationType.BEHAVIOR,
                identifier = "invite_timeout_seconds",
                description = "Seconds before an unanswered trade invite expires.",
                defaultValue = 10,
                min = 1)
        int inviteTimeoutSeconds,

        @IntegerConfig(type = ConfigurationType.BEHAVIOR,
                identifier = "negotiation_round_duration_seconds",
                description = "Seconds spent on each negotiation round.",
                defaultValue = 5,
                min = 1)
        int negotiationRoundDurationSeconds,

        @IntegerConfig(type = ConfigurationType.BEHAVIOR,
                identifier = "opening_offer_duration_seconds",
                description = "Seconds spent presenting the opening offer.",
                defaultValue = 2,
                min = 1)
        int openingOfferDurationSeconds,

        @IntegerConfig(type = ConfigurationType.BEHAVIOR,
                identifier = "walkaway_duration_seconds",
                description = "Seconds spent on the walk-away phase before the session closes.",
                defaultValue = 1,
                min = 1)
        int walkawayDurationSeconds

) {

    public ClockTicks negotiationRoundDuration() {
        return ClockTicks.seconds(this.negotiationRoundDurationSeconds);
    }

    public ClockTicks openingOfferDuration() {
        return ClockTicks.seconds(this.openingOfferDurationSeconds);
    }

    public ClockTicks walkawayDuration() {
        return ClockTicks.seconds(this.walkawayDurationSeconds);
    }

}
