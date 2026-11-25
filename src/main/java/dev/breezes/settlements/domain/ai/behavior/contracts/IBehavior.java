package dev.breezes.settlements.domain.ai.behavior.contracts;

import dev.breezes.settlements.domain.ai.behavior.model.BehaviorStatus;
import dev.breezes.settlements.domain.ai.conditions.ICondition;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

import javax.annotation.Nonnull;
import java.util.List;

public interface IBehavior<T extends Entity> {

    /**
     * List of preconditions that must be met for this behavior to start
     */
    List<ICondition<T>> getPreconditions();

    /**
     * List of conditions that must be met for this behavior to continue running
     * - this can be completely different from preconditions, and the behavior will not check preconditions once running
     */
    List<ICondition<T>> getContinueConditions();

    BehaviorStatus getStatus();

    /**
     * Returns whether the behavior can start: false while it is running, otherwise whether every precondition holds.
     */
    boolean checkPreconditions(@Nonnull Level world, @Nonnull T entity);

    /**
     * Logic to be performed when the behavior starts
     */
    void start(@Nonnull Level world, @Nonnull T entity);

    /**
     * Advance the behavior to the next delta ticks
     * <p>
     * This method does nothing if the behavior is not running
     */
    void tick(int delta, @Nonnull Level world, @Nonnull T entity);

    /**
     * Logic to be performed when the behavior stops
     */
    void stop(@Nonnull Level world, @Nonnull T entity);

    /**
     * Can be called any time to request the behavior to stop immediately
     * <p>
     * This is usually called within the behavior if a condition is no longer met
     */
    void requestStop(@Nonnull String reason);

}
