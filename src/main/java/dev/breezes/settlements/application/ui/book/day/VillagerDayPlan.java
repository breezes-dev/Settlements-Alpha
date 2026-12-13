package dev.breezes.settlements.application.ui.book.day;

import dev.breezes.settlements.domain.ai.planning.PlanAuthor;
import dev.breezes.settlements.domain.ai.schedule.PlanDayType;
import dev.breezes.settlements.domain.world.CivilDateTime;
import lombok.Builder;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nullable;
import java.util.List;

/**
 * One calendar day's plan, with all behavior indexes referring to its own table of unique behavior keys.
 * Wake time, bedtime, and block anchors fall on that day, with wake time before bedtime and anchors in strictly
 * increasing order.
 *
 * @param calendarDay the plan's midnight-based calendar day
 * @param author      the kind of producer that wrote the plan
 * @param wake        the scheduled wake time including the villager's personal offset
 * @param bedtime     the scheduled bedtime including the villager's personal offset
 * @param installedAt when the plan was installed, or null for a plan that is not installed
 * @param blocks      at most {@link VillagerDayLimits#MAX_BLOCKS}, copied into an immutable list
 * @param chances     the situational intentions in rank order, at most {@link VillagerDayLimits#MAX_CHANCES},
 *                    copied into an immutable list
 * @param behaviors   the behaviors the plan names, at most {@link VillagerDayLimits#MAX_PLAN_BEHAVIORS}, copied
 *                    into an immutable list
 */
@Builder
public record VillagerDayPlan(
        long calendarDay,
        PlanDayType dayType,
        PlanAuthor author,
        CivilDateTime wake,
        CivilDateTime bedtime,
        @Nullable CivilDateTime installedAt,
        List<VillagerDayPlanBlock> blocks,
        List<VillagerDayIntendedBehavior> chances,
        List<VillagerDayBehavior> behaviors
) {

    public VillagerDayPlan {
        Validate.notNull(dayType, "Day plan day type must not be null");
        Validate.notNull(author, "Day plan author must not be null");
        Validate.notNull(wake, "Day plan wake must not be null");
        Validate.notNull(bedtime, "Day plan bedtime must not be null");
        Validate.noNullElements(blocks, "Day plan blocks must not contain null");
        Validate.noNullElements(chances, "Day plan chances must not contain null");
        Validate.noNullElements(behaviors, "Day plan behaviors must not contain null");
        Validate.isTrue(blocks.size() <= VillagerDayLimits.MAX_BLOCKS,
                "Day plan must have at most %d blocks, not %d", VillagerDayLimits.MAX_BLOCKS, blocks.size());
        Validate.isTrue(chances.size() <= VillagerDayLimits.MAX_CHANCES,
                "Day plan must have at most %d chances, not %d", VillagerDayLimits.MAX_CHANCES, chances.size());
        Validate.isTrue(behaviors.size() <= VillagerDayLimits.MAX_PLAN_BEHAVIORS,
                "Day plan must have at most %d behaviors, not %d",
                VillagerDayLimits.MAX_PLAN_BEHAVIORS, behaviors.size());

        Validate.isTrue(wake.isBefore(bedtime), "Day plan wake must be before bedtime");
        requireOnCalendarDay(wake, calendarDay, "wake");
        requireOnCalendarDay(bedtime, calendarDay, "bedtime");

        CivilDateTime previousAnchor = null;
        for (VillagerDayPlanBlock block : blocks) {
            requireOnCalendarDay(block.anchor(), calendarDay, "block anchor");
            Validate.isTrue(previousAnchor == null || previousAnchor.isBefore(block.anchor()),
                    "Day plan block anchors must be strictly increasing");
            previousAnchor = block.anchor();
        }
        Validate.isTrue(behaviors.stream().map(VillagerDayBehavior::behaviorKey).distinct().count() == behaviors.size(),
                "Day plan behavior table must not repeat a behavior key");

        int behaviorCount = behaviors.size();
        for (VillagerDayPlanBlock block : blocks) {
            if (block.action() != null) {
                requireIndexInTable(block.action().behaviorIndex(), behaviorCount);
            }
            for (VillagerDayFillerEntry entry : block.filler().entries()) {
                if (!entry.isBreak()) {
                    requireIndexInTable(entry.behaviorIndex(), behaviorCount);
                }
            }
        }
        for (VillagerDayIntendedBehavior chance : chances) {
            requireIndexInTable(chance.behaviorIndex(), behaviorCount);
        }

        blocks = List.copyOf(blocks);
        chances = List.copyOf(chances);
        behaviors = List.copyOf(behaviors);
    }

    private static void requireOnCalendarDay(CivilDateTime time, long calendarDay, String name) {
        Validate.isTrue(time.calendarDay() == calendarDay,
                "Day plan %s must be on the plan's calendar day %d, not %d", name, calendarDay, time.calendarDay());
    }

    private static void requireIndexInTable(int behaviorIndex, int behaviorCount) {
        Validate.isTrue(behaviorIndex < behaviorCount,
                "Day plan behavior index %d is outside its table of %d behaviors", behaviorIndex, behaviorCount);
    }

}
