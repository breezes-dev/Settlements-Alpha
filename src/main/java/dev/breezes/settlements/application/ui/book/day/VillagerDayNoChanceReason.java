package dev.breezes.settlements.application.ui.book.day;

/**
 * Why none of a plan's chances is open. Day wire values are the constants' ordinals, so adding, removing, or
 * reordering constants changes the format.
 */
public enum VillagerDayNoChanceReason {

    ASLEEP,
    REST,
    NOT_NOW;

    /**
     * Selects why no chance is open. Sleeping in a bed takes precedence over rest. Returns NOT_NOW when neither
     * applies.
     */
    public static VillagerDayNoChanceReason of(boolean asleepInBed, boolean activityIsRest) {
        if (asleepInBed) {
            return ASLEEP;
        }
        if (activityIsRest) {
            return REST;
        }
        return NOT_NOW;
    }

}
