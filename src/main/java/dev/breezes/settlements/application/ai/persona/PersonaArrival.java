package dev.breezes.settlements.application.ai.persona;

import dev.breezes.settlements.domain.personality.VillagerPersonality;

import java.util.UUID;

/**
 * What one PERSONA exchange concluded, handed from the transport thread to the server thread through one queue. The
 * arrivals of an exchange are enqueued in the order its villagers were answered, and its batch end comes last.
 */
sealed interface PersonaArrival {

    /**
     * SIS wrote the villager a persona.
     *
     * @param personality a ready persona
     */
    record Delivered(UUID villagerId, VillagerPersonality personality) implements PersonaArrival {
    }

    /**
     * The villager has no persona from this exchange, whatever the cause.
     */
    record Failed(UUID villagerId) implements PersonaArrival {
    }

    /**
     * The exchange is over: every villager of it has had its arrival.
     *
     * @param requestId      the id the batch was sent under
     * @param deliveredCount how many villagers of the batch were delivered a persona
     */
    record BatchEnded(UUID requestId, int deliveredCount) implements PersonaArrival {
    }

}
