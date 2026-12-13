package dev.breezes.settlements.domain.ai.execution;

import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.world.CivilDateTime;
import dev.breezes.settlements.domain.world.WorldCalendar;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VillagerDayRecordTest {

    private static final long START_DAY = 12;
    private static final CivilDateTime START_MOMENT = at(START_DAY, 3_000);

    @Test
    void startCoverageAt_holdsTheMomentsDayWithCoverageFromIt() {
        // Arrange
        VillagerDayRecord record = new VillagerDayRecord();

        // Act
        record.startCoverageAt(START_MOMENT);

        // Assert
        assertEquals(START_DAY, record.getCalendarDay());
        assertEquals(START_MOMENT, record.getCoverageStart());
        assertFalse(record.isDroppedEarlierEntries());
        assertTrue(record.entries().isEmpty());
    }

    @Test
    void recordEndedAction_recordsADeed_whenABlockActionNeverStarted() {
        // Arrange
        VillagerDayRecord record = startedRecord();
        EndedAction neverStarted = neverStartedAction(ExecutionOrigin.PLANNED_BLOCK_ACTION, at(START_DAY, 6_000));

        // Act
        record.recordEndedAction(neverStarted);

        // Assert
        assertEquals(List.of(new DayRecordDeed(0, neverStarted)), record.entries());
    }

    @ParameterizedTest
    @EnumSource(value = ExecutionOrigin.class, names = {"PLANNED_GAP_FILLING", "SITUATIONAL"})
    void recordEndedAction_changesNothing_whenANonBlockActionNeverStarted(ExecutionOrigin origin) {
        // Arrange
        VillagerDayRecord record = startedRecord();
        int versionBefore = record.getVersion();
        int epochBefore = record.getEpoch();
        long dayBefore = record.getCalendarDay();
        EndedAction neverStarted = neverStartedAction(origin, at(START_DAY + 3, 6_000));

        // Act
        record.recordEndedAction(neverStarted);

        // Assert
        assertTrue(record.entries().isEmpty());
        assertEquals(versionBefore, record.getVersion());
        assertEquals(epochBefore, record.getEpoch());
        assertEquals(dayBefore, record.getCalendarDay());
    }

    @ParameterizedTest
    @EnumSource(ExecutionOrigin.class)
    void recordEndedAction_recordsADeed_whenTheActionStarted(ExecutionOrigin origin) {
        // Arrange
        VillagerDayRecord record = startedRecord();
        EndedAction started = startedAction(origin, at(START_DAY, 6_000));

        // Act
        record.recordEndedAction(started);

        // Assert
        assertEquals(List.of(new DayRecordDeed(0, started)), record.entries());
    }

    @Test
    void recordEndedAction_turnsOverWithWholeCoverage_whenADeedEndsOnALaterDay() {
        // Arrange
        VillagerDayRecord record = startedRecord();
        record.recordEndedAction(startedAction(ExecutionOrigin.SITUATIONAL, at(START_DAY, 5_000)));
        record.recordEndedAction(startedAction(ExecutionOrigin.SITUATIONAL, at(START_DAY, 6_000)));
        int epochBefore = record.getEpoch();
        EndedAction nextDayDeed = startedAction(ExecutionOrigin.SITUATIONAL, at(START_DAY + 1, 100));

        // Act
        record.recordEndedAction(nextDayDeed);

        // Assert
        assertEquals(START_DAY + 1, record.getCalendarDay());
        assertNull(record.getCoverageStart());
        assertTrue(record.getEpoch() > epochBefore);
        assertEquals(List.of(new DayRecordDeed(0, nextDayDeed)), record.entries());
    }

    @Test
    void recordEndedAction_restartsWithCoverageAtTheDeed_whenADeedEndsOnAnEarlierDay() {
        // Arrange
        VillagerDayRecord record = startedRecord();
        record.recordEndedAction(startedAction(ExecutionOrigin.SITUATIONAL, at(START_DAY, 5_000)));
        int epochBefore = record.getEpoch();
        CivilDateTime deedEnd = at(START_DAY - 2, 7_000);
        EndedAction earlierDayDeed = startedAction(ExecutionOrigin.SITUATIONAL, deedEnd);

        // Act
        record.recordEndedAction(earlierDayDeed);

        // Assert
        assertEquals(START_DAY - 2, record.getCalendarDay());
        assertEquals(deedEnd, record.getCoverageStart());
        assertTrue(record.getEpoch() > epochBefore);
        assertEquals(List.of(new DayRecordDeed(0, earlierDayDeed)), record.entries());
    }

    @Test
    void recordEndedAction_restartsAtTheDeed_whenNoDayIsHeldYet() {
        // Arrange
        VillagerDayRecord record = new VillagerDayRecord();
        CivilDateTime deedEnd = at(START_DAY + 5, 2_000);
        EndedAction deed = startedAction(ExecutionOrigin.SITUATIONAL, deedEnd);

        // Act
        record.recordEndedAction(deed);

        // Assert
        assertEquals(START_DAY + 5, record.getCalendarDay());
        assertEquals(deedEnd, record.getCoverageStart());
        assertEquals(List.of(new DayRecordDeed(0, deed)), record.entries());
    }

    @Test
    void recordPlanAdoption_turnsOverWithWholeCoverage_whenAdoptedOnALaterDay() {
        // Arrange
        VillagerDayRecord record = startedRecord();
        record.recordEndedAction(startedAction(ExecutionOrigin.SITUATIONAL, at(START_DAY, 5_000)));
        int epochBefore = record.getEpoch();

        // Act
        record.recordPlanAdoption(at(START_DAY + 1, 200));

        // Assert
        assertEquals(START_DAY + 1, record.getCalendarDay());
        assertNull(record.getCoverageStart());
        assertTrue(record.getEpoch() > epochBefore);
        assertTrue(record.entries().isEmpty());
    }

    @Test
    void recordPlanAdoption_restartsWithCoverageAtTheAdoption_whenAdoptedOnAnEarlierDay() {
        // Arrange
        VillagerDayRecord record = startedRecord();
        int epochBefore = record.getEpoch();
        CivilDateTime adoptedAt = at(START_DAY - 1, 4_000);

        // Act
        record.recordPlanAdoption(adoptedAt);

        // Assert
        assertEquals(START_DAY - 1, record.getCalendarDay());
        assertEquals(adoptedAt, record.getCoverageStart());
        assertTrue(record.getEpoch() > epochBefore);
    }

    @Test
    void recordPlanAdoption_appendsAReplanningAtItsTime_whenTheLastAdoptionFellOnTheSameDay() {
        // Arrange
        VillagerDayRecord record = startedRecord();
        record.recordPlanAdoption(at(START_DAY, 4_000));
        CivilDateTime secondAdoptedAt = at(START_DAY, 9_000);

        // Act
        record.recordPlanAdoption(secondAdoptedAt);

        // Assert
        assertEquals(List.of(new DayRecordReplanning(0, secondAdoptedAt)), record.entries());
    }

    @Test
    void recordPlanAdoption_appendsNothing_forTheFirstAdoptionAfterTheStart() {
        // Arrange
        VillagerDayRecord record = startedRecord();

        // Act
        record.recordPlanAdoption(at(START_DAY, 4_000));

        // Assert
        assertTrue(record.entries().isEmpty());
    }

    @Test
    void recordPlanAdoption_appendsNothing_forANewDaysFirstAdoption() {
        // Arrange
        VillagerDayRecord record = startedRecord();
        record.recordPlanAdoption(at(START_DAY, 4_000));

        // Act
        record.recordPlanAdoption(at(START_DAY + 1, 200));

        // Assert
        assertTrue(record.entries().isEmpty());
    }

    @Test
    void recordPlanAdoption_appendsNoReplanning_whenOnlyAnAdoptionBeforeTheLastFellOnTheSameDay() {
        // Arrange
        VillagerDayRecord record = startedRecord();
        record.recordPlanAdoption(at(START_DAY, 4_000));
        record.recordPlanAdoption(at(START_DAY + 1, 200));

        // Act
        record.recordPlanAdoption(at(START_DAY, 6_000));

        // Assert
        assertEquals(START_DAY, record.getCalendarDay());
        assertTrue(record.entries().isEmpty());
    }

    @Test
    void recordPlanAdoption_keepsItsReplanningAfterTheRestartItCauses_whenTheLastAdoptionFellOnTheSameDay() {
        // Arrange
        VillagerDayRecord record = startedRecord();
        record.recordPlanAdoption(at(START_DAY, 4_000));
        record.recordEndedAction(startedAction(ExecutionOrigin.SITUATIONAL, at(START_DAY + 1, 50)));
        CivilDateTime rewoundAdoption = at(START_DAY, 6_000);

        // Act
        record.recordPlanAdoption(rewoundAdoption);

        // Assert
        assertEquals(START_DAY, record.getCalendarDay());
        assertEquals(rewoundAdoption, record.getCoverageStart());
        assertEquals(List.of(new DayRecordReplanning(0, rewoundAdoption)), record.entries());
    }

    @Test
    void entries_reflectsLaterAppendsAndRejectsWrites() {
        // Arrange
        VillagerDayRecord record = startedRecord();
        List<DayRecordEntry> entries = record.entries();
        EndedAction deed = startedAction(ExecutionOrigin.SITUATIONAL, at(START_DAY, 6_000));

        // Act
        record.recordEndedAction(deed);

        // Assert
        assertEquals(List.of(new DayRecordDeed(0, deed)), entries);
        assertThrows(UnsupportedOperationException.class, entries::clear);
    }

    @Test
    void recordPlanAdoption_appendsNoReplanning_whenADeedAlreadyTurnedTheRecordOverToTheNewDay() {
        // Arrange
        VillagerDayRecord record = startedRecord();
        record.recordPlanAdoption(at(START_DAY, 4_000));
        EndedAction clockJumpDeed = startedAction(ExecutionOrigin.SITUATIONAL, at(START_DAY + 1, 50));
        record.recordEndedAction(clockJumpDeed);

        // Act
        record.recordPlanAdoption(at(START_DAY + 1, 51));

        // Assert
        assertEquals(List.of(new DayRecordDeed(0, clockJumpDeed)), record.entries());
    }

    @Test
    void recordPlanAdoption_remembersTheLastAdoptionDay_throughARestart() {
        // Arrange
        VillagerDayRecord record = startedRecord();
        record.recordPlanAdoption(at(START_DAY, 4_000));
        record.recordEndedAction(startedAction(ExecutionOrigin.SITUATIONAL, at(START_DAY - 1, 8_000)));
        CivilDateTime backOnStartDay = at(START_DAY, 4_500);

        // Act
        record.recordPlanAdoption(backOnStartDay);

        // Assert
        assertEquals(List.of(new DayRecordReplanning(0, backOnStartDay)), record.entries());
    }

    @Test
    void append_dropsTheOldestEntryAndKeepsTheOtherSequences_whenOnePastTheBound() {
        // Arrange
        VillagerDayRecord record = startedRecord();

        // Act
        for (int i = 0; i <= VillagerDayRecord.MAX_ENTRIES; i++) {
            record.recordEndedAction(startedAction(ExecutionOrigin.SITUATIONAL, at(START_DAY, 5_000 + i)));
        }

        // Assert
        List<DayRecordEntry> entries = record.entries();

        assertEquals(VillagerDayRecord.MAX_ENTRIES, entries.size());
        assertTrue(record.isDroppedEarlierEntries());
        assertEquals(1, record.firstSequence());
        for (int i = 0; i < entries.size(); i++) {
            assertEquals(i + 1, entries.get(i).sequence());
        }
    }

    @Test
    void firstSequence_isZero_whenNothingWasDropped() {
        // Arrange
        VillagerDayRecord record = startedRecord();
        record.recordEndedAction(startedAction(ExecutionOrigin.SITUATIONAL, at(START_DAY, 5_000)));
        record.recordEndedAction(startedAction(ExecutionOrigin.SITUATIONAL, at(START_DAY, 5_100)));

        // Act, Assert
        assertEquals(0, record.firstSequence());
        assertFalse(record.isDroppedEarlierEntries());
    }

    @Test
    void turnover_clearsTheDroppedFlagAndRestartsSequences_afterEntriesWereDropped() {
        // Arrange
        VillagerDayRecord record = startedRecord();
        for (int i = 0; i <= VillagerDayRecord.MAX_ENTRIES; i++) {
            record.recordEndedAction(startedAction(ExecutionOrigin.SITUATIONAL, at(START_DAY, 5_000 + i)));
        }

        // Act
        record.recordEndedAction(startedAction(ExecutionOrigin.SITUATIONAL, at(START_DAY + 1, 10)));

        // Assert
        assertFalse(record.isDroppedEarlierEntries());
        assertEquals(0, record.firstSequence());
        assertEquals(0, record.entries().get(0).sequence());
    }

    @Test
    void version_risesOnEveryChange_andEpochOnlyOnStartTurnoverAndRestart() {
        // Arrange
        VillagerDayRecord record = new VillagerDayRecord();
        int version = record.getVersion();
        int epoch = record.getEpoch();

        // Act, Assert
        record.startCoverageAt(START_MOMENT);
        assertTrue(record.getVersion() > version);
        assertTrue(record.getEpoch() > epoch);
        version = record.getVersion();
        epoch = record.getEpoch();

        record.recordEndedAction(startedAction(ExecutionOrigin.SITUATIONAL, at(START_DAY, 5_000)));
        assertTrue(record.getVersion() > version);
        assertEquals(epoch, record.getEpoch());
        version = record.getVersion();

        record.recordPlanAdoption(at(START_DAY, 5_100));
        assertEquals(version, record.getVersion());
        record.recordPlanAdoption(at(START_DAY, 5_200));
        assertTrue(record.getVersion() > version);
        assertEquals(epoch, record.getEpoch());
        version = record.getVersion();

        record.recordEndedAction(startedAction(ExecutionOrigin.SITUATIONAL, at(START_DAY + 1, 5)));
        assertTrue(record.getVersion() > version);
        assertTrue(record.getEpoch() > epoch);
        version = record.getVersion();
        epoch = record.getEpoch();

        record.recordEndedAction(startedAction(ExecutionOrigin.SITUATIONAL, at(START_DAY - 1, 5)));
        assertTrue(record.getVersion() > version);
        assertTrue(record.getEpoch() > epoch);
    }

    @Test
    void version_risesOnceForTheAppendThatDropsAnEntry() {
        // Arrange
        VillagerDayRecord record = startedRecord();
        for (int i = 0; i < VillagerDayRecord.MAX_ENTRIES; i++) {
            record.recordEndedAction(startedAction(ExecutionOrigin.SITUATIONAL, at(START_DAY, 5_000 + i)));
        }
        int versionBefore = record.getVersion();

        // Act
        record.recordEndedAction(startedAction(ExecutionOrigin.SITUATIONAL, at(START_DAY, 20_000)));

        // Assert
        assertEquals(versionBefore + 1, record.getVersion());
    }

    @Test
    void isHeldFor_isFalseForEveryDay_beforeAnyStart() {
        // Arrange
        VillagerDayRecord record = new VillagerDayRecord();

        // Act, Assert
        assertFalse(record.isHeldFor(START_DAY));
        assertFalse(record.isHeldFor(0));
    }

    @Test
    void isHeldFor_isTrueOnlyForTheHeldDay() {
        // Arrange
        VillagerDayRecord record = startedRecord();

        // Act, Assert
        assertTrue(record.isHeldFor(START_DAY));
        assertFalse(record.isHeldFor(START_DAY + 1));
        assertFalse(record.isHeldFor(START_DAY - 1));
    }

    private static VillagerDayRecord startedRecord() {
        VillagerDayRecord record = new VillagerDayRecord();
        record.startCoverageAt(START_MOMENT);
        return record;
    }

    private static CivilDateTime at(long calendarDay, int civilTick) {
        return new CivilDateTime(WorldCalendar.absoluteTickForCivil(calendarDay, civilTick));
    }

    private static EndedAction startedAction(ExecutionOrigin origin, CivilDateTime endedAt) {
        return endedAction(origin, ExecutionEndingReason.COMPLETED, new CivilDateTime(endedAt.dayTime() - 10), endedAt);
    }

    private static EndedAction neverStartedAction(ExecutionOrigin origin, CivilDateTime endedAt) {
        return endedAction(origin, ExecutionEndingReason.PRECONDITIONS_FAILED, null, endedAt);
    }

    private static EndedAction endedAction(ExecutionOrigin origin,
                                           ExecutionEndingReason reason,
                                           CivilDateTime startedAt,
                                           CivilDateTime endedAt) {
        boolean situational = origin == ExecutionOrigin.SITUATIONAL;
        ExecutionOutcome outcome = ExecutionOutcome.builder()
                .behaviorKey(BehaviorKey.FISHING)
                .origin(origin)
                .situationalTier(situational ? SituationalTier.REACTIVE : null)
                .startedAt(startedAt)
                .endedAt(endedAt)
                .endingReason(reason)
                .build();
        return EndedAction.builder()
                .outcome(outcome)
                .reason("")
                .installationSerial(situational ? EndedAction.NO_INSTALLATION_SERIAL : 1)
                .build();
    }

}
