package dev.breezes.settlements.application.ai.behavior.teardown;

import net.minecraft.server.level.ServerLevel;

import javax.annotation.Nonnull;

/**
 * A handle for undoing a change or handing it over before a run ends. It works once, and does nothing after the run has
 * ended, so the change is undone at most once.
 */
public final class TemporaryArtifactHandle {

    private final TeardownObligation obligation;
    private final TeardownScope scope;

    public TemporaryArtifactHandle(@Nonnull TeardownObligation obligation, @Nonnull TeardownScope scope) {
        this.obligation = obligation;
        this.scope = scope;
    }

    /**
     * Leaves the change in place and erases its record if loaded. Cancel in the tick ownership changes so cleanup
     * cannot undo the transfer, such as a newborn taking a bed.
     *
     * @param level the level where ownership changed
     */
    public void cancel(@Nonnull ServerLevel level) {
        // Once this change is settled, an equal record belongs to a later run
        if (this.scope.stopTracking(this.obligation)) {
            this.obligation.eraseRecord(level);
        }
    }

    /**
     * Attempts to undo the change immediately.
     *
     * @param level the level where the change was made
     */
    public void dispose(@Nonnull ServerLevel level) {
        if (this.scope.stopTracking(this.obligation)) {
            TeardownScope.undo(level, this.obligation);
        }
    }

}
