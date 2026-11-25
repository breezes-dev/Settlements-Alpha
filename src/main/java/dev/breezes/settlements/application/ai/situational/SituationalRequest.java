package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.application.ai.execution.ForegroundAction;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.time.ClockTicks;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nullable;

/**
 * The result of a {@link SituationalRule} evaluation: what the rule asks to run. The rule's tier and identity attach
 * when the request becomes a proposal, so a request cannot name another rule's.
 */
public sealed interface SituationalRequest {

    /**
     * A catalog behavior, started by the executor once its preconditions pass.
     *
     * @param behaviorKey    the behavior to run
     * @param selectedTarget the entity the behavior should act on, or null when no target was supplied
     */
    record CatalogBehavior(BehaviorKey behaviorKey, @Nullable LivingEntity selectedTarget) implements SituationalRequest {

        public CatalogBehavior(BehaviorKey behaviorKey) {
            this(behaviorKey, null);
        }

    }

    /**
     * An unstarted action the rule built itself, for composite actions that are not catalog behaviors.
     *
     * @param action     the action to run
     * @param runCeiling the longest the run may last in simulation time
     */
    record PreparedAction(ForegroundAction action, ClockTicks runCeiling) implements SituationalRequest {
    }

}
