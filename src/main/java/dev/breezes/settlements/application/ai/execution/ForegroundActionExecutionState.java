package dev.breezes.settlements.application.ai.execution;

import dev.breezes.settlements.application.ai.agenda.AgendaExecutionState;
import dev.breezes.settlements.application.ai.behavior.teardown.TeardownObligation;
import dev.breezes.settlements.domain.ai.catalog.BehaviorChannel;
import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.execution.CadenceFactKind;
import dev.breezes.settlements.domain.ai.execution.EndedAction;
import dev.breezes.settlements.domain.ai.execution.ExecutionEndingReason;
import dev.breezes.settlements.domain.ai.execution.ForegroundRunId;
import dev.breezes.settlements.domain.ai.situational.ForegroundActionArbitrationRules;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.world.CivilDateTime;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Manages at most one installed foreground run for a villager and records behavior cadence facts in
 * {@link BehaviorCadenceFacts}.
 * <p>
 * Cadence facts use the simulation time supplied to the call that records them. Actions without a catalog behavior
 * key produce no cadence facts.
 * <p>
 * Not thread-safe; use only on the server thread.
 */
public final class ForegroundActionExecutionState {

    private final BehaviorCadenceFacts cadenceFacts;

    @Nullable
    private InstalledForegroundRun installedRun;

    @Nullable
    private EndedForegroundRun lastEndedRun;

    /**
     * Creates execution state with no installed or previously ended run.
     *
     * @param cadenceFacts destination for the villager's behavior cadence facts
     */
    public ForegroundActionExecutionState(@Nonnull BehaviorCadenceFacts cadenceFacts) {
        this.cadenceFacts = cadenceFacts;
    }

    /**
     * Returns whether a foreground run is installed.
     */
    public boolean hasInstalledRun() {
        return this.installedRun != null;
    }

    /**
     * Returns the installed run, or null when none is installed.
     */
    @Nullable
    public InstalledForegroundRun installedRun() {
        return this.installedRun;
    }

    /**
     * Returns the most recently ended run, or null when none has ended. Failed starts do not replace this record.
     */
    @Nullable
    public EndedForegroundRun lastEndedRun() {
        return this.lastEndedRun;
    }

    /**
     * Returns the channels the installed run occupies, empty when none is installed.
     */
    public Set<BehaviorChannel> occupiedChannels() {
        InstalledForegroundRun run = this.installedRun;
        return run == null ? Set.of() : run.getAction().occupiedChannels();
    }

    /**
     * Returns the installed run's display metadata, or null when none is installed.
     */
    @Nullable
    public BehaviorDisplayMetadata displayInfo() {
        InstalledForegroundRun run = this.installedRun;
        if (run == null) {
            return null;
        }
        return run.getAction().displayInfo();
    }

    /**
     * Returns the factor the installed run applies to the villager's hunger drain, 1.0 when none is installed.
     */
    public double hungerDrainModifier() {
        InstalledForegroundRun run = this.installedRun;
        return run == null ? 1.0 : run.getAction().hungerDrainModifier();
    }

    /**
     * The installed run's open obligations. Empty when no run is installed.
     */
    public Collection<TeardownObligation> openObligations() {
        InstalledForegroundRun run = this.installedRun;
        if (run == null) {
            return List.of();
        }

        return run.getAction().openObligations();
    }

    /**
     * Attempts to start the proposed action and install it as the foreground run.
     * <p>
     * Failed preconditions or a RuntimeException from checking preconditions or starting the action leave no run
     * installed. Such exceptions are captured in the result.
     * <p>
     * For planned proposals, notifies the occurrence on success or failure. Failed or throwing precondition checks
     * yield a result with no ended action for situational proposals.
     *
     * @param action     the action prepared for the proposal
     * @param runCeiling maximum simulation-time duration; must be positive
     * @param civilCap   the civil moment at which the run must stop; null when no civil cap applies
     * @param gameTime   current simulation time, in ticks
     * @param now        civil time of the start or failed attempt
     * @throws IllegalStateException    if a run is already installed
     * @throws IllegalArgumentException if runCeiling is not positive
     */
    ForegroundActionInstallResult tryInstall(@Nonnull ForegroundRunId runId,
                                             @Nonnull ForegroundActionProposal proposal,
                                             @Nonnull ForegroundAction action,
                                             @Nonnull ClockTicks runCeiling,
                                             @Nullable CivilDateTime civilCap,
                                             long gameTime,
                                             @Nonnull CivilDateTime now) {
        Validate.validState(this.installedRun == null, "A foreground run is already installed");

        ForegroundActionInstallResult refusal = this.checkPreconditions(proposal, action, gameTime, now);
        if (refusal != null) {
            return refusal;
        }

        return this.start(runId, proposal, action, runCeiling, civilCap, gameTime, now);
    }

    /**
     * Attempts to replace the installed run with a situational proposal's action.
     * <p>
     * The installed run remains active if the candidate's preconditions fail or throw. After they pass, the installed
     * run ends with DISPLACED_BY_ANOTHER_ACTION, and the handler receives that ending while no run is installed and
     * before the candidate starts. A RuntimeException from starting the candidate is captured in the result and leaves
     * no run installed; the previous run is not restored.
     * <p>
     * If the handler throws, its exception propagates and the candidate is not started.
     *
     * @param action                   the action prepared for the proposal
     * @param runCeiling               maximum simulation-time duration of the new run; must be positive
     * @param civilCap                 the civil moment at which the new run must stop; null when no civil cap applies
     * @param gameTime                 current simulation time, in ticks
     * @param now                      civil time of the displacement and the candidate's start or failed attempt
     * @param replacedRunEndingHandler receives the displaced run's ending; must leave the foreground unoccupied
     * @throws IllegalStateException    if no run is installed, or the handler installed one
     * @throws IllegalArgumentException if the proposal is planned or runCeiling is not positive
     */
    ForegroundActionInstallResult tryReplace(@Nonnull ForegroundRunId runId,
                                             @Nonnull ForegroundActionProposal proposal,
                                             @Nonnull ForegroundAction action,
                                             @Nonnull ClockTicks runCeiling,
                                             @Nullable CivilDateTime civilCap,
                                             long gameTime,
                                             @Nonnull CivilDateTime now,
                                             @Nonnull Consumer<ForegroundRunEnding> replacedRunEndingHandler) {
        InstalledForegroundRun outgoing = this.installedRun;
        Validate.validState(outgoing != null, "No foreground run is installed to displace");
        Validate.isTrue(!(proposal instanceof ForegroundActionProposal.Planned),
                "A planned proposal for %s cannot displace a foreground run", proposal.behaviorKey());

        ForegroundActionInstallResult refusal = this.checkPreconditions(proposal, action, gameTime, now);
        if (refusal != null) {
            return refusal;
        }

        ForegroundRunEnding replaced = this.endRun(outgoing, ExecutionEndingReason.DISPLACED_BY_ANOTHER_ACTION, gameTime, now,
                proposal.behaviorKey(), null);
        // Report the outgoing ending before startup so observers cannot see the replacement as already active
        replacedRunEndingHandler.accept(replaced);
        Validate.validState(this.installedRun == null,
                "A foreground run was installed while the run it replaces was being reported as ended");

        return this.start(runId, proposal, action, runCeiling, civilCap, gameTime, now);
    }

    /**
     * Records a MISSING_FROM_CATALOG refusal without changing any installed run.
     * <p>
     * Returns an ended action and notifies the occurrence only for planned proposals. Records the behavior's attempt
     * as failed for both planned and situational proposals.
     *
     * @param gameTime current simulation time, in ticks
     * @param now      civil time of the failed attempt
     */
    ForegroundActionInstallResult rejectMissingCatalogBehavior(@Nonnull ForegroundActionProposal proposal,
                                                               long gameTime,
                                                               @Nonnull CivilDateTime now) {
        this.recordFailedAttempt(proposal, gameTime);
        EndedAction endedAction = proposal instanceof ForegroundActionProposal.Planned
                ? this.reportFailedStart(proposal, ExecutionEndingReason.MISSING_FROM_CATALOG, gameTime, now)
                : null;
        return ForegroundActionInstallResult.builder()
                .status(ForegroundActionInstallStatus.MISSING_FROM_CATALOG)
                .actionId(String.valueOf(proposal.behaviorKey()))
                .endedAction(endedAction)
                .build();
    }

    /**
     * Advances the installed action by one simulation tick, ending the run if the action finishes or advancing throws
     * a RuntimeException. A reached deadline ends the run without advancing the action.
     *
     * @param gameTime current simulation time, in ticks
     * @param now      civil time used for deadline checks and the ending timestamp
     * @return the run's ending, or null when no run is installed or the run continues
     */
    @Nullable
    ForegroundRunEnding advance(long gameTime, @Nonnull CivilDateTime now) {
        InstalledForegroundRun run = this.installedRun;
        if (run == null) {
            return null;
        }

        // Check deadlines before advancing so an expired action cannot commit another tick's effects
        ForegroundRunEnding deadlineEnding = this.endRunAtReachedDeadline(gameTime, now);
        if (deadlineEnding != null) {
            return deadlineEnding;
        }

        ForegroundAction action = run.getAction();
        try {
            action.advanceOneTick();
        } catch (RuntimeException e) {
            return this.endRun(run, ExecutionEndingReason.EXCEPTION_WHILE_RUNNING, gameTime, now, null, e);
        }
        this.recordActionReports(run.getProposal().behaviorKey(), action, gameTime);
        if (action.hasFinished()) {
            return this.endRun(run, ExecutionEndingReason.COMPLETED, gameTime, now, null, null);
        }

        return null;
    }

    /**
     * Ends the installed run without advancing its action when it has reached its civil cap or its ceiling, with
     * BLOCK_BOUNDARY_CAP_REACHED or RUN_CEILING_REACHED.
     *
     * @param gameTime current simulation time, in ticks
     * @param now      civil time used for the deadline check and the ending timestamp
     * @return the run's ending, or null when no run is installed or the run has reached neither limit
     */
    @Nullable
    ForegroundRunEnding endRunAtReachedDeadline(long gameTime, @Nonnull CivilDateTime now) {
        InstalledForegroundRun run = this.installedRun;
        if (run == null) {
            return null;
        }

        ExecutionEndingReason limitReached = run.getEffectiveDeadline().reachedLimitAt(gameTime, now);
        return limitReached == null ? null : this.endRun(run, limitReached, gameTime, now, null, null);
    }

    /**
     * Stops the installed run for an externally requested reason.
     *
     * @param endingReason          why the run is stopped; one of DISPLACED_BY_ANOTHER_ACTION,
     *                              ACTIVITY_NO_LONGER_ADMITS, CLOCK_JUMP_DETECTED, or RUNTIME_RETIRED
     * @param displacingBehaviorKey the replacing action's catalog key, or null when absent; only allowed with
     *                              DISPLACED_BY_ANOTHER_ACTION
     * @param gameTime              current simulation time, in ticks
     * @param now                   civil time of the ending
     * @return the run's ending, or null when no run is installed
     * @throws IllegalArgumentException if the reason is not an externally requested one, or the displacing behavior
     *                                  accompanies another reason
     */
    @Nullable
    ForegroundRunEnding stopInstalledRun(@Nonnull ExecutionEndingReason endingReason,
                                         @Nullable BehaviorKey displacingBehaviorKey,
                                         long gameTime,
                                         @Nonnull CivilDateTime now) {
        Validate.isTrue(isExternalStopReason(endingReason), "Foreground run cannot be stopped on request for reason %s", endingReason);
        Validate.isTrue(displacingBehaviorKey == null || endingReason == ExecutionEndingReason.DISPLACED_BY_ANOTHER_ACTION,
                "Displacing behavior %s is only allowed with DISPLACED_BY_ANOTHER_ACTION, not %s", displacingBehaviorKey, endingReason);

        InstalledForegroundRun run = this.installedRun;
        if (run == null) {
            return null;
        }

        return this.endRun(run, endingReason, gameTime, now, displacingBehaviorKey, null);
    }

    /**
     * Shortens the installed run's civil cap, or adds one when none exists, using the supplied agenda and the run's
     * original proposal and start time. Exempt runs and runs the agenda does not cap keep their limits.
     * <p>
     * Does nothing when no run is installed. A reached cap ends the run at the next deadline check rather than here.
     */
    public void shortenCivilCapToAgendaCap(@Nonnull AgendaExecutionState agenda) {
        InstalledForegroundRun run = this.installedRun;
        if (run == null) {
            return;
        }

        CivilDateTime cap = civilCapFor(run.getProposal(), agenda, run.getStartedAt().dayTime());
        if (cap != null) {
            run.shortenCivilCap(cap);
        }
    }

    /**
     * Returns the agenda's civil cap for the proposal at the given start time, or null when the proposal is exempt
     * or the agenda supplies no cap.
     *
     * @param dayTime the proposed start's absolute world day time, in ticks
     */
    @Nullable
    static CivilDateTime civilCapFor(@Nonnull ForegroundActionProposal proposal,
                                     @Nonnull AgendaExecutionState agenda,
                                     long dayTime) {
        SituationalTier tier = proposal.situationalTier();
        if (tier != null && ForegroundActionArbitrationRules.isExemptFromBlockBoundaryCap(tier)) {
            return null;
        }

        return agenda.ordinaryRunCapStartingAt(dayTime);
    }

    private static boolean isExternalStopReason(ExecutionEndingReason endingReason) {
        return switch (endingReason) {
            case DISPLACED_BY_ANOTHER_ACTION, ACTIVITY_NO_LONGER_ADMITS, CLOCK_JUMP_DETECTED, RUNTIME_RETIRED -> true;
            default -> false;
        };
    }

    private static void reportOutcomeToPlannedOccurrence(ForegroundActionProposal proposal,
                                                         @Nullable EndedAction endedAction,
                                                         long gameTime) {
        if (endedAction != null && proposal instanceof ForegroundActionProposal.Planned planned) {
            planned.occurrence().reportAttemptEnded(endedAction.outcome(), gameTime);
        }
    }

    /**
     * Returns the refusal when the action cannot start, or null when its preconditions are met.
     * RuntimeExceptions from checking preconditions are captured in the refusal.
     */
    @Nullable
    private ForegroundActionInstallResult checkPreconditions(ForegroundActionProposal proposal,
                                                             ForegroundAction action,
                                                             long gameTime,
                                                             CivilDateTime now) {
        boolean planned = proposal instanceof ForegroundActionProposal.Planned;

        boolean preconditionsMet;
        try {
            preconditionsMet = action.checkPreconditions();
        } catch (RuntimeException e) {
            this.recordFailedAttempt(proposal, gameTime);
            EndedAction endedAction = planned
                    ? this.reportFailedStart(proposal, ExecutionEndingReason.EXCEPTION_BEFORE_START, gameTime, now)
                    : null;
            return ForegroundActionInstallResult.builder()
                    .status(ForegroundActionInstallStatus.PRECONDITIONS_THREW)
                    .actionId(action.diagnosticId())
                    .endedAction(endedAction)
                    .failure(e)
                    .build();
        }
        if (preconditionsMet) {
            return null;
        }

        this.recordFailedAttempt(proposal, gameTime);
        EndedAction endedAction = planned
                ? this.reportFailedStart(proposal, ExecutionEndingReason.PRECONDITIONS_FAILED, gameTime, now)
                : null;
        return ForegroundActionInstallResult.builder()
                .status(ForegroundActionInstallStatus.PRECONDITIONS_FAILED)
                .actionId(action.diagnosticId())
                .endedAction(endedAction)
                .build();
    }

    private ForegroundActionInstallResult start(ForegroundRunId runId,
                                                ForegroundActionProposal proposal,
                                                ForegroundAction action,
                                                ClockTicks runCeiling,
                                                @Nullable CivilDateTime civilCap,
                                                long gameTime,
                                                CivilDateTime now) {
        try {
            action.start();
        } catch (RuntimeException e) {
            // A failed start may still have committed an effect; preserve that report alongside the failed attempt
            this.recordActionReports(proposal.behaviorKey(), action, gameTime);
            this.recordFailedAttempt(proposal, gameTime);
            EndedAction endedAction = this.reportFailedStart(proposal, ExecutionEndingReason.EXCEPTION_BEFORE_START, gameTime, now);
            return ForegroundActionInstallResult.builder()
                    .status(ForegroundActionInstallStatus.START_THREW)
                    .actionId(action.diagnosticId())
                    .endedAction(endedAction)
                    .failure(e)
                    .build();
        }

        this.installedRun = InstalledForegroundRun.builder()
                .id(runId)
                .proposal(proposal)
                .action(action)
                .runCeiling(runCeiling)
                .civilCap(civilCap)
                .startedAtGameTime(gameTime)
                .startedAt(now)
                .build();
        this.recordActionReports(proposal.behaviorKey(), action, gameTime);
        if (proposal instanceof ForegroundActionProposal.Planned planned) {
            planned.occurrence().reportAttemptStarted(gameTime, now);
        }

        return ForegroundActionInstallResult.builder()
                .status(ForegroundActionInstallStatus.INSTALLED)
                .actionId(action.diagnosticId())
                .build();
    }

    private void recordFailedAttempt(ForegroundActionProposal proposal, long gameTime) {
        BehaviorKey behaviorKey = proposal.behaviorKey();
        if (behaviorKey != null) {
            this.cadenceFacts.record(behaviorKey, CadenceFactKind.ATTEMPT_FAILED, gameTime);
        }
    }

    /**
     * Consumes pending cadence reports for the catalog behavior at gameTime.
     * <p>
     * Does nothing without a behavior key.
     */
    private void recordActionReports(@Nullable BehaviorKey behaviorKey, ForegroundAction action, long gameTime) {
        if (behaviorKey == null) {
            return;
        }

        if (action.takeEffectCommittedReport()) {
            this.cadenceFacts.record(behaviorKey, CadenceFactKind.EFFECT_COMMITTED, gameTime);
        }
        if (action.takeFailedAttemptReport()) {
            this.cadenceFacts.record(behaviorKey, CadenceFactKind.ATTEMPT_FAILED, gameTime);
        }
    }

    @Nullable
    private EndedAction reportFailedStart(ForegroundActionProposal proposal,
                                          ExecutionEndingReason endingReason,
                                          long gameTime,
                                          CivilDateTime now) {
        EndedAction endedAction = proposal.endedActionAt(endingReason, null, now, null);
        reportOutcomeToPlannedOccurrence(proposal, endedAction, gameTime);

        return endedAction;
    }

    /**
     * Ends the installed run even if stopping it throws a RuntimeException, preserving action and stop failures in
     * the returned ending.
     */
    private ForegroundRunEnding endRun(InstalledForegroundRun run,
                                       ExecutionEndingReason endingReason,
                                       long gameTime,
                                       CivilDateTime now,
                                       @Nullable BehaviorKey displacingBehaviorKey,
                                       @Nullable RuntimeException actionFailure) {
        ForegroundAction action = run.getAction();
        RuntimeException stopFailure = null;
        try {
            action.stop();
        } catch (RuntimeException e) {
            // The run must still end, or a throwing stop would keep the villager's foreground occupied forever.
            stopFailure = e;
        }

        BehaviorKey behaviorKey = run.getProposal().behaviorKey();
        this.recordActionReports(behaviorKey, action, gameTime);
        if (behaviorKey != null) {
            this.cadenceFacts.record(behaviorKey, CadenceFactKind.RUN_ENDED, gameTime);
        }

        // Clear before reporting the ending so callbacks observe no installed run.
        this.installedRun = null;
        this.lastEndedRun = new EndedForegroundRun(run.getProposal().origin(), run.getStartedAtGameTime(), gameTime);
        EndedAction endedAction = run.end(endingReason, now, displacingBehaviorKey);
        reportOutcomeToPlannedOccurrence(run.getProposal(), endedAction, gameTime);

        return ForegroundRunEnding.builder()
                .runId(run.getId())
                .actionId(action.diagnosticId())
                .endingReason(endingReason)
                .endedAction(endedAction)
                .actionFailure(actionFailure)
                .stopFailure(stopFailure)
                .build();
    }

}
