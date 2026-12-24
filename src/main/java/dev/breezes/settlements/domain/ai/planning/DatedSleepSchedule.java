package dev.breezes.settlements.domain.ai.planning;

import org.apache.commons.lang3.Validate;

/**
 * A sleep schedule and the calendar day it plans.
 *
 * @param calendarDay   the midnight-anchored calendar day the schedule's wake and bedtime fall on
 * @param sleepSchedule the schedule for that day
 */
public record DatedSleepSchedule(long calendarDay, DaySleepSchedule sleepSchedule) {

    public DatedSleepSchedule {
        Validate.notNull(sleepSchedule, "Dated sleep schedule must have a schedule for day %d", calendarDay);
    }

}
