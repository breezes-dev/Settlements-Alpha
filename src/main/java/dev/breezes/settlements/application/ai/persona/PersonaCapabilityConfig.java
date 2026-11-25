package dev.breezes.settlements.application.ai.persona;

import dev.breezes.settlements.infrastructure.config.annotations.BehaviorConfig;
import dev.breezes.settlements.infrastructure.config.annotations.ConfigurationType;
import dev.breezes.settlements.infrastructure.config.annotations.booleans.BooleanConfig;
import dev.breezes.settlements.infrastructure.config.annotations.integers.IntegerConfig;

/**
 * The PERSONA capability: villager personas written by SIS. Takes effect only while the SIS master switch
 * and endpoint are set; see {@link dev.breezes.settlements.application.ai.inference.InferenceGate}.
 */
@BehaviorConfig(name = "capability_persona", type = ConfigurationType.INFERENCE)
public record PersonaCapabilityConfig(

        @BooleanConfig(
                type = ConfigurationType.INFERENCE,
                identifier = "enabled",
                description = "Ask the Settlements Inference Service (SIS) to write a persona for each villager that has none yet. "
                        + "When off, nothing is asked of SIS and villagers get no generated persona. "
                        + "Requires [inference] enabled and endpoint_base_url to be set",
                defaultValue = false)
        boolean enabled,

        @IntegerConfig(
                type = ConfigurationType.INFERENCE,
                identifier = "request_deadline_seconds",
                description = "Time budget in seconds for one batch of persona requests to SIS. Generous by default, since nothing waits on it.",
                defaultValue = 300,
                min = 5,
                max = 1200)
        int requestDeadlineSeconds

) {

}
