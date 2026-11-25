package dev.breezes.settlements.application.ai.inference;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * Capability discriminator for requests sent through the shared inference backend transport.
 */
@AllArgsConstructor
@Getter
public enum InferenceCapability {

    // TODO: SIS does not serve this route and the shared contract has no MONOLOGUE folder; drop or reserve it once the
    //  contract decides whether MONOLOGUE exists
    MONOLOGUE("/v1/monologue"),
    PERSONA("/v1/persona"),
    PLAN("/v1/plan"),
    ;

    private final String path;

}
