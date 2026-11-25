package dev.breezes.settlements.application.ai.inference;

import com.google.gson.JsonElement;

import java.util.UUID;

/**
 * What the line envelope of one response line says, before a capability reads its result.
 */
public sealed interface InferenceLineClassification {

    /**
     * A line that cannot be held to any villager of the batch, which affects no villager.
     *
     * @param detail why the line was ignored, for logs
     */
    record Ignored(String detail) implements InferenceLineClassification {
    }

    /**
     * A line for a villager of the batch that breaks the envelope.
     *
     * @param jsonPointer where in the line, as an RFC 6901 JSON Pointer
     * @param detail      what was wrong, for logs
     */
    record Rejected(UUID villagerId, String jsonPointer, String detail) implements InferenceLineClassification {
    }

    /**
     * A failure line: SIS has no result for the villager.
     */
    record Failed(UUID villagerId, InferenceFailureReasonCode reasonCode) implements InferenceLineClassification {
    }

    /**
     * A result line, whose result the capability still has to read.
     *
     * @param result the line's member for the capability's result, never JSON null
     */
    record Result(UUID villagerId, JsonElement result) implements InferenceLineClassification {
    }

}
