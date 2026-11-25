package dev.breezes.settlements.domain.ai.execution;

import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.time.CivilTimeOfDay;
import dev.breezes.settlements.domain.time.TimeOfDay;
import dev.breezes.settlements.domain.world.CivilDateTime;
import dev.breezes.settlements.domain.world.WorldCalendar;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ExecutionFeedbackLogTest {

    private static final long CURRENT_CALENDAR_DAY = 10;
    private static final CivilDateTime NOW = noonOf(CURRENT_CALENDAR_DAY);

    @Test
    void snapshotOutcomes_keepsAppendOrder_whenALaterOutcomeEndedEarlier() {
        // Arrange
        ExecutionFeedbackLog log = new ExecutionFeedbackLog();
        ExecutionOutcome beforeRewind = outcomeEndedAt(noonOf(CURRENT_CALENDAR_DAY));
        ExecutionOutcome afterRewind = outcomeEndedAt(noonOf(CURRENT_CALENDAR_DAY - 1));
        log.append(beforeRewind);
        log.append(afterRewind);

        // Act
        List<ExecutionOutcome> snapshot = log.snapshotOutcomes(NOW);

        // Assert
        assertEquals(List.of(beforeRewind, afterRewind), snapshot);
    }

    @Test
    void append_removesTheEarliestAppendedOutcome_whenOneOverTheCountBound() {
        // Arrange
        ExecutionFeedbackLog log = new ExecutionFeedbackLog();
        List<ExecutionOutcome> appended = IntStream.rangeClosed(0, ExecutionFeedbackLog.MAX_RETAINED_OUTCOMES)
                .mapToObj(tick -> outcomeEndedAt(new CivilDateTime(NOW.dayTime() - tick)))
                .toList();

        // Act
        appended.forEach(log::append);

        // Assert
        assertEquals(appended.subList(1, appended.size()), log.snapshotOutcomes(NOW));
    }

    @Test
    void snapshotOutcomes_includesTheEarliestRetainedDay_andExcludesTheTickBeforeIt() {
        // Arrange
        ExecutionFeedbackLog log = new ExecutionFeedbackLog();
        long earliestRetainedCalendarDay = CURRENT_CALENDAR_DAY - (ExecutionFeedbackLog.RETAINED_CALENDAR_DAYS - 1);
        CivilDateTime earliestRetainedMidnight =
                new CivilDateTime(WorldCalendar.absoluteTickForCivil(earliestRetainedCalendarDay, 0));
        ExecutionOutcome endedAtEarliestRetainedMidnight = outcomeEndedAt(earliestRetainedMidnight);
        ExecutionOutcome endedJustBeforeIt = outcomeEndedAt(new CivilDateTime(earliestRetainedMidnight.dayTime() - 1));
        log.append(endedAtEarliestRetainedMidnight);
        log.append(endedJustBeforeIt);

        // Act
        List<ExecutionOutcome> snapshot = log.snapshotOutcomes(NOW);

        // Assert
        assertEquals(List.of(endedAtEarliestRetainedMidnight), snapshot);
    }

    @Test
    void snapshotOutcomes_excludesAnExpiredOutcome_withoutRemovingIt() {
        // Arrange
        ExecutionFeedbackLog log = new ExecutionFeedbackLog();
        CivilDateTime expiredEnd = noonOf(CURRENT_CALENDAR_DAY - ExecutionFeedbackLog.RETAINED_CALENDAR_DAYS);
        ExecutionOutcome expired = outcomeEndedAt(expiredEnd);
        log.append(expired);

        // Act
        List<ExecutionOutcome> snapshotNow = log.snapshotOutcomes(NOW);
        List<ExecutionOutcome> snapshotOnTheExpiredDay = log.snapshotOutcomes(expiredEnd);

        // Assert
        assertEquals(List.of(), snapshotNow);
        assertEquals(List.of(expired), snapshotOnTheExpiredDay);
    }

    @Test
    void snapshotOutcomes_includesAnOutcomeEndingAtNow_andExcludesOneEndingAfterIt() {
        // Arrange
        ExecutionFeedbackLog log = new ExecutionFeedbackLog();
        ExecutionOutcome endedAtNow = outcomeEndedAt(NOW);
        ExecutionOutcome endedBeforeARewind = outcomeEndedAt(new CivilDateTime(NOW.dayTime() + 1));
        log.append(endedAtNow);
        log.append(endedBeforeARewind);

        // Act
        List<ExecutionOutcome> snapshot = log.snapshotOutcomes(NOW);

        // Assert
        assertEquals(List.of(endedAtNow), snapshot);
    }

    @Test
    void snapshotOutcomes_isUnaffectedByLaterAppends() {
        // Arrange
        ExecutionFeedbackLog log = new ExecutionFeedbackLog();
        ExecutionOutcome first = outcomeEndedAt(NOW);
        log.append(first);
        List<ExecutionOutcome> snapshot = log.snapshotOutcomes(NOW);

        // Act
        log.append(outcomeEndedAt(new CivilDateTime(NOW.dayTime() - 1)));

        // Assert
        assertEquals(List.of(first), snapshot);
    }

    private static CivilDateTime noonOf(long calendarDay) {
        int noonCivilTick = CivilTimeOfDay.of(TimeOfDay.AT_12_00).civilTick();
        return new CivilDateTime(WorldCalendar.absoluteTickForCivil(calendarDay, noonCivilTick));
    }

    private static ExecutionOutcome outcomeEndedAt(CivilDateTime endedAt) {
        return ExecutionOutcome.builder()
                .behaviorKey(BehaviorKey.FISHING)
                .origin(ExecutionOrigin.PLANNED_BLOCK_ACTION)
                .endedAt(endedAt)
                .endingReason(ExecutionEndingReason.PRECONDITIONS_FAILED)
                .build();
    }

}
