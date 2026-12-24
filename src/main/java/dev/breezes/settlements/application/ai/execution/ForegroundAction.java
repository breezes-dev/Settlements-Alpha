package dev.breezes.settlements.application.ai.execution;

import dev.breezes.settlements.application.ai.behavior.teardown.TeardownObligation;
import dev.breezes.settlements.domain.ai.catalog.BehaviorCategory;
import dev.breezes.settlements.domain.ai.catalog.BehaviorChannel;
import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;

import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * One action a villager performs in the foreground, bound to that villager when created. Every method is called on the
 * server thread.
 * <p>
 * Stop is called exactly once for every action whose start returned normally, however its run ends, including after
 * advanceOneTick threw. An action whose start threw is not stopped, and neither is one whose preconditions failed.
 */
public interface ForegroundAction {

    /**
     * Returns whether the action may start now.
     *
     * @throws RuntimeException if checking the preconditions fails
     */
    boolean checkPreconditions();

    /**
     * Starts the action. Called at most once, and only after checkPreconditions returned true.
     *
     * @throws RuntimeException if the action cannot start; it must have released anything it acquired
     */
    void start();

    /**
     * Advances the action by one simulation tick. Called only while the action is started and not finished.
     *
     * @throws RuntimeException if the action fails
     */
    void advanceOneTick();

    /**
     * Releases everything the action holds. Safe to call more than once; later calls do nothing.
     */
    void stop();

    /**
     * Returns whether the action finished on its own.
     */
    boolean hasFinished();

    /**
     * Returns the channels the action occupies while it runs, empty when it occupies none.
     */
    Set<BehaviorChannel> occupiedChannels();

    /**
     * Returns how the action presents itself to players. The value may change while the action runs.
     */
    BehaviorDisplayMetadata displayInfo();

    /**
     * Returns the category the action works in.
     */
    BehaviorCategory category();

    /**
     * Returns whether the action admits interruption by situational work below emergency tier.
     */
    boolean isInterruptible();

    /**
     * Returns the factor the action applies to the villager's hunger drain while it runs; 1.0 leaves the drain
     * unchanged.
     */
    default double hungerDrainModifier() {
        return 1.0;
    }

    /**
     * Returns whether the action committed its effect since the previous call, and forgets the report. A report
     * raised while start, advanceOneTick, or stop runs is available once that call returns, including one that threw.
     */
    default boolean takeEffectCommittedReport() {
        return false;
    }

    /**
     * Returns whether the action reported a failed attempt since the previous call, and forgets the report. Reports
     * become available on the same terms as for takeEffectCommittedReport.
     */
    default boolean takeFailedAttemptReport() {
        return false;
    }

    /**
     * The changes still due for cleanup when this action stops. Empty by default.
     */
    default Collection<TeardownObligation> openObligations() {
        return List.of();
    }

    /**
     * Returns an identifier for log lines; it is not a catalog key.
     */
    String diagnosticId();

}
