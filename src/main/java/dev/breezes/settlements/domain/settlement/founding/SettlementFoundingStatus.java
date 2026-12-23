package dev.breezes.settlements.domain.settlement.founding;

import lombok.Builder;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Founding progress at an unclaimed bell. Only unassigned villagers count toward the founding minimum.
 */
@Builder
public record SettlementFoundingStatus(
        int unassignedVillagers,
        Stage stage,
        int membersOfOtherSettlements,
        @Nullable UUID sharedOtherSettlementId
) {

    /**
     * @param unassignedVillagers       the number of villagers with founding tickets at this bell
     * @param stage                     the current founding stage
     * @param membersOfOtherSettlements the number of villagers meeting here who already belong to a settlement
     * @param sharedOtherSettlementId   the settlement shared by those members, or null if there are no members or
     *                                  they belong to different settlements
     * @throws NullPointerException     if stage is null
     * @throws IllegalArgumentException if either count is negative or a shared settlement id is given without members
     */
    public SettlementFoundingStatus {
        Validate.isTrue(unassignedVillagers >= 0, "Unassigned villagers must not be negative: %d", unassignedVillagers);
        Validate.notNull(stage, "Stage must not be null");
        Validate.isTrue(membersOfOtherSettlements >= 0,
                "Members of other settlements must not be negative: %d", membersOfOtherSettlements);
        Validate.isTrue(sharedOtherSettlementId == null || membersOfOtherSettlements > 0,
                "A shared settlement %s needs members of it", sharedOtherSettlementId);
    }

    /**
     * The founding stage displayed at a bell.
     */
    public enum Stage {

        /**
         * Too few villagers have founding tickets.
         */
        GATHERING,

        /**
         * Enough villagers have founding tickets and no refusal is displayed. This includes the wait before an attempt.
         */
        BEING_FOUNDED,

        /**
         * A founding was refused because other settlements left too little free land.
         */
        TOO_LITTLE_FREE_LAND,

        /**
         * A founding could not be named or stored, or an attempt failed with an exception or survey error.
         */
        FAILED

    }

}
