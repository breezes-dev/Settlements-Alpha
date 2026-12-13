package dev.breezes.settlements.application.ui.book.day;

import dev.breezes.settlements.domain.world.CivilDateTime;
import lombok.Builder;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nullable;
import java.util.List;

/**
 * A villager's recorded deeds and replannings for one calendar day, with every behavior index referring to its
 * own table of unique behavior keys. Deed ends, replanning times, and any coverage start fall on that day.
 *
 * @param planSerial            the positive installation serial of today's plan, or zero if there is no plan today.
 *                              A deed attributed to today's plan requires a positive serial.
 * @param epoch                 nonnegative identifier distinguishing separate recordings of the same day
 * @param coverageStartedAt     when recording began, or null when coverage is whole or unstated
 * @param droppedEarlierEntries whether earlier entries were dropped to stay within the limit, true exactly when
 *                              the first sequence is positive
 * @param firstSequence         the first retained entry's nonnegative sequence number. Each following entry takes
 *                              the next number, and the last entry's number fits in an int.
 * @param entries               entries in append order, at most {@link VillagerDayLimits#MAX_RECORD_ENTRIES}, copied
 *                              into an immutable list
 * @param behaviors             the behaviors the entries name, at most {@link VillagerDayLimits#MAX_RECORD_BEHAVIORS},
 *                              copied into an immutable list
 */
@Builder
public record VillagerDayRecordSnapshot(
        int planSerial,
        long calendarDay,
        int epoch,
        @Nullable CivilDateTime coverageStartedAt,
        boolean droppedEarlierEntries,
        int firstSequence,
        List<VillagerDayRecordEntry> entries,
        List<VillagerDayBehavior> behaviors
) {

    public VillagerDayRecordSnapshot {
        Validate.isTrue(planSerial >= 0, "Day record plan serial must not be negative");
        Validate.isTrue(epoch >= 0, "Day record epoch must not be negative");
        Validate.isTrue(firstSequence >= 0, "Day record first sequence must not be negative");
        Validate.noNullElements(entries, "Day record entries must not contain null");
        Validate.noNullElements(behaviors, "Day record behaviors must not contain null");
        Validate.isTrue(entries.size() <= VillagerDayLimits.MAX_RECORD_ENTRIES,
                "Day record must have at most %d entries, not %d",
                VillagerDayLimits.MAX_RECORD_ENTRIES, entries.size());
        Validate.isTrue(behaviors.size() <= VillagerDayLimits.MAX_RECORD_BEHAVIORS,
                "Day record must have at most %d behaviors, not %d",
                VillagerDayLimits.MAX_RECORD_BEHAVIORS, behaviors.size());
        Validate.isTrue(droppedEarlierEntries == (firstSequence > 0),
                "Day record must have dropped earlier entries exactly when its first sequence is positive");
        Validate.isTrue(!entries.isEmpty() || firstSequence == 0,
                "Day record without entries must have first sequence zero, not %d", firstSequence);
        Validate.isTrue(entries.isEmpty() || firstSequence + (long) entries.size() - 1 <= Integer.MAX_VALUE,
                "Day record last entry sequence must fit in an int, not first sequence %d with %d entries",
                firstSequence, entries.size());
        Validate.isTrue(coverageStartedAt == null || coverageStartedAt.calendarDay() == calendarDay,
                "Day record coverage start must be on the record's calendar day %d", calendarDay);
        Validate.isTrue(behaviors.stream().map(VillagerDayBehavior::behaviorKey).distinct().count() == behaviors.size(),
                "Day record behavior table must not repeat a behavior key");
        for (VillagerDayRecordEntry entry : entries) {
            CivilDateTime entryTime = switch (entry) {
                case VillagerDayDeed deed -> deed.endedAt();
                case VillagerDayReplanning replanning -> replanning.adoptedAt();
            };
            Validate.isTrue(entryTime.calendarDay() == calendarDay,
                    "Day record entry time must be on the record's calendar day %d, not %d",
                    calendarDay, entryTime.calendarDay());
            if (entry instanceof VillagerDayDeed deed) {
                Validate.isTrue(deed.behaviorIndex() < behaviors.size(),
                        "Day record deed behavior index %d is outside its table of %d behaviors",
                        deed.behaviorIndex(), behaviors.size());
                Validate.isTrue(!deed.belongsToTodaysPlan() || planSerial > 0,
                        "Day record deed must not belong to today's installed plan without a plan serial");
            }
        }
        entries = List.copyOf(entries);
        behaviors = List.copyOf(behaviors);
    }

}
