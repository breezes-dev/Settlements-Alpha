package dev.breezes.settlements.application.ai.inference.persona;

import org.apache.commons.lang3.Validate;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * A PERSONA request payload, naming each villager at most once.
 *
 * @param villagers stored as an immutable copy; nonempty, and at most {@link #MAX_VILLAGERS}
 */
public record PersonaBatchRequest(List<PersonaVillagerRequest> villagers) {

    /**
     * The most villagers SIS accepts in one PERSONA request.
     */
    public static final int MAX_VILLAGERS = 200;

    public PersonaBatchRequest {
        Validate.notEmpty(villagers, "PERSONA request must name at least one villager");
        Validate.noNullElements(villagers, "PERSONA request villagers must not contain null");
        Validate.isTrue(villagers.size() <= MAX_VILLAGERS, "PERSONA request must name at most %d villagers", MAX_VILLAGERS);
        villagers = List.copyOf(villagers);
        Set<UUID> villagerIds = new HashSet<>();
        for (PersonaVillagerRequest villager : villagers) {
            // A response line names only its villager, so a second entry for one villager could not be told apart.
            Validate.isTrue(villagerIds.add(villager.villagerId()),
                    "PERSONA request names villager %s more than once", villager.villagerId());
        }
    }

}
