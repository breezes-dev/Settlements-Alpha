package dev.breezes.settlements.application.ai.inference.plan;

import dev.breezes.settlements.infrastructure.config.annotations.BehaviorConfig;
import dev.breezes.settlements.infrastructure.config.annotations.ConfigurationType;
import dev.breezes.settlements.infrastructure.config.annotations.booleans.BooleanConfig;
import dev.breezes.settlements.infrastructure.config.annotations.integers.IntegerConfig;

/**
 * The PLAN capability: villager day plans chosen by SIS. Takes effect only while the SIS master switch and endpoint
 * are set; see {@link dev.breezes.settlements.application.ai.inference.InferenceGate}.
 */
@BehaviorConfig(name = "capability_plan", type = ConfigurationType.INFERENCE)
public record PlanCapabilityConfig(

        @BooleanConfig(
                type = ConfigurationType.INFERENCE,
                identifier = "enabled",
                description = "Ask the Settlements Inference Service (SIS) to choose each villager's daily plan. "
                        + "When off, villagers keep the built-in heuristic day plan and nothing is asked of SIS. "
                        + "Requires [inference] enabled and endpoint_base_url to be set",
                defaultValue = false)
        boolean enabled,

        @IntegerConfig(
                type = ConfigurationType.INFERENCE,
                identifier = "request_deadline_seconds",
                description = "Total time budget in seconds for one daily plan request to SIS.",
                defaultValue = 1200,
                min = 5,
                max = 1200)
        int requestDeadlineSeconds

) {

}
