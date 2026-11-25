package dev.breezes.settlements.domain.ai.execution;

/**
 * Attribution for an agenda occurrence whose start window expired before it started.
 */
public enum StartWindowExpiryCause {

    /**
     * Expiry attributed to planned work from an earlier block or its break. Also used when no other blocker is
     * identified.
     */
    EARLIER_PLANNED_WORK,

    /**
     * A situational action, including a standing rule or duty, is installed, or its minimum break is active, when
     * expiry is observed.
     */
    ANOTHER_ADMITTED_ACTION,

    /**
     * The villager was responding to danger, a raid phase, or a bell when expiry is observed, so its activity excluded
     * planned work. Night sleep at the bedtime never counts.
     */
    ACTIVITY_EXCLUDED_PLANNED_WORK,

    /**
     * The occurrence's block never became current because it had no time within the villager's exact waking window.
     */
    OUTSIDE_WAKING_WINDOW,

    /**
     * The clock passed the block's start window before the block became current, even though the block overlapped the
     * villager's exact waking window.
     */
    CLOCK_ADVANCED_PAST_BLOCK

}
