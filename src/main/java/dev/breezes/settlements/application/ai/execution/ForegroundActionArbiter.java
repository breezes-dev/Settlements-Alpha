package dev.breezes.settlements.application.ai.execution;

import dev.breezes.settlements.application.ai.agenda.PlannedBehaviorSource;
import dev.breezes.settlements.application.ai.brain.ActivityArbiter;
import dev.breezes.settlements.application.ai.situational.SituationalBehaviorSource;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.ai.execution.ExecutionEndingReason;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.schedule.Activity;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Selects a villager's foreground action and decides whether its installed run continues or is replaced.
 */
@ServerScope
@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class ForegroundActionArbiter {

    private final ForegroundActionExecutor executor;
    private final SituationalBehaviorSource situationalSource;
    private final PlannedBehaviorSource plannedSource;

    /**
     * Runs one tick of foreground arbitration.
     * Call once per server tick per villager on the server thread.
     * <p>
     * A run started during this call is not advanced until a later call. A run that reaches its deadline ends with that
     * deadline's reason even when the activity stops admitting it on the same tick.
     *
     * @param activity              the villager's active non-core activity, or null when none is active
     * @param activityAdmitsPlanned whether the villager's activity admits planned work
     * @param gameTime              current simulation time, in ticks
     * @param dayTime               current absolute world day time, in ticks
     */
    public void tick(@Nonnull ServerLevel level,
                     @Nonnull BaseVillager villager,
                     @Nullable Activity activity,
                     boolean activityAdmitsPlanned,
                     long gameTime,
                     long dayTime) {
        this.situationalSource.advanceProbeClocks(villager);
        boolean activityReactive = activity != null && ActivityArbiter.isReactive(activity);
        // Agenda expiration and block transitions must still take effect while the activity excludes planned work
        this.plannedSource.advanceAgendaAndPublishExpiredOutcomes(villager, gameTime, dayTime, activityReactive);

        InstalledForegroundRun installedRun = villager.getSettlementsBrain().foregroundExecution().installedRun();
        if (installedRun != null) {
            // A deadline outranks an activity change on the same tick: at the bedtime both fall due, and the cap is
            // why the run ends
            if (this.executor.endRunAtReachedDeadline(villager, gameTime, dayTime)) {
                return;
            }
            if (isRunAdmittedDuring(installedRun, activity, activityReactive, activityAdmitsPlanned)) {
                this.continueOrDisplaceInstalledRun(level, villager, activity, activityReactive, installedRun, gameTime, dayTime);
                return;
            }

            this.executor.stopInstalledRun(villager, ExecutionEndingReason.ACTIVITY_NO_LONGER_ADMITS, null, gameTime, dayTime);
        }

        this.startForFreeVillager(level, villager, activity, activityReactive, activityAdmitsPlanned, gameTime, dayTime);
    }

    /**
     * Returns whether the installed run may continue during the activity.
     */
    static boolean isRunAdmittedDuring(@Nonnull InstalledForegroundRun run,
                                       @Nullable Activity activity,
                                       boolean activityReactive,
                                       boolean activityAdmitsPlanned) {
        if (run.getProposal() instanceof ForegroundActionProposal.SituationalProposal situational) {
            return SituationalBehaviorSource.isAdmissibleDuring(situational.rule(), activity, activityReactive);
        }

        return activityAdmitsPlanned;
    }

    private void continueOrDisplaceInstalledRun(ServerLevel level,
                                                BaseVillager villager,
                                                @Nullable Activity activity,
                                                boolean activityReactive,
                                                InstalledForegroundRun installedRun,
                                                long gameTime,
                                                long dayTime) {
        ForegroundActionProposal.SituationalProposal candidate =
                this.situationalSource.propose(level, villager, activity, activityReactive, installedRun, false, gameTime, dayTime);
        if (candidate != null) {
            if (this.executor.tryReplace(villager, candidate, gameTime, dayTime).wasInstalled()) {
                return;
            }
        }

        // A refused replacement must not prevent the current run from advancing
        this.executor.advance(villager, gameTime, dayTime);
    }

    private void startForFreeVillager(ServerLevel level,
                                      BaseVillager villager,
                                      @Nullable Activity activity,
                                      boolean activityReactive,
                                      boolean activityAdmitsPlanned,
                                      long gameTime,
                                      long dayTime) {
        boolean blockActionDue = this.plannedSource.isBlockActionDue(villager, dayTime, activityAdmitsPlanned);
        ForegroundActionProposal.SituationalProposal candidate = this.situationalSource.propose(level, villager, activity,
                activityReactive, null, blockActionDue, gameTime, dayTime);
        if (candidate != null && this.executor.tryInstall(villager, candidate, gameTime, dayTime).wasInstalled()) {
            return;
        }

        // A failed situational installation must not block planned work
        ForegroundActionProposal.Planned planned = this.plannedSource.proposeNext(villager, gameTime, dayTime, activityAdmitsPlanned);
        if (planned != null) {
            this.executor.tryInstall(villager, planned, gameTime, dayTime);
        }
    }

}
