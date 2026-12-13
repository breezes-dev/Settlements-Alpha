package dev.breezes.settlements.application.ai.agenda;

import dev.breezes.settlements.domain.ai.execution.EndedAction;
import dev.breezes.settlements.domain.ai.execution.ExecutionOutcome;
import dev.breezes.settlements.domain.ai.planning.AgendaBlock;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFilling;
import dev.breezes.settlements.domain.ai.planning.BackgroundActivity;
import dev.breezes.settlements.domain.ai.planning.DaySleepSchedule;
import dev.breezes.settlements.domain.ai.planning.PlanAuthor;
import dev.breezes.settlements.domain.ai.planning.PlanningBundle;
import dev.breezes.settlements.domain.ai.planning.PlanningGeneration;
import dev.breezes.settlements.domain.ai.schedule.BackgroundActivityRhythm;
import dev.breezes.settlements.domain.time.CivilTimeOfDay;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.time.GameTicks;
import dev.breezes.settlements.domain.time.TimeOfDay;
import dev.breezes.settlements.domain.world.WorldCalendar;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Builds test agendas for {@link #PLANNED_DAY} with a nominal wake at 07:00 and nominal bedtime at 21:00.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AgendaTestBundles {

    public static final long PLANNED_DAY = 3;

    /**
     * The minimum break the test agendas are installed with.
     */
    public static final ClockTicks MINIMUM_BREAK = ClockTicks.of(200);

    /**
     * Returns the civil moment on the planned day, in world day-time ticks.
     */
    public static long at(TimeOfDay timeOfDay) {
        return WorldCalendar.absoluteTickForCivil(PLANNED_DAY, timeOfDay.getCivilTick());
    }

    /**
     * Returns a bundle of the given blocks.
     */
    public static PlanningBundle bundleOf(AgendaBlock... blocks) {
        return bundleOfBlocks(List.of(blocks), GameTicks.of(0));
    }

    /**
     * Returns a bundle of the given blocks whose exact wake and bedtime are the nominal ones shifted by the offset.
     */
    public static PlanningBundle bundleWithSleepOffset(GameTicks wakeSleepOffset, AgendaBlock... blocks) {
        return bundleOfBlocks(List.of(blocks), wakeSleepOffset);
    }

    /**
     * Returns a builder for a block at the anchor with no action, ambient filling, and strict lateness. A test sets
     * whatever makes its case.
     */
    public static AgendaBlock.AgendaBlockBuilder blockAt(TimeOfDay anchor) {
        return AgendaBlock.builder()
                .at(CivilTimeOfDay.of(anchor))
                .gapFilling(new AgendaGapFilling.AmbientFilling())
                .maxLatenessMinutes(0);
    }

    /**
     * Returns an empty block anchored at the time that names the given background intention, or none when null.
     */
    public static AgendaBlock blockWithIntention(TimeOfDay anchor, @Nullable BackgroundActivity intention) {
        return blockAt(anchor).backgroundIntention(intention).build();
    }

    /**
     * Returns a bundle of empty blocks anchored at the given times, each allowed the given lateness in minutes.
     */
    public static PlanningBundle bundleWithAnchors(int maxLatenessMinutes, TimeOfDay... anchors) {
        List<AgendaBlock> blocks = new ArrayList<>();
        for (TimeOfDay anchor : anchors) {
            blocks.add(blockAt(anchor).maxLatenessMinutes(maxLatenessMinutes).build());
        }

        return bundleOfBlocks(blocks, GameTicks.of(0));
    }

    /**
     * Returns a rhythm over the bundle's exact waking window with fixed test-owned stretches: IDLE until 09:00, WORK
     * until 15:00, MEET after.
     */
    public static BackgroundActivityRhythm rhythmOf(PlanningBundle bundle) {
        return rhythmOf(bundle, TimeOfDay.AT_09_00, TimeOfDay.AT_15_00);
    }

    /**
     * Returns a rhythm over the bundle's exact waking window with IDLE until the work start, WORK until the work end,
     * and MEET after.
     */
    public static BackgroundActivityRhythm rhythmOf(PlanningBundle bundle, TimeOfDay workStart, TimeOfDay workEnd) {
        return BackgroundActivityRhythm.builder()
                .wakeCivil(bundle.sleepSchedule().wake().civilTick())
                .bedtimeCivil(bundle.sleepSchedule().bedtime().civilTick())
                .workStartCivil(workStart.getCivilTick())
                .workEndCivil(workEnd.getCivilTick())
                .idleEndCivil(workStart.getCivilTick())
                .meetStartCivil(workEnd.getCivilTick())
                .build();
    }

    /**
     * A mutable list of the given ended actions' outcomes, in the same order.
     */
    public static List<ExecutionOutcome> outcomesOf(List<EndedAction> endedActions) {
        List<ExecutionOutcome> outcomes = new ArrayList<>();
        for (EndedAction endedAction : endedActions) {
            outcomes.add(endedAction.outcome());
        }
        return outcomes;
    }

    private static PlanningBundle bundleOfBlocks(List<AgendaBlock> blocks, GameTicks wakeSleepOffset) {
        return PlanningBundle.builder()
                .generation(new PlanningGeneration(1))
                .author(PlanAuthor.HEURISTIC)
                .calendarDay(PLANNED_DAY)
                .sleepSchedule(DaySleepSchedule.builder()
                        .nominalWake(TimeOfDay.AT_07_00)
                        .nominalBedtime(TimeOfDay.AT_21_00)
                        .nominalNextWake(TimeOfDay.AT_07_00)
                        .wakeSleepOffset(wakeSleepOffset)
                        .build())
                .agenda(blocks)
                .situationalIntentions(List.of())
                .build();
    }

}
