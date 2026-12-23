package dev.breezes.settlements.application.ui.book.day;

import dev.breezes.settlements.application.ai.agenda.AgendaActionStanding;
import dev.breezes.settlements.application.ai.agenda.InstalledAgenda;
import dev.breezes.settlements.application.ai.brain.ActivityArbiter;
import dev.breezes.settlements.application.ai.brain.IVillagerBrain;
import dev.breezes.settlements.application.ai.execution.ForegroundActionExecutionState;
import dev.breezes.settlements.application.ai.execution.ForegroundActionProposal;
import dev.breezes.settlements.application.ai.execution.InstalledForegroundRun;
import dev.breezes.settlements.application.ai.situational.SituationalIntentionRules;
import dev.breezes.settlements.bootstrap.registry.activities.ActivityRegistry;
import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.catalog.IBehaviorCatalog;
import dev.breezes.settlements.domain.ai.execution.ActionRecipient;
import dev.breezes.settlements.domain.ai.execution.DayRecordDeed;
import dev.breezes.settlements.domain.ai.execution.DayRecordEntry;
import dev.breezes.settlements.domain.ai.execution.DayRecordReplanning;
import dev.breezes.settlements.domain.ai.execution.EndedAction;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.ai.execution.ExecutionOutcome;
import dev.breezes.settlements.domain.ai.execution.VillagerDayRecord;
import dev.breezes.settlements.domain.ai.planning.AgendaBlock;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFilling;
import dev.breezes.settlements.domain.ai.planning.PlanningBundle;
import dev.breezes.settlements.domain.ai.planning.invocation.AgendaInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.AmbientInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.ai.schedule.IWeekCycleProvider;
import dev.breezes.settlements.domain.ai.schedule.PlanDayType;
import dev.breezes.settlements.domain.common.TranslatableName;
import dev.breezes.settlements.domain.world.CivilDateTime;
import dev.breezes.settlements.domain.world.WorldCalendar;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.shared.annotations.functional.ServerSide;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import net.minecraft.world.entity.schedule.Activity;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * Builds Day snapshots using the villager's level clock and fits their values to the wire limits. Confined to the
 * server thread.
 */
@ServerSide
@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class VillagerDaySnapshotBuilder {

    /**
     * The plan serial of a day with no installed plan. Installation serials start above it.
     */
    public static final int NO_PLAN_SERIAL = 0;

    private final IBehaviorCatalog behaviorCatalog;
    private final IWeekCycleProvider weekCycleProvider;
    private final SituationalIntentionRules situationalIntentionRules;

    /**
     * The current calendar day's installation serial, or {@link #NO_PLAN_SERIAL} if that day has no installed plan.
     * Allocation-free.
     */
    public int todayPlanSerial(BaseVillager villager) {
        return planSerialOf(this.todaysAgenda(villager));
    }

    /**
     * Builds today's plan snapshot. The plan is absent unless an agenda is installed for the current calendar day.
     */
    public VillagerDayPlanSnapshot buildTodayPlan(BaseVillager villager) {
        InstalledAgenda agenda = this.todaysAgenda(villager);
        if (agenda == null) {
            return VillagerDayPlanSnapshot.builder().day(VillagerDayPlanDay.TODAY).planSerial(NO_PLAN_SERIAL).build();
        }

        PlanningBundle bundle = agenda.getBundle();
        VillagerDayPlan plan = planOf(bundle, this.weekCycleProvider.getDayType(bundle.calendarDay()),
                agenda.getInstalledAt(), this.behaviorCatalog::getDisplayInfo);
        return VillagerDayPlanSnapshot.builder()
                .day(VillagerDayPlanDay.TODAY)
                .planSerial(planSerialOf(agenda))
                .plan(plan)
                .build();
    }

    /**
     * Builds tomorrow's plan snapshot. The plan is absent unless a bundle is staged for the next calendar day.
     */
    public VillagerDayPlanSnapshot buildTomorrowPlan(BaseVillager villager) {
        PlanningBundle staged = villager.getSettlementsBrain().dailyPlanning().stagedNextDayBundle();
        PlanningBundle tomorrowsBundle = tomorrowsBundleOf(staged, clockCalendarDayOf(villager));
        if (tomorrowsBundle == null) {
            return VillagerDayPlanSnapshot.builder()
                    .day(VillagerDayPlanDay.TOMORROW)
                    .planSerial(NO_PLAN_SERIAL)
                    .build();
        }

        VillagerDayPlan plan = planOf(tomorrowsBundle, this.weekCycleProvider.getDayType(tomorrowsBundle.calendarDay()),
                null, this.behaviorCatalog::getDisplayInfo);
        return VillagerDayPlanSnapshot.builder()
                .day(VillagerDayPlanDay.TOMORROW)
                .planSerial(NO_PLAN_SERIAL)
                .plan(plan)
                .build();
    }

    /**
     * Builds today's block standings, what the villager is doing now, and which of the plan's chances are open.
     * With no plan for today there are no standings and no chance flags.
     */
    public VillagerDayProgressSnapshot buildProgress(BaseVillager villager) {
        IVillagerBrain brain = villager.getSettlementsBrain();
        long dayTime = villager.level().getDayTime();
        InstalledAgenda agenda = todaysAgendaOf(brain.agendaExecution().getInstalledAgenda(),
                WorldCalendar.calendarDayOf(dayTime));
        ActivityArbiter activityArbiter = brain.activity();
        Activity activity = activityArbiter.getRecordedActivity();
        boolean asleepInBed = villager.isSleeping();

        List<VillagerDayBlockStanding> standings = List.of();
        List<Boolean> openChances = List.of();
        VillagerDayNoChanceReason noChanceReason = null;
        if (agenda != null) {
            standings = standingsOf(agenda, dayTime);
            // A missing activity cannot be classified as reactive
            boolean activityReactive = activity != null && ActivityArbiter.isReactive(activity);
            openChances = this.situationalIntentionRules.admittedDuringActivity(
                    agenda.getBundle().situationalIntentions(), activity, activityReactive);
            if (!openChances.isEmpty() && !openChances.contains(Boolean.TRUE)) {
                noChanceReason = VillagerDayNoChanceReason.of(asleepInBed, activity == Activity.REST);
            }
        }

        return VillagerDayProgressSnapshot.builder()
                .planSerial(planSerialOf(agenda))
                .standings(standings)
                .now(nowOf(brain.foregroundExecution(), activity, asleepInBed,
                        activityArbiter.getSleepStart(), activityArbiter.getRecordedActivityStart()))
                .openChances(openChances)
                .noChanceReason(noChanceReason)
                .build();
    }

    /**
     * Builds the villager's day record as of the clock's calendar day, attributed against today's installed plan.
     */
    public VillagerDayRecordSnapshot buildRecord(BaseVillager villager) {
        IVillagerBrain brain = villager.getSettlementsBrain();
        return recordOf(brain.dayRecord(), clockCalendarDayOf(villager), planSerialOf(this.todaysAgenda(villager)),
                this.behaviorCatalog::getDisplayInfo);
    }

    /**
     * The installed agenda for the given calendar day, or null if absent or for a different day.
     */
    @Nullable
    static InstalledAgenda todaysAgendaOf(@Nullable InstalledAgenda installedAgenda, long clockCalendarDay) {
        if (installedAgenda == null || installedAgenda.getBundle().calendarDay() != clockCalendarDay) {
            return null;
        }
        return installedAgenda;
    }

    /**
     * The staged bundle for the day after the given calendar day, or null if absent or for a different day.
     */
    @Nullable
    static PlanningBundle tomorrowsBundleOf(@Nullable PlanningBundle stagedBundle, long clockCalendarDay) {
        if (stagedBundle == null || stagedBundle.calendarDay() != clockCalendarDay + 1) {
            return null;
        }
        return stagedBundle;
    }

    /**
     * The agenda's installation serial, or {@link #NO_PLAN_SERIAL} if the agenda is absent.
     */
    static int planSerialOf(@Nullable InstalledAgenda todaysAgenda) {
        if (todaysAgenda == null) {
            return NO_PLAN_SERIAL;
        }
        return todaysAgenda.getInstallationSerial();
    }

    /**
     * Builds a Day plan from a bundle. The behavior table preserves first occurrence in block order, with each
     * block's action before its filler and the chances after all blocks.
     *
     * @param installedAt   the installation time on the bundle's calendar day, or null for an uninstalled plan
     * @param displayLookup a lookup that returns an empty result for a behavior key without display information
     */
    static VillagerDayPlan planOf(PlanningBundle bundle,
                                  PlanDayType dayType,
                                  @Nullable CivilDateTime installedAt,
                                  Function<BehaviorKey, Optional<BehaviorDisplayMetadata>> displayLookup) {
        VillagerDayBehaviorTable table = new VillagerDayBehaviorTable(displayLookup);
        List<VillagerDayPlanBlock> blocks = new ArrayList<>(bundle.agenda().size());
        for (int blockIndex = 0; blockIndex < bundle.agenda().size(); blockIndex++) {
            AgendaBlock block = bundle.agenda().get(blockIndex);
            blocks.add(VillagerDayPlanBlock.builder()
                    .anchor(bundle.datedAnchor(blockIndex))
                    .action(intendedBehaviorOf(block.action(), table))
                    .filler(fillerOf(block.gapFilling(), table))
                    .intention(block.backgroundIntention())
                    .build());
        }
        List<VillagerDayIntendedBehavior> chances = new ArrayList<>(bundle.situationalIntentions().size());
        for (BehaviorInvocation intention : bundle.situationalIntentions()) {
            chances.add(intendedBehaviorOf(intention, table));
        }

        return VillagerDayPlan.builder()
                .calendarDay(bundle.calendarDay())
                .dayType(dayType)
                .author(bundle.author())
                .wake(bundle.datedWake())
                .bedtime(bundle.datedBedtime())
                .installedAt(installedAt)
                .blocks(blocks)
                .chances(chances)
                .behaviors(table.behaviors())
                .build();
    }

    /**
     * Builds the block standings at the given civil time, in agenda order.
     */
    static List<VillagerDayBlockStanding> standingsOf(InstalledAgenda agenda, long dayTime) {
        List<VillagerDayBlockStanding> standings = new ArrayList<>(agenda.getBlockCount());
        for (int blockIndex = 0; blockIndex < agenda.getBlockCount(); blockIndex++) {
            AgendaActionStanding actionStanding = agenda.actionStandingAt(blockIndex, dayTime);
            VillagerDayOutcome outcome = null;
            CivilDateTime endedAt = null;
            if (actionStanding == AgendaActionStanding.ENDED) {
                ExecutionOutcome executionOutcome = agenda.actionOutcomeOf(blockIndex);
                outcome = VillagerDayOutcome.of(executionOutcome.endingReason(),
                        executionOutcome.startWindowExpiryCause());
                endedAt = executionOutcome.endedAt();
            }
            boolean standingCanHaveStartTime = actionStanding == AgendaActionStanding.RUNNING
                    || actionStanding == AgendaActionStanding.ENDED;
            standings.add(VillagerDayBlockStanding.builder()
                    .position(agenda.positionOf(blockIndex))
                    .actionStanding(actionStanding)
                    .actionStartedAt(standingCanHaveStartTime ? agenda.actionStartedAtOf(blockIndex) : null)
                    .outcome(outcome)
                    .actionEndedAt(endedAt)
                    .build());
        }
        return standings;
    }

    /**
     * Converts the record to a snapshot of the clock's calendar day. A record held for another day reads as that
     * day's empty record, with no coverage claim and nothing dropped.
     *
     * @param todayPlanSerial the positive installation serial of today's plan, or {@link #NO_PLAN_SERIAL}
     */
    static VillagerDayRecordSnapshot recordOf(VillagerDayRecord record,
                                              long clockCalendarDay,
                                              int todayPlanSerial,
                                              Function<BehaviorKey, Optional<BehaviorDisplayMetadata>> displayLookup) {
        if (!record.isHeldFor(clockCalendarDay)) {
            return VillagerDayRecordSnapshot.builder()
                    .planSerial(todayPlanSerial)
                    .calendarDay(clockCalendarDay)
                    .epoch(record.getEpoch())
                    .entries(List.of())
                    .behaviors(List.of())
                    .build();
        }

        VillagerDayBehaviorTable table = new VillagerDayBehaviorTable(displayLookup);
        List<VillagerDayRecordEntry> entries = new ArrayList<>(record.entries().size());
        for (DayRecordEntry entry : record.entries()) {
            switch (entry) {
                case DayRecordDeed deed -> entries.add(deedOf(deed.endedAction(), todayPlanSerial, table));
                case DayRecordReplanning replanning -> entries.add(new VillagerDayReplanning(replanning.adoptedAt()));
            }
        }

        return VillagerDayRecordSnapshot.builder()
                .planSerial(todayPlanSerial)
                .calendarDay(record.getCalendarDay())
                .epoch(record.getEpoch())
                .coverageStartedAt(record.getCoverageStart())
                .droppedEarlierEntries(record.isDroppedEarlierEntries())
                .firstSequence(record.firstSequence())
                .entries(entries)
                .behaviors(table.behaviors())
                .build();
    }

    /**
     * Returns whether the deed is a planned block action with the given installation serial. The reserved serial
     * {@link #NO_PLAN_SERIAL} matches no deed.
     */
    static boolean isBlockActionOfPlan(EndedAction endedAction, int planSerial) {
        return planSerial != NO_PLAN_SERIAL
                && endedAction.outcome().origin() == ExecutionOrigin.PLANNED_BLOCK_ACTION
                && endedAction.installationSerial() == planSerial;
    }

    /**
     * Shortens a name past {@link VillagerDayLimits#MAX_RECIPIENT_NAME_CODE_POINTS} code points to that many, the last
     * being an ellipsis. Returns shorter names and names at the limit unchanged.
     */
    static String fitName(String name) {
        if (name.codePointCount(0, name.length()) <= VillagerDayLimits.MAX_RECIPIENT_NAME_CODE_POINTS) {
            return name;
        }

        int cut = name.offsetByCodePoints(0, VillagerDayLimits.MAX_RECIPIENT_NAME_CODE_POINTS - 1);
        return name.substring(0, cut) + "…";
    }

    /**
     * Fits the text of the recipient's name when present. Returns null if the recipient is absent or its entity type ID
     * exceeds the wire limit.
     */
    @Nullable
    static ActionRecipient fitRecipient(@Nullable ActionRecipient recipient) {
        if (recipient == null || recipient.entityTypeId().length() > VillagerDayLimits.MAX_KEY_LENGTH) {
            return null;
        }
        if (recipient.name() == null) {
            return recipient;
        }

        return ActionRecipient.builder()
                .entityTypeId(recipient.entityTypeId())
                .name(TranslatableName.builder()
                        .text(fitName(recipient.name().text()))
                        .translationKey(recipient.name().translationKey())
                        .build())
                .build();
    }

    /**
     * The Day idle activity, with ASLEEP taking precedence when the villager is asleep in a bed. An absent or
     * unmapped activity otherwise yields OTHER.
     */
    static VillagerDayIdleActivity idleActivityOf(@Nullable Activity activity, boolean asleepInBed) {
        if (asleepInBed) {
            return VillagerDayIdleActivity.ASLEEP;
        }
        if (activity == Activity.WORK) {
            return VillagerDayIdleActivity.WORK;
        }
        if (activity == Activity.MEET) {
            return VillagerDayIdleActivity.MEET;
        }
        if (activity == Activity.IDLE) {
            return VillagerDayIdleActivity.IDLE;
        }
        if (activity == Activity.REST) {
            return VillagerDayIdleActivity.REST;
        }
        if (activity == ActivityRegistry.COMBAT) {
            return VillagerDayIdleActivity.COMBAT;
        }
        if (activity == Activity.PANIC) {
            return VillagerDayIdleActivity.PANIC;
        }
        if (activity == Activity.HIDE) {
            return VillagerDayIdleActivity.HIDE;
        }
        if (activity == Activity.PRE_RAID) {
            return VillagerDayIdleActivity.PRE_RAID;
        }
        if (activity == ActivityRegistry.RAID_HIDE) {
            return VillagerDayIdleActivity.RAID_HIDE;
        }
        if (activity == ActivityRegistry.RAID_CELEBRATE) {
            return VillagerDayIdleActivity.RAID_CELEBRATE;
        }
        return VillagerDayIdleActivity.OTHER;
    }

    @Nullable
    private InstalledAgenda todaysAgenda(BaseVillager villager) {
        return todaysAgendaOf(villager.getSettlementsBrain().agendaExecution().getInstalledAgenda(),
                clockCalendarDayOf(villager));
    }

    private static long clockCalendarDayOf(BaseVillager villager) {
        return WorldCalendar.calendarDayOf(villager.level().getDayTime());
    }

    /**
     * The current run's snapshot when a run is installed. Otherwise, the idle state if the villager is asleep in a
     * bed or has a recorded activity, or null.
     */
    @Nullable
    static VillagerDayNow nowOf(ForegroundActionExecutionState foregroundExecution,
                                @Nullable Activity activity,
                                boolean asleepInBed,
                                @Nullable CivilDateTime sleepStart,
                                @Nullable CivilDateTime recordedActivityStart) {
        InstalledForegroundRun run = foregroundExecution.installedRun();
        if (run != null) {
            ForegroundActionProposal proposal = run.getProposal();
            // The page names no origin or reason for a prepared action, such as combat, which no invocation backs
            ExecutionOrigin origin = proposal instanceof ForegroundActionProposal.SituationalPrepared
                    ? null
                    : proposal.origin();
            BehaviorDisplayMetadata displayInfo = foregroundExecution.displayInfo();
            return VillagerDayNowRun.builder()
                    .display(displayInfo == null
                            ? VillagerDayBehaviorTable.UNKNOWN_BEHAVIOR_DISPLAY
                            : VillagerDayBehaviorTable.fitDisplay(displayInfo))
                    .startedAt(run.getStartedAt())
                    .origin(origin)
                    .recipient(fitRecipient(proposal.recipient()))
                    .reason(origin == null ? "" : proposal.reason())
                    .build();
        }
        // A villager loaded asleep without AI can stay asleep with no recorded activity
        if (activity == null && !asleepInBed) {
            return null;
        }

        return VillagerDayNowIdle.builder()
                .activity(idleActivityOf(activity, asleepInBed))
                .since(asleepInBed ? sleepStart : recordedActivityStart)
                .build();
    }

    @Nullable
    private static VillagerDayIntendedBehavior intendedBehaviorOf(@Nullable BehaviorInvocation invocation,
                                                                  VillagerDayBehaviorTable table) {
        if (invocation == null) {
            return null;
        }

        return VillagerDayIntendedBehavior.builder()
                .behaviorIndex(table.getOrAddBehaviorIndex(invocation.behaviorKey()))
                .reason(invocation.reason())
                .build();
    }

    private static VillagerDayFiller fillerOf(AgendaGapFilling gapFilling, VillagerDayBehaviorTable table) {
        List<AgendaInvocation> invocations = switch (gapFilling) {
            case AgendaGapFilling.AmbientFilling ambient -> List.of();
            case AgendaGapFilling.RepeatSequenceFilling repeated -> repeated.sequence();
            case AgendaGapFilling.WeightedRandomFilling weighted -> weighted.choices().stream()
                    .map(AgendaGapFilling.WeightedFillingChoice::invocation)
                    .toList();
        };
        List<VillagerDayFillerEntry> entries = new ArrayList<>(invocations.size());
        for (AgendaInvocation invocation : invocations) {
            switch (invocation) {
                case BehaviorInvocation behavior -> entries.add(
                        VillagerDayFillerEntry.ofBehavior(table.getOrAddBehaviorIndex(behavior.behaviorKey())));
                case AmbientInvocation ambient -> entries.add(VillagerDayFillerEntry.ofBreak());
            }
        }

        return new VillagerDayFiller(gapFilling.mode(), entries);
    }

    private static VillagerDayDeed deedOf(EndedAction endedAction,
                                          int todayPlanSerial,
                                          VillagerDayBehaviorTable table) {
        ExecutionOutcome outcome = endedAction.outcome();
        boolean blockAction = outcome.origin() == ExecutionOrigin.PLANNED_BLOCK_ACTION;
        boolean belongsToTodaysPlan = isBlockActionOfPlan(endedAction, todayPlanSerial);
        return VillagerDayDeed.builder()
                .behaviorIndex(table.getOrAddBehaviorIndex(outcome.behaviorKey()))
                .origin(outcome.origin())
                .outcome(VillagerDayOutcome.of(outcome.endingReason(), outcome.startWindowExpiryCause()))
                .startedAt(outcome.startedAt())
                .endedAt(outcome.endedAt())
                .recipient(fitRecipient(endedAction.recipient()))
                .belongsToTodaysPlan(belongsToTodaysPlan)
                // A replaced block action needs its own reason because today's plan has no matching block
                .reason(blockAction && !belongsToTodaysPlan ? endedAction.reason() : "")
                .build();
    }

}
