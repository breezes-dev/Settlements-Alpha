package dev.breezes.settlements.domain.ai.planning;

import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.time.CivilTimeOfDay;
import dev.breezes.settlements.domain.world.CivilDateTime;
import dev.breezes.settlements.domain.world.WorldCalendar;
import lombok.Builder;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.Objects;

/**
 * An immutable result of one villager's plan for a calendar day. Agenda anchors strictly increase in civil
 * order and are not bounded by the sleep schedule.
 *
 * @param generation            the planning request this result answers
 * @param author                the producer of this plan
 * @param calendarDay           the midnight-anchored calendar day this result plans
 * @param sleepSchedule         the sleep schedule for the day
 * @param agenda                blocks copied in supplied order, possibly empty, at most MAX_AGENDA_BLOCK_COUNT
 * @param situationalIntentions behaviors to perform when an opportunity appears, ranked highest first, possibly empty,
 *                              at most MAX_SITUATIONAL_INTENTION_COUNT; several entries may name the same behavior
 */
@Builder
public record PlanningBundle(
        PlanningGeneration generation,
        PlanAuthor author,
        long calendarDay,
        DaySleepSchedule sleepSchedule,
        List<AgendaBlock> agenda,
        List<BehaviorInvocation> situationalIntentions
) {

    /**
     * Most blocks an agenda accepts.
     */
    public static final int MAX_AGENDA_BLOCK_COUNT = 16;

    /**
     * Most situational intentions a bundle accepts.
     */
    public static final int MAX_SITUATIONAL_INTENTION_COUNT = 16;

    public PlanningBundle {
        Validate.notNull(generation, "Planning bundle generation must not be null");
        Validate.notNull(author, "Planning bundle author must not be null for day %d", calendarDay);
        Validate.notNull(sleepSchedule, "Planning bundle sleep schedule must not be null for day %d", calendarDay);

        Validate.notNull(agenda, "Planning bundle agenda must not be null for day %d", calendarDay);
        Validate.noNullElements(agenda, "Planning bundle agenda must not contain null for day %d", calendarDay);
        agenda = List.copyOf(agenda);
        Validate.isTrue(agenda.size() <= MAX_AGENDA_BLOCK_COUNT,
                "Planning bundle agenda for day %d must have at most %d blocks, not %d",
                calendarDay, MAX_AGENDA_BLOCK_COUNT, agenda.size());
        validateAnchorOrder(agenda, calendarDay);

        Validate.notNull(situationalIntentions,
                "Planning bundle situational intentions must not be null for day %d", calendarDay);
        Validate.noNullElements(situationalIntentions,
                "Planning bundle situational intentions must not contain null for day %d", calendarDay);
        situationalIntentions = List.copyOf(situationalIntentions);
        Validate.isTrue(situationalIntentions.size() <= MAX_SITUATIONAL_INTENTION_COUNT,
                "Planning bundle for day %d must have at most %d situational intentions, not %d",
                calendarDay, MAX_SITUATIONAL_INTENTION_COUNT, situationalIntentions.size());
    }

    /**
     * Returns the exact wake, dated on this bundle's calendar day. Each call may allocate.
     */
    public CivilDateTime datedWake() {
        return this.datedOnCalendarDay(this.sleepSchedule.wake());
    }

    /**
     * Returns the exact bedtime, dated on this bundle's calendar day. Each call may allocate.
     */
    public CivilDateTime datedBedtime() {
        return this.datedOnCalendarDay(this.sleepSchedule.bedtime());
    }

    /**
     * Returns the anchor of the block at the index, dated on this bundle's calendar day. Each call may allocate.
     *
     * @throws IndexOutOfBoundsException if the index is outside the agenda
     */
    public CivilDateTime datedAnchor(int blockIndex) {
        Objects.checkIndex(blockIndex, this.agenda.size());
        return this.datedOnCalendarDay(this.agenda.get(blockIndex).at());
    }

    /**
     * Returns the end of the block at the index: the next block's anchor or the exact bedtime, whichever comes first,
     * dated on this bundle's calendar day. The end falls at or before the block's own anchor when that anchor is not
     * before bedtime. Each call may allocate.
     *
     * @throws IndexOutOfBoundsException if the index is outside the agenda
     */
    public CivilDateTime blockEnd(int blockIndex) {
        Objects.checkIndex(blockIndex, this.agenda.size());
        CivilTimeOfDay end = this.sleepSchedule.bedtime();
        int nextBlockIndex = blockIndex + 1;
        if (nextBlockIndex < this.agenda.size()) {
            CivilTimeOfDay nextAnchor = this.agenda.get(nextBlockIndex).at();
            if (end.isAfter(nextAnchor)) {
                end = nextAnchor;
            }
        }

        return this.datedOnCalendarDay(end);
    }

    /**
     * Returns the civil cap for an ordinary run still running at the anchor of the block at the index: the earlier of
     * the anchor plus that block's maximum lateness and the block's end. Each call may allocate.
     *
     * @throws IndexOutOfBoundsException if the index is outside the agenda
     */
    public CivilDateTime ordinaryRunCapAtAnchor(int blockIndex) {
        AgendaBlock block = this.agenda.get(blockIndex);
        // Adding the lateness to the dated anchor lets a late anchor's allowance pass midnight instead of wrapping.
        long latenessLimitDayTime = this.datedOnCalendarDay(block.at()).dayTime() + block.maxLateness().getTicksAsInt();
        long blockEndDayTime = this.blockEnd(blockIndex).dayTime();
        return new CivilDateTime(Math.min(latenessLimitDayTime, blockEndDayTime));
    }

    private CivilDateTime datedOnCalendarDay(@Nonnull CivilTimeOfDay timeOfDay) {
        return new CivilDateTime(WorldCalendar.absoluteTickForCivil(this.calendarDay, timeOfDay.civilTick()));
    }

    private static void validateAnchorOrder(List<AgendaBlock> agenda, long calendarDay) {
        CivilTimeOfDay previousAnchor = null;
        for (AgendaBlock block : agenda) {
            CivilTimeOfDay anchor = block.at();
            // Sorting would hide an invalid authored order, and merging equal anchors would combine distinct blocks.
            Validate.isTrue(previousAnchor == null || anchor.isAfter(previousAnchor),
                    "Planning bundle anchor %s for day %d must come after the previous anchor %s",
                    anchor, calendarDay, previousAnchor);
            previousAnchor = anchor;
        }
    }

}
