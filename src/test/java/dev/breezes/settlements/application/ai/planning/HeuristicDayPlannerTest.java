package dev.breezes.settlements.application.ai.planning;

import dev.breezes.settlements.application.ai.planning.HeuristicAgendaLayout.BlockWindow;
import dev.breezes.settlements.domain.ai.catalog.BehaviorCategory;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.catalog.BehaviorPlanningMetadata;
import dev.breezes.settlements.domain.ai.catalog.WeightedBehavior;
import dev.breezes.settlements.domain.ai.catalog.WorkIntensity;
import dev.breezes.settlements.domain.ai.planning.AgendaBlock;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFilling.AmbientFilling;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFilling.WeightedFillingChoice;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFilling.WeightedRandomFilling;
import dev.breezes.settlements.domain.ai.planning.Chronotype;
import dev.breezes.settlements.domain.ai.planning.DaySleepSchedule;
import dev.breezes.settlements.domain.ai.planning.PlanAuthor;
import dev.breezes.settlements.domain.ai.planning.PlanningBundle;
import dev.breezes.settlements.domain.ai.planning.PlanningGeneration;
import dev.breezes.settlements.domain.ai.planning.invocation.AgendaInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationUse;
import dev.breezes.settlements.domain.ai.schedule.BackgroundActivityRhythm;
import dev.breezes.settlements.domain.ai.schedule.PlanDayType;
import dev.breezes.settlements.domain.ai.schedule.ScheduleProfile;
import dev.breezes.settlements.domain.entities.VillagerProfessionKey;
import dev.breezes.settlements.domain.genetics.Gene;
import dev.breezes.settlements.domain.genetics.GeneType;
import dev.breezes.settlements.domain.genetics.GeneticsProfile;
import dev.breezes.settlements.domain.time.CivilTimeOfDay;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.time.GameTicks;
import dev.breezes.settlements.domain.time.TimeOfDay;
import net.minecraft.core.RegistryAccess;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.IntStream;

import static dev.breezes.settlements.application.ai.planning.HeuristicMealSchedule.NOMINAL_DINNER;
import static dev.breezes.settlements.application.ai.planning.HeuristicMealSchedule.NOMINAL_LUNCH;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HeuristicDayPlannerTest {

    private static final long CALENDAR_DAY = 40L;
    private static final PlanningGeneration GENERATION = new PlanningGeneration(7L);
    private static final int SEED_COUNT = 60;
    private static final int BREAK_TICKS = ClockTicks.seconds(HeuristicPlannerFixtures.MINIMUM_BREAK_SECONDS).getTicksAsInt();
    private static final int HALF_HOUR_TICKS = GameTicks.minutes(30).getTicksAsInt();
    private static final GeneticsProfile AVERAGE_WILL = willOf(0.5);

    private static final Map<BehaviorKey, BehaviorPlanningMetadata> DESCRIPTORS_BY_KEY = new HashMap<>();

    static {
        HeuristicPlannerFixtures.DESCRIPTORS.forEach(descriptor -> DESCRIPTORS_BY_KEY.put(descriptor.getKey(), descriptor));
    }

    private PlanDayType dayType = PlanDayType.WORK_DAY;
    private HeuristicDayPlanner planner = HeuristicPlannerFixtures.planner(day -> this.dayType);

    // ---- work stretch and free blocks ----

    @Test
    void workStretchBlocks_authorOnlyWorkOptions_andFreeBlocksAuthorNoWork() {
        // Arrange — the farmer's stretch ends far from any meal, so no boundary snaps
        UUID villager = new UUID(11L, 0L);
        ScheduleProfile profile = ScheduleProfile.defaultFor(VillagerProfessionKey.FARMER);
        BackgroundActivityRhythm rhythm = BackgroundActivityRhythm.derive(profile, PlanDayType.WORK_DAY, 0.5,
                profile.nominalWake(PlanDayType.WORK_DAY).getCivilTick(), profile.nominalBedtime().getCivilTick());
        boolean sawWorkBlock = false;
        boolean sawFreeBlock = false;

        for (int seed = 0; seed < SEED_COUNT; seed++) {
            // Act
            PlanningBundle bundle = this.plan(VillagerProfessionKey.FARMER, villager, AVERAGE_WILL, null, seed);

            // Assert
            for (AgendaBlock block : bundle.agenda()) {
                int anchor = block.at().civilTick();
                boolean inStretch = anchor >= rhythm.idleEndCivil() && anchor < rhythm.meetStartCivil();
                for (BehaviorKey key : behaviorKeysOf(block)) {
                    if (key.equals(BehaviorKey.EAT_FOOD) && block.action() != null && block.action().behaviorKey().equals(key)) {
                        continue;
                    }
                    assertEquals(inStretch, categoryOf(key) == BehaviorCategory.WORK,
                            "Block at " + anchor + " offered " + key.id() + " on the wrong side of the work stretch");
                }
                sawWorkBlock |= inStretch;
                sawFreeBlock |= !inStretch;
            }
        }
        assertTrue(sawWorkBlock && sawFreeBlock, "the farmer's day must have both kinds of block");
    }

    @Test
    void dinnerBlock_whenWorkEndsJustAfterIt_leavesNoAnchorBetweenAndAuthorsNoWork() {
        // Arrange — a high WILL librarian works past the earliest dinner anchor
        GeneticsProfile determined = willOf(1.0);
        UUID villager = new UUID(11L, 0L);
        ScheduleProfile profile = ScheduleProfile.defaultFor(VillagerProfessionKey.LIBRARIAN);
        int workEnd = BackgroundActivityRhythm.derive(profile, PlanDayType.WORK_DAY, 1.0,
                profile.nominalWake(PlanDayType.WORK_DAY).getCivilTick(), profile.nominalBedtime().getCivilTick()).meetStartCivil();
        int dinnerAnchor = mealAnchor(NOMINAL_DINNER, villager);
        assertTrue(dinnerAnchor < workEnd, "the villager must dine before work ends");
        boolean sawFiller = false;

        for (int seed = 0; seed < SEED_COUNT; seed++) {
            // Act
            PlanningBundle bundle = this.plan(VillagerProfessionKey.LIBRARIAN, villager, determined, null, seed);

            // Assert
            AgendaBlock dinner = blockAt(bundle, dinnerAnchor);
            assertNotNull(dinner, "the dinner anchor must be authored");
            for (int anchor : anchorsOf(bundle)) {
                assertFalse(anchor > dinnerAnchor && anchor < workEnd, "work end must snap onto dinner");
            }
            for (BehaviorKey key : fillerKeysOf(dinner)) {
                sawFiller = true;
                assertNotEquals(BehaviorCategory.WORK, categoryOf(key), "dinner is a free block, not a work block");
            }
        }
        assertTrue(sawFiller);
    }

    @Test
    void freeBlocks_whenAnEmployedVillagerWakesAfterWork_doNotOfferWork() {
        // Arrange
        this.planner = HeuristicPlannerFixtures.planner(day -> PlanDayType.WORK_DAY, List.of(
                DESCRIPTORS_BY_KEY.get(BehaviorKey.EAT_FOOD),
                DESCRIPTORS_BY_KEY.get(BehaviorKey.CULTIVATE_PLOT)));
        VillagerProfessionKey profession = VillagerProfessionKey.FARMER;
        TimeOfDay lateWake = offsetByHalfHours(ScheduleProfile.defaultFor(profession).nominalBedtime(), -3);

        // Act
        PlanningBundle bundle = this.plan(profession, new UUID(11L, 0L), AVERAGE_WILL, lateWake, 1);

        // Assert
        assertTrue(bundle.agenda().stream().anyMatch(HeuristicDayPlannerTest::isEating));
        assertFalse(bundle.agenda().stream()
                .flatMap(block -> behaviorKeysOf(block).stream())
                .anyMatch(BehaviorKey.CULTIVATE_PLOT::equals));
    }

    @ParameterizedTest
    @EnumSource(PlanDayType.class)
    void noWorkHoursProfession_neverAuthorsAWorkOption_whenRestDayWeightsZeroIt(PlanDayType type) {
        // Arrange — the nitwit's rest-day policy zeroes both kinds of work, and the nitwit has no work stretch
        this.dayType = type;
        boolean sawAnyBehavior = false;

        for (int seed = 0; seed < SEED_COUNT; seed++) {
            // Act
            PlanningBundle bundle = this.plan(VillagerProfessionKey.NITWIT, new UUID(5L, 0L), AVERAGE_WILL, null, seed);

            // Assert
            for (AgendaBlock block : bundle.agenda()) {
                for (BehaviorKey key : behaviorKeysOf(block)) {
                    sawAnyBehavior = true;
                    assertNotEquals(BehaviorCategory.WORK, categoryOf(key));
                }
            }
        }
        assertTrue(sawAnyBehavior);
    }

    @Test
    void noneProfession_onAWorkDay_getsNoWorkBlock() {
        // Arrange
        this.dayType = PlanDayType.WORK_DAY;
        boolean sawAnyBehavior = false;

        for (int seed = 0; seed < SEED_COUNT; seed++) {
            // Act
            PlanningBundle bundle = this.plan(VillagerProfessionKey.NONE, new UUID(5L, 0L), AVERAGE_WILL, null, seed);

            // Assert
            for (AgendaBlock block : bundle.agenda()) {
                for (BehaviorKey key : behaviorKeysOf(block)) {
                    sawAnyBehavior = true;
                    assertNotEquals(BehaviorCategory.WORK, categoryOf(key));
                }
            }
        }
        assertTrue(sawAnyBehavior);
    }

    // ---- anchors ----

    @Test
    void boundaryAnchors_areIdenticalAcrossChronotypes_whileMealAnchorsFollowEachMealOffset() {
        // Arrange
        UUID first = villagerWhere(chronotype -> chronotype.mealOffsetTicks() < -HALF_HOUR_TICKS / 4);
        UUID second = villagerWhere(chronotype -> chronotype.mealOffsetTicks() > HALF_HOUR_TICKS / 4);
        ScheduleProfile profile = ScheduleProfile.defaultFor(VillagerProfessionKey.FARMER);
        int nominalWake = profile.nominalWake(PlanDayType.WORK_DAY).getCivilTick();

        // Act
        PlanningBundle firstBundle = this.plan(VillagerProfessionKey.FARMER, first, AVERAGE_WILL, null, 1);
        PlanningBundle secondBundle = this.plan(VillagerProfessionKey.FARMER, second, AVERAGE_WILL, null, 1);

        // Assert
        for (PlanningBundle bundle : List.of(firstBundle, secondBundle)) {
            assertEquals(nominalWake, bundle.agenda().getFirst().at().civilTick());
        }
        List<Integer> firstAnchors = anchorsOf(firstBundle);
        List<Integer> secondAnchors = anchorsOf(secondBundle);
        BackgroundActivityRhythm rhythm = BackgroundActivityRhythm.derive(profile, PlanDayType.WORK_DAY, 0.5,
                nominalWake, profile.nominalBedtime().getCivilTick());
        for (int boundary : List.of(rhythm.idleEndCivil(), rhythm.meetStartCivil())) {
            assertTrue(firstAnchors.contains(boundary) && secondAnchors.contains(boundary),
                    "work boundary " + boundary + " must not move with the chronotype");
        }
        for (UUID villager : List.of(first, second)) {
            int offset = Chronotype.forVillager(villager).mealOffsetTicks();
            List<Integer> anchors = villager.equals(first) ? firstAnchors : secondAnchors;
            assertTrue(anchors.contains(NOMINAL_LUNCH.getCivilTick() + offset));
            assertTrue(anchors.contains(NOMINAL_DINNER.getCivilTick() + offset));
        }
    }

    @Test
    void longSpan_splitsIntoEqualParts() {
        // Arrange — a rest day has no work boundaries, so wake to lunch is one long span
        this.dayType = PlanDayType.REST_DAY;
        UUID villager = new UUID(11L, 0L);
        int lunchAnchor = mealAnchor(NOMINAL_LUNCH, villager);

        // Act
        PlanningBundle bundle = this.plan(VillagerProfessionKey.FARMER, villager, AVERAGE_WILL, null, 1);

        // Assert
        List<Integer> beforeLunch = anchorsOf(bundle).stream().filter(anchor -> anchor <= lunchAnchor).toList();
        assertTrue(beforeLunch.size() > 2, "wake to lunch is too long for one block");
        int firstPart = beforeLunch.get(1) - beforeLunch.get(0);
        for (int index = 1; index < beforeLunch.size(); index++) {
            assertTrue(Math.abs((beforeLunch.get(index) - beforeLunch.get(index - 1)) - firstPart) <= beforeLunch.size(),
                    "parts of one span must be equal");
        }
    }

    // ---- meals ----

    @Test
    void breakfast_isOnTheFirstBlock_andLunchAndDinnerGetTheirOwnBlocks() {
        // Arrange
        UUID villager = new UUID(11L, 0L);

        // Act
        PlanningBundle bundle = this.plan(VillagerProfessionKey.FARMER, villager, AVERAGE_WILL, null, 1);

        // Assert
        assertEquals(List.of(bundle.agenda().getFirst().at().civilTick(), mealAnchor(NOMINAL_LUNCH, villager),
                        mealAnchor(NOMINAL_DINNER, villager)),
                bundle.agenda().stream().filter(HeuristicDayPlannerTest::isEating).map(block -> block.at().civilTick()).toList());
    }

    @Test
    void meals_whenWakeIsAfterLunch_skipLunchButKeepBreakfastAndDinner() {
        // Arrange
        UUID villager = new UUID(11L, 0L);

        // Act
        TimeOfDay afterLunch = offsetByHalfHours(NOMINAL_LUNCH, 1);
        PlanningBundle bundle = this.plan(VillagerProfessionKey.FARMER, villager, AVERAGE_WILL, afterLunch, 1);

        // Assert
        List<AgendaBlock> eating = bundle.agenda().stream().filter(block -> isEating(block)).toList();
        assertEquals(2, eating.size());
        assertEquals(bundle.agenda().getFirst(), eating.getFirst());
        assertEquals(mealAnchor(NOMINAL_DINNER, villager), eating.getLast().at().civilTick());
    }

    @Test
    void meals_whenWakeIsAfterDinner_leaveOnlyBreakfast() {
        // Arrange
        UUID villager = new UUID(11L, 0L);

        // Act
        TimeOfDay afterDinner = offsetByHalfHours(NOMINAL_DINNER, 1);
        PlanningBundle bundle = this.plan(VillagerProfessionKey.FARMER, villager, AVERAGE_WILL, afterDinner, 1);

        // Assert
        assertEquals(List.of(bundle.agenda().getFirst()), bundle.agenda().stream().filter(block -> isEating(block)).toList());
    }

    @Test
    void breakfast_whenTheFirstBlockEndsBeforeALateWakersExactWake_movesToTheFirstBlockThatRemains() {
        // Arrange — a nominal 08:00 wake puts the stretch start at 08:30, and a late waker wakes after that
        UUID nightOwl = villagerWhere(chronotype -> chronotype.wakeSleepOffsetTicks() > HALF_HOUR_TICKS + 20);

        // Act
        PlanningBundle bundle = this.plan(VillagerProfessionKey.FARMER, nightOwl, AVERAGE_WILL, TimeOfDay.AT_08_00, 1);

        // Assert
        AgendaBlock first = bundle.agenda().getFirst();
        assertEquals(TimeOfDay.AT_08_30.getCivilTick(), first.at().civilTick());
        assertTrue(isEating(first));
    }

    @Test
    void meals_whenTheNominalWakeIsJustBeforeLunch_giveOneMealBeforeDinner() {
        // Arrange - lunch falls less than one block after the nominal wake.
        UUID villager = villagerWhere(chronotype -> chronotype.mealOffsetTicks() < -HALF_HOUR_TICKS / 4);
        TimeOfDay justBeforeLunch = offsetByHalfHours(NOMINAL_LUNCH, -1);

        // Act
        PlanningBundle bundle = this.plan(VillagerProfessionKey.FARMER, villager, AVERAGE_WILL, justBeforeLunch, 1);

        // Assert
        assertEquals(1, mealsBeforeDinner(bundle, villager));
        int lunchAnchor = mealAnchor(NOMINAL_LUNCH, villager);
        assertEquals(lunchAnchor, bundle.agenda().getFirst().at().civilTick(), "the day starts at the meal, not in a sliver before it");
    }

    @Test
    void meals_whenTheExactWakeIsJustBeforeLunch_giveOneMealBeforeDinner() {
        // Arrange - nominal wake leaves room for breakfast, but the villager wakes shortly before lunch.
        TimeOfDay nominalWake = offsetByHalfHours(NOMINAL_LUNCH, -2);
        UUID nightOwl = villagerWhere(chronotype -> {
            int exactWake = nominalWake.getCivilTick() + chronotype.wakeSleepOffsetTicks();
            int lunchAnchor = NOMINAL_LUNCH.getCivilTick() + chronotype.mealOffsetTicks();
            return exactWake < lunchAnchor && lunchAnchor - exactWake < HeuristicMealSchedule.MIN_TICKS_BETWEEN_MEALS / 2;
        });

        // Act
        PlanningBundle bundle = this.plan(VillagerProfessionKey.FARMER, nightOwl, AVERAGE_WILL, nominalWake, 1);

        // Assert
        assertEquals(nominalWake.getCivilTick(), bundle.agenda().getFirst().at().civilTick());
        assertFalse(isEating(bundle.agenda().getFirst()));
        assertEquals(1, mealsBeforeDinner(bundle, nightOwl));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void unavailableMeals_doNotPullTheWakeOntoLunch(boolean canEatSituationally) {
        // Arrange - lunch falls less than one block after the nominal wake.
        List<BehaviorPlanningMetadata> descriptors = HeuristicPlannerFixtures.without(BehaviorKey.EAT_FOOD);
        if (canEatSituationally) {
            descriptors.add(HeuristicPlannerFixtures.descriptor(BehaviorKey.EAT_FOOD, BehaviorCategory.LEISURE,
                    WorkIntensity.NONE, 10, InvocationUse.SITUATIONAL));
        }
        this.planner = HeuristicPlannerFixtures.planner(day -> this.dayType, descriptors);
        UUID villager = villagerWhere(chronotype -> chronotype.mealOffsetTicks() < 0 && chronotype.wakeSleepOffsetTicks() <= 0);
        TimeOfDay nominalWake = offsetByHalfHours(NOMINAL_LUNCH, -1);

        // Act
        PlanningBundle bundle = this.plan(VillagerProfessionKey.LIBRARIAN, villager, AVERAGE_WILL, nominalWake, 1);

        // Assert
        assertEquals(nominalWake.getCivilTick(), bundle.agenda().getFirst().at().civilTick());
        assertFalse(bundle.agenda().stream().flatMap(block -> behaviorKeysOf(block).stream()).anyMatch(BehaviorKey.EAT_FOOD::equals));
    }

    @Test
    void fixedMealAfterExactBedtime_cannotDisplaceWakeOrBreakfast() {
        // Arrange - a short nominal window contains dinner, but actual bedtime comes before dinner starts.
        UUID villager = villagerWhere(chronotype -> chronotype.wakeSleepOffsetTicks() < -GameTicks.minutes(35).getTicksAsInt()
                && chronotype.mealOffsetTicks() < 0 && chronotype.mealOffsetTicks() > -GameTicks.minutes(5).getTicksAsInt());
        Chronotype chronotype = Chronotype.forVillager(villager);
        TimeOfDay nominalWake = offsetByHalfHours(NOMINAL_DINNER, -1);
        TimeOfDay nominalBedtime = offsetByHalfHours(NOMINAL_DINNER, 1);
        DaySleepSchedule sleep = DaySleepSchedule.builder()
                .nominalWake(nominalWake)
                .nominalBedtime(nominalBedtime)
                .nominalNextWake(nominalWake)
                .wakeSleepOffset(GameTicks.of(chronotype.wakeSleepOffsetTicks()))
                .build();
        WeightedBehavior eating = new WeightedBehavior(DESCRIPTORS_BY_KEY.get(BehaviorKey.EAT_FOOD), 0);
        HeuristicMealSchedule meals = new HeuristicMealSchedule(List.of(eating), sleep, chronotype);
        BackgroundActivityRhythm rhythm = BackgroundActivityRhythm.derive(ScheduleProfile.defaultFor(VillagerProfessionKey.NONE),
                PlanDayType.REST_DAY, 0.5, nominalWake.getCivilTick(), nominalBedtime.getCivilTick());

        // Act
        List<BlockWindow> windows = HeuristicAgendaLayout.build(sleep, rhythm, meals.getFixedAnchors());

        // Assert
        assertEquals(Map.of(nominalWake.getCivilTick(), eating), meals.assignActions(windows));
    }

    @Test
    void eating_neverAppearsAsFillerOrAsTheActionOfABlockNoMealRowAnchors() {
        // Arrange — eating carries a large pool weight, so any leak into the general draws would show
        UUID villager = new UUID(11L, 0L);
        List<Integer> mealAnchors = List.of(mealAnchor(NOMINAL_LUNCH, villager), mealAnchor(NOMINAL_DINNER, villager));

        for (PlanDayType type : PlanDayType.values()) {
            this.dayType = type;
            for (int seed = 0; seed < SEED_COUNT; seed++) {
                // Act
                PlanningBundle bundle = this.plan(VillagerProfessionKey.FARMER, villager, AVERAGE_WILL, null, seed);

                // Assert
                for (AgendaBlock block : bundle.agenda()) {
                    assertFalse(fillerKeysOf(block).contains(BehaviorKey.EAT_FOOD));
                    boolean mealBlock = block == bundle.agenda().getFirst() || mealAnchors.contains(block.at().civilTick());
                    assertTrue(mealBlock || !isEating(block), "eating outside a meal block at " + block.at());
                }
            }
        }
    }

    // ---- fit ----

    @Test
    void breakfast_whenItsEstimateAndBreakExceedTheUsableSpan_stillGetsTheFirstBlock() {
        // Arrange - the meal outlasts any waking day, so no block can fit it.
        int mealEstimateMinutes = 24 * 60;
        BehaviorPlanningMetadata eating = HeuristicPlannerFixtures.descriptor(BehaviorKey.EAT_FOOD, BehaviorCategory.LEISURE,
                WorkIntensity.NONE, mealEstimateMinutes, InvocationUse.AGENDA);
        this.planner = HeuristicPlannerFixtures.planner(day -> this.dayType, List.of(eating));
        UUID villager = villagerWhere(chronotype -> chronotype.wakeSleepOffsetTicks() <= 0);

        // Act
        PlanningBundle bundle = this.plan(VillagerProfessionKey.FARMER, villager, AVERAGE_WILL, TimeOfDay.AT_08_00, 1);

        // Assert
        assertEquals(TimeOfDay.AT_08_00.getCivilTick(), bundle.agenda().getFirst().at().civilTick());
        assertTrue(isEating(bundle.agenda().getFirst()));
    }

    @Test
    void everyNonMealAction_fitsItsBlockWithTheBreak_andFillerFitsTheRemainder() {
        // Arrange — villagers on both sides of the wake and bedtime offsets exercise the exact window
        List<UUID> villagers = List.of(
                villagerWhere(chronotype -> chronotype.wakeSleepOffsetTicks() < -HALF_HOUR_TICKS),
                villagerWhere(chronotype -> chronotype.wakeSleepOffsetTicks() > HALF_HOUR_TICKS),
                new UUID(11L, 0L));

        for (UUID villager : villagers) {
            for (PlanDayType type : PlanDayType.values()) {
                this.dayType = type;
                for (int seed = 0; seed < SEED_COUNT / 4; seed++) {
                    // Act
                    PlanningBundle bundle = this.plan(VillagerProfessionKey.FARMER, villager, AVERAGE_WILL, null, seed);

                    // Assert
                    for (int index = 0; index < bundle.agenda().size(); index++) {
                        AgendaBlock block = bundle.agenda().get(index);
                        int span = usableSpan(bundle, index);
                        int actionCost = 0;
                        if (block.action() != null) {
                            actionCost = estimateTicksOf(block.action().behaviorKey()) + BREAK_TICKS;
                            if (!isEating(block)) {
                                assertTrue(actionCost <= span, "action " + block.action().behaviorKey().id() + " does not fit");
                            }
                        }
                        for (BehaviorKey key : fillerKeysOf(block)) {
                            assertTrue(estimateTicksOf(key) <= span - actionCost,
                                    "filler " + key.id() + " does not fit the remainder");
                        }
                    }
                }
            }
        }
    }

    @Test
    void shortBlock_whenNoOptionFitsTheBreak_hasNoAction() {
        // Arrange — without eating there is no meal block, and the 30-minute first block holds no action plus break
        HeuristicDayPlanner mealless = HeuristicPlannerFixtures.planner(day -> this.dayType,
                HeuristicPlannerFixtures.without(BehaviorKey.EAT_FOOD));
        UUID villager = villagerWhere(chronotype -> chronotype.wakeSleepOffsetTicks() <= 0);

        // Act
        PlanningBundle bundle = mealless.planDay(villager, VillagerProfessionKey.FARMER, AVERAGE_WILL, RegistryAccess.EMPTY,
                CALENDAR_DAY, GENERATION, TimeOfDay.AT_08_00, new Random(1));

        // Assert
        AgendaBlock first = bundle.agenda().getFirst();
        assertEquals(TimeOfDay.AT_08_00.getCivilTick(), first.at().civilTick());
        assertNull(first.action());
        assertTrue(bundle.agenda().stream().anyMatch(block -> block.action() != null), "later blocks still author actions");
    }

    // ---- invariants over the whole day grid ----

    @Test
    void everyWakeDayTypeAndProfile_buildsABundleWithAnchorsInTheNominalWindow() {
        // Arrange
        UUID villager = new UUID(11L, 0L);
        int latestWakeTick = CivilTimeOfDay.of(TimeOfDay.AT_23_00).civilTick();

        for (ScheduleProfile profile : ScheduleProfile.defaultProfiles()) {
            for (PlanDayType type : PlanDayType.values()) {
                this.dayType = type;
                for (TimeOfDay wake : TimeOfDay.values()) {
                    if (wake.getCivilTick() > latestWakeTick) {
                        continue;
                    }

                    // Act
                    PlanningBundle bundle = this.plan(profile.profession(), villager, AVERAGE_WILL, wake, 3);

                    // Assert
                    int nominalBedtime = bundle.sleepSchedule().nominalBedtime().getCivilTick();
                    assertTrue(bundle.agenda().size() <= PlanningBundle.MAX_AGENDA_BLOCK_COUNT);
                    for (AgendaBlock block : bundle.agenda()) {
                        assertTrue(block.at().civilTick() >= wake.getCivilTick() && block.at().civilTick() < nominalBedtime,
                                profile.profession() + " " + type + " wake " + wake + " anchored at " + block.at());
                    }
                }
            }
        }
    }

    @Test
    void everyGivenSleepSchedule_buildsABundleThatKeepsIt_withAnchorsInItsNominalWindow() {
        // Arrange — another author's schedule can be far shorter than any a profession's default gives
        UUID villager = new UUID(11L, 0L);
        for (ScheduleProfile profile : ScheduleProfile.defaultProfiles()) {
            for (PlanDayType type : PlanDayType.values()) {
                this.dayType = type;
                for (DaySleepSchedule schedule : everyNominalWakingWindow(villager)) {
                    // Act
                    PlanningBundle bundle = this.planner.planDay(villager, profile.profession(), AVERAGE_WILL,
                            RegistryAccess.EMPTY, CALENDAR_DAY, GENERATION, schedule, new Random(3));

                    // Assert
                    assertEquals(schedule, bundle.sleepSchedule());
                    for (AgendaBlock block : bundle.agenda()) {
                        int anchor = block.at().civilTick();
                        assertTrue(anchor >= schedule.nominalWake().getCivilTick() && anchor < schedule.nominalBedtime().getCivilTick(),
                                profile.profession() + " " + type + " " + schedule + " anchored at " + block.at());
                    }
                }
            }
        }
    }

    @Test
    void sameRandomSeed_givesTheSamePlan_andDifferentSeedsGiveDifferentPlans() {
        // Arrange
        UUID villager = new UUID(11L, 0L);

        // Act
        PlanningBundle first = this.plan(VillagerProfessionKey.FARMER, villager, AVERAGE_WILL, null, 5);
        PlanningBundle repeated = this.plan(VillagerProfessionKey.FARMER, villager, AVERAGE_WILL, null, 5);

        // Assert
        assertEquals(first, repeated);
        assertTrue(IntStream.range(6, 6 + SEED_COUNT).anyMatch(seed ->
                !first.equals(this.plan(VillagerProfessionKey.FARMER, villager, AVERAGE_WILL, null, seed))));
    }

    @Test
    void bundleIsAuthoredByTheHeuristic_withNoBackgroundIntentionOnAnyBlock() {
        // Act
        PlanningBundle bundle = this.plan(VillagerProfessionKey.FARMER, new UUID(11L, 0L), AVERAGE_WILL, null, 1);

        // Assert
        assertEquals(PlanAuthor.HEURISTIC, bundle.author());
        assertEquals(GENERATION, bundle.generation());
        assertEquals(CALENDAR_DAY, bundle.calendarDay());
        for (AgendaBlock block : bundle.agenda()) {
            assertNull(block.backgroundIntention());
        }
    }

    // ---- uses and the situational list ----

    @Test
    void situationalOnlyOptions_neverAppearInTheAgenda_andAgendaOnlyOptionsNeverInTheList() {
        // Arrange
        UUID villager = new UUID(11L, 0L);
        // No catalog behavior has both uses today, so the dual-use descriptor is built here
        List<BehaviorPlanningMetadata> descriptors = new ArrayList<>(HeuristicPlannerFixtures.without(BehaviorKey.WALK_DOG));
        descriptors.add(HeuristicPlannerFixtures.descriptor(BehaviorKey.WALK_DOG, BehaviorCategory.LEISURE,
                WorkIntensity.NONE, 30, InvocationUse.AGENDA, InvocationUse.SITUATIONAL));
        this.planner = HeuristicPlannerFixtures.planner(day -> this.dayType, descriptors);
        List<BehaviorKey> situationalOnly = List.of(HeuristicPlannerFixtures.HEAVY_SITUATIONAL_WORK, BehaviorKey.DONATE_EMERALDS,
                BehaviorKey.PET_ANIMAL, BehaviorKey.THROW_POTIONS);
        List<BehaviorKey> agendaOnly = List.of(BehaviorKey.HARVEST_RIPE_CROPS, BehaviorKey.CULTIVATE_PLOT,
                BehaviorKey.SURVEY_LANDSCAPE, HeuristicPlannerFixtures.LONG_WALK, BehaviorKey.COURTSHIP_INITIATE,
                BehaviorKey.EAT_FOOD);

        for (PlanDayType type : PlanDayType.values()) {
            this.dayType = type;
            for (int seed = 0; seed < SEED_COUNT / 4; seed++) {
                // Act
                PlanningBundle bundle = this.plan(VillagerProfessionKey.FARMER, villager, AVERAGE_WILL, null, seed);

                // Assert
                for (AgendaBlock block : bundle.agenda()) {
                    for (BehaviorKey key : behaviorKeysOf(block)) {
                        assertFalse(situationalOnly.contains(key), key.id() + " is situational only");
                    }
                }
                List<BehaviorKey> listed = bundle.situationalIntentions().stream().map(BehaviorInvocation::behaviorKey).toList();
                for (BehaviorKey key : agendaOnly) {
                    assertFalse(listed.contains(key), key.id() + " is agenda only");
                }
                assertTrue(listed.containsAll(situationalOnly) && listed.contains(BehaviorKey.WALK_DOG));
            }
        }
    }

    @Test
    void situationalList_ranksByCategory_thenPoolWeightDescending_thenKeyId() {
        // Arrange — no catalog behavior has both uses today; this one ties pet_animal's weight and category
        List<BehaviorPlanningMetadata> descriptors = new ArrayList<>(HeuristicPlannerFixtures.without(BehaviorKey.WALK_DOG));
        descriptors.add(HeuristicPlannerFixtures.descriptor(BehaviorKey.WALK_DOG, BehaviorCategory.LEISURE,
                WorkIntensity.NONE, 30, InvocationUse.AGENDA, InvocationUse.SITUATIONAL));
        this.planner = HeuristicPlannerFixtures.planner(day -> this.dayType, descriptors);

        // Act
        PlanningBundle bundle = this.plan(VillagerProfessionKey.FARMER, new UUID(11L, 0L), AVERAGE_WILL, null, 1);

        // Assert — work (the heavier pool weight first), social, then leisure (equal weights, so by id)
        assertEquals(List.of(BehaviorKey.THROW_POTIONS, HeuristicPlannerFixtures.HEAVY_SITUATIONAL_WORK, BehaviorKey.DONATE_EMERALDS,
                        BehaviorKey.PET_ANIMAL, BehaviorKey.WALK_DOG),
                bundle.situationalIntentions().stream().map(BehaviorInvocation::behaviorKey).toList());
        bundle.situationalIntentions().forEach(invocation -> assertEquals("", invocation.reason()));
    }

    // ---- filler weights ----

    @Test
    void fillerWeights_neverGiveAHeavierOptionLessThanALighterOneInTheSameBlock() {
        // Arrange
        UUID villager = new UUID(11L, 0L);
        Map<BehaviorKey, Integer> poolWeights = Map.of(
                BehaviorKey.HARVEST_RIPE_CROPS, 6, BehaviorKey.CULTIVATE_PLOT, 2, BehaviorKey.SURVEY_LANDSCAPE, 3,
                HeuristicPlannerFixtures.LONG_WALK, 20, BehaviorKey.COURTSHIP_INITIATE, 2, BehaviorKey.WALK_DOG, 1);
        boolean comparedAPair = false;

        for (int seed = 0; seed < SEED_COUNT; seed++) {
            // Act
            PlanningBundle bundle = this.plan(VillagerProfessionKey.FARMER, villager, AVERAGE_WILL, null, seed);

            // Assert
            for (AgendaBlock block : bundle.agenda()) {
                if (!(block.gapFilling() instanceof WeightedRandomFilling filling)) {
                    continue;
                }
                List<WeightedFillingChoice> behaviors = filling.choices().stream()
                        .filter(choice -> choice.invocation() instanceof BehaviorInvocation).toList();
                for (WeightedFillingChoice heavier : behaviors) {
                    for (WeightedFillingChoice lighter : behaviors) {
                        int heavierPool = poolWeights.get(((BehaviorInvocation) heavier.invocation()).behaviorKey());
                        int lighterPool = poolWeights.get(((BehaviorInvocation) lighter.invocation()).behaviorKey());
                        if (heavierPool > lighterPool) {
                            comparedAPair = true;
                            assertTrue(heavier.weight() >= lighter.weight());
                        }
                    }
                }
            }
        }
        assertTrue(comparedAPair);
    }

    @Test
    void filler_isAmbientOnlyOrWeightedWithAnAmbientChoice_andNeverRepeatsABehaviorWithinABlock() {
        // Arrange
        UUID villager = new UUID(11L, 0L);

        for (int seed = 0; seed < SEED_COUNT; seed++) {
            // Act
            PlanningBundle bundle = this.plan(VillagerProfessionKey.FARMER, villager, AVERAGE_WILL, null, seed);

            // Assert
            for (AgendaBlock block : bundle.agenda()) {
                List<BehaviorKey> fillerKeys = fillerKeysOf(block);
                assertEquals(fillerKeys.size(), fillerKeys.stream().distinct().count());
                if (block.gapFilling() instanceof WeightedRandomFilling filling) {
                    assertFalse(fillerKeys.isEmpty(), "a weighted filling without behaviors should be ambient filling");
                    assertTrue(filling.choices().size() <= WeightedRandomFilling.MAX_CHOICE_COUNT);
                } else {
                    assertInstanceOf(AmbientFilling.class, block.gapFilling());
                }
            }
        }
    }

    // ---- degenerate menus ----

    @Test
    void emptyMenu_givesAnEmptyAgendaAndEmptyList_withValidSleep() {
        // Arrange
        HeuristicDayPlanner bare = HeuristicPlannerFixtures.planner(day -> this.dayType, List.of());

        // Act
        PlanningBundle bundle = bare.planDay(new UUID(11L, 0L), VillagerProfessionKey.FARMER, AVERAGE_WILL,
                RegistryAccess.EMPTY, CALENDAR_DAY, GENERATION, TimeOfDay.AT_05_00, new Random(1));

        // Assert
        assertTrue(bundle.agenda().isEmpty());
        assertTrue(bundle.situationalIntentions().isEmpty());
        assertTrue(bundle.sleepSchedule().bedtime().isAfter(bundle.sleepSchedule().wake()));
    }

    @Test
    void menuOfOnlySituationalOptions_givesAnEmptyAgenda() {
        // Arrange
        List<BehaviorPlanningMetadata> situationalOnly = HeuristicPlannerFixtures.DESCRIPTORS.stream()
                .filter(descriptor -> descriptor.getPlanUses().size() == 1
                        && descriptor.getPlanUses().contains(InvocationUse.SITUATIONAL))
                .toList();
        HeuristicDayPlanner planner = HeuristicPlannerFixtures.planner(day -> this.dayType, situationalOnly);

        // Act
        PlanningBundle bundle = planner.planDay(new UUID(11L, 0L), VillagerProfessionKey.FARMER, AVERAGE_WILL,
                RegistryAccess.EMPTY, CALENDAR_DAY, GENERATION, TimeOfDay.AT_05_00, new Random(1));

        // Assert
        assertTrue(bundle.agenda().isEmpty());
        assertFalse(bundle.situationalIntentions().isEmpty());
    }

    // ---- helpers ----

    private PlanningBundle plan(VillagerProfessionKey profession, UUID villager, GeneticsProfile genetics, TimeOfDay wake, long seed) {
        TimeOfDay nominalWake = wake != null ? wake : ScheduleProfile.defaultFor(profession).nominalWake(this.dayType);
        return this.planner.planDay(villager, profession, genetics, RegistryAccess.EMPTY, CALENDAR_DAY, GENERATION,
                nominalWake, new Random(seed));
    }

    /**
     * Returns a schedule for every valid pair of nominal wake and bedtime, with the villager's own offset.
     */
    private static List<DaySleepSchedule> everyNominalWakingWindow(UUID villager) {
        GameTicks offset = GameTicks.of(Chronotype.forVillager(villager).wakeSleepOffsetTicks());
        List<DaySleepSchedule> schedules = new ArrayList<>();
        for (TimeOfDay wake : TimeOfDay.values()) {
            for (TimeOfDay bedtime : TimeOfDay.values()) {
                if (bedtime.getCivilTick() > wake.getCivilTick()) {
                    schedules.add(DaySleepSchedule.builder()
                            .nominalWake(wake)
                            .nominalBedtime(bedtime)
                            .nominalNextWake(TimeOfDay.AT_06_00)
                            .wakeSleepOffset(offset)
                            .build());
                }
            }
        }
        return schedules;
    }

    private static GeneticsProfile willOf(double will) {
        return new GeneticsProfile(Map.of(GeneType.WILL, new Gene(will)));
    }

    /**
     * Returns the first villager id, in a fixed order, whose chronotype satisfies the condition.
     */
    private static UUID villagerWhere(Predicate<Chronotype> condition) {
        for (long seed = 1L; seed < 100_000L; seed++) {
            UUID candidate = new UUID(seed, 0L);
            if (condition.test(Chronotype.forVillager(candidate))) {
                return candidate;
            }
        }
        throw new IllegalStateException("No villager id matches the chronotype condition");
    }

    private static long mealsBeforeDinner(PlanningBundle bundle, UUID villager) {
        int dinnerAnchor = mealAnchor(NOMINAL_DINNER, villager);
        return bundle.agenda().stream().filter(block -> isEating(block) && block.at().civilTick() < dinnerAnchor).count();
    }

    private static TimeOfDay offsetByHalfHours(TimeOfDay reference, int halfHours) {
        return TimeOfDay.values()[reference.ordinal() + halfHours];
    }

    private static int mealAnchor(TimeOfDay nominalMeal, UUID villager) {
        return nominalMeal.getCivilTick() + Chronotype.forVillager(villager).mealOffsetTicks();
    }

    private static BehaviorCategory categoryOf(BehaviorKey key) {
        return DESCRIPTORS_BY_KEY.get(key).getCategory();
    }

    private static int estimateTicksOf(BehaviorKey key) {
        return DESCRIPTORS_BY_KEY.get(key).getEstimatedDuration().getTicksAsInt();
    }

    private static boolean isEating(AgendaBlock block) {
        return block.action() != null && block.action().behaviorKey().equals(BehaviorKey.EAT_FOOD);
    }

    private static List<BehaviorKey> fillerKeysOf(AgendaBlock block) {
        List<BehaviorKey> keys = new ArrayList<>();
        if (block.gapFilling() instanceof WeightedRandomFilling filling) {
            for (WeightedFillingChoice choice : filling.choices()) {
                AgendaInvocation invocation = choice.invocation();
                if (invocation instanceof BehaviorInvocation behavior) {
                    keys.add(behavior.behaviorKey());
                }
            }
        }

        return keys;
    }

    private static List<BehaviorKey> behaviorKeysOf(AgendaBlock block) {
        List<BehaviorKey> keys = new ArrayList<>();
        if (block.action() != null) {
            keys.add(block.action().behaviorKey());
        }
        keys.addAll(fillerKeysOf(block));
        return keys;
    }

    private static List<Integer> anchorsOf(PlanningBundle bundle) {
        return bundle.agenda().stream().map(block -> block.at().civilTick()).toList();
    }

    private static AgendaBlock blockAt(PlanningBundle bundle, int civilTick) {
        return bundle.agenda().stream().filter(block -> block.at().civilTick() == civilTick).findFirst().orElse(null);
    }

    /**
     * Returns how long the block runs inside the exact waking window.
     */
    private static int usableSpan(PlanningBundle bundle, int blockIndex) {
        long start = Math.max(bundle.datedAnchor(blockIndex).dayTime(), bundle.datedWake().dayTime());
        return (int) (bundle.blockEnd(blockIndex).dayTime() - start);
    }

}
