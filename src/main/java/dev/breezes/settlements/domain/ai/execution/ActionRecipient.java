package dev.breezes.settlements.domain.ai.execution;

import dev.breezes.settlements.domain.common.TranslatableName;
import lombok.Builder;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nullable;

/**
 * A description of the entity an action is for.
 *
 * @param entityTypeId the target's nonblank entity type id, such as minecraft:villager
 * @param name         the target's full name, or null when it has no name to record
 */
@Builder
public record ActionRecipient(String entityTypeId, @Nullable TranslatableName name) {

    public ActionRecipient {
        Validate.notBlank(entityTypeId, "Action recipient entity type id must not be blank");
    }

}
