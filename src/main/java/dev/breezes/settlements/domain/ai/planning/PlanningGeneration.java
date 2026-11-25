package dev.breezes.settlements.domain.ai.planning;

/**
 * Identity of one planning request for a villager: two generations are the same request exactly when they are equal.
 *
 * @param sequence the issuer's number for the request
 */
public record PlanningGeneration(long sequence) {

}
