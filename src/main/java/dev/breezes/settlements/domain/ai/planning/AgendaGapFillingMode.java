package dev.breezes.settlements.domain.ai.planning;

/**
 * The strategy for filling an agenda block's spare time. Day wire values are the constants' ordinals, so adding,
 * removing, or reordering constants changes the format.
 */
public enum AgendaGapFillingMode {
    AMBIENT, REPEAT_SEQUENCE, WEIGHTED_RANDOM
}
