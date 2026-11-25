package dev.breezes.settlements.application.ai.inference.plan;

import dev.breezes.settlements.application.ai.inference.InferenceFailureReasonCode;
import dev.breezes.settlements.domain.ai.planning.PlanningBundle;

import java.util.List;
import java.util.UUID;

/**
 * The meaning of one PLAN response line.
 */
public sealed interface PlanningLineDecoding {

    /**
     * A line that cannot be held to any villager of the batch, which affects no villager.
     *
     * @param detail why the line was ignored, for logs
     */
    record Ignored(String detail) implements PlanningLineDecoding {
    }

    /**
     * A plan accepted for the villager, possibly after local recoveries.
     *
     * @param recoveries the recoveries applied, in line order, stored as an immutable copy; possibly empty
     */
    record Accepted(UUID villagerId, PlanningBundle bundle, List<PlanningResponseRecovery> recoveries)
            implements PlanningLineDecoding {

        public Accepted {
            recoveries = List.copyOf(recoveries);
        }

    }

    /**
     * A line rejected for the villager it names.
     */
    record Rejected(UUID villagerId, PlanningResponseRejection rejection) implements PlanningLineDecoding {
    }

    /**
     * A failure line: SIS has no plan for the villager.
     */
    record Failed(UUID villagerId, InferenceFailureReasonCode reasonCode) implements PlanningLineDecoding {
    }

}
