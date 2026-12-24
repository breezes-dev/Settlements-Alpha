package dev.breezes.settlements.application.ai.planning;

import dev.breezes.settlements.application.ai.agenda.AgendaConfig;
import dev.breezes.settlements.application.ai.agenda.AgendaExecutionState;
import dev.breezes.settlements.application.ai.brain.IVillagerBrain;
import dev.breezes.settlements.application.ai.execution.ForegroundActionExecutionState;
import dev.breezes.settlements.application.ai.execution.ForegroundActionExecutor;
import dev.breezes.settlements.application.ai.inference.InferenceCapability;
import dev.breezes.settlements.application.ai.inference.InferenceGate;
import dev.breezes.settlements.application.ai.planning.DailyPlanningState.ArrivalDecision;
import dev.breezes.settlements.application.ai.planning.DailyPlanningState.PromotionOutcome;
import dev.breezes.settlements.application.ai.situational.SituationalIntentionRules;
import dev.breezes.settlements.application.ai.situational.SituationalIntentionState;
import dev.breezes.settlements.bootstrap.registry.attachments.AttachmentRegistry;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.ai.catalog.IBehaviorCatalog;
import dev.breezes.settlements.domain.ai.execution.ExecutionEndingReason;
import dev.breezes.settlements.domain.ai.planning.DatedSleepSchedule;
import dev.breezes.settlements.domain.ai.planning.DaySleepSchedule;
import dev.breezes.settlements.domain.ai.planning.PlanningArrival;
import dev.breezes.settlements.domain.ai.planning.PlanningBundle;
import dev.breezes.settlements.domain.ai.planning.PlanningGeneration;
import dev.breezes.settlements.domain.ai.schedule.BackgroundActivityRhythm;
import dev.breezes.settlements.domain.ai.schedule.IWeekCycleProvider;
import dev.breezes.settlements.domain.ai.schedule.PlanDayType;
import dev.breezes.settlements.domain.ai.schedule.ScheduleProfile;
import dev.breezes.settlements.domain.entities.VillagerProfessionKey;
import dev.breezes.settlements.domain.genetics.GeneType;
import dev.breezes.settlements.domain.genetics.GeneticsProfile;
import dev.breezes.settlements.domain.time.CivilTimeOfDay;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.time.TimeOfDay;
import dev.breezes.settlements.domain.world.CivilDateTime;
import dev.breezes.settlements.domain.world.WorldCalendar;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.infrastructure.minecraft.event.villager.VillagerPlanAdoptedEvent;
import dev.breezes.settlements.shared.util.RandomUtil;
import jakarta.inject.Inject;
import lombok.CustomLog;
import net.minecraft.core.RegistryAccess;
import net.neoforged.neoforge.common.NeoForge;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;
import java.util.Random;
import java.util.UUID;

/**
 * Coordinates a villager's daily planning and installs adopted bundles for execution.
 * <p>
 * Provides an immediate heuristic bundle for every planning generation it issues. When SIS requests are enabled,
 * it queues eligible current-day requests before the civil-time cutoff. It can queue one request for tomorrow
 * once that day's generation exists and any settle delay has passed.
 * <p>
 * Server thread only.
 */
@ServerScope
@CustomLog(topic = "planning")
public final class DailyPlanningLifecycle {

    /**
     * Exclusive civil-time cutoff for queueing current-day SIS requests.
     */
    private static final CivilTimeOfDay CURRENT_DAY_REQUEST_CUTOFF = CivilTimeOfDay.of(TimeOfDay.AT_11_00);

    /**
     * How long a day waits, in wall-clock time, after a failed or rejected plan request before it is requested again.
     * Wall-clock time keeps the wait independent of server TPS and tick-rate changes.
     */
    static final Duration RETRY_INTERVAL = Duration.ofSeconds(60);

    private final IWeekCycleProvider weekCycle;
    private final IBehaviorCatalog catalog;
    private final SituationalIntentionRules intentionRules;
    private final ClockTicks minimumBreak;
    private final ForegroundActionExecutor foregroundExecutor;
    private final HeuristicDayPlanner heuristicDayPlanner;
    private final PlanRequestAssembler planRequestAssembler;
    private final PlanRequestService planRequestService;
    private final boolean sisRequestsEnabled;

    private long lastIssuedGeneration;

    // The inference gate is fixed for the server's lifetime, so the PLAN capability is resolved once
    @Inject
    DailyPlanningLifecycle(@Nonnull IWeekCycleProvider weekCycle,
                           @Nonnull IBehaviorCatalog catalog,
                           @Nonnull SituationalIntentionRules intentionRules,
                           @Nonnull AgendaConfig agendaConfig,
                           @Nonnull ForegroundActionExecutor foregroundExecutor,
                           @Nonnull HeuristicDayPlanner heuristicDayPlanner,
                           @Nonnull PlanRequestAssembler planRequestAssembler,
                           @Nonnull PlanRequestService planRequestService,
                           @Nonnull InferenceGate inferenceGate) {
        this.weekCycle = weekCycle;
        this.catalog = catalog;
        this.intentionRules = intentionRules;
        this.minimumBreak = ClockTicks.seconds(agendaConfig.minimumBreakSeconds());
        this.foregroundExecutor = foregroundExecutor;
        this.heuristicDayPlanner = heuristicDayPlanner;
        this.planRequestAssembler = planRequestAssembler;
        this.planRequestService = planRequestService;
        this.sisRequestsEnabled = inferenceGate.isEnabled(InferenceCapability.PLAN);
    }

    /**
     * Updates the villager's planning and execution state for the current calendar day.
     * A day-time jump since the villager's previous tick first stops its installed run with CLOCK_JUMP_DETECTED.
     * Allocates nothing on a tick without a jump that adopts and requests nothing. Queues the assembly of each SIS
     * request the tick makes due. A tick that replaces the held bundle records its sleep schedule on the villager and
     * posts one {@link VillagerPlanAdoptedEvent}.
     *
     * @param gameTime current simulation time, in ticks
     * @param dayTime  current absolute world day time, in ticks
     */
    public void tick(@Nonnull BaseVillager villager, long gameTime, long dayTime) {
        IVillagerBrain brain = villager.getSettlementsBrain();
        DailyPlanningState planning = brain.dailyPlanning();
        // Stopping first makes a run whose deadline the jump passed report the jump rather than the deadline
        if (planning.recordClockAndDetectJump(dayTime, villager.level().getDayTimePerTick())) {
            log.debug("Clock jump detected (entity: {}, dayTime: {})", villager.getUUID(), dayTime);
            this.foregroundExecutor.stopInstalledRun(villager, ExecutionEndingReason.CLOCK_JUMP_DETECTED, null, gameTime, dayTime);
        }

        // The core below takes the clock reading as a parameter and never reads the clock itself
        long wallClockNanos = System.nanoTime();
        PlanningBundle adoptedBefore = planning.getAdoptedBundle();
        List<DuePlanRequest> dueRequests = this.tick(villager.getUUID(), planning, brain.agendaExecution(),
                brain.situationalIntentions(), brain.foregroundExecution(), villager.getProfession(), villager.getGenetics(),
                villager.level().registryAccess(), RandomUtil.RANDOM, gameTime, dayTime, wallClockNanos);
        // Every adoption replaces the bundle, so after a jump a missing line means the plan was kept
        PlanningBundle adopted = planning.getAdoptedBundle();
        if (adopted != adoptedBefore) {
            log.debug("Adopted plan (entity: {}, day: {}, generation: {}, author: {})", villager.getUUID(),
                    adopted.calendarDay(), adopted.generation().sequence(), adopted.author());
            villager.setData(AttachmentRegistry.VILLAGER_SLEEP_SCHEDULE,
                    new DatedSleepSchedule(adopted.calendarDay(), adopted.sleepSchedule()));
            NeoForge.EVENT_BUS.post(new VillagerPlanAdoptedEvent(villager, adopted, adoptedBefore,
                    new CivilDateTime(dayTime)));
        }

        // Indexed, since an enhanced for over the shared empty list still allocates an iterator
        for (int i = 0; i < dueRequests.size(); i++) {
            DuePlanRequest due = dueRequests.get(i);
            this.planRequestService.enqueue(PlanRequestAssembly.builder()
                    .planning(planning)
                    .due(due)
                    .liveCalendarDay(() -> readLiveCalendarDay(villager))
                    .assembleRequest(() -> this.planRequestAssembler.assemble(villager, planning, due, villager.level().getDayTime()))
                    .build());
            log.debug("PLAN request queued (entity: {}, day: {}, generation: {})", villager.getUUID(), due.calendarDay(),
                    due.generation().sequence());
        }
    }

    /**
     * Updates the supplied state for the current calendar day, and marks the day's SIS requests in flight when they are
     * due. All state and schedule inputs must describe the villager with the given id.
     *
     * @param random         the source of every heuristic draw
     * @param gameTime       current simulation time, in ticks
     * @param dayTime        current absolute world day time, in ticks
     * @param wallClockNanos a monotonic wall-clock reading, in nanoseconds, which orders only against other readings
     * @return the requests that became due, in the order they were marked, which the caller assembles and queues; the
     * shared empty list when none did
     */
    List<DuePlanRequest> tick(@Nonnull UUID villagerId,
                              @Nonnull DailyPlanningState planning,
                              @Nonnull AgendaExecutionState agenda,
                              @Nonnull SituationalIntentionState intentions,
                              @Nonnull ForegroundActionExecutionState foreground,
                              @Nonnull VillagerProfessionKey profession,
                              @Nonnull GeneticsProfile genetics,
                              @Nonnull RegistryAccess registryAccess,
                              @Nonnull Random random,
                              long gameTime,
                              long dayTime,
                              long wallClockNanos) {
        long calendarDay = WorldCalendar.calendarDayOf(dayTime);

        // Drain before promotion to avoid installing a heuristic agenda that a queued next-day result would immediately replace
        for (PlanningArrival arrival = planning.pollArrival(); arrival != null; arrival = planning.pollArrival()) {
            ArrivalDecision decision = planning.accept(arrival, calendarDay);
            if (decision == ArrivalDecision.ADOPTED) {
                this.installAdoptedBundle(planning.getAdoptedBundle(), agenda, intentions, foreground, profession,
                        genetics, gameTime, dayTime);
            } else if (decision == ArrivalDecision.STAGED) {
                log.debug("Staged plan (entity: {}, day: {}, generation: {}, author: {})", villagerId,
                        arrival.calendarDay(), arrival.generation().sequence(), arrival.author());
            } else if (decision == ArrivalDecision.FAILURE_ACCEPTED) {
                planning.holdSisRequestsUntil(arrival.calendarDay(), wallClockNanos + RETRY_INTERVAL.toNanos());
                log.debug("PLAN request failed (entity: {}, day: {}, generation: {})", villagerId, arrival.calendarDay(),
                        arrival.generation().sequence());
            }
        }

        PromotionOutcome promotion = planning.promoteNextDay(calendarDay);
        if (promotion == PromotionOutcome.PROMOTED_WITH_STAGED_RESULT) {
            this.installAdoptedBundle(planning.getAdoptedBundle(), agenda, intentions, foreground, profession,
                    genetics, gameTime, dayTime);
        } else if (promotion == PromotionOutcome.PROMOTED_AWAITING_RESULT) {
            PlanningBundle heuristicDay = this.heuristicDayPlanner.planDay(villagerId, profession, genetics, registryAccess,
                    calendarDay, planning.currentDayGeneration(), planning.currentDayNominalWake(), random);
            this.adoptHeuristicDay(planning, heuristicDay, agenda, intentions, foreground, profession, genetics, gameTime, dayTime);
        }

        PlanningBundle adopted = planning.getAdoptedBundle();
        if (adopted == null || adopted.calendarDay() != calendarDay) {
            // The heuristic's own bedtime can be later than the restored one, which would wake a villager already asleep
            DaySleepSchedule sleepSchedule = planning.restoredSleepScheduleFor(calendarDay).orElseGet(() -> {
                TimeOfDay nominalWake = planning.committedNominalWakeFor(calendarDay)
                        .orElseGet(() -> ScheduleProfile.defaultFor(profession).nominalWake(this.weekCycle.getDayType(calendarDay)));
                return this.heuristicDayPlanner.sleepScheduleFor(villagerId, profession, calendarDay, nominalWake);
            });
            PlanningGeneration generation = this.issueGeneration();
            planning.requestCurrentDay(calendarDay, generation, sleepSchedule.nominalWake());
            PlanningBundle heuristicDay = this.heuristicDayPlanner.planDay(villagerId, profession, genetics, registryAccess, calendarDay,
                    generation, sleepSchedule, random);
            this.adoptHeuristicDay(planning, heuristicDay, agenda, intentions, foreground, profession, genetics, gameTime, dayTime);
        }

        // Created on the first due request, so a tick with none allocates nothing
        List<DuePlanRequest> dueRequests = null;

        // Require a completed bedtime advance so the final block outcomes are available before requesting tomorrow
        long tomorrow = calendarDay + 1;
        if (agenda.hasAdvancedToBedtime() && !planning.hasNextDayRequest(tomorrow)) {
            // A bundle for today has been adopted above, so tomorrow's nominal wake is already committed
            TimeOfDay committedWake = planning.committedNominalWakeFor(tomorrow).orElseThrow();
            PlanningGeneration generation = this.issueGeneration();
            planning.requestNextDay(tomorrow, generation, committedWake);
            ArrivalDecision decision = planning.accept(new PlanningArrival.Delivered(
                    this.heuristicDayPlanner.planDay(villagerId, profession, genetics, registryAccess, tomorrow, generation,
                            committedWake, random)), calendarDay);
            Validate.validState(decision == ArrivalDecision.STAGED, "Heuristic day %d was %s instead of staged", tomorrow, decision);
        }

        // Tomorrow is asked once; a failure waits for the current-day rule after midnight. A reset's settle delay can
        // pass after the request was created, so this is checked on every tick rather than at creation
        if (this.sisRequestsEnabled && planning.canRequestNextDayFromSis(tomorrow, wallClockNanos)) {
            dueRequests = this.markRequestDue(dueRequests, planning, tomorrow, planning.nextDayGeneration(),
                    planning.nextDayNominalWake());
        }

        if (this.sisRequestsEnabled
                && planning.canRequestCurrentDayFromSis(wallClockNanos)
                && WorldCalendar.civilOffsetWithin(calendarDay, dayTime) < CURRENT_DAY_REQUEST_CUTOFF.civilTick()) {
            dueRequests = this.markRequestDue(dueRequests, planning, calendarDay, planning.currentDayGeneration(),
                    planning.currentDayNominalWake());
        }
        return dueRequests == null ? List.of() : dueRequests;
    }

    private static OptionalLong readLiveCalendarDay(BaseVillager villager) {
        if (!villager.isAlive()) {
            return OptionalLong.empty();
        }
        return OptionalLong.of(WorldCalendar.calendarDayOf(villager.level().getDayTime()));
    }

    /**
     * Marks the day's SIS request in flight, so the rules that follow in the same tick see it, and adds it to the due
     * requests.
     *
     * @param dueRequests the requests due so far, or null when none is
     * @return the due requests including this one
     */
    private List<DuePlanRequest> markRequestDue(@Nullable List<DuePlanRequest> dueRequests,
                                                DailyPlanningState planning,
                                                long calendarDay,
                                                PlanningGeneration generation,
                                                TimeOfDay nominalWake) {
        planning.markSisRequestInFlight(calendarDay);
        List<DuePlanRequest> due = dueRequests == null ? new ArrayList<>(2) : dueRequests;
        due.add(new DuePlanRequest(calendarDay, generation, nominalWake));
        return due;
    }

    /**
     * Issues the next planning generation from a sequence shared across villagers for the server lifetime.
     */
    private PlanningGeneration issueGeneration() {
        this.lastIssuedGeneration++;
        return new PlanningGeneration(this.lastIssuedGeneration);
    }

    private void adoptHeuristicDay(DailyPlanningState planning,
                                   PlanningBundle heuristicDay,
                                   AgendaExecutionState agenda,
                                   SituationalIntentionState intentions,
                                   ForegroundActionExecutionState foreground,
                                   VillagerProfessionKey profession,
                                   GeneticsProfile genetics,
                                   long gameTime,
                                   long dayTime) {
        ArrivalDecision decision = planning.accept(new PlanningArrival.Delivered(heuristicDay), heuristicDay.calendarDay());
        Validate.validState(decision == ArrivalDecision.ADOPTED,
                "Heuristic day %d was %s instead of adopted", heuristicDay.calendarDay(), decision);
        this.installAdoptedBundle(heuristicDay, agenda, intentions, foreground, profession, genetics, gameTime, dayTime);
    }

    /**
     * Installs the bundle's agenda and intentions, and tightens any applicable foreground civil cap.
     *
     * @throws IllegalStateException if an intention has no rule, leaving the installed agenda, intentions, and cap unchanged
     */
    private void installAdoptedBundle(PlanningBundle bundle,
                                      AgendaExecutionState agenda,
                                      SituationalIntentionState intentions,
                                      ForegroundActionExecutionState foreground,
                                      VillagerProfessionKey profession,
                                      GeneticsProfile genetics,
                                      long gameTime,
                                      long dayTime) {
        SituationalIntentionState.CompiledIntentions compiledIntentions =
                SituationalIntentionState.compile(bundle.situationalIntentions(), this.intentionRules);
        PlanDayType dayType = this.weekCycle.getDayType(bundle.calendarDay());

        // Use exact times so the background rhythm covers the agenda's waking window
        BackgroundActivityRhythm rhythm = BackgroundActivityRhythm.derive(ScheduleProfile.defaultFor(profession), dayType,
                genetics.getGeneValue(GeneType.WILL), bundle.sleepSchedule().wake().civilTick(),
                bundle.sleepSchedule().bedtime().civilTick());

        // Install first so the run's cap is computed from the newly adopted agenda
        agenda.install(bundle, this.catalog, rhythm, this.minimumBreak, gameTime, dayTime);
        intentions.install(compiledIntentions);
        foreground.shortenCivilCapToAgendaCap(agenda);
    }

}
