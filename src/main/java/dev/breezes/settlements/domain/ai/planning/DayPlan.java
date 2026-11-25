package dev.breezes.settlements.domain.ai.planning;

import dev.breezes.settlements.domain.ai.schedule.PlanDayType;
import dev.breezes.settlements.domain.world.WorldCalendar;
import lombok.Builder;
import lombok.Getter;
import lombok.Singular;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.List;

import static dev.breezes.settlements.domain.time.TimeOfDay.TICKS_PER_DAY;

/**
 * A villager's intended activity plan for one calendar day.
 * <p>
 * Authored times are civil ticks measured from that day's midnight.
 */
@Getter
public class DayPlan {

    /**
     * An unmodifiable copy of the supplied slot list, ordered by start tick.
     */
    private final List<PlanSlot> slots;

    private final PlanDayType dayType;

    /**
     * The calendar day this plan was authored for, using {@link WorldCalendar}'s midnight-based day numbering.
     */
    private final long calendarDay;

    private final DayPlanSchedule schedule;

    private PlanStatus status;

    /**
     * Creates a plan from the supplied slots and schedule.
     *
     * @param status initial plan status, or null to use {@link PlanStatus#PENDING}
     * @throws IllegalArgumentException if a slot's estimated end exceeds the end of the calendar day, or if schedule
     *                                  activity blocks have nonpositive duration or overlap
     */
    @Builder
    public DayPlan(@Nonnull @Singular List<PlanSlot> slots,
                   PlanDayType dayType,
                   long calendarDay,
                   @Nonnull DayPlanSchedule schedule,
                   @Nullable PlanStatus status) {
        this.schedule = schedule;
        validateSchedule(schedule);
        validateSlotWindows(slots);
        this.slots = slots.stream()
                .sorted(Comparator.comparingInt(PlanSlot::getStartTick))
                .toList();
        this.dayType = dayType;
        this.calendarDay = calendarDay;
        this.status = status == null ? PlanStatus.PENDING : status;
    }

    /**
     * Returns this plan's scheduled wake time as an absolute Minecraft dayTime tick.
     */
    public long getWakeAtAbsoluteTick() {
        return WorldCalendar.absoluteTickForCivil(this.calendarDay, this.schedule.wakeTick());
    }

    public void markStatus(PlanStatus status) {
        this.status = status;
    }

    private static void validateSlotWindows(List<PlanSlot> slots) {
        for (PlanSlot slot : slots) {
            if (slot.getStartTick() + slot.getEstimatedDurationTicks() > TICKS_PER_DAY) {
                throw new IllegalArgumentException("slot must end within its civil day");
            }
        }
    }

    private static void validateSchedule(DayPlanSchedule schedule) {
        List<DayPlanActivityBlock> sortedBlocks = schedule.activityBlocks().stream()
                .sorted(Comparator.comparingInt(DayPlanActivityBlock::startTick))
                .toList();

        int previousEnd = Integer.MIN_VALUE;
        for (DayPlanActivityBlock block : sortedBlocks) {
            if (block.endTick() <= block.startTick()) {
                throw new IllegalArgumentException("activity block endTick must be after startTick");
            }
            if (previousEnd != Integer.MIN_VALUE && block.startTick() < previousEnd) {
                throw new IllegalArgumentException("activity blocks must not overlap");
            }
            previousEnd = block.endTick();
        }
    }

}
