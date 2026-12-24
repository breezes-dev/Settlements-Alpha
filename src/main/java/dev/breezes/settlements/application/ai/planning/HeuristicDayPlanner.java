package dev.breezes.settlements.application.ai.planning;

import dev.breezes.settlements.application.ai.agenda.AgendaConfig;
import dev.breezes.settlements.application.ai.catalog.BehaviorPoolResolver;
import dev.breezes.settlements.application.ai.planning.HeuristicAgendaLayout.BlockWindow;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.ai.catalog.BehaviorCategory;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.catalog.WeightedBehavior;
import dev.breezes.settlements.domain.ai.planning.AgendaBlock;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFilling;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFilling.AmbientFilling;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFilling.WeightedFillingChoice;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFilling.WeightedRandomFilling;
import dev.breezes.settlements.domain.ai.planning.Chronotype;
import dev.breezes.settlements.domain.ai.planning.DaySleepSchedule;
import dev.breezes.settlements.domain.ai.planning.PlanAuthor;
import dev.breezes.settlements.domain.ai.planning.PlanningBundle;
import dev.breezes.settlements.domain.ai.planning.PlanningGeneration;
import dev.breezes.settlements.domain.ai.planning.invocation.AmbientInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorOption;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationArguments;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationUse;
import dev.breezes.settlements.domain.ai.schedule.BackgroundActivityRhythm;
import dev.breezes.settlements.domain.ai.schedule.IWeekCycleProvider;
import dev.breezes.settlements.domain.ai.schedule.PlanDayType;
import dev.breezes.settlements.domain.ai.schedule.RestDayPolicy;
import dev.breezes.settlements.domain.ai.schedule.ScheduleProfile;
import dev.breezes.settlements.domain.entities.VillagerProfessionKey;
import dev.breezes.settlements.domain.genetics.GeneType;
import dev.breezes.settlements.domain.genetics.GeneticsProfile;
import dev.breezes.settlements.domain.time.CivilTimeOfDay;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.time.GameTicks;
import dev.breezes.settlements.domain.time.TimeOfDay;
import jakarta.inject.Inject;
import net.minecraft.core.RegistryAccess;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Builds a villager's complete heuristic bundle for one day.
 * A day with nothing to author gets an empty agenda.
 */
@ServerScope
public final class HeuristicDayPlanner {

    private static final int BLOCK_MAX_LATENESS_MINUTES = 30;
    private static final int AMBIENT_FILLER_MINUTES = 20;
    private static final int AMBIENT_FILLER_TICKS = GameTicks.minutes(AMBIENT_FILLER_MINUTES).getTicksAsInt();
    private static final int AMBIENT_SHARE_WORK = 10;
    private static final int AMBIENT_SHARE_FREE = 30;

    private static final Comparator<WeightedBehavior> SITUATIONAL_ORDER = Comparator
            .comparingInt((WeightedBehavior option) -> categoryRank(option.descriptor().getCategory()))
            .thenComparing(Comparator.comparingInt(WeightedBehavior::weight).reversed())
            .thenComparing(option -> option.key().id());

    private final PlanningMenuService planningMenuService;
    private final BehaviorPoolResolver behaviorPoolResolver;
    private final IWeekCycleProvider weekCycleProvider;
    private final int minimumBreakTicks;

    @Inject
    HeuristicDayPlanner(@Nonnull PlanningMenuService planningMenuService,
                        @Nonnull BehaviorPoolResolver behaviorPoolResolver,
                        @Nonnull IWeekCycleProvider weekCycleProvider,
                        @Nonnull AgendaConfig agendaConfig) {
        this.planningMenuService = planningMenuService;
        this.behaviorPoolResolver = behaviorPoolResolver;
        this.weekCycleProvider = weekCycleProvider;
        this.minimumBreakTicks = ClockTicks.seconds(agendaConfig.minimumBreakSeconds()).getTicksAsInt();
    }

    /**
     * Returns the sleep schedule the heuristic gives the day: the profession's bedtime and next wake, shifted by the
     * villager's chronotype.
     *
     * @param nominalWake the day's committed nominal wake, at or before the latest valid wake
     */
    public DaySleepSchedule sleepScheduleFor(@Nonnull UUID villagerId,
                                             @Nonnull VillagerProfessionKey profession,
                                             long calendarDay,
                                             @Nonnull TimeOfDay nominalWake) {
        ScheduleProfile profile = ScheduleProfile.defaultFor(profession);
        return DaySleepSchedule.builder()
                .nominalWake(nominalWake)
                .nominalBedtime(DaySleepSchedule.validNominalBedtimeAfter(nominalWake, profile.nominalBedtime()))
                .nominalNextWake(profile.nominalWake(this.weekCycleProvider.getDayType(calendarDay + 1)))
                .wakeSleepOffset(GameTicks.of(Chronotype.forVillager(villagerId).wakeSleepOffsetTicks()))
                .build();
    }

    /**
     * Plans the day within the sleep schedule {@link #sleepScheduleFor} gives it.
     *
     * @param nominalWake the day's committed nominal wake, at or before the latest valid wake
     */
    public PlanningBundle planDay(@Nonnull UUID villagerId,
                                  @Nonnull VillagerProfessionKey profession,
                                  @Nonnull GeneticsProfile genetics,
                                  @Nonnull RegistryAccess registryAccess,
                                  long calendarDay,
                                  @Nonnull PlanningGeneration generation,
                                  @Nonnull TimeOfDay nominalWake,
                                  @Nonnull Random random) {
        return this.planDay(villagerId, profession, genetics, registryAccess, calendarDay, generation,
                this.sleepScheduleFor(villagerId, profession, calendarDay, nominalWake), random);
    }

    /**
     * Plans the day within the given sleep schedule, whoever authored it. Agenda anchors use its nominal waking window,
     * and duration checks use its exact waking window. Draws only from the supplied random.
     */
    public PlanningBundle planDay(@Nonnull UUID villagerId,
                                  @Nonnull VillagerProfessionKey profession,
                                  @Nonnull GeneticsProfile genetics,
                                  @Nonnull RegistryAccess registryAccess,
                                  long calendarDay,
                                  @Nonnull PlanningGeneration generation,
                                  @Nonnull DaySleepSchedule sleepSchedule,
                                  @Nonnull Random random) {
        ScheduleProfile profile = ScheduleProfile.defaultFor(profession);
        PlanDayType dayType = this.weekCycleProvider.getDayType(calendarDay);
        Chronotype chronotype = Chronotype.forVillager(villagerId);

        Map<BehaviorKey, BehaviorOption> menu = this.planningMenuService.buildMenu(profession, registryAccess);
        List<WeightedBehavior> agendaOptions = new ArrayList<>();
        List<WeightedBehavior> situationalOptions = new ArrayList<>();
        for (WeightedBehavior pooled : this.behaviorPoolResolver.resolve(profession)) {
            BehaviorOption menuOption = menu.get(pooled.key());
            if (menuOption == null) {
                continue;
            }

            if (menuOption.supportedInvocationMethods().contains(InvocationUse.AGENDA)) {
                agendaOptions.add(pooled);
            }

            if (menuOption.supportedInvocationMethods().contains(InvocationUse.SITUATIONAL)) {
                situationalOptions.add(pooled);
            }
        }

        HeuristicMealSchedule mealSchedule = new HeuristicMealSchedule(agendaOptions, sleepSchedule, chronotype);
        agendaOptions.removeIf(option -> HeuristicMealSchedule.reserves(option.key()) || option.weight() == 0);
        List<AgendaBlock> agenda = this.planAgenda(profile, dayType, genetics, RestDayPolicy.defaultFor(profession),
                sleepSchedule, agendaOptions, mealSchedule, random);
        return PlanningBundle.builder()
                .generation(generation)
                .author(PlanAuthor.HEURISTIC)
                .calendarDay(calendarDay)
                .sleepSchedule(sleepSchedule)
                .agenda(agenda)
                .situationalIntentions(this.rankSituationalIntentions(situationalOptions))
                .build();
    }

    private List<AgendaBlock> planAgenda(ScheduleProfile profile,
                                         PlanDayType dayType,
                                         GeneticsProfile genetics,
                                         RestDayPolicy restDayPolicy,
                                         DaySleepSchedule sleepSchedule,
                                         List<WeightedBehavior> options,
                                         HeuristicMealSchedule mealSchedule,
                                         Random random) {
        if (options.isEmpty() && !mealSchedule.hasMealOption()) {
            return List.of();
        }

        int nominalWake = sleepSchedule.nominalWake().getCivilTick();
        int nominalBedtime = sleepSchedule.nominalBedtime().getCivilTick();
        BackgroundActivityRhythm rhythm = BackgroundActivityRhythm.derive(profile, dayType,
                genetics.getGeneValue(GeneType.WILL), nominalWake, nominalBedtime);
        List<BlockWindow> windows = HeuristicAgendaLayout.build(sleepSchedule, rhythm, mealSchedule.getFixedAnchors());
        Map<Integer, WeightedBehavior> preassignedActions = mealSchedule.assignActions(windows);
        boolean useWorkDayWeights = dayType == PlanDayType.WORK_DAY && profile.hasWorkHours();
        List<AgendaBlock> agenda = new ArrayList<>(windows.size());
        boolean hasContent = false;
        for (BlockWindow window : windows) {
            AgendaBlock block = this.authorBlock(window, useWorkDayWeights,
                    preassignedActions.get(window.anchorTick()), options, restDayPolicy, random);
            hasContent |= block.action() != null || block.gapFilling() instanceof WeightedRandomFilling;
            agenda.add(block);
        }

        return hasContent ? agenda : List.of();
    }

    private AgendaBlock authorBlock(BlockWindow window,
                                    boolean useWorkDayWeights,
                                    @Nullable WeightedBehavior preassignedAction,
                                    List<WeightedBehavior> options,
                                    RestDayPolicy restDayPolicy,
                                    Random random) {
        double[] kindWeights = new double[options.size()];
        for (int index = 0; index < kindWeights.length; index++) {
            kindWeights[index] = kindWeight(options.get(index), window.workBlock(), useWorkDayWeights, restDayPolicy);
        }

        int usableSpan = window.usableSpanTicks();
        // A preassigned action keeps its place even if its estimate would rule it out of a random draw.
        WeightedBehavior action = preassignedAction;
        if (action == null) {
            double[] fittingWeights = new double[kindWeights.length];
            for (int index = 0; index < fittingWeights.length; index++) {
                boolean fits = estimatedDurationTicks(options.get(index)) + this.minimumBreakTicks <= usableSpan;
                fittingWeights[index] = fits ? kindWeights[index] : 0.0D;
            }
            int drawn = drawIndex(fittingWeights, random);
            action = drawn < 0 ? null : options.get(drawn);
        }

        int remainder = action == null ? usableSpan : usableSpan - (estimatedDurationTicks(action) + this.minimumBreakTicks);
        return AgendaBlock.builder()
                .at(new CivilTimeOfDay(window.anchorTick()))
                .action(action == null ? null : invocationOf(action))
                .gapFilling(this.fillerFor(options, kindWeights, remainder, window.workBlock(), random))
                .maxLatenessMinutes(BLOCK_MAX_LATENESS_MINUTES)
                .build();
    }

    private AgendaGapFilling fillerFor(List<WeightedBehavior> options,
                                       double[] kindWeights,
                                       int remainder,
                                       boolean isWorkBlock,
                                       Random random) {
        double[] weights = new double[kindWeights.length];
        for (int index = 0; index < weights.length; index++) {
            weights[index] = estimatedDurationTicks(options.get(index)) <= remainder ? kindWeights[index] : 0.0D;
        }

        // Leave a slot for ambient activity if its duration fits the remainder
        int[] chosenIndices = new int[WeightedRandomFilling.MAX_CHOICE_COUNT - 1];
        double[] chosenWeights = new double[chosenIndices.length];
        int chosenCount = 0;
        double chosenTotal = 0.0D;
        while (chosenCount < chosenIndices.length) {
            int drawn = drawIndex(weights, random);
            if (drawn < 0) {
                break;
            }

            chosenIndices[chosenCount] = drawn;
            chosenWeights[chosenCount] = weights[drawn];
            chosenTotal += weights[drawn];
            // Give each behavior one choice so repeated draws cannot inflate its selection weight
            weights[drawn] = 0.0D;
            chosenCount++;
        }
        if (chosenCount == 0) {
            return new AmbientFilling();
        }

        boolean ambientFits = AMBIENT_FILLER_TICKS <= remainder;
        int ambientShare = isWorkBlock ? AMBIENT_SHARE_WORK : AMBIENT_SHARE_FREE;
        int behaviorShare = ambientFits ? WeightedFillingChoice.MAX_WEIGHT - ambientShare : WeightedFillingChoice.MAX_WEIGHT;
        List<WeightedFillingChoice> choices = new ArrayList<>(chosenCount + 1);
        // Scale the selected weights into the behavior share to approximate their original ratios
        for (int chosen = 0; chosen < chosenCount; chosen++) {
            long proportionalWeight = Math.round(behaviorShare * chosenWeights[chosen] / chosenTotal);
            // A selected behavior still needs a chance to run when its scaled weight rounds to zero
            int weight = Math.clamp(proportionalWeight, 1, WeightedFillingChoice.MAX_WEIGHT);
            choices.add(new WeightedFillingChoice(weight, invocationOf(options.get(chosenIndices[chosen]))));
        }
        if (ambientFits) {
            choices.add(new WeightedFillingChoice(ambientShare, new AmbientInvocation("", AMBIENT_FILLER_MINUTES)));
        }

        return new WeightedRandomFilling(choices);
    }

    private List<BehaviorInvocation> rankSituationalIntentions(List<WeightedBehavior> situationalOptions) {
        situationalOptions.sort(SITUATIONAL_ORDER);
        int count = Math.min(situationalOptions.size(), PlanningBundle.MAX_SITUATIONAL_INTENTION_COUNT);
        List<BehaviorInvocation> intentions = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            intentions.add(invocationOf(situationalOptions.get(index)));
        }

        return intentions;
    }

    /**
     * Returns the option's weight in a block of the given kind. On a work day with work hours, work blocks offer work
     * and free blocks offer everything else at pool weight. Otherwise the rest-day policy scales every option.
     */
    private static double kindWeight(WeightedBehavior option,
                                     boolean isWorkBlock,
                                     boolean useWorkDayWeights,
                                     RestDayPolicy restDayPolicy) {
        BehaviorCategory category = option.descriptor().getCategory();
        if (useWorkDayWeights) {
            boolean isWorkOption = category == BehaviorCategory.WORK;
            return isWorkOption == isWorkBlock ? option.weight() : 0.0D;
        }

        return option.weight() * restDayPolicy.multiplierFor(category, option.descriptor().getIntensity());
    }

    /**
     * Returns the index drawn in proportion to its positive weight, or -1 when no weight is positive.
     */
    private static int drawIndex(double[] weights, Random random) {
        double total = 0.0D;
        for (double weight : weights) {
            total += weight;
        }
        if (total <= 0.0D) {
            return -1;
        }

        double target = random.nextDouble() * total;
        double cumulative = 0.0D;
        int lastPositive = -1;
        for (int index = 0; index < weights.length; index++) {
            if (weights[index] <= 0.0D) {
                continue;
            }

            cumulative += weights[index];
            lastPositive = index;
            if (cumulative > target) {
                return index;
            }
        }

        // Floating-point accumulation can fall just short of the total
        return lastPositive;
    }

    private static int estimatedDurationTicks(WeightedBehavior option) {
        return option.descriptor().getEstimatedDuration().getTicksAsInt();
    }

    private static BehaviorInvocation invocationOf(WeightedBehavior option) {
        return new BehaviorInvocation(option.key(), "", InvocationArguments.NONE);
    }

    private static int categoryRank(BehaviorCategory category) {
        return switch (category) {
            case WORK -> 0;
            case SOCIAL -> 1;
            case LEISURE -> 2;
            case COMBAT -> 3;
        };
    }

}
