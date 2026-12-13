package dev.breezes.settlements.application.ui.book.day;

import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.planning.AgendaBlock;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFilling;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFillingMode;
import dev.breezes.settlements.domain.ai.planning.BackgroundActivity;
import dev.breezes.settlements.domain.ai.planning.DaySleepSchedule;
import dev.breezes.settlements.domain.ai.planning.PlanAuthor;
import dev.breezes.settlements.domain.ai.planning.PlanningBundle;
import dev.breezes.settlements.domain.ai.planning.PlanningGeneration;
import dev.breezes.settlements.domain.ai.planning.invocation.AgendaInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.AmbientInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationArguments;
import dev.breezes.settlements.domain.ai.schedule.PlanDayType;
import dev.breezes.settlements.domain.time.CivilTimeOfDay;
import dev.breezes.settlements.domain.time.GameTicks;
import dev.breezes.settlements.domain.time.TimeOfDay;
import dev.breezes.settlements.domain.world.CivilDateTime;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VillagerDaySnapshotBuilderPlanTest {

    private static final long CALENDAR_DAY = VillagerDayFixtures.DAY;
    private static final BehaviorKey FISHING = BehaviorKey.FISHING;
    private static final BehaviorKey SHEAR_SHEEP = BehaviorKey.SHEAR_SHEEP;
    private static final BehaviorKey BREED_SHEEP = BehaviorKey.BREED_SHEEP;
    private static final BehaviorKey HARVEST_ORE = BehaviorKey.HARVEST_ORE;

    private static final Function<BehaviorKey, Optional<BehaviorDisplayMetadata>> EVERY_BEHAVIOR_DESCRIBED =
            key -> Optional.of(displayFor(key.id()));

    @Test
    void behaviorTable_namesEachBehaviorOnceInFirstSeenOrder_withIndexesMatchingTheTable() {
        // Arrange
        AgendaBlock first = block(TimeOfDay.AT_08_00, behavior(FISHING, "Fish is cheap"),
                new AgendaGapFilling.RepeatSequenceFilling(List.of(behavior(SHEAR_SHEEP, ""), behavior(FISHING, ""))));
        AgendaBlock second = block(TimeOfDay.AT_10_00, behavior(HARVEST_ORE, "Ore is due"), ambient());
        PlanningBundle bundle = bundle(List.of(first, second),
                List.of(behavior(BREED_SHEEP, "Lambs"), behavior(FISHING, "Calm water")));

        // Act
        VillagerDayPlan plan = convert(bundle, EVERY_BEHAVIOR_DESCRIBED);

        // Assert
        assertEquals(List.of(FISHING, SHEAR_SHEEP, HARVEST_ORE, BREED_SHEEP),
                plan.behaviors().stream().map(VillagerDayBehavior::behaviorKey).toList());
        assertEquals(0, plan.blocks().get(0).action().behaviorIndex());
        assertEquals(List.of(VillagerDayFillerEntry.ofBehavior(1), VillagerDayFillerEntry.ofBehavior(0)),
                plan.blocks().get(0).filler().entries());
        assertEquals(2, plan.blocks().get(1).action().behaviorIndex());
        assertEquals(List.of(3, 0), plan.chances().stream().map(VillagerDayIntendedBehavior::behaviorIndex).toList());
    }

    @Test
    void block_withNoAction_hasNoActionAndKeepsItsFillerAndIntention() {
        // Arrange
        AgendaBlock spareTimeOnly = AgendaBlock.builder()
                .at(CivilTimeOfDay.of(TimeOfDay.AT_08_00))
                .action(null)
                .gapFilling(new AgendaGapFilling.RepeatSequenceFilling(List.of(behavior(FISHING, ""))))
                .maxLatenessMinutes(0)
                .backgroundIntention(BackgroundActivity.MEET)
                .build();

        // Act
        VillagerDayPlan plan = convert(bundle(List.of(spareTimeOnly), List.of()), EVERY_BEHAVIOR_DESCRIBED);

        // Assert
        VillagerDayPlanBlock block = plan.blocks().getFirst();
        assertNull(block.action());
        assertEquals(AgendaGapFillingMode.REPEAT_SEQUENCE, block.filler().mode());
        assertEquals(BackgroundActivity.MEET, block.intention());
    }

    @Test
    void filler_ofEachMode_carriesTheModeAndItsEntriesInOrder_withBreaksAsBreaks() {
        // Arrange
        AgendaInvocation aBreak = new AmbientInvocation("", AmbientInvocation.SHORTEST_MINIMUM_GAME_MINUTES);
        AgendaBlock ambientBlock = block(TimeOfDay.AT_08_00, null, ambient());
        AgendaBlock repeatedBlock = block(TimeOfDay.AT_09_00, null, new AgendaGapFilling.RepeatSequenceFilling(
                List.of(behavior(FISHING, ""), aBreak, behavior(SHEAR_SHEEP, ""), behavior(FISHING, ""))));
        AgendaBlock weightedBlock = block(TimeOfDay.AT_10_00, null, new AgendaGapFilling.WeightedRandomFilling(List.of(
                new AgendaGapFilling.WeightedFillingChoice(2, aBreak),
                new AgendaGapFilling.WeightedFillingChoice(5, behavior(SHEAR_SHEEP, "")),
                new AgendaGapFilling.WeightedFillingChoice(1, behavior(FISHING, "")))));

        // Act
        VillagerDayPlan plan = convert(bundle(List.of(ambientBlock, repeatedBlock, weightedBlock), List.of()),
                EVERY_BEHAVIOR_DESCRIBED);

        // Assert
        VillagerDayFiller ambientFiller = plan.blocks().get(0).filler();
        assertEquals(AgendaGapFillingMode.AMBIENT, ambientFiller.mode());
        assertTrue(ambientFiller.entries().isEmpty());
        VillagerDayFiller repeatedFiller = plan.blocks().get(1).filler();
        assertEquals(AgendaGapFillingMode.REPEAT_SEQUENCE, repeatedFiller.mode());
        assertEquals(List.of(VillagerDayFillerEntry.ofBehavior(0), VillagerDayFillerEntry.ofBreak(),
                VillagerDayFillerEntry.ofBehavior(1), VillagerDayFillerEntry.ofBehavior(0)), repeatedFiller.entries());
        VillagerDayFiller weightedFiller = plan.blocks().get(2).filler();
        assertEquals(AgendaGapFillingMode.WEIGHTED_RANDOM, weightedFiller.mode());
        assertEquals(List.of(VillagerDayFillerEntry.ofBreak(), VillagerDayFillerEntry.ofBehavior(1),
                VillagerDayFillerEntry.ofBehavior(0)), weightedFiller.entries());
    }

    @Test
    void chances_keepRankOrderAndTheirOwnReasons_evenWhenTheyNameTheSameBehavior() {
        // Arrange
        PlanningBundle bundle = bundle(List.of(),
                List.of(behavior(FISHING, "Best pond"), behavior(SHEAR_SHEEP, "Wool"), behavior(FISHING, "Spare rod")));

        // Act
        VillagerDayPlan plan = convert(bundle, EVERY_BEHAVIOR_DESCRIBED);

        // Assert
        assertEquals(List.of(0, 1, 0),
                plan.chances().stream().map(VillagerDayIntendedBehavior::behaviorIndex).toList());
        assertEquals(List.of("Best pond", "Wool", "Spare rod"),
                plan.chances().stream().map(VillagerDayIntendedBehavior::reason).toList());
    }

    @Test
    void planFields_comeFromTheBundle_withTheInstallationTimePassedThrough() {
        // Arrange
        PlanDayType dayType = PlanDayType.REST_DAY;
        PlanAuthor author = PlanAuthor.HEURISTIC;
        // The offset is nonzero and the two wakes differ, so neither nominal times nor tomorrow's wake can match
        DaySleepSchedule sleepSchedule = DaySleepSchedule.builder()
                .nominalWake(TimeOfDay.AT_07_00)
                .nominalBedtime(TimeOfDay.AT_21_00)
                .nominalNextWake(TimeOfDay.AT_09_00)
                .wakeSleepOffset(GameTicks.of(1_500))
                .build();
        PlanningBundle bundle = bundleBy(author, sleepSchedule,
                List.of(block(TimeOfDay.AT_08_00, behavior(FISHING, ""), ambient())), List.of());
        CivilDateTime installedAt = VillagerDayFixtures.at(6500);

        // Act
        VillagerDayPlan plan = VillagerDaySnapshotBuilder.planOf(bundle, dayType, installedAt,
                EVERY_BEHAVIOR_DESCRIBED);

        // Assert
        assertEquals(CALENDAR_DAY, plan.calendarDay());
        assertEquals(dayType, plan.dayType());
        assertEquals(author, plan.author());
        assertEquals(bundle.datedWake(), plan.wake());
        assertEquals(bundle.datedBedtime(), plan.bedtime());
        assertNotEquals(sleepSchedule.wake(), sleepSchedule.nextWake());
        assertEquals(bundle.datedAnchor(0), plan.blocks().getFirst().anchor());
        assertEquals(installedAt, plan.installedAt());
    }

    @Test
    void behavior_withNoDisplayInformation_takesTheUnknownBehaviorFallbackAndKeepsItsKey() {
        // Arrange
        PlanningBundle bundle = bundle(List.of(), List.of(behavior(FISHING, "")));

        // Act
        VillagerDayPlan plan = convert(bundle, key -> Optional.empty());

        // Assert
        VillagerDayBehavior behavior = plan.behaviors().getFirst();
        assertEquals(FISHING, behavior.behaviorKey());
        assertEquals(VillagerDayBehaviorTable.UNKNOWN_BEHAVIOR_DISPLAY, behavior.display());
    }

    @Test
    void behavior_whoseDisplayNameKeyOrIconIsPastItsCap_takesTheFallback() {
        // Arrange
        String tooLong = "a".repeat(VillagerDayLimits.MAX_KEY_LENGTH + 1);
        BehaviorDisplayMetadata longNameKey = BehaviorDisplayMetadata.builder()
                .displayNameKey(tooLong)
                .iconItemId(ResourceLocation.withDefaultNamespace("stone"))
                .build();
        BehaviorDisplayMetadata longIconId = BehaviorDisplayMetadata.builder()
                .displayNameKey("ui.test.short")
                .iconItemId(ResourceLocation.withDefaultNamespace(tooLong))
                .build();
        PlanningBundle bundle = bundle(List.of(), List.of(behavior(FISHING, ""), behavior(SHEAR_SHEEP, "")));

        // Act
        VillagerDayPlan plan = convert(bundle, key -> Optional.of(key.equals(FISHING) ? longNameKey : longIconId));

        // Assert
        assertEquals(VillagerDayBehaviorTable.UNKNOWN_BEHAVIOR_DISPLAY, plan.behaviors().get(0).display());
        assertEquals(VillagerDayBehaviorTable.UNKNOWN_BEHAVIOR_DISPLAY, plan.behaviors().get(1).display());
    }

    private static VillagerDayPlan convert(PlanningBundle bundle,
                                           Function<BehaviorKey, Optional<BehaviorDisplayMetadata>> displayLookup) {
        return VillagerDaySnapshotBuilder.planOf(bundle, PlanDayType.WORK_DAY, null, displayLookup);
    }

    private static PlanningBundle bundle(List<AgendaBlock> blocks, List<BehaviorInvocation> intentions) {
        return bundleBy(PlanAuthor.SIS, blocks, intentions);
    }

    private static PlanningBundle bundleBy(PlanAuthor author,
                                           List<AgendaBlock> blocks,
                                           List<BehaviorInvocation> intentions) {
        DaySleepSchedule sleepSchedule = DaySleepSchedule.builder()
                .nominalWake(TimeOfDay.AT_07_00)
                .nominalBedtime(TimeOfDay.AT_21_00)
                .nominalNextWake(TimeOfDay.AT_07_00)
                .wakeSleepOffset(GameTicks.of(0))
                .build();
        return bundleBy(author, sleepSchedule, blocks, intentions);
    }

    private static PlanningBundle bundleBy(PlanAuthor author,
                                           DaySleepSchedule sleepSchedule,
                                           List<AgendaBlock> blocks,
                                           List<BehaviorInvocation> intentions) {
        return PlanningBundle.builder()
                .generation(new PlanningGeneration(1))
                .author(author)
                .calendarDay(CALENDAR_DAY)
                .sleepSchedule(sleepSchedule)
                .agenda(blocks)
                .situationalIntentions(intentions)
                .build();
    }

    private static AgendaBlock block(TimeOfDay anchor, BehaviorInvocation action, AgendaGapFilling gapFilling) {
        return AgendaBlock.builder()
                .at(CivilTimeOfDay.of(anchor))
                .action(action)
                .gapFilling(gapFilling)
                .maxLatenessMinutes(0)
                .build();
    }

    private static AgendaGapFilling ambient() {
        return new AgendaGapFilling.AmbientFilling();
    }

    private static BehaviorInvocation behavior(BehaviorKey key, String reason) {
        return new BehaviorInvocation(key, reason, InvocationArguments.NONE);
    }

    private static BehaviorDisplayMetadata displayFor(String label) {
        return BehaviorDisplayMetadata.builder()
                .displayNameKey("ui.test." + label)
                .iconItemId(ResourceLocation.withDefaultNamespace("stone"))
                .build();
    }

}
