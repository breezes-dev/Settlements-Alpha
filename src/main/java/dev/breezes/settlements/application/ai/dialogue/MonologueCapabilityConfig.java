package dev.breezes.settlements.application.ai.dialogue;

import dev.breezes.settlements.infrastructure.config.annotations.BehaviorConfig;
import dev.breezes.settlements.infrastructure.config.annotations.ConfigurationType;
import dev.breezes.settlements.infrastructure.config.annotations.booleans.BooleanConfig;
import dev.breezes.settlements.infrastructure.config.annotations.integers.IntegerConfig;

/**
 * The MONOLOGUE capability: villager dialogue lines written by SIS. Takes effect only while the SIS master switch and
 * endpoint are set; see {@link dev.breezes.settlements.application.ai.inference.InferenceGate}.
 */
@BehaviorConfig(name = "capability_monologue", type = ConfigurationType.INFERENCE)
public record MonologueCapabilityConfig(

        @BooleanConfig(
                type = ConfigurationType.INFERENCE,
                identifier = "enabled",
                description = "Ask the Settlements Inference Service (SIS) to write dialogue lines for villagers each evening. "
                        + "When off, villagers speak only the built-in scripted lines and nothing is asked of SIS. "
                        + "Requires [inference] enabled and endpoint_base_url to be set",
                defaultValue = false)
        boolean enabled,

        @IntegerConfig(
                type = ConfigurationType.INFERENCE,
                identifier = "request_deadline_seconds",
                description = "Total time budget in seconds for one evening dialogue request to SIS, covering all villagers in it.",
                defaultValue = 60,
                min = 5,
                max = 300)
        int requestDeadlineSeconds,

        @IntegerConfig(
                type = ConfigurationType.INFERENCE,
                identifier = "pack_lines_per_villager",
                description = "How many candidate dialogue lines SIS is asked to write per villager each evening.",
                defaultValue = 12,
                min = 1,
                max = 50)
        int packLinesPerVillager

) {

}
