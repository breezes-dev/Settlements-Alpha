package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.application.ui.book.VillagerHungerCategory;
import dev.breezes.settlements.application.ui.book.VillagerLiveFactsSnapshot;
import dev.breezes.settlements.application.ui.book.VillagerNatureSnapshot;
import dev.breezes.settlements.application.ui.book.VillagerPersonaState;
import dev.breezes.settlements.domain.genetics.GeneType;
import dev.breezes.settlements.domain.personality.OriginType;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VillagerBookFactsTest {

    @Test
    void equalInGroups_whenOnlyAnotherGroupChanged() {
        // Arrange
        VillagerBookFacts shown = VillagerBookFacts.NONE.withLiveFacts(liveFacts(5)).withNature(nature());
        VillagerBookFacts latest = shown.withLiveFacts(liveFacts(6));

        // Act
        boolean equal = latest.equalsInGroups(shown, Set.of(VillagerBookFacts.Group.NATURE));

        // Assert
        assertTrue(equal);
    }

    @Test
    void unequalInGroups_whenAGivenGroupChanged() {
        // Arrange
        VillagerBookFacts shown = VillagerBookFacts.NONE.withLiveFacts(liveFacts(5)).withNature(nature());
        VillagerBookFacts latest = shown.withLiveFacts(liveFacts(6));

        // Act
        boolean equal = latest.equalsInGroups(shown,
                Set.of(VillagerBookFacts.Group.LIVE_FACTS, VillagerBookFacts.Group.NATURE));

        // Assert
        assertFalse(equal);
    }

    @Test
    void unequalInGroups_whenAGivenGroupFirstArrives() {
        // Arrange
        VillagerBookFacts latest = VillagerBookFacts.NONE.withNature(nature());

        // Act
        boolean equal = latest.equalsInGroups(VillagerBookFacts.NONE, Set.of(VillagerBookFacts.Group.NATURE));

        // Assert
        assertFalse(equal);
    }

    @Test
    void equalInGroups_forEqualButSeparatelyBuiltFacts() {
        // Arrange
        VillagerBookFacts shown = VillagerBookFacts.NONE.withLiveFacts(liveFacts(5));
        VillagerBookFacts latest = VillagerBookFacts.NONE.withLiveFacts(liveFacts(5));

        // Act
        boolean equal = latest.equalsInGroups(shown, Set.of(VillagerBookFacts.Group.LIVE_FACTS));

        // Assert
        assertTrue(equal);
    }

    @Test
    void receivingAGroup_keepsTheOtherGroups() {
        // Arrange
        VillagerLiveFactsSnapshot liveFacts = liveFacts(5);
        VillagerNatureSnapshot nature = nature();

        // Act
        VillagerBookFacts natureAfterLiveFacts = VillagerBookFacts.NONE.withLiveFacts(liveFacts).withNature(nature);
        VillagerBookFacts liveFactsAfterNature = VillagerBookFacts.NONE.withNature(nature).withLiveFacts(liveFacts);

        // Assert
        assertEquals(new VillagerBookFacts(null, liveFacts, nature), natureAfterLiveFacts);
        assertEquals(new VillagerBookFacts(null, liveFacts, nature), liveFactsAfterNature);
    }

    private static VillagerLiveFactsSnapshot liveFacts(int reputation) {
        return VillagerLiveFactsSnapshot.builder()
                .origin(OriginType.WORLDGEN)
                .hungerCategory(VillagerHungerCategory.WELL_FED)
                .hungerPercent(90)
                .reputation(reputation)
                .tradeExperience(0)
                .build();
    }

    private static VillagerNatureSnapshot nature() {
        return VillagerNatureSnapshot.builder()
                .personaState(VillagerPersonaState.OFF)
                .geneValues(Collections.nCopies(GeneType.VALUES.length, 0.5))
                .build();
    }

}
