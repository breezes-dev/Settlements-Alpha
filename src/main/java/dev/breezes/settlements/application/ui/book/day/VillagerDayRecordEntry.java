package dev.breezes.settlements.application.ui.book.day;

/**
 * One entry of a day's record: a deed or a replanning.
 */
public sealed interface VillagerDayRecordEntry permits VillagerDayDeed, VillagerDayReplanning {

}
