package dev.breezes.settlements.application.ui.book.day;

/**
 * What the villager is doing at the moment of a progress snapshot: running an action, or in an idle state.
 */
public sealed interface VillagerDayNow permits VillagerDayNowRun, VillagerDayNowIdle {

}
