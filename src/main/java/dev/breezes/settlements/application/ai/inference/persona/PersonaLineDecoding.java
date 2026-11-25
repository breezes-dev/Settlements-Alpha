package dev.breezes.settlements.application.ai.inference.persona;

import dev.breezes.settlements.application.ai.inference.InferenceFailureReasonCode;
import dev.breezes.settlements.domain.personality.VillagerPersonality;

import java.util.UUID;

/**
 * The meaning of one PERSONA response line.
 */
public sealed interface PersonaLineDecoding {

    /**
     * A line that cannot be held to any villager still waiting in the batch, which affects no villager.
     *
     * @param detail why the line was ignored, for logs
     */
    record Ignored(String detail) implements PersonaLineDecoding {
    }

    /**
     * A persona accepted for the villager.
     *
     * @param personality a {@link dev.breezes.settlements.domain.personality.PersonalityStatus#READY} persona
     */
    record Accepted(UUID villagerId, VillagerPersonality personality) implements PersonaLineDecoding {
    }

    /**
     * A line rejected for the villager it names.
     *
     * @param jsonPointer where in the line, as an RFC 6901 JSON Pointer
     * @param detail      what was wrong, for logs
     */
    record Rejected(UUID villagerId, String jsonPointer, String detail) implements PersonaLineDecoding {
    }

    /**
     * A failure line: SIS has no persona for the villager.
     */
    record Failed(UUID villagerId, InferenceFailureReasonCode reasonCode) implements PersonaLineDecoding {
    }

}
