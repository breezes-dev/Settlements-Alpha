package dev.breezes.settlements.application.ai.behavior.teardown;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import javax.annotation.Nonnull;

/**
 * An immutable description of one temporary change a behavior must undo, even if its run ends early.
 * <p>
 * A change that a save can contain needs a record in the same piece of world data, so that no save holds the change
 * without the record.
 */
public interface TeardownObligation {

    // Sealing this interface would exclude test implementations

    /**
     * The position for the chunk load check. It stays fixed even if the target moves.
     */
    BlockPos targetPos();

    /**
     * Returns whether the behavior still owns the change and can undo it now. Returns false while the target is not
     * loaded, even if it still exists.
     */
    boolean stillValid(@Nonnull ServerLevel level);

    /**
     * Undoes the change. Call only after {@link #stillValid} returns true for the same level. Implementations must be
     * idempotent and tolerate changes to the target between the check and cleanup.
     */
    void discharge(@Nonnull ServerLevel level);

    /**
     * Records the obligation alongside the change so both survive the same save. Does nothing by default, which is safe
     * only when no save can contain the change.
     *
     * @param level the level where the change was made this tick
     */
    default void writeRecord(@Nonnull ServerLevel level) {
    }

    /**
     * Erases the obligation's own record. Leaves unloaded data alone so cleanup can be retried on load.
     */
    default void eraseRecord(@Nonnull ServerLevel level) {
    }

    /**
     * A human-readable description of the cleanup action and its target.
     */
    String describe();

}
