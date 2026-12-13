package dev.breezes.settlements.domain.ai.planning;

/**
 * A villager's intended activity while no foreground action runs. The PLAN intention values are the constants'
 * names, and Day wire values are their ordinals, so adding, removing, or reordering constants changes the Day format.
 */
public enum BackgroundActivity {

    WORK,

    MEET,

    IDLE,

    REST

}
