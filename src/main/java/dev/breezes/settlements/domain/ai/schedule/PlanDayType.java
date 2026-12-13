package dev.breezes.settlements.domain.ai.schedule;

/**
 * The type of day in the village's work rhythm. Day wire values are the constants' ordinals, so adding, removing,
 * or reordering constants changes the format.
 */
public enum PlanDayType {

    /**
     * Similar concept to weekdays
     */
    WORK_DAY,

    /**
     * Similar concept to weekends
     */
    REST_DAY,
    ;

}
