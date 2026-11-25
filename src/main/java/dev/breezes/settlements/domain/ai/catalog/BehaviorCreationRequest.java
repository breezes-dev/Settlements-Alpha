package dev.breezes.settlements.domain.ai.catalog;

import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import lombok.Builder;
import net.minecraft.world.entity.LivingEntity;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nullable;

/**
 * Inputs used to create a fresh catalog behavior instance.
 *
 * @param invocation     the behavior to create and its authored parameters
 * @param selectedTarget the entity chosen for this attempt, or null when no target was supplied
 */
@Builder
public record BehaviorCreationRequest(
        BehaviorInvocation invocation,
        @Nullable LivingEntity selectedTarget
) {

    /**
     * Creates a request for a catalog behavior.
     *
     * @throws NullPointerException if invocation is null
     */
    public BehaviorCreationRequest {
        Validate.notNull(invocation, "Behavior creation invocation must not be null");
    }

}
