package dev.breezes.settlements.application.ai.inference;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;

/**
 * Shared protocol constants for the mod-side inference contract.
 */
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class InferenceProtocol {

    public static final int VERSION = 4;

}
