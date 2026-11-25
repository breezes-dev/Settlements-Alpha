package dev.breezes.settlements.application.ai.inference;

import dev.breezes.settlements.application.ai.dialogue.MonologueCapabilityConfig;
import dev.breezes.settlements.application.ai.inference.InferenceGate.MasterSwitchState;
import dev.breezes.settlements.application.ai.inference.plan.PlanCapabilityConfig;
import dev.breezes.settlements.application.ai.persona.PersonaCapabilityConfig;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InferenceGateTest {

    private static final String ENDPOINT = "http://127.0.0.1:12345";
    private static final int ANY_DEADLINE_SECONDS = 60;
    private static final int ANY_PACK_LINES = 1;

    @Test
    void isEnabled_whenMasterOff_isOffForEveryCapabilityEvenWithOwnFlagOn() {
        // Arrange
        InferenceGate gate = gateFor(false, ENDPOINT, EnumSet.allOf(InferenceCapability.class));

        // Act & Assert
        assertEquals(MasterSwitchState.DISABLED, gate.getMasterSwitchState());
        for (InferenceCapability capability : InferenceCapability.values()) {
            assertFalse(gate.isEnabled(capability), capability.name());
        }
        assertFalse(gate.isAnyCapabilityEnabled());
    }

    @Test
    void isEnabled_whenEndpointBlank_isOffForEveryCapabilityEvenWithOwnFlagOn() {
        // Arrange
        InferenceGate gate = gateFor(true, "", EnumSet.allOf(InferenceCapability.class));

        // Act & Assert
        assertEquals(MasterSwitchState.MISSING_ENDPOINT, gate.getMasterSwitchState());
        for (InferenceCapability capability : InferenceCapability.values()) {
            assertFalse(gate.isEnabled(capability), capability.name());
        }
        assertFalse(gate.isAnyCapabilityEnabled());
    }

    @Test
    void isEnabled_whenMasterAndEndpointSet_followsEachCapabilitysOwnFlag() {
        for (InferenceCapability onlyEnabled : InferenceCapability.values()) {
            // Arrange
            InferenceGate gate = gateFor(true, ENDPOINT, EnumSet.of(onlyEnabled));

            // Act & Assert
            assertEquals(MasterSwitchState.ENDPOINT_CONFIGURED, gate.getMasterSwitchState());
            for (InferenceCapability capability : InferenceCapability.values()) {
                assertEquals(capability == onlyEnabled, gate.isEnabled(capability),
                        capability + " with only " + onlyEnabled + " on");
            }
            assertTrue(gate.isAnyCapabilityEnabled());
        }
    }

    @Test
    void isEnabled_whenMasterAndEndpointSetButNoCapabilityOn_isOffForEveryCapability() {
        // Arrange
        InferenceGate gate = gateFor(true, ENDPOINT, EnumSet.noneOf(InferenceCapability.class));

        // Act & Assert
        assertEquals(MasterSwitchState.ENDPOINT_CONFIGURED, gate.getMasterSwitchState());
        for (InferenceCapability capability : InferenceCapability.values()) {
            assertFalse(gate.isEnabled(capability), capability.name());
        }
        assertFalse(gate.isAnyCapabilityEnabled());
    }

    private static InferenceGate gateFor(boolean master, String endpoint, Set<InferenceCapability> enabledCapabilities) {
        InferenceConfig inferenceConfig = new InferenceConfig(master, endpoint, "", "en_us");
        return new InferenceGate(
                inferenceConfig,
                new MonologueCapabilityConfig(enabledCapabilities.contains(InferenceCapability.MONOLOGUE),
                        ANY_DEADLINE_SECONDS, ANY_PACK_LINES),
                new PlanCapabilityConfig(enabledCapabilities.contains(InferenceCapability.PLAN), ANY_DEADLINE_SECONDS),
                new PersonaCapabilityConfig(enabledCapabilities.contains(InferenceCapability.PERSONA), ANY_DEADLINE_SECONDS));
    }

}
