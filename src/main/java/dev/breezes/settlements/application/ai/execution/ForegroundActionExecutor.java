package dev.breezes.settlements.application.ai.execution;

import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.ai.behavior.contracts.IBehavior;
import dev.breezes.settlements.domain.ai.catalog.BehaviorCreationRequest;
import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.catalog.BehaviorPlanningMetadata;
import dev.breezes.settlements.domain.ai.catalog.IBehaviorCatalog;
import dev.breezes.settlements.domain.ai.execution.EndedAction;
import dev.breezes.settlements.domain.ai.execution.ExecutionEndingReason;
import dev.breezes.settlements.domain.ai.execution.ForegroundRunId;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.world.CivilDateTime;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.infrastructure.minecraft.event.villager.VillagerActionEndedEvent;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.CustomLog;
import lombok.RequiredArgsConstructor;
import net.neoforged.neoforge.common.NeoForge;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;

/**
 * Runs villagers' foreground actions and publishes the endings of intended catalog actions.
 * <p>
 * A run installed from a situational catalog proposal whose rule declares a claim category holds the selected target in
 * that category through {@link InteractionTargetClaims} until the run ends, whatever the reason.
 * <p>
 * All operations must run on the server thread. Run ids are unique across villagers and brain rebuilds for the
 * lifetime of the server.
 * <p>
 * Clock arguments use the world's current simulation time for gameTime and absolute day time for dayTime, both in ticks.
 * Reuse the same clock readings for every operation within a tick.
 */
@ServerScope
@CustomLog(topic = "planning")
@RequiredArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class ForegroundActionExecutor {

    private final IBehaviorCatalog catalog;
    private final InteractionTargetClaims targetClaims;

    // Run ids are issued on the server thread, so the counter needs no synchronization.
    private long lastIssuedRunId = 0L;

    /**
     * Tries to start and install the proposal as the villager's foreground run.
     * Publishes any ended action produced by the attempt.
     *
     * @throws IllegalStateException if the villager already has a foreground run installed
     */
    public ForegroundActionInstallResult tryInstall(@Nonnull BaseVillager villager,
                                                    @Nonnull ForegroundActionProposal proposal,
                                                    long gameTime,
                                                    long dayTime) {
        return this.tryInstall(villager, proposal, gameTime, dayTime, false);
    }

    /**
     * Tries to replace the villager's installed run with a situational proposal. The installed run keeps running when
     * the proposal's preconditions fail or throw. Once they pass, the installed run ends and any ended action is
     * published while no run is installed, before the proposal starts.
     * <p>
     * A RuntimeException from starting the replacement is returned as a failed attempt with no run installed.
     *
     * @throws IllegalStateException    if the villager has no foreground run installed
     * @throws IllegalArgumentException if the proposal is a planned one
     */
    public ForegroundActionInstallResult tryReplace(@Nonnull BaseVillager villager,
                                                    @Nonnull ForegroundActionProposal proposal,
                                                    long gameTime,
                                                    long dayTime) {
        return this.tryInstall(villager, proposal, gameTime, dayTime, true);
    }

    /**
     * Advances the villager's installed run by one simulation tick, or ends it without advancing when a deadline is
     * reached. Publishes the ending if the run was for a catalog action. Does nothing when no run is installed.
     */
    public void advance(@Nonnull BaseVillager villager, long gameTime, long dayTime) {
        ForegroundActionExecutionState state = villager.getSettlementsBrain().foregroundExecution();
        if (!state.hasInstalledRun()) {
            return;
        }

        this.finish(villager, state.advance(gameTime, new CivilDateTime(dayTime)));
    }

    /**
     * Ends the villager's installed run without advancing it when the run has reached its civil cap or its ceiling,
     * and publishes the ending if the run was for a catalog action.
     *
     * @return whether a run ended
     */
    public boolean endRunAtReachedDeadline(@Nonnull BaseVillager villager, long gameTime, long dayTime) {
        ForegroundActionExecutionState state = villager.getSettlementsBrain().foregroundExecution();
        if (!state.hasInstalledRun()) {
            return false;
        }

        ForegroundRunEnding ending = state.endRunAtReachedDeadline(gameTime, new CivilDateTime(dayTime));
        this.finish(villager, ending);
        return ending != null;
    }

    /**
     * Stops the villager's installed run and publishes any ended action. Does nothing when no run is installed.
     *
     * @param endingReason          why the run is stopped: DISPLACED_BY_ANOTHER_ACTION, ACTIVITY_NO_LONGER_ADMITS,
     *                              CLOCK_JUMP_DETECTED, or RUNTIME_RETIRED
     * @param displacingBehaviorKey the displacing action's catalog key, or null when absent; allowed only with
     *                              DISPLACED_BY_ANOTHER_ACTION
     * @throws IllegalArgumentException if endingReason is not one of the allowed stop reasons, or a displacing behavior
     *                                  key is supplied for a reason other than DISPLACED_BY_ANOTHER_ACTION
     */
    public void stopInstalledRun(@Nonnull BaseVillager villager,
                                 @Nonnull ExecutionEndingReason endingReason,
                                 @Nullable BehaviorKey displacingBehaviorKey,
                                 long gameTime,
                                 long dayTime) {
        ForegroundActionExecutionState state = villager.getSettlementsBrain().foregroundExecution();
        this.finish(villager, state.stopInstalledRun(endingReason, displacingBehaviorKey, gameTime, new CivilDateTime(dayTime)));
    }

    /**
     * Publishes each ended action as a {@link VillagerActionEndedEvent} in list order. Allocates nothing for an
     * empty list.
     */
    public void publishEndedActions(@Nonnull BaseVillager villager, @Nonnull List<EndedAction> endedActions) {
        for (int i = 0; i < endedActions.size(); i++) {
            this.publish(villager, endedActions.get(i));
        }
    }

    private ForegroundActionInstallResult tryInstall(BaseVillager villager,
                                                     ForegroundActionProposal proposal,
                                                     long gameTime,
                                                     long dayTime,
                                                     boolean replace) {
        ForegroundActionExecutionState state = villager.getSettlementsBrain().foregroundExecution();
        CivilDateTime now = new CivilDateTime(dayTime);

        ForegroundAction action;
        ClockTicks runCeiling;
        if (proposal instanceof ForegroundActionProposal.SituationalPrepared prepared) {
            action = prepared.action();
            runCeiling = prepared.runCeiling();
        } else {
            BehaviorKey behaviorKey = proposal.behaviorKey();
            if (!this.catalog.exists(behaviorKey)) {
                ForegroundActionInstallResult refusal = state.rejectMissingCatalogBehavior(proposal, gameTime, now);
                log.error("Foreground action for villager {} skipped: behavior '{}' missing from catalog",
                        villager.getUUID(), refusal.actionId());
                this.publish(villager, refusal.endedAction());
                return refusal;
            }

            // A registered key with missing parts violates the catalog contract and must fail fast.
            BehaviorPlanningMetadata descriptor = this.catalog.getDescriptor(behaviorKey)
                    .orElseThrow(() -> missingCatalogPart(behaviorKey, "descriptor"));
            BehaviorDisplayMetadata displayInfo = this.catalog.getDisplayInfo(behaviorKey)
                    .orElseThrow(() -> missingCatalogPart(behaviorKey, "display info"));
            BehaviorCreationRequest.BehaviorCreationRequestBuilder creationRequest = BehaviorCreationRequest.builder();
            if (proposal instanceof ForegroundActionProposal.SituationalCatalog situational) {
                creationRequest.invocation(situational.invocation()).selectedTarget(situational.selectedTarget());
            } else {
                creationRequest.invocation(((ForegroundActionProposal.Planned) proposal).invocation());
            }
            IBehavior<BaseVillager> behavior = this.catalog.createBehavior(creationRequest.build())
                    .orElseThrow(() -> missingCatalogPart(behaviorKey, "factory"));
            action = new CatalogBehaviorAction(behavior, villager, descriptor, displayInfo);
            runCeiling = descriptor.getMaxRunDuration();
        }

        this.lastIssuedRunId++;
        ForegroundRunId runId = new ForegroundRunId(this.lastIssuedRunId);
        // Capture the agenda cap now: a later agenda change can only shorten it, never extend it
        CivilDateTime civilCap = ForegroundActionExecutionState.civilCapFor(proposal, villager.getSettlementsBrain().agendaExecution(), dayTime);
        ForegroundActionInstallResult result = replace
                ? state.tryReplace(runId, proposal, action, runCeiling, civilCap, gameTime, now,
                replacedRunEnding -> this.finish(villager, replacedRunEnding))
                : state.tryInstall(runId, proposal, action, runCeiling, civilCap, gameTime, now);

        if (result.failure() != null) {
            log.error("Foreground action '{}' threw before starting for villager {} ({})",
                    result.actionId(), villager.getUUID(), result.status(), result.failure());
        }
        if (result.wasInstalled()) {
            this.acquireTargetClaim(proposal, state.installedRun(), gameTime, now);
        }
        this.publish(villager, result.endedAction());

        return result;
    }

    /**
     * Takes the selected target of a situational catalog proposal for the run just installed, when the proposing rule
     * declares a claim category.
     */
    private void acquireTargetClaim(ForegroundActionProposal proposal, InstalledForegroundRun run, long gameTime, CivilDateTime now) {
        if (!(proposal instanceof ForegroundActionProposal.SituationalCatalog situational) || situational.selectedTarget() == null) {
            return;
        }

        Optional<InteractionCategory> category = situational.rule().claimCategory();
        category.ifPresent(interactionCategory ->
                this.targetClaims.acquire(run, situational.selectedTarget().getUUID(), interactionCategory, gameTime, now));
    }

    private static IllegalStateException missingCatalogPart(BehaviorKey behaviorKey, String part) {
        return new IllegalStateException("Catalog behavior '%s' has no %s".formatted(behaviorKey, part));
    }

    private void finish(BaseVillager villager, @Nullable ForegroundRunEnding ending) {
        if (ending == null) {
            return;
        }

        this.targetClaims.release(ending.runId());
        if (ending.actionFailure() != null) {
            log.error("Foreground action '{}' threw while running for villager {}; stopped it",
                    ending.actionId(), villager.getUUID(), ending.actionFailure());
        }
        if (ending.stopFailure() != null) {
            log.error("Foreground action '{}' threw while stopping for villager {}",
                    ending.actionId(), villager.getUUID(), ending.stopFailure());
        }

        this.publish(villager, ending.endedAction());
    }

    private void publish(BaseVillager villager, @Nullable EndedAction endedAction) {
        if (endedAction != null) {
            NeoForge.EVENT_BUS.post(new VillagerActionEndedEvent(villager, endedAction));
        }
    }

}
