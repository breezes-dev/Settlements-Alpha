package dev.breezes.settlements.application.ai.behavior.teardown;

import lombok.CustomLog;
import net.minecraft.server.level.ServerLevel;

import javax.annotation.Nonnull;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;

/**
 * The open obligations of one behavior run. Unloading the entity without stopping the run leaves its obligations open.
 */
@CustomLog(topic = "behavior")
public final class TeardownScope {

    private final Deque<TeardownObligation> live = new ArrayDeque<>();

    /**
     * Registers a temporary change and writes any required record. Register it in the same tick as the change because
     * the world can be saved between ticks.
     *
     * @param level the level where the change was made
     * @return a handle for early cleanup or transfer of ownership. Ignore it to leave cleanup until the run stops
     */
    public TemporaryArtifactHandle track(@Nonnull ServerLevel level, @Nonnull TeardownObligation obligation) {
        this.live.push(obligation);
        obligation.writeRecord(level);

        return new TemporaryArtifactHandle(obligation, this);
    }

    /**
     * Tries to undo each open change once, newest first. One failure does not stop the rest. Does nothing if empty.
     */
    public void teardownAll(@Nonnull ServerLevel level) {
        while (!this.live.isEmpty()) {
            TeardownObligation obligation = this.live.peek();
            this.stopTracking(obligation);
            undo(level, obligation);
        }
    }

    /**
     * Undoes a change the behavior still owns. Erases its record if loaded, including when ownership has passed to
     * someone else. If validation or cleanup throws, logs the failure and keeps the record for another attempt on load.
     */
    public static void undo(@Nonnull ServerLevel level, @Nonnull TeardownObligation obligation) {
        try {
            if (obligation.stillValid(level)) {
                obligation.discharge(level);
            }
            obligation.eraseRecord(level);
        } catch (Exception e) {
            log.error("Teardown obligation failed '{}'", obligation.describe(), e);
        }
    }

    /**
     * Removes the obligation from this scope without undoing its change or erasing its record. Returns whether this
     * scope was still tracking it.
     */
    boolean stopTracking(@Nonnull TeardownObligation obligation) {
        return this.live.remove(obligation);
    }

    /**
     * A read-only view of the obligations still tracked, newest first.
     */
    public Collection<TeardownObligation> openObligations() {
        return Collections.unmodifiableCollection(this.live);
    }

}
