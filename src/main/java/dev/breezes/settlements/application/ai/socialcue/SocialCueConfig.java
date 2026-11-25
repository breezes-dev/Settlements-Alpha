package dev.breezes.settlements.application.ai.socialcue;

import dev.breezes.settlements.infrastructure.config.annotations.BehaviorConfig;
import dev.breezes.settlements.infrastructure.config.annotations.ConfigurationType;
import dev.breezes.settlements.infrastructure.config.annotations.doubles.DoubleConfig;
import dev.breezes.settlements.infrastructure.config.annotations.integers.IntegerConfig;
import dev.breezes.settlements.infrastructure.config.annotations.strings.StringConfig;

/**
 * Cadence and range knobs for the social cue lane: the ambient chatter cooldown, the gossip cadence and range, and
 * the charisma curve every cue's cooldown is scaled through.
 * <p>
 * These live in {@code general.toml} rather than {@code inference.toml} because the cues they tune run whether or not
 * SIS is enabled.
 */
@BehaviorConfig(name = "social_cue", type = ConfigurationType.GENERAL)
public record SocialCueConfig(

        @IntegerConfig(
                type = ConfigurationType.GENERAL,
                identifier = "villager_chatter_cooldown_seconds",
                description = "Base cooldown, before charisma and jitter, between ambient villager chatter bubbles",
                defaultValue = 120,
                min = 5,
                max = 86_400)
        int villagerChatterCooldownSeconds,

        @DoubleConfig(
                type = ConfigurationType.GENERAL,
                identifier = "social_cue_low_charisma_cooldown_multiplier",
                description = "Cooldown multiplier applied at CHARISMA=0.0 before jitter; larger values make low-CHA villagers quieter",
                defaultValue = 4.0,
                min = 0.01,
                max = 100.0)
        double socialCueLowCharismaCooldownMultiplier,

        @DoubleConfig(
                type = ConfigurationType.GENERAL,
                identifier = "social_cue_high_charisma_cooldown_multiplier",
                description = "Cooldown multiplier applied at CHARISMA=1.0 before jitter; smaller values make high-CHA villagers more talkative",
                defaultValue = 0.5,
                min = 0.01,
                max = 100.0)
        double socialCueHighCharismaCooldownMultiplier,

        @DoubleConfig(
                type = ConfigurationType.GENERAL,
                identifier = "social_cue_cooldown_jitter_fraction",
                description = "Random per-cue cooldown jitter half-width; 0.25 means each completed cue varies by +/-25% after charisma scaling",
                defaultValue = 0.25,
                min = 0.0,
                max = 1.0)
        double socialCueCooldownJitterFraction,

        @StringConfig(
                type = ConfigurationType.GENERAL,
                identifier = "social_cue_charisma_cooldown_scaling",
                description = "How CHARISMA maps between low/high cooldown multipliers. Supported values: linear, exponential",
                defaultValue = "exponential")
        String socialCueCharismaCooldownScaling,

        @IntegerConfig(
                type = ConfigurationType.GENERAL,
                identifier = "gossip_max_distance_squared",
                description = "Maximum squared block distance between two villagers for gossip to be possible",
                defaultValue = 25,
                min = 4,
                max = 400)
        int gossipMaxDistanceSquared,

        @IntegerConfig(
                type = ConfigurationType.GENERAL,
                identifier = "gossip_initiate_cooldown_seconds",
                description = "Base cooldown, before charisma and jitter, between attempts by one villager to initiate gossip",
                defaultValue = 120,
                min = 5,
                max = 86_400)
        int gossipInitiateCooldownSeconds,

        @IntegerConfig(
                type = ConfigurationType.GENERAL,
                identifier = "gossip_accept_cooldown_seconds",
                description = "Base cooldown, before charisma and jitter, between gossip accept cues for one villager",
                defaultValue = 10,
                min = 1,
                max = 86_400)
        int gossipAcceptCooldownSeconds,

        @IntegerConfig(
                type = ConfigurationType.GENERAL,
                identifier = "gossip_target_cooldown_seconds",
                description = "Exact per-receiver cooldown after one villager initiates gossip with another villager",
                defaultValue = 300,
                min = 5,
                max = 86_400)
        int gossipTargetCooldownSeconds

) {

}
