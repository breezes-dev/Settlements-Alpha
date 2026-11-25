package dev.breezes.settlements.domain.ai.schedule;

import dev.breezes.settlements.domain.ai.planning.DayPlanActivityContext;
import dev.breezes.settlements.domain.entities.VillagerProfessionKey;
import dev.breezes.settlements.domain.time.CivilTime;
import dev.breezes.settlements.domain.time.TimeOfDay;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BackgroundActivityRhythmTest {

    private static final double NEUTRAL_WILL = 0.5;
    private static final int WAKE = TimeOfDay.AT_07_00.getCivilTick();
    private static final int BEDTIME = TimeOfDay.AT_19_00.getCivilTick();

    @Test
    void workDay_dividesTheWakingWindowIntoIdleThenWorkThenMeet() {
        // Arrange
        BackgroundActivityRhythm rhythm = derive(workerProfile(), PlanDayType.WORK_DAY, NEUTRAL_WILL);

        // Act
        List<DayPlanActivityContext> contexts = contextsInOrder(rhythm, WAKE, BEDTIME);

        // Assert
        assertEquals(List.of(DayPlanActivityContext.IDLE, DayPlanActivityContext.WORK, DayPlanActivityContext.MEET), contexts);
    }

    @Test
    void stretches_areHalfOpen_atTheirBoundaries() {
        // Arrange
        BackgroundActivityRhythm rhythm = derive(workerProfile(), PlanDayType.WORK_DAY, NEUTRAL_WILL);

        // Act, Assert
        assertEquals(DayPlanActivityContext.IDLE, rhythm.contextAt(rhythm.idleEndCivil() - 1));
        assertEquals(DayPlanActivityContext.WORK, rhythm.contextAt(rhythm.idleEndCivil()));
        assertEquals(DayPlanActivityContext.WORK, rhythm.contextAt(rhythm.meetStartCivil() - 1));
        assertEquals(DayPlanActivityContext.MEET, rhythm.contextAt(rhythm.meetStartCivil()));
    }

    @Test
    void restDay_hasNoWorkStretch() {
        // Arrange
        BackgroundActivityRhythm rhythm = derive(workerProfile(), PlanDayType.REST_DAY, NEUTRAL_WILL);

        // Act
        List<DayPlanActivityContext> contexts = contextsInOrder(rhythm, WAKE, BEDTIME);

        // Assert
        assertFalse(contexts.contains(DayPlanActivityContext.WORK));
    }

    @Test
    void workDay_hasNoWorkStretch_whenTheWorkIntervalIsEmpty_whateverTheProfession() {
        // Arrange
        int workStartTick = TimeOfDay.AT_08_00.getMinecraftTick();
        ScheduleProfile noWorkHours = profileWorking(VillagerProfessionKey.MASON, workStartTick, workStartTick);

        // Act
        BackgroundActivityRhythm rhythm = derive(noWorkHours, PlanDayType.WORK_DAY, NEUTRAL_WILL);

        // Assert
        assertFalse(contextsInOrder(rhythm, WAKE, BEDTIME).contains(DayPlanActivityContext.WORK));
    }

    @Test
    void workDay_hasNoWorkStretch_forTheUnemployedDefaultProfile() {
        // Arrange
        ScheduleProfile unemployed = ScheduleProfile.defaultFor(VillagerProfessionKey.NONE);
        int wakeCivil = CivilTime.civilFromMcTick(unemployed.defaultWakeTick());
        int bedtimeCivil = CivilTime.civilFromMcTick(unemployed.defaultSleepTick());

        // Act
        BackgroundActivityRhythm rhythm = BackgroundActivityRhythm.derive(unemployed, PlanDayType.WORK_DAY, NEUTRAL_WILL, wakeCivil, bedtimeCivil);

        // Assert
        assertFalse(contextsInOrder(rhythm, wakeCivil, bedtimeCivil).contains(DayPlanActivityContext.WORK));
    }

    @Test
    void workEnd_isKeptAtTheEarliestBound_andRaisedToItFromOneTickBefore() {
        // Arrange
        int earliestWorkEndCivil = CivilTime.civilFromMcTick(BackgroundActivityRhythm.EARLIEST_WORK_END_MC_TICK);

        // Act
        BackgroundActivityRhythm atBound = derive(workerProfileEndingAt(BackgroundActivityRhythm.EARLIEST_WORK_END_MC_TICK), PlanDayType.WORK_DAY, NEUTRAL_WILL);
        BackgroundActivityRhythm beforeBound = derive(workerProfileEndingAt(BackgroundActivityRhythm.EARLIEST_WORK_END_MC_TICK - 1), PlanDayType.WORK_DAY, NEUTRAL_WILL);

        // Assert
        assertEquals(earliestWorkEndCivil, atBound.workEndCivil());
        assertEquals(earliestWorkEndCivil, beforeBound.workEndCivil());
    }

    @Test
    void workEnd_isKeptAtTheLatestBound_andLoweredToItFromOneTickAfter() {
        // Arrange
        int latestWorkEndCivil = CivilTime.civilFromMcTick(BackgroundActivityRhythm.LATEST_WORK_END_MC_TICK);

        // Act
        BackgroundActivityRhythm atBound = derive(workerProfileEndingAt(BackgroundActivityRhythm.LATEST_WORK_END_MC_TICK), PlanDayType.WORK_DAY, NEUTRAL_WILL);
        BackgroundActivityRhythm afterBound = derive(workerProfileEndingAt(BackgroundActivityRhythm.LATEST_WORK_END_MC_TICK + 1), PlanDayType.WORK_DAY, NEUTRAL_WILL);

        // Assert
        assertEquals(latestWorkEndCivil, atBound.workEndCivil());
        assertEquals(latestWorkEndCivil, afterBound.workEndCivil());
    }

    @Test
    void workDay_stillWorks_whenTheWorkStartFallsExactlyAtTheBedtime() {
        // Arrange
        int bedtimeAtWorkStart = CivilTime.civilFromMcTick(workerProfile().workStartTick());

        // Act
        BackgroundActivityRhythm rhythm = BackgroundActivityRhythm.derive(workerProfile(), PlanDayType.WORK_DAY, NEUTRAL_WILL, WAKE, bedtimeAtWorkStart);

        // Assert
        assertTrue(contextsInOrder(rhythm, WAKE, bedtimeAtWorkStart).contains(DayPlanActivityContext.WORK));
    }

    @Test
    void restDayWork_endsEarlierThanWorkDayWork_forAProfessionWorkingPastTheRestDayCap() {
        // Arrange
        ScheduleProfile profile = workerProfile();

        // Act
        BackgroundActivityRhythm restDay = derive(profile, PlanDayType.REST_DAY, NEUTRAL_WILL);
        BackgroundActivityRhythm workDay = derive(profile, PlanDayType.WORK_DAY, NEUTRAL_WILL);

        // Assert
        assertTrue(restDay.workEndCivil() < workDay.workEndCivil());
    }

    @Test
    void higherWill_neverEndsWorkEarlier() {
        // Arrange
        ScheduleProfile profile = workerProfile();
        int previousMeetStart = Integer.MIN_VALUE;
        int previousWorkEnd = Integer.MIN_VALUE;

        // Act, Assert
        for (double will = 0.0; will <= 1.0; will += 0.1) {
            BackgroundActivityRhythm rhythm = derive(profile, PlanDayType.WORK_DAY, will);
            assertTrue(rhythm.meetStartCivil() >= previousMeetStart, "meet start at WILL " + will);
            assertTrue(rhythm.workEndCivil() >= previousWorkEnd, "work end at WILL " + will);
            previousMeetStart = rhythm.meetStartCivil();
            previousWorkEnd = rhythm.workEndCivil();
        }
    }

    @Test
    void work_neverEndsAfterBedtime_andNeverStartsBeforeTheWake_evenWhenBedtimeComesEarly() {
        // Arrange
        int earlyBedtime = TimeOfDay.AT_10_30.getCivilTick();

        // Act
        BackgroundActivityRhythm rhythm = BackgroundActivityRhythm.derive(workerProfile(), PlanDayType.WORK_DAY, 1.0, WAKE, earlyBedtime);

        // Assert
        assertTrue(rhythm.meetStartCivil() <= earlyBedtime);
        assertTrue(rhythm.idleEndCivil() >= WAKE);
    }

    @Test
    void workDay_startsWorkAfterTheWake_whenTheWorkStartPrecedesALateWake() {
        // Arrange
        int lateWake = TimeOfDay.AT_10_00.getCivilTick();
        int lateBedtime = TimeOfDay.AT_22_00.getCivilTick();

        // Act
        BackgroundActivityRhythm rhythm = BackgroundActivityRhythm.derive(workerProfile(), PlanDayType.WORK_DAY, NEUTRAL_WILL, lateWake, lateBedtime);

        // Assert
        assertTrue(rhythm.idleEndCivil() > lateWake);
        assertEquals(DayPlanActivityContext.IDLE, rhythm.contextAt(lateWake));
    }

    @Test
    void restDay_staysInMeetFromAWakeAfterTheMeetStart_withNoIdleBlock() {
        // Arrange
        int sleepInWake = TimeOfDay.AT_14_00.getCivilTick();
        int bedtime = TimeOfDay.AT_22_00.getCivilTick();

        // Act
        BackgroundActivityRhythm rhythm = BackgroundActivityRhythm.derive(workerProfile(), PlanDayType.REST_DAY, NEUTRAL_WILL, sleepInWake, bedtime);

        // Assert
        assertEquals(List.of(DayPlanActivityContext.MEET), contextsInOrder(rhythm, sleepInWake, bedtime));
    }

    @Test
    void noWorkMeetStart_neverComesAfterBedtime() {
        // Arrange
        int earlyBedtime = TimeOfDay.AT_09_00.getCivilTick();

        // Act, Assert
        assertEquals(earlyBedtime, BackgroundActivityRhythm.noWorkMeetStartCivil(earlyBedtime));
        assertTrue(BackgroundActivityRhythm.noWorkMeetStartCivil(TimeOfDay.AT_23_00.getCivilTick()) > earlyBedtime);
    }

    /**
     * Returns the distinct stretches met while walking every civil tick from the wake up to the bedtime, in order.
     */
    private static List<DayPlanActivityContext> contextsInOrder(BackgroundActivityRhythm rhythm, int wakeCivil, int bedtimeCivil) {
        List<DayPlanActivityContext> contexts = new ArrayList<>();
        for (int civilTick = wakeCivil; civilTick < bedtimeCivil; civilTick++) {
            DayPlanActivityContext context = rhythm.contextAt(civilTick);
            if (contexts.isEmpty() || contexts.getLast() != context) {
                contexts.add(context);
            }
        }
        return contexts;
    }

    private static BackgroundActivityRhythm derive(ScheduleProfile profile, PlanDayType dayType, double will) {
        return BackgroundActivityRhythm.derive(profile, dayType, will, WAKE, BEDTIME);
    }

    private static ScheduleProfile workerProfile() {
        return workerProfileOf(VillagerProfessionKey.MASON);
    }

    // Works from 08:00 to 15:00, after the rest day cap and clear of the work-end clamps at WILL 0.5
    private static ScheduleProfile workerProfileOf(VillagerProfessionKey profession) {
        return profileWorking(profession, TimeOfDay.AT_08_00.getMinecraftTick(), TimeOfDay.AT_15_00.getMinecraftTick());
    }

    // Starts work at 08:00, inside the waking window and before every work-end clamp bound
    private static ScheduleProfile workerProfileEndingAt(int workEndMcTick) {
        return profileWorking(VillagerProfessionKey.MASON, TimeOfDay.AT_08_00.getMinecraftTick(), workEndMcTick);
    }

    private static ScheduleProfile profileWorking(VillagerProfessionKey profession, int workStartMcTick, int workEndMcTick) {
        return ScheduleProfile.builder()
                .profession(profession)
                .defaultWakeTick(TimeOfDay.AT_07_00.getMinecraftTick())
                .workStartTick(workStartMcTick)
                .workEndTick(workEndMcTick)
                .defaultSleepTick(TimeOfDay.AT_19_00.getMinecraftTick())
                .scheduleDescription("test")
                .build();
    }

}
