package dev.breezes.settlements.application.ui.book.day;

import lombok.Builder;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nullable;
import java.util.List;

/**
 * How today's plan stands and what the villager is doing. A reason that no chance is open is present exactly when
 * there are chances and none is open.
 *
 * @param planSerial     the installation serial of the plan it describes, or zero when there is no plan for today
 * @param standings      one per block of that plan, at most {@link VillagerDayLimits#MAX_BLOCKS}, copied into an
 *                       immutable list
 * @param now            what the villager is doing, or null when that is unknown
 * @param openChances    one flag per chance of the plan in plan order, true when the chance is open, at most
 *                       {@link VillagerDayLimits#MAX_CHANCES}, copied into an immutable list
 * @param noChanceReason why no chance is open, or null
 */
@Builder
public record VillagerDayProgressSnapshot(
        int planSerial,
        List<VillagerDayBlockStanding> standings,
        @Nullable VillagerDayNow now,
        List<Boolean> openChances,
        @Nullable VillagerDayNoChanceReason noChanceReason
) {

    public VillagerDayProgressSnapshot {
        Validate.isTrue(planSerial >= 0, "Day progress plan serial must not be negative");
        Validate.noNullElements(standings, "Day progress standings must not contain null");
        Validate.noNullElements(openChances, "Day progress open chance flags must not contain null");
        Validate.isTrue(standings.size() <= VillagerDayLimits.MAX_BLOCKS,
                "Day progress must have at most %d standings, not %d", VillagerDayLimits.MAX_BLOCKS, standings.size());
        Validate.isTrue(openChances.size() <= VillagerDayLimits.MAX_CHANCES,
                "Day progress must have at most %d open chance flags, not %d",
                VillagerDayLimits.MAX_CHANCES, openChances.size());
        Validate.isTrue(planSerial > 0 || (standings.isEmpty() && openChances.isEmpty()),
                "Day progress without a plan for today must have no standings and no open chance flags");
        boolean chancesAllClosed = !openChances.isEmpty() && !openChances.contains(Boolean.TRUE);
        Validate.isTrue(chancesAllClosed == (noChanceReason != null),
                "Day progress must have a no-chance reason exactly when it has chances and none is open");
        standings = List.copyOf(standings);
        openChances = List.copyOf(openChances);
    }

}
