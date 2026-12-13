package dev.breezes.settlements.application.ui.book.day;

import dev.breezes.settlements.domain.ai.planning.BackgroundActivity;
import dev.breezes.settlements.domain.world.CivilDateTime;
import lombok.Builder;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nullable;

/**
 * One block of a plan.
 *
 * @param anchor    the block's authored time on the plan's calendar day
 * @param action    the block's authored action, or null for a block with only spare time
 * @param filler    how the block's spare time is filled
 * @param intention what the villager intends while no action runs, or null when the plan names none
 */
@Builder
public record VillagerDayPlanBlock(
        CivilDateTime anchor,
        @Nullable VillagerDayIntendedBehavior action,
        VillagerDayFiller filler,
        @Nullable BackgroundActivity intention
) {

    public VillagerDayPlanBlock {
        Validate.notNull(anchor, "Day plan block anchor must not be null");
        Validate.notNull(filler, "Day plan block filler must not be null");
    }

}
