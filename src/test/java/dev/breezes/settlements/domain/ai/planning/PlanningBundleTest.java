package dev.breezes.settlements.domain.ai.planning;

import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationArguments;
import dev.breezes.settlements.domain.ai.planning.invocation.TargetTypeFilter;
import dev.breezes.settlements.domain.time.CivilTimeOfDay;
import dev.breezes.settlements.domain.time.GameTicks;
import dev.breezes.settlements.domain.time.TimeOfDay;
import dev.breezes.settlements.domain.world.CivilDateTime;
import dev.breezes.settlements.domain.world.WorldCalendar;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PlanningBundleTest {

    private static final long PLANNED_CALENDAR_DAY = 3;
    private static final int EARLY_BIRD_OFFSET_TICKS = -GameTicks.TICKS_PER_GAME_HOUR / 4;
    private static final int HALF_HOUR_LATENESS_MINUTES = 30;
    private static final int HOUR_LATENESS_MINUTES = 60;

    private static final ResourceLocation CATS = ResourceLocation.fromNamespaceAndPath("test", "cats");
    private static final ResourceLocation WOLVES = ResourceLocation.fromNamespaceAndPath("test", "wolves");

    private static final BehaviorInvocation DONATE_EMERALDS =
            new BehaviorInvocation(BehaviorKey.DONATE_EMERALDS, "", InvocationArguments.NONE);

    @Test
    void preservesSituationalIntentionsThatNameTheSameBehavior() {
        // Arrange
        BehaviorInvocation petCats = petAnimal(CATS);
        BehaviorInvocation petWolves = petAnimal(WOLVES);
        List<BehaviorInvocation> intentions = List.of(petCats, DONATE_EMERALDS, petWolves);

        // Act
        PlanningBundle bundle = bundleBuilder().situationalIntentions(intentions).build();

        // Assert
        assertEquals(List.of(petCats, DONATE_EMERALDS, petWolves), bundle.situationalIntentions());
    }

    @Test
    void acceptsAnEmptyAgendaAndAnEmptySituationalList() {
        // Act, Assert
        assertDoesNotThrow(() -> bundleBuilder().agenda(List.of()).situationalIntentions(List.of()).build());
    }

    @Test
    void rejectsADuplicateAnchor() {
        // Arrange
        List<AgendaBlock> agenda = List.of(block(TimeOfDay.AT_09_00), block(TimeOfDay.AT_09_00));

        // Act, Assert
        assertThrows(IllegalArgumentException.class, () -> bundleBuilder().agenda(agenda).build());
    }

    @Test
    void rejectsUnorderedAnchors() {
        // Arrange
        List<AgendaBlock> agenda = List.of(block(TimeOfDay.AT_12_00), block(TimeOfDay.AT_09_00));

        // Act, Assert
        assertThrows(IllegalArgumentException.class, () -> bundleBuilder().agenda(agenda).build());
    }

    @Test
    void acceptsAnchorsBeforeWakeAndAtOrAfterBedtime() {
        // Arrange
        DaySleepSchedule schedule = DaySleepSchedule.builder()
                .nominalWake(TimeOfDay.AT_07_00)
                .nominalBedtime(TimeOfDay.AT_21_00)
                .nominalNextWake(TimeOfDay.AT_07_00)
                .wakeSleepOffset(GameTicks.of(0))
                .build();
        List<AgendaBlock> agenda = List.of(
                block(TimeOfDay.AT_06_30), block(TimeOfDay.AT_21_00), block(TimeOfDay.AT_22_00));

        // Act, Assert
        assertDoesNotThrow(() -> bundleBuilder().sleepSchedule(schedule).agenda(agenda).build());
    }

    @Test
    void acceptsAnAgendaAtTheLimit() {
        // Arrange
        List<AgendaBlock> agenda = blocksAtConsecutiveTicks(PlanningBundle.MAX_AGENDA_BLOCK_COUNT);

        // Act, Assert
        assertDoesNotThrow(() -> bundleBuilder().agenda(agenda).build());
    }

    @Test
    void rejectsAnAgendaOneOverTheLimit() {
        // Arrange
        List<AgendaBlock> agenda = blocksAtConsecutiveTicks(PlanningBundle.MAX_AGENDA_BLOCK_COUNT + 1);

        // Act, Assert
        assertThrows(IllegalArgumentException.class, () -> bundleBuilder().agenda(agenda).build());
    }

    @Test
    void acceptsSituationalIntentionsAtTheLimit() {
        // Arrange
        List<BehaviorInvocation> intentions =
                Collections.nCopies(PlanningBundle.MAX_SITUATIONAL_INTENTION_COUNT, DONATE_EMERALDS);

        // Act, Assert
        assertDoesNotThrow(() -> bundleBuilder().situationalIntentions(intentions).build());
    }

    @Test
    void rejectsSituationalIntentionsOneOverTheLimit() {
        // Arrange
        List<BehaviorInvocation> intentions =
                Collections.nCopies(PlanningBundle.MAX_SITUATIONAL_INTENTION_COUNT + 1, DONATE_EMERALDS);

        // Act, Assert
        assertThrows(IllegalArgumentException.class, () -> bundleBuilder().situationalIntentions(intentions).build());
    }

    @Test
    void ignoresLaterEditsToTheSuppliedAgenda() {
        // Arrange
        AgendaBlock morning = block(TimeOfDay.AT_09_00);
        List<AgendaBlock> agenda = new ArrayList<>(List.of(morning));
        PlanningBundle bundle = bundleBuilder().agenda(agenda).build();

        // Act
        agenda.add(block(TimeOfDay.AT_12_00));

        // Assert
        assertEquals(List.of(morning), bundle.agenda());
    }

    @Test
    void datedWakeAndBedtime_applyTheOffsetOnThePlannedDay() {
        // Arrange
        PlanningBundle bundle = bundleBuilder()
                .sleepSchedule(sleepSchedule(TimeOfDay.AT_21_00, EARLY_BIRD_OFFSET_TICKS))
                .build();

        // Act
        CivilDateTime wake = bundle.datedWake();
        CivilDateTime bedtime = bundle.datedBedtime();

        // Assert
        assertEquals(datedOnPlannedDay(TimeOfDay.AT_07_00.getCivilTick() + EARLY_BIRD_OFFSET_TICKS), wake);
        assertEquals(datedOnPlannedDay(TimeOfDay.AT_21_00.getCivilTick() + EARLY_BIRD_OFFSET_TICKS), bedtime);
    }

    @Test
    void datedAnchor_isTheBlockAnchorOnThePlannedDay() {
        // Arrange
        PlanningBundle bundle = bundleBuilder()
                .agenda(List.of(block(TimeOfDay.AT_09_00), block(TimeOfDay.AT_12_00)))
                .build();

        // Act
        CivilDateTime anchor = bundle.datedAnchor(1);

        // Assert
        assertEquals(datedOnPlannedDay(TimeOfDay.AT_12_00.getCivilTick()), anchor);
    }

    @Test
    void datedAnchor_rejectsAnIndexPastTheLastBlock() {
        // Arrange
        PlanningBundle bundle = bundleBuilder().agenda(List.of(block(TimeOfDay.AT_09_00))).build();

        // Act, Assert
        assertThrows(IndexOutOfBoundsException.class, () -> bundle.datedAnchor(1));
    }

    @Test
    void blockEnd_isTheNextAnchor_whenItComesBeforeBedtime() {
        // Arrange
        PlanningBundle bundle = bundleBuilder()
                .agenda(List.of(block(TimeOfDay.AT_09_00), block(TimeOfDay.AT_12_00)))
                .build();

        // Act
        CivilDateTime end = bundle.blockEnd(0);

        // Assert
        assertEquals(datedOnPlannedDay(TimeOfDay.AT_12_00.getCivilTick()), end);
    }

    @Test
    void blockEnd_isTheExactBedtime_forTheLastBlock() {
        // Arrange
        PlanningBundle bundle = bundleBuilder()
                .sleepSchedule(sleepSchedule(TimeOfDay.AT_21_00, EARLY_BIRD_OFFSET_TICKS))
                .agenda(List.of(block(TimeOfDay.AT_09_00)))
                .build();

        // Act
        CivilDateTime end = bundle.blockEnd(0);

        // Assert
        assertEquals(datedOnPlannedDay(TimeOfDay.AT_21_00.getCivilTick() + EARLY_BIRD_OFFSET_TICKS), end);
    }

    @Test
    void blockEnd_isTheExactBedtime_whenTheNextAnchorFollowsIt() {
        // Arrange
        PlanningBundle bundle = bundleBuilder()
                .sleepSchedule(sleepSchedule(TimeOfDay.AT_21_00, 0))
                .agenda(List.of(block(TimeOfDay.AT_20_00), block(TimeOfDay.AT_22_00)))
                .build();

        // Act
        CivilDateTime end = bundle.blockEnd(0);

        // Assert
        assertEquals(datedOnPlannedDay(TimeOfDay.AT_21_00.getCivilTick()), end);
    }

    @Test
    void blockEnd_rejectsAnIndexPastTheLastBlock() {
        // Arrange
        PlanningBundle bundle = bundleBuilder().agenda(List.of(block(TimeOfDay.AT_09_00))).build();

        // Act, Assert
        assertThrows(IndexOutOfBoundsException.class, () -> bundle.blockEnd(1));
    }

    @Test
    void ordinaryRunCapAtAnchor_isTheAnchor_forAStrictBlock() {
        // Arrange
        PlanningBundle bundle = bundleBuilder()
                .agenda(List.of(block(TimeOfDay.AT_09_00), block(TimeOfDay.AT_12_00, 0), block(TimeOfDay.AT_14_00)))
                .build();

        // Act
        CivilDateTime cap = bundle.ordinaryRunCapAtAnchor(1);

        // Assert
        assertEquals(datedOnPlannedDay(TimeOfDay.AT_12_00.getCivilTick()), cap);
    }

    @Test
    void ordinaryRunCapAtAnchor_addsTheLateness_whenItEndsInsideTheBlock() {
        // Arrange
        PlanningBundle bundle = bundleBuilder()
                .agenda(List.of(
                        block(TimeOfDay.AT_09_00),
                        block(TimeOfDay.AT_12_00, HALF_HOUR_LATENESS_MINUTES),
                        block(TimeOfDay.AT_14_00)))
                .build();

        // Act
        CivilDateTime cap = bundle.ordinaryRunCapAtAnchor(1);

        // Assert
        assertEquals(datedOnPlannedDay(TimeOfDay.AT_12_30.getCivilTick()), cap);
    }

    @Test
    void ordinaryRunCapAtAnchor_isTheNextAnchor_whenTheLatenessOutlastsAShortBlock() {
        // Arrange
        PlanningBundle bundle = bundleBuilder()
                .agenda(List.of(
                        block(TimeOfDay.AT_09_00),
                        block(TimeOfDay.AT_12_00, HOUR_LATENESS_MINUTES),
                        block(TimeOfDay.AT_12_30)))
                .build();

        // Act
        CivilDateTime cap = bundle.ordinaryRunCapAtAnchor(1);

        // Assert
        assertEquals(datedOnPlannedDay(TimeOfDay.AT_12_30.getCivilTick()), cap);
    }

    @Test
    void ordinaryRunCapAtAnchor_isTheExactBedtime_whenTheLatenessOutlastsTheLastBlock() {
        // Arrange
        PlanningBundle bundle = bundleBuilder()
                .sleepSchedule(sleepSchedule(TimeOfDay.AT_21_00, 0))
                .agenda(List.of(block(TimeOfDay.AT_09_00), block(TimeOfDay.AT_20_30, HOUR_LATENESS_MINUTES)))
                .build();

        // Act
        CivilDateTime cap = bundle.ordinaryRunCapAtAnchor(1);

        // Assert
        assertEquals(datedOnPlannedDay(TimeOfDay.AT_21_00.getCivilTick()), cap);
    }

    @Test
    void ordinaryRunCapAtAnchor_isTheExactBedtimeOnThePlannedDay_whenTheLatenessPassesMidnight() {
        // Arrange
        CivilTimeOfDay lastTickOfTheDay = new CivilTimeOfDay(TimeOfDay.TICKS_PER_DAY - 1);
        PlanningBundle bundle = bundleBuilder()
                .sleepSchedule(sleepSchedule(DaySleepSchedule.LATEST_BEDTIME, 0))
                .agenda(List.of(
                        block(TimeOfDay.AT_09_00),
                        block(lastTickOfTheDay, AgendaBlock.LONGEST_MAX_LATENESS_MINUTES)))
                .build();

        // Act
        CivilDateTime cap = bundle.ordinaryRunCapAtAnchor(1);

        // Assert
        assertEquals(datedOnPlannedDay(DaySleepSchedule.LATEST_BEDTIME.getCivilTick()), cap);
    }

    @Test
    void ordinaryRunCapAtAnchor_isTheEarlierExactBedtime_whenTheAnchorFollowsBedtime() {
        // Arrange
        PlanningBundle bundle = bundleBuilder()
                .sleepSchedule(sleepSchedule(TimeOfDay.AT_21_00, 0))
                .agenda(List.of(block(TimeOfDay.AT_09_00), block(TimeOfDay.AT_22_00, HALF_HOUR_LATENESS_MINUTES)))
                .build();

        // Act
        CivilDateTime cap = bundle.ordinaryRunCapAtAnchor(1);

        // Assert
        assertEquals(datedOnPlannedDay(TimeOfDay.AT_21_00.getCivilTick()), cap);
    }

    private static CivilDateTime datedOnPlannedDay(int civilTick) {
        return new CivilDateTime(WorldCalendar.absoluteTickForCivil(PLANNED_CALENDAR_DAY, civilTick));
    }

    private static DaySleepSchedule sleepSchedule(TimeOfDay nominalBedtime, int wakeSleepOffsetTicks) {
        return DaySleepSchedule.builder()
                .nominalWake(TimeOfDay.AT_07_00)
                .nominalBedtime(nominalBedtime)
                .nominalNextWake(TimeOfDay.AT_07_00)
                .wakeSleepOffset(GameTicks.of(wakeSleepOffsetTicks))
                .build();
    }

    private static List<AgendaBlock> blocksAtConsecutiveTicks(int blockCount) {
        return IntStream.range(0, blockCount).mapToObj(tick -> block(new CivilTimeOfDay(tick))).toList();
    }

    private static PlanningBundle.PlanningBundleBuilder bundleBuilder() {
        return PlanningBundle.builder()
                .generation(new PlanningGeneration(1))
                .author(PlanAuthor.HEURISTIC)
                .calendarDay(PLANNED_CALENDAR_DAY)
                .sleepSchedule(DaySleepSchedule.builder()
                        .nominalWake(TimeOfDay.AT_07_00)
                        .nominalBedtime(TimeOfDay.AT_21_00)
                        .nominalNextWake(TimeOfDay.AT_07_00)
                        .wakeSleepOffset(GameTicks.of(0))
                        .build())
                .agenda(List.of())
                .situationalIntentions(List.of());
    }

    private static AgendaBlock block(TimeOfDay at) {
        return block(CivilTimeOfDay.of(at));
    }

    private static AgendaBlock block(CivilTimeOfDay at) {
        return AgendaBlock.builder()
                .at(at)
                .gapFilling(new AgendaGapFilling.AmbientFilling())
                .build();
    }

    private static AgendaBlock block(TimeOfDay at, int maxLatenessMinutes) {
        return block(CivilTimeOfDay.of(at), maxLatenessMinutes);
    }

    private static AgendaBlock block(CivilTimeOfDay at, int maxLatenessMinutes) {
        return AgendaBlock.builder()
                .at(at)
                .gapFilling(new AgendaGapFilling.AmbientFilling())
                .maxLatenessMinutes(maxLatenessMinutes)
                .build();
    }

    private static BehaviorInvocation petAnimal(ResourceLocation includedEntityType) {
        return new BehaviorInvocation(BehaviorKey.PET_ANIMAL, "",
                new InvocationArguments(new TargetTypeFilter(Set.of(includedEntityType), Set.of())));
    }

}
