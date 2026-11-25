package dev.breezes.settlements.infrastructure.minecraft.behavior.foreground;

import dev.breezes.settlements.application.ai.execution.ForegroundActionArbiter;
import dev.breezes.settlements.application.ai.execution.ForegroundActionExecutor;
import dev.breezes.settlements.domain.ai.execution.ExecutionEndingReason;
import dev.breezes.settlements.domain.ai.memory.MemoryTypeRegistry;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import jakarta.inject.Inject;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.schedule.Activity;

import javax.annotation.Nonnull;
import java.util.Map;
import java.util.Set;

/**
 * Hosts foreground arbitration for one villager's vanilla brain and maintains FOREGROUND_ACTION_ACTIVE.
 * <p>
 * Remains active across idle periods and activity changes.
 */
public class ForegroundActionHostBehavior extends Behavior<Villager> {

    private static final Set<Activity> DAYTIME_ACTIVITIES_ADMITTING_PLANNED_WORK = Set.of(Activity.WORK, Activity.MEET, Activity.IDLE);

    private final ForegroundActionArbiter arbiter;
    private final ForegroundActionExecutor executor;

    @Inject
    public ForegroundActionHostBehavior(@Nonnull ForegroundActionArbiter arbiter,
                                        @Nonnull ForegroundActionExecutor executor) {
        super(Map.of());
        this.arbiter = arbiter;
        this.executor = executor;
    }

    @Override
    protected boolean checkExtraStartConditions(@Nonnull ServerLevel level, @Nonnull Villager villager) {
        return villager instanceof BaseVillager;
    }

    @Override
    protected boolean timedOut(long gameTime) {
        // A host timeout would stop a foreground run that may still be allowed to continue
        return false;
    }

    @Override
    protected boolean canStillUse(@Nonnull ServerLevel level, @Nonnull Villager villager, long gameTime) {
        // Keep arbitration available even when no foreground run is installed or the activity changes
        return true;
    }

    /**
     * Runs one arbitration tick and synchronizes FOREGROUND_ACTION_ACTIVE with whether a run is installed.
     * Does nothing for villagers that are not BaseVillager instances.
     *
     * @param gameTime current simulation time, in ticks
     */
    @Override
    protected void tick(@Nonnull ServerLevel level, @Nonnull Villager villager, long gameTime) {
        if (!(villager instanceof BaseVillager baseVillager)) {
            return;
        }

        long dayTime = level.getDayTime();
        Activity activity = villager.getBrain().getActiveNonCoreActivity().orElse(null);

        // Admit planned work during REST within the waking window so a nap cannot block the agenda
        boolean activityAdmitsPlanned = activity != null
                && (DAYTIME_ACTIVITIES_ADMITTING_PLANNED_WORK.contains(activity)
                || this.isRestWithinInstalledWakingWindow(baseVillager, activity, dayTime));
        this.arbiter.tick(level, baseVillager, activity, activityAdmitsPlanned, gameTime, dayTime);
        this.syncForegroundActionActiveMemory(baseVillager);
    }

    /**
     * Returns whether the activity is REST within the installed agenda's exact waking window.
     */
    private boolean isRestWithinInstalledWakingWindow(BaseVillager villager, Activity activity, long dayTime) {
        return activity == Activity.REST && villager.getSettlementsBrain().agendaExecution().isWithinWakingWindow(dayTime);
    }

    /**
     * Retires the installed run with RUNTIME_RETIRED and updates FOREGROUND_ACTION_ACTIVE.
     * Does nothing for villagers that are not BaseVillager instances.
     */
    @Override
    protected void stop(@Nonnull ServerLevel level, @Nonnull Villager villager, long gameTime) {
        if (villager instanceof BaseVillager baseVillager) {
            this.executor.stopInstalledRun(baseVillager, ExecutionEndingReason.RUNTIME_RETIRED, null, gameTime, level.getDayTime());
            this.syncForegroundActionActiveMemory(baseVillager);
        }
    }

    /**
     * Synchronizes FOREGROUND_ACTION_ACTIVE presence with whether a foreground run is installed.
     */
    private void syncForegroundActionActiveMemory(@Nonnull BaseVillager villager) {
        Brain<?> brain = villager.getBrain();
        MemoryModuleType<Boolean> memory = MemoryTypeRegistry.FOREGROUND_ACTION_ACTIVE.getModuleType();
        boolean occupied = villager.getSettlementsBrain().foregroundExecution().hasInstalledRun();
        if (occupied == brain.hasMemoryValue(memory)) {
            return;
        }

        if (occupied) {
            brain.setMemory(memory, true);
        } else {
            brain.eraseMemory(memory);
        }
    }

}
