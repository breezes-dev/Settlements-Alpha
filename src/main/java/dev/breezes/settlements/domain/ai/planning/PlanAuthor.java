package dev.breezes.settlements.domain.ai.planning;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * The kind of producer that authored a villager's plan. Day wire values are the constants' ordinals, so adding,
 * removing, or reordering constants changes the format.
 */
@AllArgsConstructor
@Getter
public enum PlanAuthor {

    /**
     * The deterministic heuristic planner.
     */
    HEURISTIC(0),

    /**
     * The Settlements Inference Service (SIS).
     */
    SIS(1);

    /**
     * This author's rank, with higher ranks taking precedence.
     */
    private final int rank;

}
