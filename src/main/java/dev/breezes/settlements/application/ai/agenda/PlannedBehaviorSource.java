package dev.breezes.settlements.application.ai.agenda;

import dev.breezes.settlements.application.ai.brain.IVillagerBrain;
import dev.breezes.settlements.application.ai.execution.ForegroundActionExecutor;
import dev.breezes.settlements.application.ai.execution.ForegroundActionProposal;
import dev.breezes.settlements.application.ai.execution.InstalledForegroundRun;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import jakarta.inject.Inject;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Supplies planned foreground actions and maintains a villager's agenda progress.
 * <p>
 * With no agenda installed, maintenance has no effect, no action is due, and no proposal is returned. Per-tick
 * operations allocate nothing unless progress changes or a proposal is selected.
 */
@ServerScope
public final class PlannedBehaviorSource {

    private final ForegroundActionExecutor executor;

    @Inject
    PlannedBehaviorSource(@Nonnull ForegroundActionExecutor executor) {
        this.executor = executor;
    }

    /**
     * Advances the villager's block windows and pauses to the given moments and publishes the outcomes of behaviors
     * whose start windows have ended. Updates progress even when the activity excludes planned work or civil time
     * has not advanced.
     *
     * @param activityReactive whether the villager's current activity responds to danger, a raid, or a bell
     */
    public void advanceAgendaAndPublishExpiredOutcomes(@Nonnull BaseVillager villager,
                                                       long gameTime,
                                                       long dayTime,
                                                       boolean activityReactive) {
        IVillagerBrain brain = villager.getSettlementsBrain();
        AgendaExecutionState agenda = brain.agendaExecution();
        agenda.advanceBlocksAndPauses(gameTime, dayTime, originOf(brain.foregroundExecution().installedRun()),
                brain.foregroundExecution().lastEndedRun(), activityReactive);
        this.executor.publishOutcomes(villager, agenda.takeExpiredOutcomes());
    }

    /**
     * Returns whether the current block has a pending action whose window has begun and the current activity
     * admits planned work. The action remains due during selection breaks. Call after {@link #advanceAgendaAndPublishExpiredOutcomes}.
     *
     * @param activityAdmitsPlanned whether the villager's current activity admits planned work
     */
    public boolean isBlockActionDue(@Nonnull BaseVillager villager, long dayTime, boolean activityAdmitsPlanned) {
        return villager.getSettlementsBrain().agendaExecution().isBlockActionDue(dayTime, activityAdmitsPlanned);
    }

    /**
     * Returns the next eligible planned proposal, or null when none is available. The villager must have no foreground
     * run installed. Call after {@link #advanceAgendaAndPublishExpiredOutcomes}.
     *
     * @param activityAdmitsPlanned whether the villager's current activity admits planned work
     */
    @Nullable
    public ForegroundActionProposal.Planned proposeNext(@Nonnull BaseVillager villager,
                                                        long gameTime,
                                                        long dayTime,
                                                        boolean activityAdmitsPlanned) {
        IVillagerBrain brain = villager.getSettlementsBrain();
        return brain.agendaExecution().nextProposal(gameTime, dayTime, null, brain.foregroundExecution().lastEndedRun(),
                activityAdmitsPlanned);
    }

    @Nullable
    private static ExecutionOrigin originOf(@Nullable InstalledForegroundRun run) {
        return run == null ? null : run.getProposal().origin();
    }

}
