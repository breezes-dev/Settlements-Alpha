package dev.breezes.settlements.application.ai.inference;

import dev.breezes.settlements.application.ai.dialogue.MonologueCapabilityConfig;
import dev.breezes.settlements.application.ai.inference.plan.PlanCapabilityConfig;
import dev.breezes.settlements.application.ai.persona.PersonaCapabilityConfig;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import lombok.Getter;

import java.util.EnumSet;
import java.util.Set;

/**
 * Decides, per capability, whether the Settlements Inference Service (SIS) is used this session.
 * <p>
 * A capability is on only when the master switch is on, an endpoint is set, and the capability's own switch is on.
 * The configuration is read once at server start, so each answer is fixed at construction and safe to read every
 * tick. Registration seams consult this class rather than deriving their own check.
 */
@Singleton
public final class InferenceGate {

    /**
     * The state of the shared {@code [inference]} section, independent of any capability's own switch.
     */
    public enum MasterSwitchState {

        /**
         * The master switch is off.
         */
        DISABLED,

        /**
         * The master switch is on, but no endpoint is set.
         */
        MISSING_ENDPOINT,

        /**
         * The master switch is on, and an endpoint is set.
         */
        ENDPOINT_CONFIGURED

    }

    @Getter
    private final MasterSwitchState masterSwitchState;

    /**
     * Capabilities whose own switch is on, whatever the master switch state.
     */
    private final Set<InferenceCapability> switchedOnCapabilities = EnumSet.noneOf(InferenceCapability.class);

    @Inject
    InferenceGate(InferenceConfig inferenceConfig,
                  MonologueCapabilityConfig monologueConfig,
                  PlanCapabilityConfig planConfig,
                  PersonaCapabilityConfig personaConfig) {
        if (!inferenceConfig.enabled()) {
            this.masterSwitchState = MasterSwitchState.DISABLED;
        } else if (!inferenceConfig.hasEndpoint()) {
            this.masterSwitchState = MasterSwitchState.MISSING_ENDPOINT;
        } else {
            this.masterSwitchState = MasterSwitchState.ENDPOINT_CONFIGURED;
        }

        if (monologueConfig.enabled()) {
            this.switchedOnCapabilities.add(InferenceCapability.MONOLOGUE);
        }
        if (planConfig.enabled()) {
            this.switchedOnCapabilities.add(InferenceCapability.PLAN);
        }
        if (personaConfig.enabled()) {
            this.switchedOnCapabilities.add(InferenceCapability.PERSONA);
        }
    }

    public boolean isEnabled(InferenceCapability capability) {
        // Check the master switch on every read, so a capability's own switch can never turn SIS on alone
        return this.masterSwitchState == MasterSwitchState.ENDPOINT_CONFIGURED
                && this.switchedOnCapabilities.contains(capability);
    }

    /**
     * True when at least one capability is on, so the shared transport is in use.
     */
    public boolean isAnyCapabilityEnabled() {
        return this.masterSwitchState == MasterSwitchState.ENDPOINT_CONFIGURED && !this.switchedOnCapabilities.isEmpty();
    }

}
