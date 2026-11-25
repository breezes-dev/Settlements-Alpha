package dev.breezes.settlements.application.ai.execution;

import dev.breezes.settlements.application.ai.situational.SituationalRule;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.execution.ExecutionEndingReason;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.ai.execution.ExecutionOutcome;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.world.CivilDateTime;
import net.minecraft.world.entity.LivingEntity;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * What a source asks the foreground executor to run: planned work or a situational rule's action.
 */
public sealed interface ForegroundActionProposal {

    /**
     * Returns where the proposed action came from.
     */
    ExecutionOrigin origin();

    /**
     * Returns the admitting rule's tier, or null for a planned proposal.
     */
    @Nullable
    SituationalTier situationalTier();

    /**
     * Returns the catalog behavior the proposal intends, or null when the action is not a catalog behavior.
     */
    @Nullable
    BehaviorKey behaviorKey();

    /**
     * Returns the outcome of this proposal ending at the given moment, or null when the proposal has no catalog
     * behavior to report.
     *
     * @param startedAt the moment the action started; null exactly when the reason implies it never started
     */
    @Nullable
    default ExecutionOutcome outcomeEndingAt(@Nonnull ExecutionEndingReason endingReason,
                                             @Nullable CivilDateTime startedAt,
                                             @Nonnull CivilDateTime endedAt,
                                             @Nullable BehaviorKey displacingBehaviorKey) {
        BehaviorKey behaviorKey = this.behaviorKey();
        if (behaviorKey == null) {
            return null;
        }

        return ExecutionOutcome.builder()
                .behaviorKey(behaviorKey)
                .origin(this.origin())
                .situationalTier(this.situationalTier())
                .startedAt(startedAt)
                .endedAt(endedAt)
                .endingReason(endingReason)
                .displacingBehaviorKey(displacingBehaviorKey)
                .build();
    }

    /**
     * Planned work: a catalog behavior from an agenda block, whose planned occurrence owns the outcome.
     *
     * @param invocation the planned behavior and its arguments
     * @param origin     which planned source produced the invocation; never SITUATIONAL
     * @param occurrence the planned occurrence told how the attempt ended
     */
    record Planned(BehaviorInvocation invocation,
                   ExecutionOrigin origin,
                   PlannedOccurrence occurrence) implements ForegroundActionProposal {

        public Planned {
            Validate.notNull(invocation, "Planned proposal invocation must not be null");
            Validate.notNull(origin, "Planned proposal origin must not be null for %s", invocation.behaviorKey());
            Validate.isTrue(origin != ExecutionOrigin.SITUATIONAL,
                    "Planned proposal for %s must have a planned origin, not %s", invocation.behaviorKey(), origin);
            Validate.notNull(occurrence, "Planned proposal occurrence must not be null for %s",
                    invocation.behaviorKey());
        }

        @Override
        @Nullable
        public SituationalTier situationalTier() {
            return null;
        }

        @Override
        public BehaviorKey behaviorKey() {
            return this.invocation.behaviorKey();
        }

    }

    /**
     * A proposal made by a situational rule. Its tier is always the rule's own.
     */
    sealed interface SituationalProposal extends ForegroundActionProposal {

        /**
         * Returns the rule that admitted the proposal.
         */
        SituationalRule rule();

        @Override
        default ExecutionOrigin origin() {
            return ExecutionOrigin.SITUATIONAL;
        }

        @Override
        default SituationalTier situationalTier() {
            return this.rule().tier();
        }

    }

    /**
     * A situational rule's request to run a catalog behavior.
     *
     * @param rule           the rule that admitted the proposal
     * @param invocation     the behavior to run and its arguments
     * @param selectedTarget the entity chosen for this attempt, or null when no target was supplied
     */
    record SituationalCatalog(SituationalRule rule,
                              BehaviorInvocation invocation,
                              @Nullable LivingEntity selectedTarget) implements SituationalProposal {

        public SituationalCatalog {
            Validate.notNull(rule, "Situational catalog proposal rule must not be null");
            Validate.notNull(invocation, "Situational catalog proposal invocation must not be null for tier %s",
                    rule.tier());
        }

        @Override
        public BehaviorKey behaviorKey() {
            return this.invocation.behaviorKey();
        }

    }

    /**
     * A situational rule's request to run an action it prepared itself, for composite actions that are not catalog
     * behaviors. The proposal has no catalog behavior key.
     *
     * @param rule       the rule that admitted the proposal
     * @param action     the prepared action
     * @param runCeiling the longest the run may last in simulation time
     */
    record SituationalPrepared(SituationalRule rule,
                               ForegroundAction action,
                               ClockTicks runCeiling) implements SituationalProposal {

        public SituationalPrepared {
            Validate.notNull(rule, "Situational prepared proposal rule must not be null");
            Validate.notNull(action, "Situational prepared proposal action must not be null for tier %s", rule.tier());
            Validate.notNull(runCeiling, "Situational prepared proposal run ceiling must not be null for %s",
                    action.diagnosticId());
        }

        @Override
        @Nullable
        public BehaviorKey behaviorKey() {
            return null;
        }

    }

}
