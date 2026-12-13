package dev.breezes.settlements.application.ui.book.day;

/**
 * What the villager is doing while no action runs. Each constant's lowercase name is its translation key suffix.
 * Day wire values are the constants' ordinals, so adding, removing, or reordering constants changes the format.
 */
public enum VillagerDayIdleActivity {

    WORK,
    MEET,
    IDLE,

    /**
     * Resting, not asleep in a bed.
     */
    REST,

    /**
     * Asleep in a bed.
     */
    ASLEEP,

    COMBAT,
    PANIC,
    HIDE,
    PRE_RAID,
    RAID_HIDE,
    RAID_CELEBRATE,

    /**
     * Any activity without a constant of its own.
     */
    OTHER

}
