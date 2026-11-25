package dev.breezes.settlements.application.ai.inference.plan;

import org.apache.commons.lang3.Validate;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * A PLAN request payload, naming each villager at most once.
 *
 * @param villagers stored as an immutable copy; nonempty
 */
public record PlanningBatchRequest(PlanningConstraintsDTO constraints, List<PlanningVillagerRequest> villagers) {

    public PlanningBatchRequest {
        Validate.notNull(constraints, "PLAN request constraints must not be null");
        Validate.notEmpty(villagers, "PLAN request must name at least one villager");
        Validate.noNullElements(villagers, "PLAN request villagers must not contain null");
        villagers = List.copyOf(villagers);
        Set<UUID> villagerIds = new HashSet<>();
        for (PlanningVillagerRequest villager : villagers) {
            // A response line names only its villager, so a second entry for one villager could not be told apart.
            Validate.isTrue(villagerIds.add(villager.villagerId()),
                    "PLAN request names villager %s more than once", villager.villagerId());
        }
    }

}
