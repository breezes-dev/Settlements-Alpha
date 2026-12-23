package dev.breezes.settlements.application.ai.execution;

import dev.breezes.settlements.application.ai.situational.SituationalRule;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.execution.ActionRecipient;
import dev.breezes.settlements.domain.ai.execution.EndedAction;
import dev.breezes.settlements.domain.ai.execution.ExecutionEndingReason;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.ai.execution.ExecutionOutcome;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.common.TranslatableName;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.world.CivilDateTime;
import dev.breezes.settlements.infrastructure.minecraft.text.TranslatableNameComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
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
     * The villager's reason for the catalog action, possibly empty. Null for an action prepared outside the catalog.
     */
    @Nullable
    String reason();

    /**
     * The selected target's entity type id and current name, or null when the proposal has no selected target.
     * The name is the full custom name, the player's username if the player has no custom name, or null for any
     * other target without a custom name.
     */
    @Nullable
    default ActionRecipient recipient() {
        return null;
    }

    /**
     * Builds an ended action for the given ending, or returns null for a proposal without a catalog behavior.
     * Captures the recipient as of this call if the action started and has a selected target.
     *
     * @param endingReason          why the action ended. Use an ending reason other than START_WINDOW_EXPIRED.
     * @param startedAt             when the action started, or null exactly when endingReason indicates no start
     * @param endedAt               when the action ended, possibly before startedAt after a clock rewind
     * @param displacingBehaviorKey the displacing action's catalog key, or null when there is no such key.
     *                              Only allowed with DISPLACED_BY_ANOTHER_ACTION.
     */
    @Nullable
    default EndedAction endedActionAt(@Nonnull ExecutionEndingReason endingReason,
                                      @Nullable CivilDateTime startedAt,
                                      @Nonnull CivilDateTime endedAt,
                                      @Nullable BehaviorKey displacingBehaviorKey) {
        BehaviorKey behaviorKey = this.behaviorKey();
        if (behaviorKey == null) {
            return null;
        }

        ExecutionOutcome outcome = ExecutionOutcome.builder()
                .behaviorKey(behaviorKey)
                .origin(this.origin())
                .situationalTier(this.situationalTier())
                .startedAt(startedAt)
                .endedAt(endedAt)
                .endingReason(endingReason)
                .displacingBehaviorKey(displacingBehaviorKey)
                .build();
        int installationSerial = this instanceof Planned planned
                ? planned.installationSerial()
                : EndedAction.NO_INSTALLATION_SERIAL;

        return EndedAction.builder()
                .outcome(outcome)
                .reason(this.reason())
                .recipient(startedAt == null ? null : this.recipient())
                .installationSerial(installationSerial)
                .build();
    }

    /**
     * A proposal for a catalog action from a block in an installed agenda.
     *
     * @param invocation         the planned behavior and its arguments
     * @param origin             the invocation's origin, either PLANNED_BLOCK_ACTION or PLANNED_GAP_FILLING
     * @param occurrence         the planned occurrence that receives the attempt's outcome
     * @param installationSerial the positive serial of the agenda installation that produced the invocation
     */
    record Planned(BehaviorInvocation invocation,
                   ExecutionOrigin origin,
                   PlannedOccurrence occurrence,
                   int installationSerial) implements ForegroundActionProposal {

        public Planned {
            Validate.notNull(invocation, "Planned proposal invocation must not be null");
            Validate.notNull(origin, "Planned proposal origin must not be null for %s", invocation.behaviorKey());
            Validate.isTrue(origin != ExecutionOrigin.SITUATIONAL,
                    "Planned proposal for %s must have a planned origin, not %s", invocation.behaviorKey(), origin);
            Validate.notNull(occurrence, "Planned proposal occurrence must not be null for %s",
                    invocation.behaviorKey());
            Validate.isTrue(installationSerial > 0, "Planned proposal for %s must have an installation serial above zero, not %d",
                    invocation.behaviorKey(), installationSerial);
        }

        @Override
        @Nullable
        public SituationalTier situationalTier() {
            return null;
        }

        @Override
        public String reason() {
            return this.invocation.reason();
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

        @Override
        public String reason() {
            return this.invocation.reason();
        }

        @Override
        @Nullable
        public ActionRecipient recipient() {
            LivingEntity target = this.selectedTarget;
            if (target == null) {
                return null;
            }

            return ActionRecipient.builder()
                    .entityTypeId(BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).toString())
                    .name(nameShownFor(target))
                    .build();
        }

        @Nullable
        private static TranslatableName nameShownFor(LivingEntity target) {
            Component customName = target.getCustomName();
            if (customName != null) {
                return TranslatableNameComponents.nameOf(customName);
            }
            // Usernames need no translation, and leaving a mob unnamed preserves localization by entity type
            if (target instanceof Player player) {
                return TranslatableName.untranslated(player.getGameProfile().getName());
            }

            return null;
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

        @Override
        @Nullable
        public String reason() {
            return null;
        }

    }

}
