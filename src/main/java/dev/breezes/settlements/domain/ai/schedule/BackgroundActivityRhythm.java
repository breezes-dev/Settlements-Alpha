package dev.breezes.settlements.domain.ai.schedule;

import dev.breezes.settlements.domain.ai.planning.DayPlanActivityContext;
import dev.breezes.settlements.domain.time.CivilTime;
import dev.breezes.settlements.domain.time.GameTicks;
import dev.breezes.settlements.domain.time.TimeOfDay;
import lombok.Builder;
import org.apache.commons.lang3.Validate;

/**
 * The derived division of a villager's waking day into IDLE, WORK, and MEET stretches, in order.
 * All values are civil ticks (0 = midnight).
 * <p>
 * A rest day, or any day of a profession with no work hours, has an empty WORK stretch. The stretch boundaries may
 * fall outside the waking window; the lookups answer for the window only.
 *
 * @param wakeCivil      start of the waking window, inclusive
 * @param bedtimeCivil   end of the waking window, exclusive
 * @param workStartCivil the profession's work start for this day, before it is fitted to the waking window
 * @param workEndCivil   the profession's work end for this day, before it is fitted to the waking window
 * @param idleEndCivil   end of the IDLE stretch and start of the WORK stretch
 * @param meetStartCivil end of the WORK stretch and start of the MEET stretch, at or after idleEndCivil
 */
@Builder
public record BackgroundActivityRhythm(int wakeCivil,
                                       int bedtimeCivil,
                                       int workStartCivil,
                                       int workEndCivil,
                                       int idleEndCivil,
                                       int meetStartCivil) {

    private static final int WILL_WORK_END_SPAN_TICKS = GameTicks.minutes(90).getTicksAsInt();
    private static final int MORNING_FLOOR_TICKS = GameTicks.minutes(30).getTicksAsInt();
    private static final int REST_DAY_WORK_END_CAP_MC_TICK = TimeOfDay.AT_13_00.getMinecraftTick();
    static final int EARLIEST_WORK_END_MC_TICK = TimeOfDay.AT_10_00.getMinecraftTick();
    static final int LATEST_WORK_END_MC_TICK = TimeOfDay.AT_17_00.getMinecraftTick();
    private static final int NO_WORK_MEET_START_CIVIL_TICK = TimeOfDay.AT_11_30.getCivilTick();

    public BackgroundActivityRhythm {
        Validate.isTrue(idleEndCivil <= meetStartCivil, "Rhythm IDLE end %d must not be after MEET start %d", idleEndCivil, meetStartCivil);
    }

    /**
     * Derives the rhythm for one day. Higher WILL never ends work earlier. Work never ends after bedtime, and a rest day,
     * or any day of a profession with no work hours, has no WORK stretch.
     *
     * @param profile       the profession's schedule tendencies
     * @param dayType       whether the day is a work day or a rest day
     * @param willGeneValue the villager's WILL gene value, between 0 and 1
     * @param wakeCivil     the wake, in civil ticks, either nominal or exact
     * @param bedtimeCivil  the bedtime, in civil ticks, either nominal or exact
     */
    public static BackgroundActivityRhythm derive(ScheduleProfile profile,
                                                  PlanDayType dayType,
                                                  double willGeneValue,
                                                  int wakeCivil,
                                                  int bedtimeCivil) {
        int workStartCivil = resolveWorkStartCivil(profile, wakeCivil, bedtimeCivil);
        int workEndCivil = CivilTime.civilFromMcTick(computeWorkEndMcTick(profile, dayType, willGeneValue));

        int idleEndCivil;
        int meetStartCivil;
        if (dayType == PlanDayType.REST_DAY || !profile.hasWorkHours()) {
            idleEndCivil = noWorkMeetStartCivil(bedtimeCivil);
            meetStartCivil = idleEndCivil;
        } else {
            idleEndCivil = Math.min(workStartCivil, bedtimeCivil);
            meetStartCivil = Math.clamp(workEndCivil, idleEndCivil, bedtimeCivil);
        }

        return BackgroundActivityRhythm.builder()
                .wakeCivil(wakeCivil)
                .bedtimeCivil(bedtimeCivil)
                .workStartCivil(workStartCivil)
                .workEndCivil(workEndCivil)
                .idleEndCivil(idleEndCivil)
                .meetStartCivil(meetStartCivil)
                .build();
    }

    /**
     * Returns the start of the MEET stretch on a day with no work: a fixed late-morning time, or the bedtime when that
     * comes first.
     */
    public static int noWorkMeetStartCivil(int bedtimeCivil) {
        return Math.min(NO_WORK_MEET_START_CIVIL_TICK, bedtimeCivil);
    }

    /**
     * Returns the stretch that holds the civil tick: IDLE before idleEndCivil, WORK before meetStartCivil, otherwise MEET.
     * Does not check the waking window.
     */
    public DayPlanActivityContext contextAt(int civilTick) {
        if (civilTick < this.idleEndCivil) {
            return DayPlanActivityContext.IDLE;
        }
        return civilTick < this.meetStartCivil ? DayPlanActivityContext.WORK : DayPlanActivityContext.MEET;
    }

    private static int computeWorkEndMcTick(ScheduleProfile profile, PlanDayType dayType, double willGeneValue) {
        int workEndTick = profile.workEndTick();
        if (dayType == PlanDayType.REST_DAY) {
            workEndTick = Math.min(workEndTick, REST_DAY_WORK_END_CAP_MC_TICK);
        }

        workEndTick += (int) ((willGeneValue - 0.5) * WILL_WORK_END_SPAN_TICKS);
        return Math.clamp(workEndTick, EARLIEST_WORK_END_MC_TICK, LATEST_WORK_END_MC_TICK);
    }

    private static int resolveWorkStartCivil(ScheduleProfile profile, int wakeCivil, int bedtimeCivil) {
        int morningFloorCivil = wakeCivil + MORNING_FLOOR_TICKS;
        int workStartCivil = CivilTime.civilFromMcTick(profile.workStartTick());
        // A work start the villager sleeps through, or one outside today's waking window, leaves no pre-work stretch
        if (workStartCivil >= bedtimeCivil || workStartCivil < wakeCivil) {
            return morningFloorCivil;
        }
        return Math.max(morningFloorCivil, workStartCivil);
    }

}
