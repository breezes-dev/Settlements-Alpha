package dev.breezes.settlements.domain.ai.planning;

import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFilling.RepeatSequenceFilling;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFilling.WeightedFillingChoice;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFilling.WeightedRandomFilling;
import dev.breezes.settlements.domain.ai.planning.invocation.AgendaInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.AmbientInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationArguments;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AgendaGapFillingTest {

    private static final BehaviorInvocation FISHING =
            new BehaviorInvocation(BehaviorKey.FISHING, "", InvocationArguments.NONE);

    private static final BehaviorInvocation EAT_FOOD =
            new BehaviorInvocation(BehaviorKey.EAT_FOOD, "", InvocationArguments.NONE);

    private static final AmbientInvocation AMBIENT =
            new AmbientInvocation("", AmbientInvocation.SHORTEST_MINIMUM_GAME_MINUTES);

    private static final int ANY_VALID_WEIGHT = 1;

    @Test
    void repeatSequence_rejectsAnEmptySequence() {
        // Arrange
        List<AgendaInvocation> noActions = List.of();

        // Act, Assert
        assertThrows(IllegalArgumentException.class, () -> new RepeatSequenceFilling(noActions));
    }

    @Test
    void repeatSequence_acceptsASequenceAtTheLimit() {
        // Arrange
        List<AgendaInvocation> sequence =
                Collections.nCopies(RepeatSequenceFilling.MAX_SEQUENCE_LENGTH, FISHING);

        // Act, Assert
        assertDoesNotThrow(() -> new RepeatSequenceFilling(sequence));
    }

    @Test
    void repeatSequence_rejectsASequenceOneOverTheLimit() {
        // Arrange
        List<AgendaInvocation> sequence =
                Collections.nCopies(RepeatSequenceFilling.MAX_SEQUENCE_LENGTH + 1, FISHING);

        // Act, Assert
        assertThrows(IllegalArgumentException.class, () -> new RepeatSequenceFilling(sequence));
    }

    @Test
    void repeatSequence_ignoresLaterEditsToTheSuppliedList() {
        // Arrange
        List<AgendaInvocation> sequence = new ArrayList<>(List.of(FISHING));
        RepeatSequenceFilling filling = new RepeatSequenceFilling(sequence);

        // Act
        sequence.add(EAT_FOOD);

        // Assert
        assertEquals(List.of(FISHING), filling.sequence());
    }

    @Test
    void weightedRandom_rejectsNoChoices() {
        // Arrange
        List<WeightedFillingChoice> noChoices = List.of();

        // Act, Assert
        assertThrows(IllegalArgumentException.class, () -> new WeightedRandomFilling(noChoices));
    }

    @Test
    void weightedRandom_acceptsChoicesAtTheLimit() {
        // Arrange
        List<WeightedFillingChoice> choices = Collections.nCopies(WeightedRandomFilling.MAX_CHOICE_COUNT,
                new WeightedFillingChoice(ANY_VALID_WEIGHT, FISHING));

        // Act, Assert
        assertDoesNotThrow(() -> new WeightedRandomFilling(choices));
    }

    @Test
    void weightedRandom_rejectsChoicesOneOverTheLimit() {
        // Arrange
        List<WeightedFillingChoice> choices = Collections.nCopies(WeightedRandomFilling.MAX_CHOICE_COUNT + 1,
                new WeightedFillingChoice(ANY_VALID_WEIGHT, FISHING));

        // Act, Assert
        assertThrows(IllegalArgumentException.class, () -> new WeightedRandomFilling(choices));
    }

    @Test
    void isWeightWithinBounds_acceptsBothBounds() {
        // Act
        boolean smallestAccepted = WeightedFillingChoice.isWeightWithinBounds(1);
        boolean largestAccepted = WeightedFillingChoice.isWeightWithinBounds(WeightedFillingChoice.MAX_WEIGHT);

        // Assert
        assertTrue(smallestAccepted);
        assertTrue(largestAccepted);
    }

    @Test
    void isWeightWithinBounds_rejectsAWeightAboveTheLargest() {
        // Act
        boolean aboveLargestAccepted =
                WeightedFillingChoice.isWeightWithinBounds(WeightedFillingChoice.MAX_WEIGHT + 1);

        // Assert
        assertFalse(aboveLargestAccepted);
    }

    @Test
    void weightedChoice_rejectsAZeroWeight() {
        // Act, Assert
        assertThrows(IllegalArgumentException.class, () -> new WeightedFillingChoice(0, FISHING));
    }

    @Test
    void weightedChoice_rejectsAWeightAboveTheLargest() {
        // Arrange
        int aboveLargest = WeightedFillingChoice.MAX_WEIGHT + 1;

        // Act, Assert
        assertThrows(IllegalArgumentException.class, () -> new WeightedFillingChoice(aboveLargest, FISHING));
    }

    @Test
    void listModesAcceptAmbientInvocations() {
        // Arrange
        List<AgendaInvocation> sequence = List.of(FISHING, AMBIENT);
        List<WeightedFillingChoice> choices = List.of(
                new WeightedFillingChoice(ANY_VALID_WEIGHT, FISHING),
                new WeightedFillingChoice(ANY_VALID_WEIGHT, AMBIENT));

        // Act, Assert
        assertDoesNotThrow(() -> new RepeatSequenceFilling(sequence));
        assertDoesNotThrow(() -> new WeightedRandomFilling(choices));
    }

    @Test
    void mode_eachFillingReportsItsOwnKind() {
        // Arrange
        AgendaGapFilling ambient = new AgendaGapFilling.AmbientFilling();
        AgendaGapFilling repeatSequence = new RepeatSequenceFilling(List.of(FISHING));
        AgendaGapFilling weightedRandom = new WeightedRandomFilling(
                List.of(new WeightedFillingChoice(ANY_VALID_WEIGHT, FISHING)));

        // Act, Assert
        assertEquals(AgendaGapFillingMode.AMBIENT, ambient.mode());
        assertEquals(AgendaGapFillingMode.REPEAT_SEQUENCE, repeatSequence.mode());
        assertEquals(AgendaGapFillingMode.WEIGHTED_RANDOM, weightedRandom.mode());
    }

}
