package dev.breezes.settlements.application.ai.brain;

import dev.breezes.settlements.application.ai.agenda.AgendaExecutionState;
import dev.breezes.settlements.application.ai.execution.InstalledForegroundRun;
import dev.breezes.settlements.bootstrap.registry.activities.ActivityRegistry;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.ai.planning.BackgroundActivity;
import dev.breezes.settlements.domain.ai.threat.ThreatVerdict;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.time.Tickable;
import dev.breezes.settlements.domain.time.TimeOfDay;
import dev.breezes.settlements.domain.world.CivilDateTime;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.entity.schedule.Activity;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Objects;
import java.util.Set;

/**
 * Derives one villager's non-core activity from its current state, so reactive activities need no separate exit step.
 */
public final class ActivityArbiter {

    private static final Set<Activity> REACTIVE_ACTIVITIES = Set.of(
            ActivityRegistry.COMBAT,
            Activity.PANIC,
            Activity.PRE_RAID,
            ActivityRegistry.RAID_HIDE,
            ActivityRegistry.RAID_CELEBRATE,
            Activity.HIDE);

    private static final ClockTicks EVALUATION_INTERVAL = ClockTicks.seconds(1);

    /**
     * Limits how long a bell can keep HIDE eligible, even if no hiding place is found.
     * Vanilla's hiding timeout is 15 seconds.
     */
    private static final ClockTicks BELL_HIDE_DURATION = ClockTicks.seconds(15);

    private final BaseVillager villager;
    private final Tickable cadence;

    @Nullable
    private ThreatVerdict lastEvaluatedVerdict;

    private final ObservedStateStartTracker<Activity> activityObservation = new ObservedStateStartTracker<>();
    private final ObservedStateStartTracker<Boolean> sleepingObservation = new ObservedStateStartTracker<>();

    @Nullable
    private InstalledForegroundRun lastSeenInstalledRun;

    /**
     * The daily activity that was active when the installed situational run was seen to change, held until the
     * installed run changes again; null when the installed run is not situational or no daily activity was active.
     */
    @Nullable
    private Activity activityHeldBySituationalRun;

    ActivityArbiter(@Nonnull BaseVillager villager) {
        this.villager = villager;
        this.cadence = Tickable.staggered(EVALUATION_INTERVAL);
    }

    /**
     * Whether the activity responds to something (danger, a raid, or a bell).
     */
    public static boolean isReactive(@Nonnull Activity activity) {
        return REACTIVE_ACTIVITIES.contains(activity);
    }

    /**
     * Whether the raid has an active invasion wave in progress.
     *
     * @param raid the raid at the villager's position, or null when there is none
     */
    public static boolean isRaidWaveLive(@Nullable Raid raid) {
        return determineRaidActivity(raid) == ActivityRegistry.RAID_HIDE;
    }

    /**
     * Whether the raid is awaiting its first wave or a subsequent wave.
     *
     * @param raid the raid at the villager's position, or null when there is none
     */
    public static boolean isRaidAwaitingWave(@Nullable Raid raid) {
        return determineRaidActivity(raid) == Activity.PRE_RAID;
    }

    /**
     * The active non-core activity at the end of the last evaluation, or null before the first evaluation or when no
     * non-core activity was active.
     */
    @Nullable
    public Activity getRecordedActivity() {
        return this.activityObservation.getValue();
    }

    /**
     * The civil time of the last observed activity change, including a change to no non-core activity. Null until
     * the first observed change.
     */
    @Nullable
    public CivilDateTime getRecordedActivityStart() {
        return this.activityObservation.getStart();
    }

    /**
     * The civil time of the first asleep observation since the last awake observation. Null before the first
     * evaluation, when last observed awake, or when the villager has been observed asleep at every evaluation.
     */
    @Nullable
    public CivilDateTime getSleepStart() {
        if (!Boolean.TRUE.equals(this.sleepingObservation.getValue())) {
            return null;
        }
        return this.sleepingObservation.getStart();
    }

    /**
     * Re-derives and asserts the villager's activity if needed.
     * Must be called once per server tick.
     *
     * @param verdict the villager's current threat verdict
     */
    void tick(@Nonnull ThreatVerdict verdict) {
        Brain<Villager> brain = this.villager.getBrain();

        boolean cadenceElapsed = this.cadence.tickCheckAndReset(1);
        boolean verdictChanged = verdict != this.lastEvaluatedVerdict;
        Activity recordedActivity = this.activityObservation.getValue();
        boolean changedByAnotherWriter = recordedActivity == null || !brain.isActive(recordedActivity);
        InstalledForegroundRun installedRun = this.villager.getSettlementsBrain().foregroundExecution().installedRun();
        // Compared by reference: a run installed during the previous tick must set its activity before its first advance
        boolean installedRunChanged = installedRun != this.lastSeenInstalledRun;
        if (!cadenceElapsed && !verdictChanged && !changedByAnotherWriter && !installedRunChanged) {
            return;
        }

        if (installedRunChanged) {
            this.lastSeenInstalledRun = installedRun;
            this.activityHeldBySituationalRun = installedRun == null || installedRun.getProposal().origin() != ExecutionOrigin.SITUATIONAL
                    ? null
                    : dailyActivityOf(brain.getActiveNonCoreActivity().orElse(null));
        }

        ServerLevel level = (ServerLevel) this.villager.level();
        Activity desired = this.determineDesiredActivity(level, verdict);
        if (!brain.isActive(desired)) {
            if (desired == Activity.PANIC || desired == ActivityRegistry.COMBAT) {
                // Clear the previous activity's targets so the villager can choose where to navigate to
                brain.eraseMemory(MemoryModuleType.PATH);
                brain.eraseMemory(MemoryModuleType.WALK_TARGET);
                brain.eraseMemory(MemoryModuleType.LOOK_TARGET);

                brain.eraseMemory(MemoryModuleType.INTERACTION_TARGET);
            }

            brain.setActiveActivityIfPossible(desired);
        }

        this.lastEvaluatedVerdict = verdict;
        long dayTime = level.getDayTime();
        // Using the requested activity would force reevaluation on every tick if a different activity stayed active
        this.activityObservation.observe(brain.getActiveNonCoreActivity().orElse(null), dayTime);
        this.sleepingObservation.observe(this.villager.isSleeping(), dayTime);
    }

    private Activity determineDesiredActivity(@Nonnull ServerLevel level, @Nonnull ThreatVerdict verdict) {
        // Ahead of every raid row, so a fighting villager is never sent to shelter by a live wave
        if (verdict == ThreatVerdict.COMBAT) {
            return ActivityRegistry.COMBAT;
        }

        Activity raidActivity = determineRaidActivity(level.getRaidAt(this.villager.blockPosition()));
        if (verdict == ThreatVerdict.PANIC) {
            if (raidActivity == ActivityRegistry.RAID_HIDE) {
                // A panicking villager during a raid hides
                return ActivityRegistry.RAID_HIDE;
            }

            // Non-raid panicking villagers flee
            return Activity.PANIC;
        }

        // The raid outranks the bell because HIDE ends on its own timer, which must not end shelter partway through a wave
        if (raidActivity != null) {
            return raidActivity;
        }

        boolean heardBellRecently = this.villager.getBrain().getMemory(MemoryModuleType.HEARD_BELL_TIME)
                .filter(bellTime -> level.getGameTime() < bellTime + BELL_HIDE_DURATION.getTicks())
                .isPresent();
        if (heardBellRecently) {
            return Activity.HIDE;
        }

        return this.villager.isBaby() ? this.determineBabyDailyActivity(level) : this.determineAdultDailyActivity(level);
    }

    /**
     * The activity the supplied raid calls for, or null when the raid is absent or requires no response.
     */
    @Nullable
    private static Activity determineRaidActivity(@Nullable Raid raid) {
        if (raid == null || raid.isStopped() || raid.isLoss()) {
            return null;
        }
        // Victory is checked before the wave rules: a won raid with no raiders left does not count as between waves,
        // so the wave rules alone would read it as a live wave
        if (raid.isVictory()) {
            return ActivityRegistry.RAID_CELEBRATE;
        }
        if (raid.hasFirstWaveSpawned() && !raid.isBetweenWaves()) {
            return ActivityRegistry.RAID_HIDE;
        }
        return Activity.PRE_RAID;
    }

    private Activity determineBabyDailyActivity(@Nonnull ServerLevel level) {
        int timeOfDay = Math.floorMod(level.getDayTime(), TimeOfDay.TICKS_PER_DAY);
        // TODO: babies don't have day plans, use vanilla logic
        return this.villager.getBrain().getSchedule().getActivityAt(timeOfDay);
    }

    private Activity determineAdultDailyActivity(@Nonnull ServerLevel level) {
        IVillagerBrain settlementsBrain = this.villager.getSettlementsBrain();
        AgendaExecutionState agenda = settlementsBrain.agendaExecution();
        // The planning lifecycle adopts a bundle for every adult before the activity is derived
        Validate.validState(agenda.hasInstalledAgenda(), "Adult villager %s has no installed agenda", this.villager.getUUID());
        long dayTime = level.getDayTime();

        // Bedtime owns the boundary, so a stale foreground run cannot keep the villager out of REST overnight
        if (!agenda.isWithinWakingWindow(dayTime)) {
            return Activity.REST;
        }

        // A running action needs matching ambient behavior even when the background names a different activity
        Activity foregroundActivity = this.foregroundActivityOf(settlementsBrain.foregroundExecution().installedRun());
        if (foregroundActivity != null) {
            return foregroundActivity;
        }

        return toMinecraftActivity(Objects.requireNonNull(agenda.backgroundActivityAt(dayTime)));
    }

    /**
     * The activity an installed run holds: a planned run's category decides it, a situational run keeps the activity
     * it was installed in, and combat calls for none.
     */
    @Nullable
    private Activity foregroundActivityOf(@Nullable InstalledForegroundRun run) {
        if (run == null) {
            return null;
        }
        if (run.getProposal().origin() == ExecutionOrigin.SITUATIONAL) {
            return this.activityHeldBySituationalRun;
        }

        return switch (run.category()) {
            case WORK -> Activity.WORK;
            case SOCIAL -> Activity.MEET;
            case LEISURE -> Activity.IDLE;
            case COMBAT -> null;
        };
    }

    /**
     * The activity itself when it is one of the daily activities, otherwise null.
     */
    @Nullable
    private static Activity dailyActivityOf(@Nullable Activity activity) {
        return activity == Activity.WORK || activity == Activity.MEET || activity == Activity.IDLE || activity == Activity.REST
                ? activity
                : null;
    }

    private static Activity toMinecraftActivity(@Nonnull BackgroundActivity backgroundActivity) {
        return switch (backgroundActivity) {
            case WORK -> Activity.WORK;
            case MEET -> Activity.MEET;
            case IDLE -> Activity.IDLE;
            case REST -> Activity.REST;
        };
    }

}
